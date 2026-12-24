-- Ações, conjuração, terreno, névoa e decisões do Mestre.

ALTER TABLE scenes
    ADD COLUMN fog_enabled     BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN revealed_cells  TEXT    NOT NULL DEFAULT '', -- conjunto de quadrados, BitSet em base64
    ADD COLUMN difficult_cells TEXT    NOT NULL DEFAULT '',
    ADD COLUMN presented_at    TIMESTAMP WITH TIME ZONE;    -- a mais recente aparece na tela dos jogadores

ALTER TABLE tokens
    ADD COLUMN character_level   INTEGER          NOT NULL DEFAULT 0,
    ADD COLUMN character_class   VARCHAR(20),
    ADD COLUMN proficiency_bonus INTEGER          NOT NULL DEFAULT 2,
    ADD COLUMN save_bonuses      TEXT             NOT NULL DEFAULT '{}',
    ADD COLUMN attacks           TEXT             NOT NULL DEFAULT '[]',
    ADD COLUMN weapons           TEXT             NOT NULL DEFAULT '[]',
    ADD COLUMN spells            TEXT             NOT NULL DEFAULT '[]',
    ADD COLUMN slots_used        TEXT             NOT NULL DEFAULT '[]',
    ADD COLUMN extra_movement_m  DOUBLE PRECISION NOT NULL DEFAULT 0,
    ADD COLUMN stance            VARCHAR(20),
    ADD COLUMN death_successes   INTEGER          NOT NULL DEFAULT 0,
    ADD COLUMN death_failures    INTEGER          NOT NULL DEFAULT 0,
    ADD COLUMN concentration     VARCHAR(80),
    ADD COLUMN concentration_dc  INTEGER;

-- Uma ação pode afetar vários tokens: o estado anterior passa a ser um documento.
-- Linhas antigas continuam legíveis na Crônica, mas não podem mais ser desfeitas.
UPDATE chronicle_entries SET undoable = FALSE;
ALTER TABLE chronicle_entries
    ADD COLUMN previous_state TEXT NOT NULL DEFAULT '{}',
    DROP COLUMN prev_round,
    DROP COLUMN prev_active_token_id,
    DROP COLUMN token_id,
    DROP COLUMN prev_x,
    DROP COLUMN prev_y,
    DROP COLUMN prev_movement_used_m,
    DROP COLUMN prev_hit_points,
    DROP COLUMN prev_conditions,
    ALTER COLUMN message TYPE VARCHAR(600);

CREATE TABLE campaign_rulings (
    id          UUID PRIMARY KEY,
    campaign_id UUID          NOT NULL REFERENCES campaigns (id) ON DELETE CASCADE,
    title       VARCHAR(160)  NOT NULL,
    ruling      VARCHAR(4000) NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_rulings_campaign ON campaign_rulings (campaign_id);
