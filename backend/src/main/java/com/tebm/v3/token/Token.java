package com.tebm.v3.token;

import com.tebm.v3.power.Pool;
import com.tebm.v3.divine.DivineSheet;
import com.tebm.v3.divine.Divinity;
import com.tebm.v3.character.CharacterClass;
import com.tebm.v3.token.TokenDtos.TokenRequest;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Table(name = "tokens")
public class Token {

    @Id
    private UUID id;

    @Column(name = "scene_id", nullable = false)
    private UUID sceneId;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(length = 120)
    private String subtitle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TokenKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "creature_size", nullable = false, length = 20)
    private CreatureSize size;

    @Column(nullable = false, length = 20)
    private String icon;

    @Column(name = "image_asset_id")
    private UUID imageAssetId;

    /** Centro do token, em metros a partir do canto superior esquerdo do mapa. */
    @Column(nullable = false)
    private double x;

    @Column(nullable = false)
    private double y;

    @Column(nullable = false)
    private boolean hidden;

    @Column(name = "hit_points", nullable = false)
    private int hitPoints;

    @Column(name = "max_hit_points", nullable = false)
    private int maxHitPoints;

    @Column(name = "armor_class", nullable = false)
    private int armorClass;

    @Column(name = "speed_m", nullable = false)
    private double speedM;

    @Column(name = "movement_used_m", nullable = false)
    private double movementUsedM;

    private Integer initiative;

    @Convert(converter = ConditionSetConverter.class)
    @Column(nullable = false, length = 400)
    private Set<Condition> conditions = Set.of();

    @Embedded
    private AbilityScores abilities;

    @Column(length = 4000)
    private String notes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** 0 = criatura sem níveis de classe. */
    @Column(name = "character_level", nullable = false)
    private int level;

    @Enumerated(EnumType.STRING)
    @Column(name = "character_class", length = 20)
    private CharacterClass characterClass;

    @Column(name = "proficiency_bonus", nullable = false)
    private int proficiencyBonus = 2;

    /** Bônus de resistência já prontos do bloco de um monstro; vazio para personagens. */
    @Convert(converter = TokenColumns.Bonuses.class)
    @Column(name = "save_bonuses", nullable = false, columnDefinition = "text")
    private Map<String, Integer> saveBonuses = Map.of();

    @Convert(converter = TokenColumns.Attacks.class)
    @Column(nullable = false, columnDefinition = "text")
    private List<Attack> attacks = List.of();

    @Convert(converter = TokenColumns.Strings.class)
    @Column(nullable = false, columnDefinition = "text")
    private List<String> weapons = List.of();

    @Convert(converter = TokenColumns.Strings.class)
    @Column(nullable = false, columnDefinition = "text")
    private List<String> spells = List.of();

    @Convert(converter = TokenColumns.Numbers.class)
    @Column(name = "slots_used", nullable = false, columnDefinition = "text")
    private List<Integer> slotsUsed = List.of();

    @Column(name = "extra_movement_m", nullable = false)
    private double extraMovementM;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Stance stance;

    @Column(name = "death_successes", nullable = false)
    private int deathSuccesses;

    @Column(name = "death_failures", nullable = false)
    private int deathFailures;

    @Column(length = 80)
    private String concentration;

    /** CD do teste de Constituição pendente depois de sofrer dano; null quando não há teste a fazer. */
    @Column(name = "concentration_dc")
    private Integer concentrationDc;

    /** Ficha persistente que este token representa; null para criaturas. */
    @Column(name = "character_id")
    private UUID characterId;

    @Column(name = "temporary_hit_points", nullable = false)
    private int temporaryHitPoints;

    @Column(name = "ki_used", nullable = false)
    private int kiUsed;

    @Convert(converter = TokenColumns.Use.class)
    @Column(name = "turn_use", columnDefinition = "text")
    private TurnUse turnUse = TurnUse.FRESH;

    /** XP que vale quando derrotado. */
    @Column(name = "experience_points", nullable = false)
    private int experiencePoints;

    @Column(name = "experience_awarded", nullable = false)
    private boolean experienceAwarded;

    @Convert(converter = TokenColumns.Defense.class)
    @Column(columnDefinition = "text")
    private Defenses defenses = Defenses.NONE;

    /** 0 a 6; o sexto nível mata. */
    @Column(nullable = false)
    private int exhaustion;

    /** Usos gastos por reserva de poder (id de power.Pool). */
    @Convert(converter = TokenColumns.Bonuses.class)
    @Column(name = "resources_used", nullable = false, columnDefinition = "text")
    private Map<String, Integer> resourcesUsed = Map.of();

    @Convert(converter = TokenColumns.Effects.class)
    @Column(nullable = false, columnDefinition = "text")
    private List<ActiveEffect> effects = List.of();

    /** Vem da ficha; null para criaturas e tokens antigos, que usam a tabela da classe. */
    @Convert(converter = TokenColumns.Casting.class)
    @Column(columnDefinition = "text")
    private CastingSheet casting;

    /** Id do Manual dos Monstros, de onde vêm os poderes; null para personagens e criaturas do Mestre. */
    @Column(name = "creature_id", length = 80)
    private String creatureId;

    @Convert(converter = TokenColumns.Divine.class)
    @Column(columnDefinition = "text")
    private DivineSheet divine;

    /** Duas gravações simultâneas: a segunda é recusada em vez de apagar a primeira. */
    @Version
    private Long version;

    protected Token() {
    }

    static Token create(UUID sceneId, TokenRequest request) {
        Token token = new Token();
        token.id = UUID.randomUUID();
        token.sceneId = sceneId;
        token.createdAt = Instant.now();
        token.edit(request);
        token.hitPoints = token.getMaxHitPoints();
        return token;
    }

    /** Criatura do bestiário: poderes e conjuração continuam vindo do livro. */
    Token from(String creatureId, CastingSheet casting) {
        this.creatureId = creatureId;
        this.casting = casting;
        return this;
    }

    /** Liga ao livro um token que já estava no mapa; os números dele não mudam. */
    void adopt(String creatureId, CastingSheet casting, List<String> known) {
        from(creatureId, casting);
        spells = spells.isEmpty() ? List.copyOf(known) : spells;
    }

    /** Coloca em cena um personagem com ficha; vitals é como ele saiu do último mapa (null = descansado). */
    public static Token of(UUID sceneId, UUID characterId, TokenRequest sheet, CastingSheet casting, TokenState vitals) {
        Token token = create(sceneId, sheet);
        token.characterId = characterId;
        token.hitPoints = token.getMaxHitPoints(); // os PV divinos já estão na ficha
        token.casting = casting;
        if (vitals != null) {
            token.restore(vitals);
        }
        token.resetTurn();
        return token;
    }

    /** A ficha mudou: PV ganhos no máximo também entram nos atuais. */
    public void follow(TokenRequest sheet, CastingSheet casting) {
        this.casting = casting;
        int gained = Math.max(0, sheet.maxHitPoints() - maxHitPoints);
        edit(sheet);
        if (hitPoints > 0) {
            hitPoints = Math.min(getMaxHitPoints(), hitPoints + gained);
        }
    }

    void setHidden(boolean hidden) {
        this.hidden = hidden;
    }

    /** Ficha preenchida pelo Mestre; não mexe em posição, turno nem condições. */
    void edit(TokenRequest r) {
        boolean ascended = !Objects.equals(divine, r.divine()) && hitPoints == getMaxHitPoints();
        name = r.name().trim();
        subtitle = r.subtitle();
        kind = r.kind();
        size = r.size();
        icon = r.icon();
        imageAssetId = r.imageAssetId();
        hidden = r.hidden();
        armorClass = r.armorClass();
        speedM = r.speedM();
        initiative = r.initiative();
        abilities = r.abilities();
        notes = r.notes();
        divine = r.divine();
        maxHitPoints = r.maxHitPoints();
        hitPoints = ascended ? getMaxHitPoints() : Math.min(hitPoints, getMaxHitPoints());
        level = r.level();
        characterClass = r.characterClass();
        proficiencyBonus = level > 0 || r.proficiencyBonus() == null
                ? CharacterClass.proficiencyBonus(level) : r.proficiencyBonus();
        saveBonuses = r.saveBonuses() == null ? Map.of() : Map.copyOf(r.saveBonuses());
        attacks = r.attacks() == null ? List.of() : List.copyOf(r.attacks());
        weapons = r.weapons() == null ? List.of() : List.copyOf(r.weapons());
        spells = r.spells() == null ? List.of() : List.copyOf(r.spells());
        experiencePoints = r.experiencePoints();
        defenses = r.defenses() == null ? Defenses.NONE : r.defenses();
    }

    /** O mesmo personagem em outra cena, com PV, espaços de magia e condições de agora. */
    Token copyTo(UUID otherScene) {
        Token copy = new Token();
        copy.id = UUID.randomUUID();
        copy.sceneId = otherScene;
        copy.createdAt = Instant.now();
        copy.name = name;
        copy.subtitle = subtitle;
        copy.kind = kind;
        copy.size = size;
        copy.icon = icon;
        copy.imageAssetId = imageAssetId;
        copy.maxHitPoints = maxHitPoints;
        copy.armorClass = armorClass;
        copy.speedM = speedM;
        copy.abilities = abilities;
        copy.notes = notes;
        copy.level = level;
        copy.characterClass = characterClass;
        copy.proficiencyBonus = proficiencyBonus;
        copy.saveBonuses = saveBonuses;
        copy.attacks = attacks;
        copy.weapons = weapons;
        copy.spells = spells;
        copy.defenses = defenses;
        copy.casting = casting;
        copy.creatureId = creatureId;
        copy.divine = divine;
        copy.restore(state());
        copy.resetTurn();
        return copy;
    }

    public TokenState state() {
        return new TokenState(id, x, y, hitPoints, movementUsedM, extraMovementM, stance, conditions, slotsUsed,
                deathSuccesses, deathFailures, concentration, concentrationDc, temporaryHitPoints, kiUsed, turnUse,
                exhaustion, resourcesUsed, effects);
    }

    public void restore(TokenState s) {
        x = s.x();
        y = s.y();
        exhaustion = s.exhaustion();
        resourcesUsed = s.resourcesUsed() == null ? Map.of() : Map.copyOf(s.resourcesUsed());
        effects = s.effects() == null ? List.of() : List.copyOf(s.effects());
        hitPoints = Math.min(getMaxHitPoints(), s.hitPoints());
        movementUsedM = s.movementUsedM();
        extraMovementM = s.extraMovementM();
        stance = s.stance();
        conditions = Set.copyOf(s.conditions());
        slotsUsed = List.copyOf(s.slotsUsed());
        deathSuccesses = s.deathSuccesses();
        deathFailures = s.deathFailures();
        concentration = s.concentration();
        concentrationDc = s.concentrationDc();
        temporaryHitPoints = s.temporaryHitPoints();
        kiUsed = s.kiUsed();
        turnUse = s.turnUse() == null ? TurnUse.FRESH : s.turnUse();
    }

    /** Começa o turno em combate: os efeitos contam uma rodada a menos. */
    public void beginTurn() {
        resetTurn();
        effects = effects.stream().map(ActiveEffect::tick).filter(Objects::nonNull).toList();
        heal(regeneration());
    }

    /** PV que um ser divino recupera ao começar o turno; 0 para os outros e para quem caiu. */
    public int regeneration() {
        return divine == null || hitPoints == 0 ? 0
                : Math.min(getMaxHitPoints() - hitPoints, divinity().regeneration(getAbilities()));
    }

    /** null para mortais. */
    public Divinity divinity() {
        return Divinity.of(divine);
    }

    /** O sistema soma PV, CA e deslocamento divinos só às criaturas: a ficha do personagem já traz os dela. */
    private boolean divineCreature() {
        return divine != null && characterId == null;
    }

    /** O d20 que vale: divindades maiores nunca tiram menos de 10. */
    public int natural(int d20) {
        return divine != null && divinity().effortless() ? Math.max(10, d20) : d20;
    }

    private void resetTurn() {
        movementUsedM = 0;
        extraMovementM = 0;
        stance = null;
        startTurnUse();
    }

    /** Economia do turno e reservas que voltam nele, como as ações lendárias. */
    public void startTurnUse() {
        turnUse = TurnUse.FRESH;
        resourcesUsed = resourcesUsed.entrySet().stream().filter(e -> !Pool.returnsEachTurn(e.getKey()))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** Disparada: soma o deslocamento mais uma vez neste turno. */
    public void dash() {
        extraMovementM += currentSpeedM();
    }

    public double movementAllowanceM() {
        return currentSpeedM() + extraMovementM;
    }

    /** Deslocamento com efeitos e exaustão: metade no 2º nível, zero no 5º. */
    public double currentSpeedM() {
        double speed = Math.max(0, speedM + (divineCreature() ? divinity().speedM() : 0) + effects.stream().mapToDouble(ActiveEffect::speedBonusM).sum());
        return exhaustion >= 5 ? 0 : exhaustion >= 2 ? speed / 2 : speed;
    }

    public int currentArmorClass() {
        int own = divineCreature() ? Math.max(armorClass, divinity().armorClass(getAbilities(), getProficiencyBonus())) : armorClass;
        return own + effects.stream().mapToInt(ActiveEffect::armorBonus).sum();
    }

    /** O 4º nível de exaustão corta os PV máximos pela metade; o 6º mata. */
    public void setExhaustion(int level) {
        exhaustion = Math.max(0, Math.min(6, level));
        hitPoints = exhaustion == 6 ? 0 : Math.min(hitPoints, getMaxHitPoints());
        if (exhaustion == 6) {
            deathFailures = 3;
            stopConcentrating();
        }
    }

    /** Um efeito com o mesmo nome recomeça em vez de se acumular. */
    public void addEffect(ActiveEffect effect) {
        List<ActiveEffect> next = new ArrayList<>(effects.stream().filter(e -> !e.name().equals(effect.name())).toList());
        next.add(effect.start());
        effects = List.copyOf(next);
        if (effect.blocksSpells()) {
            stopConcentrating();
        }
    }

    public void removeEffect(String id) {
        effects = effects.stream().filter(e -> !id.equals(e.id())).toList();
    }

    /** Efeitos que valem para um ataque só. */
    public void attacked() {
        effects = effects.stream().filter(e -> !e.once()).toList();
    }

    /** Defesas próprias mais as dos efeitos ativos. */
    public Defenses currentDefenses() {
        Defenses all = divine == null ? defenses : divinity().defenses(defenses);
        for (ActiveEffect e : effects) {
            all = e.resist().isEmpty() ? all : all.withResistance(e.resist());
        }
        // Petrificado: resistência a todo dano.
        return conditions.contains(Condition.PETRIFICADO) ? all.withResistance(Defenses.TYPES) : all;
    }

    public int resourceUsed(String pool) {
        return Pool.KI.equals(pool) ? kiUsed : resourcesUsed.getOrDefault(pool, 0);
    }

    public void setResourceUsed(String pool, int used) {
        if (Pool.KI.equals(pool)) {
            kiUsed = Math.max(0, used);
            return;
        }
        Map<String, Integer> next = new HashMap<>(resourcesUsed);
        next.put(pool, Math.max(0, used));
        next.values().removeIf(n -> n == 0);
        resourcesUsed = Map.copyOf(next);
    }

    public void takeStance(Stance stance) {
        this.stance = stance;
    }

    /** Dano, com as consequências de 0 PV e de concentração (Livro do Jogador, capítulos 9 e 10). */
    public void damage(int amount, boolean critical) {
        if (amount <= 0) {
            return;
        }
        int absorbed = Math.min(temporaryHitPoints, amount);
        temporaryHitPoints -= absorbed;
        if (hitPoints == 0) {
            suffer(amount - absorbed, critical);
            return;
        }
        int excess = amount - absorbed - hitPoints;
        hitPoints = Math.max(0, -excess);
        if (hitPoints == 0) {
            stopConcentrating();
            deathSuccesses = 0;
            deathFailures = excess >= wholeHitPoints() ? 3 : 0;
            if (!isDead()) { // inconsciente cai (Apêndice A, PDF p. 290) e, curado, ainda precisa se levantar
                Set<Condition> fallen = new HashSet<>(conditions);
                fallen.add(Condition.CAIDO);
                conditions = Set.copyOf(fallen);
            }
        } else if (concentration != null) {
            concentrationDc = Math.max(concentrationDc == null ? 0 : concentrationDc, Math.max(10, amount / 2));
        }
    }

    /** Dano com 0 PV (PDF p. 197-198): os PV temporários absorvem antes, e quem estava estável recomeça os testes do zero. */
    private void suffer(int amount, boolean critical) {
        if (amount == 0) {
            return;
        }
        if (isStable()) {
            deathSuccesses = 0;
            deathFailures = 0;
        }
        deathFailures = amount >= wholeHitPoints() ? 3 : Math.min(3, deathFailures + (critical ? 2 : 1));
    }

    public void heal(int amount) {
        if (amount > 0 && exhaustion < 6) {
            hitPoints = Math.min(getMaxHitPoints(), hitPoints + amount);
            deathSuccesses = 0;
            deathFailures = 0;
        }
    }

    public boolean isDead() {
        return hitPoints == 0 && (kind != TokenKind.PLAYER || deathFailures >= 3 || exhaustion == 6);
    }

    public boolean isStable() {
        return hitPoints == 0 && deathSuccesses >= 3 && deathFailures < 3;
    }

    /** Teste de resistência contra a morte com o valor natural do d20. */
    public void deathSave(int roll) {
        int d20 = natural(roll);
        if (d20 == 20) {
            heal(1);
        } else if (d20 >= 10) {
            deathSuccesses = Math.min(3, deathSuccesses + 1);
        } else {
            deathFailures = Math.min(3, deathFailures + (d20 == 1 ? 2 : 1));
        }
    }

    public void concentrateOn(String spell) {
        concentration = spell;
        concentrationDc = null;
    }

    public void stopConcentrating() {
        concentrateOn(null);
    }

    public void concentrationKept() {
        concentrationDc = null;
    }

    public int slotsMax(int spellLevel) {
        if (casting != null) {
            return casting.slots().get(spellLevel - 1);
        }
        return characterClass == null ? 0 : characterClass.slots(level)[spellLevel - 1];
    }

    public int slotsUsed(int spellLevel) {
        return slotsUsed.size() < spellLevel ? 0 : slotsUsed.get(spellLevel - 1);
    }

    public void setSlotsUsed(int spellLevel, int used) {
        List<Integer> next = new ArrayList<>();
        for (int l = 1; l <= 9; l++) {
            next.add(l == spellLevel ? Math.max(0, Math.min(slotsMax(l), used)) : slotsUsed(l));
        }
        slotsUsed = List.copyOf(next);
    }

    /** Descanso longo: PV e espaços de magia de volta. */
    public void longRest() {
        if (isDead()) {
            return;
        }
        exhaustion = Math.max(0, exhaustion - 1);
        heal(getMaxHitPoints());
        resourcesUsed = Map.of();
        effects = List.of();
        slotsUsed = List.of();
        kiUsed = 0;
        temporaryHitPoints = 0;
        stopConcentrating();
    }

    /** Descanso curto: chi, espaços do bruxo e as reservas recovered. Os dados de vida entram como cura. */
    public void shortRest(Collection<String> recovered) {
        kiUsed = 0;
        recovered.forEach(pool -> setResourceUsed(pool, 0));
        effects = effects.stream().filter(e -> e.rounds() == null).toList();
        if (casting != null) {
            if (casting.pactSlots() > 0) {
                setSlotsUsed(casting.pactLevel(), slotsUsed(casting.pactLevel()) - casting.pactSlots());
            }
            return;
        }
        if (characterClass == CharacterClass.BRUXO) {
            slotsUsed = List.of();
        }
    }

    public void spendKi() {
        kiUsed++;
    }

    /** PV temporários não se somam: vale o maior. */
    public void gainTemporaryHitPoints(int amount) {
        temporaryHitPoints = Math.max(temporaryHitPoints, amount);
    }

    public void setTurnUse(TurnUse turnUse) {
        this.turnUse = turnUse;
    }

    public void setExperienceAwarded(boolean awarded) {
        experienceAwarded = awarded;
    }

    /** Inimigo derrotado cujo XP ninguém recebeu ainda. */
    public boolean hasExperienceToGive() {
        return kind == TokenKind.ENEMY && hitPoints == 0 && experiencePoints > 0 && !experienceAwarded;
    }

    public int saveBonus(String ability) {
        int effect = effects.stream().mapToInt(ActiveEffect::saveBonus).sum();
        Integer ready = saveBonuses.get(ability);
        if (ready != null) {
            return ready + (divine == null ? 0 : divinity().proficiency()) + effect;
        }
        boolean proficient = characterClass != null && characterClass.saves().contains(ability);
        return getAbilities().modifier(ability) + (proficient ? getProficiencyBonus() : divine == null ? 0 : divinity().saveBonus()) + effect;
    }

    /** Habilidade de conjuração: a da classe ou, para criaturas, a mental mais alta. */
    public String spellAbility() {
        if (casting != null && casting.ability() != null) {
            return casting.ability();
        }
        if (characterClass != null && characterClass.spellAbility() != null) {
            return characterClass.spellAbility();
        }
        if (divine != null) {
            return "CAR";
        }
        String best = "INT";
        for (String code : List.of("SAB", "CAR")) {
            if (abilities.score(code) > abilities.score(best)) {
                best = code;
            }
        }
        return best;
    }

    public int spellAttackBonus() {
        return spellAttackBonus(spellAbility());
    }

    public int spellAttackBonus(String ability) {
        return getAbilities().modifier(ability) + getProficiencyBonus() + (divine == null ? 0 : divinity().half());
    }

    public int spellSaveDc() {
        return 8 + spellAttackBonus();
    }

    public void moveTo(double x, double y) {
        this.x = x;
        this.y = y;
    }

    public void setMovementUsedM(double movementUsedM) {
        this.movementUsedM = movementUsedM;
    }

    public void setConditions(Set<Condition> conditions) {
        this.conditions = Set.copyOf(conditions);
    }

    public void setInitiative(Integer initiative) {
        this.initiative = initiative;
    }

    /** Mortos viram cenário; personagens inconscientes ainda ocupam espaço e têm turno. */
    public boolean isOutOfFight() {
        return isDead();
    }

    public boolean isHostileTo(Token other) {
        return (kind == TokenKind.ENEMY) != (other.kind == TokenKind.ENEMY);
    }

    public UUID getCharacterId() {
        return characterId;
    }

    public int getTemporaryHitPoints() {
        return temporaryHitPoints;
    }

    public int getKiUsed() {
        return kiUsed;
    }

    public TurnUse getTurnUse() {
        return turnUse;
    }

    public int getExperiencePoints() {
        return experiencePoints;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSceneId() {
        return sceneId;
    }

    public String getName() {
        return name;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public TokenKind getKind() {
        return kind;
    }

    public CreatureSize getSize() {
        return size;
    }

    public String getIcon() {
        return icon;
    }

    public UUID getImageAssetId() {
        return imageAssetId;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public boolean isHidden() {
        return hidden;
    }

    public int getHitPoints() {
        return hitPoints;
    }

    public int getMaxHitPoints() {
        return exhaustion >= 4 ? Math.max(1, wholeHitPoints() / 2) : wholeHitPoints();
    }

    private int wholeHitPoints() {
        return maxHitPoints + (divineCreature() ? divinity().hitPoints(getAbilities()) : 0);
    }

    /** O valor da ficha, sem exaustão nem Posto Divino. */
    public int getSheetHitPoints() {
        return maxHitPoints;
    }

    public Defenses getDefenses() {
        return defenses;
    }

    public int getExhaustion() {
        return exhaustion;
    }

    public List<ActiveEffect> getEffects() {
        return effects;
    }

    public int getArmorClass() {
        return armorClass;
    }

    public double getSpeedM() {
        return speedM;
    }

    public double getMovementUsedM() {
        return movementUsedM;
    }

    public Integer getInitiative() {
        return initiative;
    }

    public Set<Condition> getConditions() {
        return conditions;
    }

    /** Seres divinos têm no mínimo 17 em tudo. */
    public AbilityScores getAbilities() {
        return divine == null ? abilities : abilities.atLeast(Divinity.MIN_ABILITY);
    }

    public AbilityScores getSheetAbilities() {
        return abilities;
    }

    public DivineSheet getDivine() {
        return divine;
    }

    public String getCreatureId() {
        return creatureId;
    }

    public CastingSheet getCasting() {
        return casting;
    }

    /** Conjuração inata: a criatura não tem espaços a gastar. */
    public boolean castsInnately() {
        return casting != null && casting.slots().stream().allMatch(n -> n == 0) && characterId == null;
    }

    public String getNotes() {
        return notes;
    }

    public int getLevel() {
        return level;
    }

    public CharacterClass getCharacterClass() {
        return characterClass;
    }

    public int getProficiencyBonus() {
        return proficiencyBonus + (divine == null ? 0 : divinity().proficiency());
    }

    public int getSheetProficiency() {
        return proficiencyBonus;
    }

    public Map<String, Integer> getSaveBonuses() {
        return saveBonuses;
    }

    public List<Attack> getAttacks() {
        return attacks;
    }

    public List<String> getWeapons() {
        return weapons;
    }

    public List<String> getSpells() {
        return spells;
    }

    public Stance getStance() {
        return stance;
    }

    public int getDeathSuccesses() {
        return deathSuccesses;
    }

    public int getDeathFailures() {
        return deathFailures;
    }

    public String getConcentration() {
        return concentration;
    }

    public Integer getConcentrationDc() {
        return concentrationDc;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
