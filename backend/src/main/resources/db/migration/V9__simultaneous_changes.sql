-- Contador de gravações: uma alteração feita sobre dados antigos é recusada em vez de apagar a mais nova.
ALTER TABLE scenes     ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE tokens     ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE characters ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
