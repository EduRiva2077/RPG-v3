package com.tebm.v3.character;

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

    ExperienceService(SceneRepository scenes, TokenRepository tokens, CharacterRepository characters, ChronicleService chronicle) {
        this.scenes = scenes;
        this.tokens = tokens;
        this.characters = characters;
        this.chronicle = chronicle;
    }

    @Transactional(readOnly = true)
    public Spoils spoils(UUID sceneId) {
        scenes.require(sceneId);
        List<Token> all = tokens.findBySceneIdOrderByCreatedAt(sceneId);
        List<Foe> foes = all.stream().filter(Token::hasExperienceToGive)
                .map(t -> new Foe(t.getId(), t.getName(), t.getExperiencePoints())).toList();
        return new Spoils(foes, foes.stream().mapToInt(Foe::experience).sum(),
                characters.findAllById(all.stream().map(Token::getCharacterId).filter(id -> id != null).toList()).stream()
                        .map(c -> new Recipient(c.getId(), c.getName(), c.getLevel())).toList());
    }

    /** Não entra no Ctrl+Z: o XP mora na ficha, onde pode ser corrigido. */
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
        foes.forEach(Token::awardExperience);
        party.forEach(c -> c.gain(share));
        chronicle.record(scene, String.join(", ", party.stream().map(PlayerCharacter::getName).toList())
                + (party.size() > 1 ? " receberam " + share + " XP cada." : " recebeu " + share + " XP."));
        chronicle.seal(sceneId);
    }
}
