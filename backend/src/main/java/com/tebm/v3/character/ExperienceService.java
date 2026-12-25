package com.tebm.v3.character;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.tebm.v3.character.CharacterDtos.AwardRequest;
import com.tebm.v3.character.CharacterDtos.Foe;
import com.tebm.v3.character.CharacterDtos.Recipient;
import com.tebm.v3.character.CharacterDtos.Spoils;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** XP dos inimigos derrotados, dividido entre os personagens da cena. */
@Service
public class ExperienceService {

    private final SceneRepository scenes;
    private final TokenRepository tokens;
    private final CharacterRepository characters;
    private final ChronicleService chronicle;
    private final ObjectMapper json;

    record Award(List<UUID> characterIds, int share, List<UUID> foeIds) {
    }

    ExperienceService(SceneRepository scenes, TokenRepository tokens, CharacterRepository characters, ChronicleService chronicle,
                      ObjectMapper json) {
        this.json = json;
        this.scenes = scenes;
        this.tokens = tokens;
        this.characters = characters;
        this.chronicle = chronicle;
    }

    @Transactional(readOnly = true)
    public Spoils spoils(UUID sceneId) {
        Scene scene = scenes.require(sceneId);
        List<Token> all = tokens.findBySceneIdOrderByCreatedAt(sceneId);
        List<Foe> foes = all.stream().filter(Token::hasExperienceToGive)
                .map(t -> new Foe(t.getId(), t.getName(), t.getExperiencePoints())).toList();
        return new Spoils(foes, foes.stream().mapToInt(Foe::experience).sum(),
                characters.findAllById(all.stream().map(Token::getCharacterId).filter(id -> id != null).toList()).stream()
                        .map(c -> new Recipient(c.getId(), c.getName(), c.getLevel())).toList(), describe(scene));
    }

    /** Não entra no Ctrl+Z: o XP mora na ficha. A última entrega de cada cena pode ser desfeita com undo. */
    @Transactional
    public void award(UUID sceneId, AwardRequest r) {
        Scene scene = scenes.require(sceneId);
        List<PlayerCharacter> party = characters.findAllById(r.characterIds()).stream()
                .filter(c -> c.getCampaignId().equals(scene.getCampaignId())).toList();
        if (party.isEmpty()) {
            throw new RuleViolationException("Escolha quem recebe o XP.");
        }
        List<Token> foes = r.foeIds().stream().map(id -> tokens.require(sceneId, id)).toList();
        if (!foes.stream().allMatch(Token::hasExperienceToGive)) {
            throw new RuleViolationException("O XP de um desses inimigos já foi entregue.");
        }
        int share = r.total() / party.size();
        foes.forEach(t -> t.setExperienceAwarded(true));
        party.forEach(c -> c.gain(share));
        chronicle.record(scene, String.join(", ", party.stream().map(PlayerCharacter::getName).toList())
                + (party.size() > 1 ? " receberam " + share + " XP cada." : " recebeu " + share + " XP."));
        chronicle.seal(sceneId);
        scene.setLastAward(write(new Award(party.stream().map(PlayerCharacter::getId).toList(), share, r.foeIds())));
    }

    /** Tira o XP de quem recebeu e devolve os inimigos à lista. O nível já ganho não volta atrás. */
    @Transactional
    public void undo(UUID sceneId) {
        Scene scene = scenes.require(sceneId);
        Award award = read(scene);
        if (award == null) {
            throw new RuleViolationException("Não há entrega de XP para desfazer nesta cena.");
        }
        List<PlayerCharacter> party = characters.findAllById(award.characterIds());
        party.forEach(c -> c.gain(-award.share()));
        tokens.findBySceneIdOrderByCreatedAt(sceneId).stream().filter(t -> award.foeIds().contains(t.getId()))
                .forEach(t -> t.setExperienceAwarded(false));
        chronicle.record(scene, "Entrega de XP desfeita: " + String.join(", ", party.stream().map(PlayerCharacter::getName).toList())
                + " (−" + award.share() + ").");
        chronicle.seal(sceneId);
        scene.setLastAward(null);
    }

    private String describe(Scene scene) {
        Award award = read(scene);
        return award == null ? null : String.join(", ", characters.findAllById(award.characterIds()).stream()
                .map(PlayerCharacter::getName).toList()) + ": " + award.share() + " XP";
    }

    private Award read(Scene scene) {
        try {
            return scene.getLastAward() == null ? null : json.readValue(scene.getLastAward(), Award.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private String write(Award award) {
        try {
            return json.writeValueAsString(award);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
