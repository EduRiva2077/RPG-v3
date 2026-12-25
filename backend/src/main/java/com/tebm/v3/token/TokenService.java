package com.tebm.v3.token;

import com.tebm.v3.asset.AssetService;
import com.tebm.v3.character.CharacterRepository;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.combat.CombatService;
import com.tebm.v3.common.NotFoundException;
import com.tebm.v3.compendium.Compendium;
import com.tebm.v3.compendium.Monster;
import com.tebm.v3.divine.DivineRules;
import com.tebm.v3.divine.DivineSheet;
import com.tebm.v3.divine.Divinity;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.movement.MovementRules;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.TokenDtos.TravelerResponse;
import com.tebm.v3.token.TokenDtos.CreateTokenRequest;
import com.tebm.v3.token.TokenDtos.TokenRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TokenService {

    private final TokenRepository tokens;
    private final SceneRepository scenes;
    private final ChronicleService chronicle;
    private final CombatService combat;
    private final AssetService assets;
    private final CharacterRepository characters;
    private final Compendium compendium;
    private final DivineRules divineRules;

    public TokenService(TokenRepository tokens, SceneRepository scenes, ChronicleService chronicle,
                        CombatService combat, AssetService assets, CharacterRepository characters,
                        Compendium compendium, DivineRules divineRules) {
        this.compendium = compendium;
        this.divineRules = divineRules;
        this.tokens = tokens;
        this.scenes = scenes;
        this.chronicle = chronicle;
        this.combat = combat;
        this.assets = assets;
        this.characters = characters;
    }

    @Transactional
    public UUID create(UUID sceneId, CreateTokenRequest request) {
        Scene scene = scenes.require(sceneId);
        assets.requireExists(request.sheet().imageAssetId());
        requireDivine(scene, request.sheet(), null);
        Token token = Token.create(sceneId, request.sheet());
        Monster monster = compendium.findMonster(request.creature());
        return place(scene, monster == null ? token : token.from(monster.id(), monster.casting()), request.x(), request.y());
    }

    private void requireDivine(Scene scene, TokenRequest r, DivineSheet current) {
        List<String> violations = divineRules.violations(scene.getCampaignId(), r.divine(), current,
                r.abilities().atLeast(Divinity.MIN_ABILITY), talent -> null);
        if (!violations.isEmpty()) {
            throw new RuleViolationException(String.join(". ", violations) + ".");
        }
    }

    @Transactional
    public void edit(UUID sceneId, UUID tokenId, TokenRequest request) {
        assets.requireExists(request.imageAssetId());
        Token token = tokens.require(sceneId, tokenId);
        if (token.getCharacterId() != null) {
            token.setHidden(request.hidden()); // o resto vem da ficha persistente
        } else {
            requireDivine(scenes.require(sceneId), request, token.getDivine());
            token.edit(request);
        }
    }

    @Transactional
    public void delete(UUID sceneId, UUID tokenId) {
        Scene scene = scenes.require(sceneId);
        Token token = tokens.require(sceneId, tokenId);
        remove(scene, token);
    }

    /** Tira do mapa; quem tem ficha guarda nela os PV e recursos de agora. */
    public void remove(Scene scene, Token token) {
        combat.leave(scene, token);
        keepVitals(token);
        tokens.delete(token);
        chronicle.seal(scene.getId());
    }

    public void removeAll(UUID sceneId) {
        tokens.findBySceneIdOrderByCreatedAt(sceneId).forEach(this::keepVitals);
        tokens.deleteBySceneId(sceneId);
    }

    private void keepVitals(Token token) {
        if (token.getCharacterId() != null) {
            characters.findById(token.getCharacterId()).ifPresent(c -> c.leaveMap(token.state()));
        }
    }

    @Transactional
    public void gainTemporaryHitPoints(UUID sceneId, UUID tokenId, int amount) {
        Token token = tokens.require(sceneId, tokenId);
        chronicle.record(scenes.require(sceneId), token.getName() + " recebeu " + amount + " PV temporários.", token);
        token.gainTemporaryHitPoints(amount);
    }

    @Transactional
    public void changeHitPoints(UUID sceneId, UUID tokenId, int delta, String damageType, boolean magical) {
        Scene scene = scenes.require(sceneId);
        Token token = tokens.require(sceneId, tokenId);
        if (delta == 0 || (delta > 0 && token.getHitPoints() == token.getMaxHitPoints())) {
            return;
        }
        Double factor = delta < 0 ? token.currentDefenses().factor(damageType, magical) : Double.valueOf(1);
        int damage = (int) (-delta * (factor == null ? 1 : factor));
        chronicle.record(scene, delta < 0
                ? damageMessage(token, damage, false) + defenseMessage(factor, damageType)
                : token.getName() + " recuperou " + Math.min(delta, token.getMaxHitPoints() - token.getHitPoints()) + " PV.",
                token);
        if (delta < 0) {
            token.damage(damage, false);
        } else {
            token.heal(delta);
        }
    }

    /** Explica por que o dano mudou; vazio quando não mudou. */
    public static String defenseMessage(Double factor, String damageType) {
        return factor == null || factor == 1 ? "" : " (" + (factor == 0 ? "imune a " : factor < 1 ? "resiste a " : "vulnerável a ")
                + damageType + ")";
    }

    @Transactional
    public void setExhaustion(UUID sceneId, UUID tokenId, int level) {
        Token token = tokens.require(sceneId, tokenId);
        if (level > token.getExhaustion() && token.currentDefenses().conditions().contains(Defenses.EXHAUSTION)) {
            throw new RuleViolationException(token.getName() + " é imune a exaustão.");
        }
        if (level != token.getExhaustion()) {
            chronicle.record(scenes.require(sceneId), token.getName()
                    + (level == 0 ? " se recuperou da exaustão." : level == 6 ? " morreu de exaustão."
                    : " está no nível " + level + " de exaustão."), token);
            token.setExhaustion(level);
        }
    }

    /** Poderes e magias do livro para uma criatura colocada sem eles. */
    @Transactional
    public void adopt(UUID sceneId, UUID tokenId, String creature) {
        Token token = tokens.require(sceneId, tokenId);
        Monster monster = compendium.findMonster(creature);
        if (monster == null) {
            throw new NotFoundException("Criatura não encontrada no bestiário.");
        }
        if (token.getCharacterId() != null) {
            throw new RuleViolationException("Os poderes de um personagem vêm da ficha.");
        }
        token.adopt(monster.id(), monster.casting(), monster.spells());
    }

    /** O Mestre corrige os usos de um poder à mão. */
    @Transactional
    public void setResource(UUID sceneId, UUID tokenId, String pool, int used) {
        Token token = tokens.require(sceneId, tokenId);
        chronicle.record(scenes.require(sceneId), token.getName() + " ajustou os usos de um poder.", token);
        token.setResourceUsed(pool, used);
    }

    @Transactional
    public void addEffect(UUID sceneId, UUID tokenId, ActiveEffect effect) {
        Token token = tokens.require(sceneId, tokenId);
        chronicle.record(scenes.require(sceneId), token.getName() + " está sob " + effect.name() + ".", token);
        token.addEffect(effect);
    }

    @Transactional
    public void removeEffect(UUID sceneId, UUID tokenId, String effectId) {
        Token token = tokens.require(sceneId, tokenId);
        token.getEffects().stream().filter(e -> effectId.equals(e.id())).findFirst().ifPresent(e -> {
            chronicle.record(scenes.require(sceneId), e.name() + " acabou para " + token.getName() + ".", token);
            token.removeEffect(effectId);
        });
    }

    /** Texto do dano antes de aplicá-lo. */
    public static String damageMessage(Token token, int amount, boolean critical) {
        String message = token.getName() + " sofreu " + amount + " de dano";
        int temporary = token.getTemporaryHitPoints();
        if (token.getHitPoints() == 0) {
            return message + (critical ? " crítico" : "") + " caído.";
        }
        return message + (amount >= token.getHitPoints() + temporary ? " e caiu." : ".");
    }

    @Transactional(readOnly = true)
    public List<TravelerResponse> travelers(UUID campaignId, UUID exceptScene) {
        Set<String> here = tokens.findBySceneIdOrderByCreatedAt(exceptScene).stream()
                .map(Token::getName).collect(Collectors.toSet());
        Map<String, TravelerResponse> latest = new LinkedHashMap<>();
        for (Scene scene : scenes.findByCampaignIdOrderByCreatedAt(campaignId)) {
            tokens.findBySceneIdOrderByCreatedAt(scene.getId()).stream()
                    .filter(t -> t.getKind() != TokenKind.ENEMY && t.getCharacterId() == null && !here.contains(t.getName()))
                    .forEach(t -> latest.put(t.getName(), new TravelerResponse(
                            t.getId(), t.getName(), t.getSubtitle(), t.getKind(), scene.getName())));
        }
        return List.copyOf(latest.values());
    }

    @Transactional
    public void bring(UUID sceneId, UUID tokenId, double x, double y) {
        Scene scene = scenes.require(sceneId);
        Token original = tokens.findById(tokenId)
                .filter(t -> t.getCharacterId() == null && scenes.require(t.getSceneId()).getCampaignId().equals(scene.getCampaignId()))
                .orElseThrow(() -> new NotFoundException("Personagem não encontrado nesta campanha."));
        place(scene, original.copyTo(sceneId), x, y);
    }

    public UUID place(Scene scene, Token token, double x, double y) {
        List<Token> others = tokens.findBySceneIdOrderByCreatedAt(scene.getId());
        MovementRules.Point spot = MovementRules.nearestFreeSpot(scene, token, others, x, y)
                .orElseThrow(() -> new RuleViolationException("Não há espaço livre no mapa para este token."));
        token.moveTo(spot.x(), spot.y());
        return tokens.save(token).getId();
    }

    @Transactional
    public void changeConditions(UUID sceneId, UUID tokenId, Set<Condition> conditions) {
        Scene scene = scenes.require(sceneId);
        Token token = tokens.require(sceneId, tokenId);
        if (token.getConditions().equals(conditions)) {
            return;
        }
        conditions.stream().filter(c -> !token.getConditions().contains(c) && token.currentDefenses().conditions().contains(c.name()))
                .findFirst().ifPresent(c -> {
                    throw new RuleViolationException(token.getName() + " é imune a " + c.label().toLowerCase() + ".");
                });
        String added = labels(conditions, token.getConditions());
        String removed = labels(token.getConditions(), conditions);
        String message = token.getName()
                + (added.isEmpty() ? "" : " recebeu " + added)
                + (added.isEmpty() || removed.isEmpty() ? "" : " e")
                + (removed.isEmpty() ? "" : " não está mais " + removed) + ".";
        chronicle.record(scene, message, token);
        token.setConditions(conditions);
        if (conditions.stream().anyMatch(Condition::preventsActions)) {
            token.stopConcentrating();
        }
    }

    private static String labels(Set<Condition> from, Set<Condition> except) {
        return from.stream().filter(c -> !except.contains(c)).sorted()
                .map(Condition::label).collect(Collectors.joining(", "));
    }
}
