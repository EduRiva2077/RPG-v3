package com.tebm.v3.scene;

import java.util.ArrayList;
import com.tebm.v3.scene.SceneDtos.PropRequest;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.common.NotFoundException;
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

    private static final int MAX_PROPS = 400;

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
        chronicle.recordCells(scene, switch (request.layer()) {
            case FOG -> request.on() ? "Parte do mapa foi revelada." : "Parte do mapa foi coberta pela névoa.";
            case DIFFICULT -> request.on() ? "Terreno difícil marcado." : "Terreno difícil removido.";
            case WALL -> request.on() ? "Paredes erguidas." : "Paredes removidas.";
        });
        CellSet before = switch (request.layer()) {
            case FOG -> scene.getRevealed();
            case DIFFICULT -> scene.getDifficult();
            case WALL -> scene.getWalls();
        };
        int size = scene.columns() * scene.rows();
        CellSet after = request.everything()
                ? request.on() ? CellSet.all(size) : CellSet.none()
                : before.with(request.cells(), request.on(), size);
        switch (request.layer()) {
            case FOG -> scene.setCells(scene.isFogEnabled(), after, scene.getDifficult());
            case DIFFICULT -> scene.setCells(scene.isFogEnabled(), scene.getRevealed(), after);
            case WALL -> scene.setScenery(after, scene.getProps());
        }
    }

    @Transactional
    public void addProp(UUID sceneId, PropRequest r) {
        Scene scene = scenes.require(sceneId);
        if (scene.getProps().size() >= MAX_PROPS) {
            throw new RuleViolationException("A cena já tem " + MAX_PROPS + " objetos.");
        }
        chronicle.recordCells(scene, r.type().label() + ": objeto colocado.");
        List<Prop> next = new ArrayList<>(scene.getProps());
        next.add(prop(UUID.randomUUID(), scene, r));
        scene.setScenery(scene.getWalls(), next);
    }

    @Transactional
    public void changeProp(UUID sceneId, UUID propId, PropRequest r) {
        Scene scene = scenes.require(sceneId);
        Prop before = requireProp(scene, propId);
        chronicle.recordCells(scene, r.type().label() + (before.open() == r.open() ? ": objeto movido."
                : r.open() ? " aberta." : " fechada."));
        scene.setScenery(scene.getWalls(), scene.getProps().stream()
                .map(p -> p.id().equals(propId) ? prop(propId, scene, r) : p).toList());
    }

    @Transactional
    public void removeProp(UUID sceneId, UUID propId) {
        Scene scene = scenes.require(sceneId);
        Prop before = requireProp(scene, propId);
        chronicle.recordCells(scene, before.type().label() + ": objeto removido.");
        scene.setScenery(scene.getWalls(), scene.getProps().stream().filter(p -> !p.id().equals(propId)).toList());
    }

    private static Prop requireProp(Scene scene, UUID propId) {
        return scene.getProps().stream().filter(p -> p.id().equals(propId)).findFirst()
                .orElseThrow(() -> new NotFoundException("Objeto não encontrado nesta cena."));
    }

    private static Prop prop(UUID id, Scene scene, PropRequest r) {
        return new Prop(id, r.type(), Math.min(r.x(), scene.getWidthM() - 0.01), Math.min(r.y(), scene.getHeightM() - 0.01), r.angle(),
                r.open());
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

    /** Câmera da tela dos jogadores. */
    @Transactional
    public void setPlayerView(UUID sceneId, PlayerView view) {
        scenes.require(sceneId).setPlayerView(view);
    }

    /** handout null tira o cartão da tela. */
    @Transactional
    public void setHandout(UUID sceneId, Handout handout) {
        scenes.require(sceneId).setHandout(handout);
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
