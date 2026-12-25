-- Criatura do bestiário por trás do token e o Posto Divino, regra da casa que cada campanha liga.
ALTER TABLE tokens
    ADD COLUMN creature_id VARCHAR(80),
    ADD COLUMN divine      TEXT;

ALTER TABLE campaigns
    ADD COLUMN divine_rules BOOLEAN NOT NULL DEFAULT FALSE;
