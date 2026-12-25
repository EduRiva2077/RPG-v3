package com.tebm.v3.character;

import java.util.Objects;
import java.util.Comparator;
import com.tebm.v3.divine.DivineRules;
import com.tebm.v3.divine.DivineSheet;
import com.tebm.v3.divine.DivineTraits;
import com.tebm.v3.divine.Divinity;
import com.tebm.v3.homebrew.CustomPower;
import com.tebm.v3.character.CharacterDtos.SheetFeature;
import com.tebm.v3.character.CharacterDtos.ClassChoice;
import com.tebm.v3.action.Powers;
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
import com.tebm.v3.compendium.Spell;
import com.tebm.v3.compendium.Weapon;
import com.tebm.v3.divine.DivineRules;
import com.tebm.v3.divine.DivineSheet;
import com.tebm.v3.divine.DivineTraits;
import com.tebm.v3.divine.Divinity;
import com.tebm.v3.homebrew.Arsenal;
import com.tebm.v3.divine.DivineRules;
import com.tebm.v3.divine.DivineSheet;
import com.tebm.v3.divine.DivineTraits;
import com.tebm.v3.divine.Divinity;
import com.tebm.v3.homebrew.CustomAttack;
import com.tebm.v3.divine.DivineRules;
import com.tebm.v3.divine.DivineSheet;
import com.tebm.v3.divine.DivineTraits;
import com.tebm.v3.divine.Divinity;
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
    private final Powers powers;
    private final Compendium compendium;
    private final TokenRepository tokens;
    private final TokenService tokenService;
    private final SceneRepository scenes;
    private final AssetService assets;
    private final DivineRules divineRules;

    CharacterService(CharacterRepository characters, CampaignService campaigns, Arsenal arsenal, Attacks attacks, Powers powers,
                     Compendium compendium, TokenRepository tokens, TokenService tokenService, SceneRepository scenes,
                     AssetService assets, DivineRules divineRules) {
        this.divineRules = divineRules;
        this.characters = characters;
        this.campaigns = campaigns;
        this.arsenal = arsenal;
        this.attacks = attacks;
        this.powers = powers;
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
        validate(campaignId, r.sheet(), r.level(), null);
        return response(characters.save(PlayerCharacter.create(campaignId, r.sheet(), r.level(), r.experience())));
    }

    @Transactional
    public CharacterResponse edit(UUID id, CharacterRequest r) {
        PlayerCharacter c = characters.require(id);
        validate(c.getCampaignId(), r.sheet(), r.level(), c.getSheet().divine());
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
        List<ClassLevel> classes = s.classes(level);
        int constitution = s.abilities().modifier("CON");
        int hitPoints = classes.isEmpty() ? 8 + constitution + (level - 1) * Math.max(1, 5 + constitution)
                : classes.getFirst().characterClass().hitDie() / 2 - 1; // o 1º nível dá o dado cheio
        for (ClassLevel c : classes) {
            hitPoints += c.level() * Math.max(1, c.characterClass().hitDie() / 2 + 1 + constitution + extraHitPoints(s, c.characterClass()));
        }
        if (s.divine() != null) { // dados cheios, talento Robusto e a Constituição vezes o posto
            hitPoints = (classes.isEmpty() ? 8 * level : classes.stream().mapToInt(c -> c.level() * c.characterClass().hitDie()).sum())
                    + level * (constitution + 2) + s.divinity().hitPoints(s.abilities());
        }
        return new SheetCheck(derived(PlayerCharacter.create(campaignId, s, level, r.experience())),
                Math.max(1, hitPoints),
                // Desligar a regra não pode travar a ficha de quem já é divino; o que for novo é recusado ao salvar.
                violations(campaignId, s, level, campaigns.get(campaignId).divineRules() ? null : s.divine()),
                refusals(Stream.concat(compendium.weapons().stream(), forge.weapons().stream()), Weapon::id,
                        w -> CharacterRules.weaponRefusal(s, w)),
                refusals(Stream.concat(compendium.spells().stream(), forge.spells().stream()), Spell::id,
                        x -> CharacterRules.spellRefusal(s, level, x)),
                refusals(forge.attacks().stream(), CustomAttack::id, a -> CharacterRules.attackRefusal(s, level, a)),
                refusals(forge.powers().stream(), CustomPower::id, p -> CharacterRules.powerRefusal(s, level, p)));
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

    private List<String> violations(UUID campaignId, CharacterSheet s, int level, DivineSheet current) {
        return Stream.concat(CharacterRules.violations(s, level, arsenal).stream(), divineRules.violations(campaignId, s.divine(), current,
                s.abilities(), t -> t.requiredClass() == null ? 0 : s.levelIn(t.requiredClass(), level)).stream()).toList();
    }

    private void validate(UUID campaignId, CharacterSheet sheet, int level, DivineSheet current) {
        assets.requireExists(sheet.imageAssetId());
        List<String> violations = violations(campaignId, sheet, level, current);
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
        tokenService.place(scene, Token.of(sceneId, c.getId(), tokenSheet(c, false, null),
                CharacterRules.casting(c.getSheet(), c.getLevel()), c.getVitals()), r.x(), r.y());
    }

    @Transactional(readOnly = true)
    public LevelUpPreview levelUpPreview(UUID id, CharacterClass chosen) {
        PlayerCharacter c = characters.require(id);
        int level = nextLevel(c);
        CharacterSheet s = c.getSheet();
        CharacterClass type = chosen == null ? s.characterClass() : chosen;
        int classLevel = type == null ? level : s.levelIn(type, c.getLevel()) + 1;
        CharacterSheet next = type == null ? s : s.leveled(s.abilities(), s.maxHitPoints(), type, null);
        String subclass = type == null ? null : subclassOf(next, level, type);
        int die = type == null ? 8 : type.hitDie();
        return new LevelUpPreview(level, type, classLevel, s.characterClass() == null ? List.of() : choices(s, c.getLevel()),
                subclass != null || type == null ? List.of() : Arrays.stream(Subclass.values())
                        .filter(x -> x.characterClass() == type).map(Subclass::label).toList(),
                die, die / 2 + 1, s.abilities().modifier("CON") + extraHitPoints(s, type),
                type != null && type.increasesAbilityAt(classLevel), CharacterClass.proficiencyBonus(level),
                CharacterRules.attacksPerAction(next, level), slots(next, level),
                type == null ? List.of() : features(type, subclass).filter(f -> f.level() == classLevel).toList());
    }

    /** Quem já tem uma classe pode somar outra se as habilidades permitirem as duas. */
    private static List<ClassChoice> choices(CharacterSheet s, int level) {
        String own = s.classes(level).stream().map(c -> c.characterClass().multiclassRefusal(s.abilities()))
                .filter(Objects::nonNull).findFirst().orElse(null);
        return Arrays.stream(CharacterClass.values()).map(c -> {
            int current = s.levelIn(c, level);
            String refusal = current > 0 ? null : own != null ? own : c.multiclassRefusal(s.abilities());
            return new ClassChoice(c, c.label(), current, refusal);
        }).sorted(Comparator.comparingInt(ClassChoice::level).reversed()).toList();
    }

    private static String subclassOf(CharacterSheet s, int level, CharacterClass type) {
        String subclass = s.classes(level).stream().filter(c -> c.characterClass() == type).map(ClassLevel::subclass)
                .filter(Objects::nonNull).findFirst().orElse(null);
        return subclass == null || subclass.isBlank() ? null : subclass;
    }

    /** PV por nível além do dado e da Constituição: anão da colina e Linhagem Dracônica. */
    private static int extraHitPoints(CharacterSheet s, CharacterClass type) {
        boolean draconic = type == CharacterClass.FEITICEIRO && s.classes(Experience.MAX_LEVEL).stream()
                .anyMatch(c -> c.known() == Subclass.DRACONICA);
        return (s.race() == Race.ANAO_DA_COLINA ? 1 : 0) + (draconic ? 1 : 0);
    }

    @Transactional
    public CharacterResponse levelUp(UUID id, LevelUpRequest r) {
        PlayerCharacter c = characters.require(id);
        int level = nextLevel(c);
        CharacterSheet s = c.getSheet();
        CharacterClass type = r.characterClass() == null ? s.characterClass() : r.characterClass();
        if (type != s.characterClass()) {
            if (s.characterClass() == null) {
                throw new RuleViolationException("Escolha a classe principal na ficha primeiro.");
            }
            choices(s, c.getLevel()).stream().filter(x -> x.id() == type && x.refusal() != null).findFirst().ifPresent(x -> {
                throw new RuleViolationException(x.refusal() + ".");
            });
        }
        int classLevel = type == null ? level : s.levelIn(type, c.getLevel()) + 1;
        int die = type == null ? 8 : type.hitDie();
        if (r.hitDie() != null && r.hitDie() > die) {
            throw new RuleViolationException("O dado de vida é um d" + die + ".");
        }
        Map<String, Integer> increases = r.increases() == null ? Map.of() : r.increases();
        if (!increases.isEmpty()) {
            if (type == null || !type.increasesAbilityAt(classLevel)) {
                throw new RuleViolationException("O " + classLevel + "º nível não aumenta habilidades.");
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
        int gained = Math.max(1, (r.hitDie() == null ? die / 2 + 1 : r.hitDie()) + constitution + extraHitPoints(s, type));
        String subclass = r.subclass() == null || r.subclass().isBlank() ? null : r.subclass().trim();
        c.levelUp(abilities, gained + retroactive, type, subclass);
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

    private static AbilityScores increased(AbilityScores a, Map<String, Integer> by) {
        return new AbilityScores(a.strength() + by.getOrDefault("FOR", 0), a.dexterity() + by.getOrDefault("DES", 0),
                a.constitution() + by.getOrDefault("CON", 0), a.intelligence() + by.getOrDefault("INT", 0),
                a.wisdom() + by.getOrDefault("SAB", 0), a.charisma() + by.getOrDefault("CAR", 0));
    }

    private void updateToken(PlayerCharacter c) {
        tokens.findByCharacterId(c.getId()).ifPresent(t -> t.follow(tokenSheet(c, t.isHidden(), t.getInitiative()),
                CharacterRules.casting(c.getSheet(), c.getLevel())));
    }

    /** A parte da ficha que o mapa precisa. */
    private static TokenRequest tokenSheet(PlayerCharacter c, boolean hidden, Integer initiative) {
        CharacterSheet s = c.getSheet();
        int level = c.getLevel();
        String subtitle = String.join(", ", Stream.of(s.race() == Race.OUTRA ? null : s.race().label(),
                        CharacterRules.classLabel(s, c.getLevel()))
                .filter(x -> x != null).toList());
        return new TokenRequest(s.name(), subtitle, TokenKind.PLAYER, s.size(), s.icon(), s.imageAssetId(), hidden,
                s.maxHitPoints(), CharacterRules.armorClass(s, level), CharacterRules.speedM(s, level), initiative, s.abilities(),
                s.notes(), c.getLevel(), s.characterClass(), null, Map.of(), List.of(), s.weapons(), s.spells(), 0, s.defenses(), s.divine());
    }

    private static List<SlotResponse> slots(CharacterSheet s, int level) {
        List<Integer> slots = CharacterRules.casting(s, level).slots();
        return IntStream.range(0, slots.size()).filter(i -> slots.get(i) > 0)
                .mapToObj(i -> new SlotResponse(i + 1, slots.get(i))).toList();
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
        int proficiency = CharacterRules.proficiency(s, level);
        Divinity divinity = s.divinity();
        int divineSave = divinity == null ? 0 : divinity.saveBonus();
        String casting = CharacterRules.spellAbility(s, level, null);
        Integer spellBonus = casting == null ? null : Integer.valueOf(s.abilities().modifier(casting) + proficiency
                + (divinity == null ? 0 : divinity.half()));
        return new Derived(CharacterRules.armorClass(s, level), CharacterRules.speedM(s, level), proficiency,
                s.abilities().modifier("DES") + (divinity == null ? 0 : divinity.battleSense()), 10 + CharacterRules.skillBonus(s, level, Skill.PERCEPCAO),
                CharacterRules.attacksPerAction(s, level), CharacterRules.hitDice(s, level), CharacterRules.kiMax(s, level),
                ABILITIES.stream().map(a -> new SaveResponse(a, s.abilities().score(a), s.abilities().modifier(a),
                        s.abilities().modifier(a) + (type != null && type.saves().contains(a) ? proficiency : divineSave))).toList(),
                Arrays.stream(Skill.values()).map(k -> new SkillResponse(k, k.label(), k.ability(),
                        CharacterRules.skillBonus(s, level, k))).toList(),
                attacks.of(c), casting, spellBonus == null ? null : Integer.valueOf(8 + spellBonus), spellBonus, slots(s, level),
                CharacterRules.preparedLimit(s, level), s.classes(level), powers.of(c),
                DivineTraits.of(divinity, s.abilities(), proficiency));
    }

    @Transactional(readOnly = true)
    public List<SheetFeature> features(UUID id) {
        PlayerCharacter c = characters.require(id);
        return c.getSheet().classes(c.getLevel()).stream().flatMap(x -> features(x.characterClass(), x.subclass())
                .filter(f -> f.level() <= x.level())).toList();
    }

    /** As da classe, as da subclasse escolhida e, para o bruxo, as invocações. */
    private Stream<SheetFeature> features(CharacterClass type, String subclass) {
        Subclass known = Subclass.find(type, subclass);
        return compendium.features(type).stream()
                .filter(f -> f.subclass() == null || f.subclass().equals(Compendium.INVOCATIONS)
                        || (known != null && f.subclass().equals(known.label())))
                .map(f -> new SheetFeature(f.subclass() == null ? type.label() : f.subclass(), f.level(), f.title(), f.text(), f.page()));
    }
}
