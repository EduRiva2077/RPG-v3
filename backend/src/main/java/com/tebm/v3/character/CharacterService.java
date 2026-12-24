package com.tebm.v3.character;

import com.tebm.v3.action.Attacks;
import com.tebm.v3.asset.AssetService;
import com.tebm.v3.campaign.CampaignService;
import com.tebm.v3.character.CharacterDtos.CharacterRequest;
import com.tebm.v3.character.CharacterDtos.CharacterResponse;
import com.tebm.v3.character.CharacterDtos.Derived;
import com.tebm.v3.character.CharacterDtos.LevelUpPreview;
import com.tebm.v3.character.CharacterDtos.LevelUpRequest;
import com.tebm.v3.character.CharacterDtos.Location;
import com.tebm.v3.character.CharacterDtos.PlaceRequest;
import com.tebm.v3.character.CharacterDtos.SaveResponse;
import com.tebm.v3.character.CharacterDtos.SheetCheck;
import com.tebm.v3.character.CharacterDtos.SkillResponse;
import com.tebm.v3.character.CharacterDtos.SlotResponse;
import com.tebm.v3.common.NotFoundException;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.compendium.Compendium;
import com.tebm.v3.compendium.Compendium.Feature;
import com.tebm.v3.compendium.Spell;
import com.tebm.v3.compendium.Weapon;
import com.tebm.v3.homebrew.Arsenal;
import com.tebm.v3.homebrew.CustomAttack;
import com.tebm.v3.homebrew.HomebrewDtos.HomebrewResponse;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenDtos.TokenRequest;
import com.tebm.v3.token.TokenKind;
import com.tebm.v3.token.TokenRepository;
import com.tebm.v3.token.TokenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Fichas da campanha: criar, editar, subir de nível e colocar em cena. */
@Service
public class CharacterService {

    private static final List<String> ABILITIES = List.of("FOR", "DES", "CON", "INT", "SAB", "CAR");

    private final CharacterRepository characters;
    private final CampaignService campaigns;
    private final Arsenal arsenal;
    private final Attacks attacks;
    private final Compendium compendium;
    private final TokenRepository tokens;
    private final TokenService tokenService;
    private final SceneRepository scenes;
    private final AssetService assets;

    CharacterService(CharacterRepository characters, CampaignService campaigns, Arsenal arsenal, Attacks attacks,
                     Compendium compendium, TokenRepository tokens, TokenService tokenService, SceneRepository scenes,
                     AssetService assets) {
        this.characters = characters;
        this.campaigns = campaigns;
        this.arsenal = arsenal;
        this.attacks = attacks;
        this.compendium = compendium;
        this.tokens = tokens;
        this.tokenService = tokenService;
        this.scenes = scenes;
        this.assets = assets;
    }

    @Transactional(readOnly = true)
    public List<CharacterResponse> list(UUID campaignId) {
        campaigns.get(campaignId);
        return characters.findByCampaignIdOrderByCreatedAt(campaignId).stream().map(this::response).toList();
    }

    @Transactional(readOnly = true)
    public CharacterResponse get(UUID id) {
        return response(characters.require(id));
    }

    @Transactional
    public CharacterResponse create(UUID campaignId, CharacterRequest r) {
        campaigns.touch(campaignId);
        validate(r.sheet(), r.level());
        return response(characters.save(PlayerCharacter.create(campaignId, r.sheet(), r.level(), r.experience())));
    }

    @Transactional
    public CharacterResponse edit(UUID id, CharacterRequest r) {
        PlayerCharacter c = characters.require(id);
        validate(r.sheet(), r.level());
        c.edit(r.sheet(), r.level(), r.experience());
        updateToken(c);
        return response(c);
    }

    @Transactional
    public void delete(UUID id) {
        PlayerCharacter c = characters.require(id);
        tokens.findByCharacterId(id).ifPresent(t -> tokenService.remove(scenes.require(t.getSceneId()), t));
        characters.delete(c);
    }

    @Transactional(readOnly = true)
    public SheetCheck check(UUID campaignId, CharacterRequest r) {
        CharacterSheet s = r.sheet();
        int level = r.level();
        HomebrewResponse forge = arsenal.list(campaignId);
        int constitution = s.abilities().modifier("CON");
        int die = hitDie(s);
        return new SheetCheck(derived(PlayerCharacter.create(campaignId, s, level, r.experience())),
                Math.max(1, die + constitution + (level - 1) * Math.max(1, die / 2 + 1 + constitution)),
                CharacterRules.violations(s, level, arsenal),
                refusals(Stream.concat(compendium.weapons().stream(), forge.weapons().stream()), Weapon::id,
                        w -> CharacterRules.weaponRefusal(s, w)),
                refusals(Stream.concat(compendium.spells().stream(), forge.spells().stream()), Spell::id,
                        x -> CharacterRules.spellRefusal(s, level, x)),
                refusals(forge.attacks().stream(), CustomAttack::id, a -> CharacterRules.attackRefusal(s, level, a)));
    }

    private static <T> Map<String, String> refusals(Stream<T> items, Function<T, String> id, Function<T, String> refusal) {
        Map<String, String> found = new HashMap<>();
        items.forEach(item -> {
            String reason = refusal.apply(item);
            if (reason != null) {
                found.put(id.apply(item), reason);
            }
        });
        return found;
    }

    private void validate(CharacterSheet sheet, int level) {
        assets.requireExists(sheet.imageAssetId());
        List<String> violations = CharacterRules.violations(sheet, level, arsenal);
        if (!violations.isEmpty()) {
            throw new RuleViolationException(String.join(". ", violations) + ".");
        }
    }

    /** Um personagem está em um lugar só: entrar em uma cena o tira da outra, com os PV e recursos de agora. */
    @Transactional
    public void place(UUID sceneId, PlaceRequest r) {
        Scene scene = scenes.require(sceneId);
        PlayerCharacter c = characters.findById(r.characterId())
                .filter(x -> x.getCampaignId().equals(scene.getCampaignId()))
                .orElseThrow(() -> new NotFoundException("Personagem não encontrado nesta campanha."));
        tokens.findByCharacterId(c.getId()).ifPresent(old -> {
            Scene from = scenes.require(old.getSceneId());
            if (from.getId().equals(sceneId)) {
                throw new RuleViolationException(c.getName() + " já está nesta cena.");
            }
            if (from.inCombat()) {
                throw new RuleViolationException(c.getName() + " está em combate em " + from.getName() + ".");
            }
            tokenService.remove(from, old);
            tokens.flush(); // character_id é único: o token antigo sai antes de o novo entrar
        });
        tokenService.place(scene, Token.of(sceneId, c.getId(), tokenSheet(c, false, null), c.getVitals()), r.x(), r.y());
    }

    @Transactional(readOnly = true)
    public LevelUpPreview levelUpPreview(UUID id) {
        PlayerCharacter c = characters.require(id);
        int level = nextLevel(c);
        CharacterSheet s = c.getSheet();
        CharacterClass type = s.characterClass();
        List<Feature> features = type == null ? List.of()
                : compendium.features(type).stream().filter(f -> f.level() == level).toList();
        int die = hitDie(s);
        return new LevelUpPreview(level, die, die / 2 + 1, s.abilities().modifier("CON"),
                type != null && type.increasesAbilityAt(level), CharacterClass.proficiencyBonus(level),
                CharacterRules.attacksPerAction(s, level), slots(s, level), features);
    }

    @Transactional
    public CharacterResponse levelUp(UUID id, LevelUpRequest r) {
        PlayerCharacter c = characters.require(id);
        int level = nextLevel(c);
        CharacterSheet s = c.getSheet();
        int die = hitDie(s);
        if (r.hitDie() != null && r.hitDie() > die) {
            throw new RuleViolationException("O dado de vida é um d" + die + ".");
        }
        Map<String, Integer> increases = r.increases() == null ? Map.of() : r.increases();
        if (!increases.isEmpty()) {
            if (s.characterClass() == null || !s.characterClass().increasesAbilityAt(level)) {
                throw new RuleViolationException("O " + level + "º nível não aumenta habilidades.");
            }
            if (!ABILITIES.containsAll(increases.keySet()) || increases.values().stream().mapToInt(i -> i).sum() != 2) {
                throw new RuleViolationException("Distribua exatamente 2 pontos de habilidade.");
            }
            increases.forEach((code, n) -> {
                if (s.abilities().score(code) + n > 20) {
                    throw new RuleViolationException("Nenhuma habilidade passa de 20.");
                }
            });
        }
        AbilityScores abilities = increased(s.abilities(), increases);
        int constitution = abilities.modifier("CON");
        // Um modificador de CON maior vale para todos os níveis anteriores.
        int retroactive = (constitution - s.abilities().modifier("CON")) * c.getLevel();
        int gained = Math.max(1, (r.hitDie() == null ? die / 2 + 1 : r.hitDie()) + constitution);
        c.levelUp(abilities, gained + retroactive);
        updateToken(c);
        return response(c);
    }

    @Transactional
    public CharacterResponse gain(UUID id, int amount) {
        PlayerCharacter c = characters.require(id);
        c.gain(amount);
        return response(c);
    }

    private static int nextLevel(PlayerCharacter c) {
        if (c.getLevel() >= Experience.MAX_LEVEL) {
            throw new RuleViolationException(c.getName() + " já está no nível máximo.");
        }
        if (!Experience.canLevelUp(c.getLevel(), c.getExperience())) {
            throw new RuleViolationException(c.getName() + " precisa de " + Experience.threshold(c.getLevel() + 1)
                    + " XP para o próximo nível.");
        }
        return c.getLevel() + 1;
    }

    private static int hitDie(CharacterSheet s) {
        return s.characterClass() == null ? 8 : s.characterClass().hitDie();
    }

    private static AbilityScores increased(AbilityScores a, Map<String, Integer> by) {
        return new AbilityScores(a.strength() + by.getOrDefault("FOR", 0), a.dexterity() + by.getOrDefault("DES", 0),
                a.constitution() + by.getOrDefault("CON", 0), a.intelligence() + by.getOrDefault("INT", 0),
                a.wisdom() + by.getOrDefault("SAB", 0), a.charisma() + by.getOrDefault("CAR", 0));
    }

    private void updateToken(PlayerCharacter c) {
        tokens.findByCharacterId(c.getId()).ifPresent(t -> t.follow(tokenSheet(c, t.isHidden(), t.getInitiative())));
    }

    /** A parte da ficha que o mapa precisa. */
    private static TokenRequest tokenSheet(PlayerCharacter c, boolean hidden, Integer initiative) {
        CharacterSheet s = c.getSheet();
        String subtitle = String.join(", ", Stream.of(s.race() == Race.OUTRA ? null : s.race().label(),
                        (s.characterClass() == null ? "Nível" : s.characterClass().label()) + " " + c.getLevel())
                .filter(x -> x != null).toList());
        return new TokenRequest(s.name(), subtitle, TokenKind.PLAYER, s.size(), s.icon(), s.imageAssetId(), hidden,
                s.maxHitPoints(), CharacterRules.armorClass(s), CharacterRules.speedM(s, c.getLevel()), initiative, s.abilities(),
                s.notes(), c.getLevel(), s.characterClass(), null, Map.of(), List.of(), s.weapons(), s.spells(), 0);
    }

    private static List<SlotResponse> slots(CharacterSheet s, int level) {
        int[] slots = s.characterClass() == null ? new int[0] : s.characterClass().slots(level);
        return IntStream.range(0, slots.length).filter(i -> slots[i] > 0)
                .mapToObj(i -> new SlotResponse(i + 1, slots[i])).toList();
    }

    private CharacterResponse response(PlayerCharacter c) {
        Token token = tokens.findByCharacterId(c.getId()).orElse(null);
        CharacterSheet s = c.getSheet();
        int level = c.getLevel();
        int hitPoints = token != null ? token.getHitPoints()
                : c.getVitals() == null ? s.maxHitPoints() : Math.min(s.maxHitPoints(), c.getVitals().hitPoints());
        return new CharacterResponse(c.getId(), c.getCampaignId(), s, level, c.getExperience(), Experience.threshold(level),
                level == Experience.MAX_LEVEL ? null : Integer.valueOf(Experience.threshold(level + 1)),
                Experience.canLevelUp(level, c.getExperience()), hitPoints, derived(c),
                token == null ? null : new Location(token.getSceneId(), scenes.require(token.getSceneId()).getName(), token.getId()));
    }

    private Derived derived(PlayerCharacter c) {
        CharacterSheet s = c.getSheet();
        int level = c.getLevel();
        CharacterClass type = s.characterClass();
        int proficiency = CharacterClass.proficiencyBonus(level);
        String casting = type == null ? null : type.spellAbility();
        Integer spellBonus = casting == null ? null : Integer.valueOf(s.abilities().modifier(casting) + proficiency);
        return new Derived(CharacterRules.armorClass(s), CharacterRules.speedM(s, level), proficiency,
                s.abilities().modifier("DES"), 10 + CharacterRules.skillBonus(s, level, Skill.PERCEPCAO),
                CharacterRules.attacksPerAction(s, level), level + "d" + hitDie(s), CharacterRules.kiMax(s, level),
                ABILITIES.stream().map(a -> new SaveResponse(a, s.abilities().score(a), s.abilities().modifier(a),
                        s.abilities().modifier(a) + (type != null && type.saves().contains(a) ? proficiency : 0))).toList(),
                Arrays.stream(Skill.values()).map(k -> new SkillResponse(k, k.label(), k.ability(),
                        CharacterRules.skillBonus(s, level, k))).toList(),
                attacks.of(c), casting, spellBonus == null ? null : Integer.valueOf(8 + spellBonus), spellBonus, slots(s, level),
                CharacterRules.preparedLimit(s, level));
    }

    @Transactional(readOnly = true)
    public List<Feature> features(UUID id) {
        PlayerCharacter c = characters.require(id);
        CharacterClass type = c.getSheet().characterClass();
        return type == null ? List.of()
                : compendium.features(type).stream().filter(f -> f.level() <= c.getLevel()).toList();
    }
}
