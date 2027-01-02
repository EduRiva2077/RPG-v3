package com.tebm.v3.asset;

import com.jayway.jsonpath.JsonPath;
import com.tebm.v3.TableTest;
import com.tebm.v3.common.RuleViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** O que entra pelo envio de imagens: só arquivo inteiro, de tamanho que o computador abre, e sem deixar sobras. */
@TableTest
class UploadTests {

    /** Feitas com o Pillow: nenhuma vem de livro. */
    private static final Map<String, String> TYPES = Map.of("rgb.png", "image/png", "paleta.png", "image/png", "entrelacada.png", "image/png",
            "cinza16.png", "image/png", "base.jpg", "image/jpeg", "progressiva.jpg", "image/jpeg", "cmyk.jpg", "image/jpeg", "perdas.webp", "image/webp", "exata.webp", "image/webp",
            "alfa.webp", "image/webp");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private AssetRepository repository;

    @Test
    void acceptsEveryWholeFormat() throws Exception {
        for (var e : TYPES.entrySet()) {
            assertThat(send(sample(e.getKey()), "application/octet-stream")).as(e.getKey()).isEqualTo(201);
        }
    }

    /** O caso da auditoria: assinatura e dimensões certas, e mais nada. */
    @Test
    void refusesAHeaderWithoutAnImage() throws Exception {
        assertThat(send(Arrays.copyOf(sample("rgb.png"), 24), "image/png")).isEqualTo(409);
    }

    @ParameterizedTest
    @ValueSource(strings = {"rgb.png", "paleta.png", "entrelacada.png", "base.jpg", "progressiva.jpg", "perdas.webp", "exata.webp", "alfa.webp"})
    void refusesFilesCutShort(String name) throws Exception {
        byte[] whole = sample(name);
        for (double part : new double[] {0.1, 0.5, 0.9}) {
            assertThat(send(Arrays.copyOf(whole, (int) (whole.length * part)), TYPES.get(name))).as(name + " " + part).isEqualTo(409);
        }
        assertThat(send(Arrays.copyOf(whole, whole.length - 3), TYPES.get(name))).as(name + " sem o fim").isEqualTo(409);
    }

    @Test
    void refusesDamagedPixels() throws Exception {
        byte[] png = sample("rgb.png");
        png[png.length / 2] ^= 0x55;
        assertThat(send(png, "image/png")).isEqualTo(409);
    }

    @Test
    void refusesOtherThingsDressedAsImages() throws Exception {
        for (String text : new String[] {"", "<svg onload=alert(1)>", "GIF89a", "<html>"}) {
            assertThat(send(text.getBytes(), "image/png")).as(text).isIn(400, 409);
        }
    }

    /** Cada lado cabe no limite, mas a imagem aberta ocuparia 256 MB de vídeo. */
    @Test
    void refusesTooManyPixels(@TempDir Path folder) throws Exception {
        var service = new AssetService(repository, folder);
        assertThatThrownBy(() -> service.store(sample("8192x8192.png"))).isInstanceOf(RuleViolationException.class).hasMessageContaining("8192");
        assertThat(folder).isEmptyDirectory();
    }

    @Test
    void aRefusedUploadLeavesNothingBehind(@TempDir Path folder) throws Exception {
        long rows = repository.count();
        assertThatThrownBy(() -> new AssetService(repository, folder).store(Arrays.copyOf(sample("rgb.png"), 24))).isInstanceOf(RuleViolationException.class);
        assertThat(folder).isEmptyDirectory();
        assertThat(repository.count()).isEqualTo(rows);
    }

    @Test
    void aDatabaseFailureLeavesNoLooseFile(@TempDir Path folder) throws Exception {
        AssetRepository broken = Mockito.mock(AssetRepository.class);
        Mockito.when(broken.save(any())).thenThrow(new DataAccessResourceFailureException("fora do ar"));
        byte[] png = sample("rgb.png");
        assertThatThrownBy(() -> new AssetService(broken, folder).store(png)).isInstanceOf(DataAccessResourceFailureException.class);
        assertThat(folder).isEmptyDirectory();
    }

    /** A porta dos jogadores entrega a cena exibida, e nenhuma outra imagem, mesmo para quem sabe o id. */
    @Test
    void playersOnlyGetTheImagesOnScreen() throws Exception {
        String shown = upload();
        String secret = upload();
        String campaign = id(mvc.perform(post("/api/v1/campaigns").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Imagens\"}")));
        String[] scenes = new String[2];
        for (int i = 0; i < 2; i++) {
            scenes[i] = id(mvc.perform(post("/api/v1/campaigns/" + campaign + "/scenes").contentType(MediaType.APPLICATION_JSON).content("""
                    {"name":"C","mapAssetId":"%s","terrain":"STONE","widthM":30,"heightM":21,"gridEnabled":true}""".formatted(i == 0 ? shown : secret))));
        }
        mvc.perform(post("/api/v1/scenes/" + scenes[0] + "/present"));
        assertThat(image(shown)).isEqualTo(200);
        assertThat(image(secret)).isEqualTo(404);
        mvc.perform(post("/api/v1/scenes/" + scenes[1] + "/present"));
        assertThat(image(shown)).isEqualTo(404);
        assertThat(image(secret)).isEqualTo(200);
    }

    private int image(String id) throws Exception {
        return mvc.perform(get("/api/v1/display/assets/" + id)).andReturn().getResponse().getStatus();
    }

    private String upload() throws Exception {
        return id(mvc.perform(multipart("/api/v1/assets").file(new MockMultipartFile("file", sample("rgb.png")))));
    }

    private static String id(ResultActions r) throws Exception {
        return JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id");
    }

    private int send(byte[] bytes, String type) throws Exception {
        return mvc.perform(multipart("/api/v1/assets").file(new MockMultipartFile("file", "x.png", type, bytes)).contentType(MediaType.MULTIPART_FORM_DATA))
                .andReturn().getResponse().getStatus();
    }

    private static byte[] sample(String name) throws IOException {
        try (InputStream in = UploadTests.class.getResourceAsStream("/imagens/" + name)) {
            return in.readAllBytes();
        }
    }
}
