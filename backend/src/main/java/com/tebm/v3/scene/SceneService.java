package com.tebm.v3.scene;

import com.tebm.v3.asset.AssetService;
import com.tebm.v3.campaign.CampaignService;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.scene.SceneDtos.SceneRequest;
import com.tebm.v3.scene.SceneDtos.SceneResponse;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenRepository;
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

    public SceneService(SceneRepository scenes, TokenRepository tokens, CampaignService campaigns,
                        ChronicleService chronicle, AssetService assets) {
        this.scenes = scenes;
        this.tokens = tokens;
        this.campaigns = campaigns;
        this.chronicle = chronicle;
        this.assets = assets;
    }

    @Transactional(readOnly = true)
    public List<SceneResponse> list(UUID campaignId) {
        campaigns.get(campaignId);
        return scenes.findByCampaignIdOrderByCreatedAt(campaignId).stream().map(SceneResponse::from).toList();
    }

    @Transactional
    public SceneResponse create(UUID campaignId, SceneRequest request) {
        campaigns.touch(campaignId);
        Scene scene = Scene.create(campaignId);
        apply(scene, request);
        return SceneResponse.from(scenes.save(scene));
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
        tokens.deleteBySceneId(sceneId);
        scenes.delete(scene);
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
