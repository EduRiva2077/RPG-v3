package com.tebm.v3.health;

import com.tebm.v3.TableTest;
import com.tebm.v3.compendium.Compendium;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@TableTest
class HealthTests {

    @Autowired
    private MockMvc mvc;

    @Test
    void tellsWhatWorksWithoutInternalDetails() throws Exception {
        for (String url : new String[] {"/api/health", "/actuator/health/liveness", "/actuator/health/readiness"}) {
            var r = mvc.perform(get(url)).andReturn().getResponse();
            assertThat(r.getStatus()).as(url).isEqualTo(200);
            assertThat(r.getContentAsString()).as(url).contains("\"status\":\"UP\"")
                    .doesNotContain("jdbc", "H2", "PostgreSQL", "target", "components");
        }
        assertThat(mvc.perform(get("/api/health")).andReturn().getResponse().getContentAsString())
                .containsPattern("\"oracle\":\"(READY|LOADING|NO_BOOKS)\"");
    }

    @Test
    void missingBooksAreNoticed(@TempDir Path empty) {
        assertThat(new Compendium(empty).isIncomplete()).isTrue();
    }

    @Test
    void anUnusableImageFolderIsNotReady() throws Exception {
        Path file = Files.createTempFile("tebm", ".txt");
        assertThat(new AssetsHealthIndicator(file.resolve("assets")).health().getStatus().getCode()).isEqualTo("DOWN");
        Files.delete(file);
    }
}
