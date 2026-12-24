package com.tebm.v3.scene;

import com.tebm.v3.asset.AssetService;
import com.tebm.v3.campaign.CampaignService;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.scene.SceneDtos.Layer;
import com.tebm.v3.scene.SceneDtos.PaintRequest;
import com.tebm.v3.scene.SceneDtos.SceneRequest;
import com.tebm.v3.scene.SceneDtos.SceneResponse;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenRepository;
import com.tebm.v3.token.TokenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class SceneService {

    private final SceneRepository scenes;
    private final TokenRepository tokens;
    private final CampaignService campaigns;
    private final ChronicleService chronicle;
    private final AssetService assets;
    private final TokenService tokenService;

    public SceneService(SceneRepository scenes, TokenRepository tokens, CampaignService campaigns,
                        ChronicleService chronicle, AssetService assets, TokenService tokenService) {
        this.scenes = scenes;
        this.tokens = tokens;
        this.campaigns = campaigns;
        this.chronicle = chronicle;
        this.assets = assets;
        this.tokenService = tokenService;
    }

    @Transactional(readOnly = true)
    public List<SceneResponse> list(UUID campaignId) {
        campaigns.get(campaignId);
        return scenes.findByCampaignIdOrderByCreatedAt(campaignId).stream()
                .map(s -> SceneResponse.from(s, scenes.isPresented(s))).toList();
    }

    @Transactional
    public SceneResponse create(UUID campaignId, SceneRequest request) {
        campaigns.touch(campaignId);
        Scene scene = Scene.create(campaignId);
        apply(scene, request);
        return SceneResponse.from(scenes.save(scene), false);
    }

    @Transactional
    public void update(UUID sceneId, SceneRequest request) {
        Scene scene = scenes.require(sceneId);
        boolean resized = scene.getWidthM() != request.widthM() || scene.getHeightM() != request.heightM();
        apply(scene, request);
        if (resized) {
            // Posições antigas podem não existir mais no mapa novo.
            tokens.findBySceneIdOrderByCreatedAt(sceneId).forEach(t -> keepInside(t, scene));
            chronicle.seal(sceneId);
        }
    }

    @Transactional
    public void delete(UUID sceneId) {
        Scene scene = scenes.require(sceneId);
        chronicle.deleteAll(sceneId);
        tokenService.removeAll(sceneId);
        scenes.delete(scene);
    }

    @Transactional
    public void paint(UUID sceneId, PaintRequest request) {
        Scene scene = scenes.require(sceneId);
        boolean fog = request.layer() == Layer.FOG;
        chronicle.recordCells(scene, fog
                ? (request.on() ? "Parte do mapa foi revelada." : "Parte do mapa foi coberta pela névoa.")
                : (request.on() ? "Terreno difícil marcado." : "Terreno difícil removido."));
        CellSet before = fog ? scene.getRevealed() : scene.getDifficult();
        int size = scene.columns() * scene.rows();
        CellSet after = request.everything()
                ? request.on() ? CellSet.all(size) : CellSet.none()
                : before.with(request.cells(), request.on(), size);
        scene.setCells(scene.isFogEnabled(), fog ? after : scene.getRevealed(), fog ? scene.getDifficult() : after);
    }

    @Transactional
    public void setFog(UUID sceneId, boolean enabled) {
        Scene scene = scenes.require(sceneId);
        if (scene.isFogEnabled() != enabled) {
            chronicle.recordCells(scene, enabled ? "A névoa cobriu o mapa." : "A névoa se dissipou.");
            scene.setCells(enabled, scene.getRevealed(), scene.getDifficult());
        }
    }

    /** Passa a mostrar esta cena na tela dos jogadores. */
    @Transactional
    public void present(UUID sceneId) {
        scenes.require(sceneId).present();
    }

    private void apply(Scene scene, SceneRequest r) {
        assets.requireExists(r.mapAssetId());
        scene.configure(r.name(), r.mapAssetId(), r.terrain(), r.widthM(), r.heightM(), r.gridEnabled());
    }

    private static void keepInside(Token token, Scene scene) {
        double half = token.getSize().spaceM() / 2;
        token.moveTo(
                Math.max(half, Math.min(scene.getWidthM() - half, token.getX())),
                Math.max(half, Math.min(scene.getHeightM() - half, token.getY())));
    }
}
