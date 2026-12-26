package com.tebm.v3.homebrew;

import com.tebm.v3.power.Pool;
import com.tebm.v3.power.Power;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tebm.v3.campaign.CampaignService;
import com.tebm.v3.common.NotFoundException;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.compendium.Compendium;
import com.tebm.v3.compendium.Spell;
import com.tebm.v3.compendium.Weapon;
import com.tebm.v3.homebrew.Homebrew.Kind;
import com.tebm.v3.homebrew.HomebrewDtos.AttackRequest;
import com.tebm.v3.homebrew.HomebrewDtos.HomebrewResponse;
import com.tebm.v3.homebrew.HomebrewDtos.PowerRequest;
import com.tebm.v3.homebrew.HomebrewDtos.SpellRequest;
import com.tebm.v3.homebrew.HomebrewDtos.WeaponRequest;
import com.tebm.v3.item.Item;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** Tudo que um personagem pode usar: os livros mais o que o Mestre criou. Os ids criados são UUIDs. */
@Service
@Transactional(readOnly = true)
public class Arsenal {

    private final Compendium compendium;
    private final HomebrewRepository repository;
    private final CampaignService campaigns;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;

    Arsenal(Compendium compendium, HomebrewRepository repository, CampaignService campaigns, ObjectMapper json,
            ApplicationEventPublisher events) {
        this.events = events;
        this.compendium = compendium;
        this.repository = repository;
        this.campaigns = campaigns;
        this.json = json;
    }

    /** null quando não existe mais: apagar algo da forja não pode quebrar fichas. */
    public Weapon findWeapon(String id) {
        Weapon weapon = compendium.findWeapon(id);
        return weapon != null ? weapon : custom(id, Kind.WEAPON, Weapon.class);
    }

    public Spell findSpell(String id) {
        Spell spell = compendium.findSpell(id);
        return spell != null ? spell : custom(id, Kind.SPELL, Spell.class);
    }

    public CustomAttack findAttack(String id) {
        return custom(id, Kind.ATTACK, CustomAttack.class);
    }

    public CustomPower findPower(String id) {
        return custom(id, Kind.POWER, CustomPower.class);
    }

    public Item findItem(String id) {
        Item item = compendium.findItem(id);
        return item != null ? item : custom(id, Kind.ITEM, Item.class);
    }

    public CustomRace findRace(String id) {
        return id == null ? null : custom(id, Kind.RACE, CustomRace.class);
    }

    public CustomClass findClass(String id) {
        return id == null ? null : custom(id, Kind.CLASS, CustomClass.class);
    }

    public Spell spell(String id) {
        Spell spell = findSpell(id);
        if (spell == null) {
            throw new NotFoundException("Magia não encontrada.");
        }
        return spell;
    }

    public HomebrewResponse list(UUID campaignId) {
        List<Homebrew> all = repository.findByCampaignIdOrderByCreatedAt(campaignId);
        return new HomebrewResponse(of(all, Kind.WEAPON, Weapon.class), of(all, Kind.SPELL, Spell.class),
                of(all, Kind.ATTACK, CustomAttack.class), of(all, Kind.POWER, CustomPower.class),
                of(all, Kind.ITEM, Item.class), of(all, Kind.RACE, CustomRace.class), of(all, Kind.CLASS, CustomClass.class),
                of(all, Kind.SUBCLASS, CustomSubclass.class), of(all, Kind.BACKGROUND, CustomBackground.class));
    }

    /** id null cria; senão troca o conteúdo e todas as fichas que usam passam a valer com o novo. */
    @Transactional
    public Weapon save(UUID campaignId, UUID id, WeaponRequest r) {
        if (r.ranged() && r.rangeM() == null) {
            throw new RuleViolationException("Informe o alcance da arma à distância.");
        }
        if (r.twoHanded() && r.versatileDice() != null) {
            throw new RuleViolationException("Uma arma de duas mãos não pode ser versátil.");
        }
        UUID key = key(id);
        String category = "Armas " + (r.martial() ? "Marciais" : "Simples") + (r.ranged() ? " à Distância" : " Corpo-a-Corpo");
        String properties = String.join(", ", Stream.of(
                r.finesse() ? "acuidade" : null, r.light() ? "leve" : null, r.heavy() ? "pesada" : null,
                r.twoHanded() ? "duas mãos" : null, r.loading() ? "recarga" : null, r.reach() ? "alcance" : null,
                r.versatileDice() == null ? null : "versátil (" + r.versatileDice() + ")",
                r.ranged() || r.rangeM() == null ? null : "arremesso").filter(p -> p != null).toList());
        boolean extra = r.extraDice() != null;
        Weapon weapon = new Weapon(key.toString(), r.name().trim(), category, null, r.dice(),
                r.damageType() + (extra && r.extraDamageType() != null ? " + " + r.extraDamageType() : ""), null, properties,
                r.ranged(), r.finesse(), r.versatileDice(), r.ranged() ? null : r.reach() ? 3 : 1.5, r.rangeM(),
                r.rangeM() == null ? null : longRange(r.rangeM(), r.longRangeM()), r.light(), r.heavy(), r.twoHanded(),
                r.loading(), r.magicBonus(), r.extraDice(), r.classes());
        return store(campaignId, id, key, Kind.WEAPON, weapon);
    }

    @Transactional
    public Spell save(UUID campaignId, UUID id, SpellRequest r) {
        if ((r.shape() == null) != (r.sizeM() == null)) {
            throw new RuleViolationException("Informe a forma e o tamanho da área, ou nenhum dos dois.");
        }
        if (r.attackRoll() && (r.saveAbility() != null || r.shape() != null || r.healing())) {
            throw new RuleViolationException("Uma magia com jogada de ataque não usa área, resistência nem cura.");
        }
        UUID key = key(id);
        String range = r.rangeM() == 0 ? "Pessoal" : r.rangeM() <= 1.5 ? "Toque"
                : String.valueOf(r.rangeM()).replaceFirst("\\.0$", "").replace('.', ',') + " metros";
        Spell spell = new Spell(key.toString(), r.name().trim(), r.level(), r.school().trim(), false, r.castingTime().trim(),
                range, r.rangeM(), r.components() == null ? "" : r.components(), r.duration().trim(), r.concentration(),
                r.classes(), r.shape(), r.sizeM(), r.saveAbility(), r.halfOnSave(), r.attackRoll(), r.dice(), r.healing(),
                r.addsAbilityModifier(), r.flatBonus(), r.damageType(), r.scalingDice(), r.description().trim(), 0);
        return store(campaignId, id, key, Kind.SPELL, spell);
    }

    @Transactional
    public CustomAttack save(UUID campaignId, UUID id, AttackRequest r) {
        if (r.reachM() == null && r.rangeM() == null) {
            throw new RuleViolationException("Informe o alcance corpo a corpo, à distância ou os dois.");
        }
        UUID key = key(id);
        CustomAttack attack = new CustomAttack(key.toString(), r.name().trim(), r.ability(), r.proficient(), r.attackBonus(),
                r.dice(), r.addsAbilityToDamage() && r.ability() != null, r.damageBonus(), r.damageType(), r.reachM(), r.rangeM(),
                r.rangeM() == null ? null : longRange(r.rangeM(), r.longRangeM()), r.economy(), r.classes(), r.minLevel(),
                r.description());
        return store(campaignId, id, key, Kind.ATTACK, attack);
    }

    @Transactional
    public CustomPower save(UUID campaignId, UUID id, PowerRequest r) {
        if (r.targets() != Power.Targets.SELF && r.rangeM() == null) {
            throw new RuleViolationException("Informe o alcance do poder.");
        }
        if (r.amount() == Power.Amount.DAMAGE && r.damageType() == null) {
            throw new RuleViolationException("Informe o tipo de dano.");
        }
        if (r.amount() == Power.Amount.BUDGET) {
            throw new RuleViolationException("Escolha cura, dano ou PV temporários.");
        }
        UUID key = key(id);
        return store(campaignId, id, key, Kind.POWER, new CustomPower(key.toString(), r.name().trim(), r.economy(), r.uses(),
                r.recovery() == null ? Pool.Rest.LONG : r.recovery(), r.targets(), r.targets() == Power.Targets.SELF ? null : r.rangeM(),
                r.amount(), r.dice(), r.bonus(), r.damageType(), r.saveAbility(), r.saveDc(), r.saveDcAbility(), r.halfOnSave(),
                r.condition(), r.effect(), r.extraAction(), r.classes(), r.minLevel(), r.description()));
    }

    @Transactional
    public Item save(UUID campaignId, UUID id, Item r) {
        UUID key = key(id);
        Item item = new Item(key.toString(), r.name(), r.type(), r.rarity(), r.attunement(), r.weightKg(), r.price(), r.armorClassBonus(),
                r.saveBonus(), r.speedBonusM(), r.minimumAbilities(), r.defenses(), r.armor(), r.type() == Item.Type.ESCUDO,
                r.type() == Item.Type.ARMA ? r.weaponId() : null, r.powerId(), r.consumable(), r.healDice(), r.healBonus(), r.description(), 0);
        ForgeRules.check(item, list(campaignId));
        if (item.weaponId() != null && findWeapon(item.weaponId()) == null) {
            throw new RuleViolationException("A arma deste item não existe mais.");
        }
        return store(campaignId, id, key, Kind.ITEM, item);
    }

    @Transactional
    public CustomRace save(UUID campaignId, UUID id, CustomRace r) {
        UUID key = key(id);
        CustomRace race = new CustomRace(key.toString(), r.name(), r.size(), r.speedM(), r.increases(), r.proficiencies(), r.weapons(),
                r.defenses(), r.hitPointsPerLevel(), r.features(), r.description());
        ForgeRules.check(race, list(campaignId));
        return store(campaignId, id, key, Kind.RACE, race);
    }

    @Transactional
    public CustomClass save(UUID campaignId, UUID id, CustomClass r) {
        UUID key = key(id);
        HomebrewResponse forge = list(campaignId);
        CustomClass type = new CustomClass(key.toString(), r.name(), r.hitDie(), r.saves(), r.primary(), r.casting(), r.spellAbility(),
                r.spellList(), r.prepares(), r.proficiencies(), r.weapons(), r.skillChoices(), r.extraAttacks(), r.features(), r.description());
        ForgeRules.check(type, forge);
        CustomClass before = id == null ? null : findClass(id.toString());
        CustomClass saved = store(campaignId, id, key, Kind.CLASS, type);
        if (before != null && !before.name().equals(type.name())) { // as subclasses seguem a classe pelo nome
            forge.subclasses().stream().filter(s -> s.ofClass().equals(before.name())).forEach(s -> {
                UUID own = UUID.fromString(s.id());
                store(campaignId, own, own, Kind.SUBCLASS, new CustomSubclass(s.id(), s.name(), type.name(), s.proficiencies(), s.features(),
                        s.description()));
            });
        }
        return saved;
    }

    @Transactional
    public CustomSubclass save(UUID campaignId, UUID id, CustomSubclass r) {
        UUID key = key(id);
        CustomSubclass subclass = new CustomSubclass(key.toString(), r.name(), r.ofClass(), r.proficiencies(), r.features(), r.description());
        ForgeRules.check(subclass, list(campaignId));
        return store(campaignId, id, key, Kind.SUBCLASS, subclass);
    }

    @Transactional
    public CustomBackground save(UUID campaignId, UUID id, CustomBackground r) {
        UUID key = key(id);
        CustomBackground background = new CustomBackground(key.toString(), r.name(), r.skills(), r.tools(), r.feature(), r.description());
        ForgeRules.check(background, list(campaignId));
        return store(campaignId, id, key, Kind.BACKGROUND, background);
    }

    /** As fichas que usam o que foi apagado continuam com a cópia delas. */
    @Transactional
    public void delete(UUID campaignId, UUID id) {
        repository.delete(require(campaignId, id));
    }

    private static double longRange(double range, Double longRange) {
        return longRange == null ? range : Math.max(range, longRange);
    }

    private static UUID key(UUID id) {
        return id == null ? UUID.randomUUID() : id;
    }

    private Homebrew require(UUID campaignId, UUID id) {
        return repository.findById(id).filter(h -> h.getCampaignId().equals(campaignId))
                .orElseThrow(() -> new NotFoundException("Criação não encontrada nesta campanha."));
    }

    private <T> T store(UUID campaignId, UUID id, UUID key, Kind kind, T value) {
        campaigns.get(campaignId);
        try {
            String data = json.writeValueAsString(value);
            if (id == null) {
                repository.save(new Homebrew(key, campaignId, kind, data));
            } else {
                Homebrew existing = require(campaignId, id);
                if (existing.getKind() != kind) {
                    throw new NotFoundException("Criação não encontrada nesta campanha.");
                }
                existing.setData(data);
                if (kind.copied()) {
                    events.publishEvent(new ForgeChanged(campaignId));
                }
            }
            return value;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private <T> List<T> of(List<Homebrew> all, Kind kind, Class<T> type) {
        return all.stream().filter(h -> h.getKind() == kind).map(h -> read(h, type)).toList();
    }

    private <T> T custom(String id, Kind kind, Class<T> type) {
        UUID key;
        try {
            key = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
        return repository.findById(key).filter(h -> h.getKind() == kind).map(h -> read(h, type)).orElse(null);
    }

    private <T> T read(Homebrew h, Class<T> type) {
        try {
            return json.readValue(h.getData(), type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
