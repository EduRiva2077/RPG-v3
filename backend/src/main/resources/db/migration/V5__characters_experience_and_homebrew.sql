-- Fichas persistentes por campanha, experiência e conteúdo criado pelo Mestre.

CREATE TABLE characters (
    id          UUID PRIMARY KEY,
    campaign_id UUID         NOT NULL REFERENCES campaigns (id) ON DELETE CASCADE,
    name        VARCHAR(80)  NOT NULL,
    level       INTEGER      NOT NULL,
    experience  INTEGER      NOT NULL DEFAULT 0,
    sheet       TEXT         NOT NULL, -- CharacterSheet em JSON
    vitals      TEXT,                  -- PV, espaços etc. enquanto está fora do mapa; no mapa vale o token
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_characters_campaign ON characters (campaign_id);

CREATE TABLE campaign_homebrew (
    id          UUID PRIMARY KEY,
    campaign_id UUID        NOT NULL REFERENCES campaigns (id) ON DELETE CASCADE,
    kind        VARCHAR(20) NOT NULL,
    data        TEXT        NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_homebrew_campaign ON campaign_homebrew (campaign_id);

ALTER TABLE tokens
    ADD COLUMN character_id          UUID UNIQUE REFERENCES characters (id) ON DELETE SET NULL,
    ADD COLUMN temporary_hit_points  INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN ki_used               INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN turn_use              TEXT,
    ADD COLUMN experience_points     INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN experience_awarded    BOOLEAN NOT NULL DEFAULT FALSE;

-- O bloco de estatísticas copiado para as anotações traz o XP: "Nível de Desafio 1/4 (50 XP)".
UPDATE tokens
SET experience_points = replace(substring(notes from '\(([0-9.]+) XP\)'), '.', '')::INTEGER
WHERE kind = 'ENEMY' AND notes ~ '\([0-9.]+ XP\)';

-- Personagens que já estavam no mapa viram fichas. Vale o token mais recente de cada nome na campanha.
CREATE TEMPORARY TABLE adopted AS
SELECT DISTINCT ON (s.campaign_id, t.name)
       t.id AS token_id, gen_random_uuid() AS character_id, s.campaign_id
FROM tokens t JOIN scenes s ON s.id = t.scene_id
WHERE t.kind = 'PLAYER'
ORDER BY s.campaign_id, t.name, t.created_at DESC;

INSERT INTO characters (id, campaign_id, name, level, experience, sheet, created_at, updated_at)
SELECT a.character_id, a.campaign_id, t.name, GREATEST(1, t.character_level),
       (ARRAY [0, 300, 900, 2700, 6500, 14000, 23000, 34000, 48000, 64000, 85000, 100000, 120000, 140000, 165000,
           195000, 225000, 265000, 305000, 355000])[GREATEST(1, t.character_level)],
       json_build_object(
           'name', t.name, 'characterClass', t.character_class, 'race', 'OUTRA', 'size', t.creature_size,
           'background', t.subtitle, 'icon', t.icon, 'imageAssetId', t.image_asset_id,
           'abilities', json_build_object('strength', t.strength, 'dexterity', t.dexterity, 'constitution', t.constitution,
               'intelligence', t.intelligence, 'wisdom', t.wisdom, 'charisma', t.charisma),
           'maxHitPoints', t.max_hit_points, 'speedM', t.speed_m, 'armor', 'NENHUMA', 'armorClassOverride', t.armor_class,
           'weapons', t.weapons::json, 'spells', t.spells::json, 'notes', t.notes)::TEXT,
       t.created_at, t.created_at
FROM adopted a JOIN tokens t ON t.id = a.token_id;

UPDATE tokens t SET character_id = a.character_id FROM adopted a WHERE a.token_id = t.id;
DROP TABLE adopted;
