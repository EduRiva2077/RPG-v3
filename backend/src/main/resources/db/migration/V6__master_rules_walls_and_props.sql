-- Defesas, exaustão, recursos de classe e efeitos ativos; paredes e objetos da cena.
ALTER TABLE tokens
    ADD COLUMN defenses       TEXT,
    ADD COLUMN exhaustion     INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN resources_used TEXT    NOT NULL DEFAULT '{}',
    ADD COLUMN effects        TEXT    NOT NULL DEFAULT '[]',
    ADD COLUMN casting        TEXT;

ALTER TABLE scenes
    ADD COLUMN wall_cells TEXT NOT NULL DEFAULT '',
    ADD COLUMN props      TEXT NOT NULL DEFAULT '[]',
    ADD COLUMN last_award TEXT;
