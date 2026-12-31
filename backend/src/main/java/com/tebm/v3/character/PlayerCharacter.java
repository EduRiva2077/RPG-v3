package com.tebm.v3.character;

import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.TokenState;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import com.tebm.v3.item.Coins;
import com.tebm.v3.item.InventoryEntry;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Personagem de uma campanha. Existe com ou sem token; em cena, os PV e recursos atuais são os do token. */
@Entity
@Table(name = "characters")
public class PlayerCharacter {

    @Id
    private UUID id;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false)
    private int level;

    @Column(nullable = false)
    private int experience;

    @Convert(converter = CharacterColumns.Sheet.class)
    @Column(nullable = false, columnDefinition = "text")
    private CharacterSheet sheet;

    /** Como ele estava ao sair do mapa; null = descansado. */
    @Convert(converter = CharacterColumns.Vitals.class)
    @Column(columnDefinition = "text")
    private TokenState vitals;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Duas gravações simultâneas: a segunda é recusada em vez de apagar a primeira. */
    @Version
    private Long version;

    protected PlayerCharacter() {
    }

    static PlayerCharacter create(UUID campaignId, CharacterSheet sheet, int level, int experience) {
        PlayerCharacter c = new PlayerCharacter();
        c.id = UUID.randomUUID();
        c.campaignId = campaignId;
        c.createdAt = Instant.now();
        c.edit(sheet, level, experience);
        return c;
    }

    /** O XP nunca fica abaixo do mínimo do nível. */
    void edit(CharacterSheet sheet, int level, int experience) {
        this.sheet = sheet;
        this.name = sheet.name();
        this.level = level;
        this.experience = Math.max(Experience.threshold(level), experience);
        this.updatedAt = Instant.now();
    }

    public void carry(List<InventoryEntry> inventory, Coins coins) {
        sheet = sheet.carrying(inventory, coins);
        updatedAt = Instant.now();
    }

    void gain(int amount) {
        experience = Math.max(Experience.threshold(level), Math.min(9_999_999, experience + amount));
        updatedAt = Instant.now();
    }

    void levelUp(AbilityScores abilities, int hitPoints, CharacterClass gained, String subclass) {
        edit(sheet.leveled(abilities, sheet.maxHitPoints() + hitPoints, gained, subclass), level + 1, experience);
    }

    public void leaveMap(TokenState state) {
        vitals = state;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCampaignId() {
        return campaignId;
    }

    public String getName() {
        return name;
    }

    public int getLevel() {
        return level;
    }

    public int getExperience() {
        return experience;
    }

    /** A ficha com itens e conteúdo da forja aplicados: é a que as regras usam. */
    public CharacterSheet outfit() {
        return sheet.outfitted(level);
    }

    /** O que o jogador escreveu. */
    public CharacterSheet getSheet() {
        return sheet;
    }

    public TokenState getVitals() {
        return vitals;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
