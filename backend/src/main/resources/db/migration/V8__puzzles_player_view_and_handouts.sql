-- Puzzles da cena, a câmera da tela dos jogadores e o que o Mestre está mostrando a eles.
ALTER TABLE scenes
    ADD COLUMN puzzles     TEXT NOT NULL DEFAULT '[]',
    ADD COLUMN player_view TEXT,
    ADD COLUMN handout     TEXT;
