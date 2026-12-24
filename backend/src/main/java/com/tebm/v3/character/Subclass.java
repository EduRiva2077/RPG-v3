package com.tebm.v3.character;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static com.tebm.v3.character.CharacterClass.*;
import static com.tebm.v3.character.Proficiency.ARMADURA_MEDIA;
import static com.tebm.v3.character.Proficiency.ARMADURA_PESADA;
import static com.tebm.v3.character.Proficiency.ARMAS_MARCIAIS;
import static com.tebm.v3.character.Proficiency.ESCUDO;

/** Subclasses do Livro do Jogador, capítulo 3. O rótulo é o título da seção no livro. */
public enum Subclass {
    FURIOSO(BARBARO, "Caminho do Furioso"),
    TOTEMICO(BARBARO, "Caminho do Guerreiro Totêmico"),
    CONHECIMENTO_BARDO(BARDO, "Colégio do Conhecimento"),
    BRAVURA(BARDO, "Colégio da Bravura", ARMADURA_MEDIA, ESCUDO, ARMAS_MARCIAIS),
    ARQUIFADA(BRUXO, "A Arquifada"),
    CORRUPTOR(BRUXO, "O Corruptor"),
    GRANDE_ANTIGO(BRUXO, "O Grande Antigo"),
    CONHECIMENTO(CLERIGO, "Domínio do Conhecimento"),
    ENGANACAO(CLERIGO, "Domínio da Enganação"),
    GUERRA(CLERIGO, "Domínio da Guerra", ARMADURA_PESADA, ARMAS_MARCIAIS),
    LUZ(CLERIGO, "Domínio da Luz"),
    NATUREZA(CLERIGO, "Domínio da Natureza", ARMADURA_PESADA),
    TEMPESTADE(CLERIGO, "Domínio da Tempestade", ARMADURA_PESADA, ARMAS_MARCIAIS),
    VIDA(CLERIGO, "Domínio da Vida", ARMADURA_PESADA),
    TERRA(DRUIDA, "Círculo da Terra"),
    LUA(DRUIDA, "Círculo da Lua"),
    DRACONICA(FEITICEIRO, "Linhagem Dracônica"),
    SELVAGEM(FEITICEIRO, "Magia Selvagem"),
    CAMPEAO(GUERREIRO, "Campeão"),
    CAVALEIRO_ARCANO(GUERREIRO, "Cavaleiro Arcano"),
    MESTRE_DE_BATALHA(GUERREIRO, "Mestre de Batalha"),
    ASSASSINO(LADINO, "Assassino"),
    LADRAO(LADINO, "Ladrão"),
    TRAPACEIRO_ARCANO(LADINO, "Trapaceiro Arcano"),
    ABJURACAO(MAGO, "Escola de Abjuração"),
    ADIVINHACAO(MAGO, "Escola de Adivinhação"),
    CONJURACAO(MAGO, "Escola de Conjuração"),
    ENCANTAMENTO(MAGO, "Escola de Encantamento"),
    EVOCACAO(MAGO, "Escola de Evocação"),
    ILUSAO(MAGO, "Escola de Ilusão"),
    NECROMANCIA(MAGO, "Escola de Necromancia"),
    TRANSMUTACAO(MAGO, "Escola de Transmutação"),
    MAO_ABERTA(MONGE, "Caminho da Mão Aberta"),
    SOMBRA(MONGE, "Caminho da Sombra"),
    QUATRO_ELEMENTOS(MONGE, "Caminho dos Quatro Elementos"),
    DEVOCAO(PALADINO, "Juramento de Devoção"),
    ANCIOES(PALADINO, "Juramento dos Anciões"),
    VINGANCA(PALADINO, "Juramento de Vingança"),
    BESTA(PATRULHEIRO, "Conclave da Besta"),
    CACADOR(PATRULHEIRO, "Conclave do Caçador"),
    RASTREADOR(PATRULHEIRO, "Conclave do Rastreador Subterrâneo");

    private final CharacterClass characterClass;
    private final String label;
    private final Set<Proficiency> proficiencies;

    Subclass(CharacterClass characterClass, String label, Proficiency... proficiencies) {
        this.characterClass = characterClass;
        this.label = label;
        this.proficiencies = EnumSet.noneOf(Proficiency.class);
        this.proficiencies.addAll(List.of(proficiencies));
    }

    /** null quando o texto não é uma subclasse do livro. */
    public static Subclass find(CharacterClass type, String text) {
        return text == null ? null : Arrays.stream(values())
                .filter(s -> s.characterClass == type && s.label.equalsIgnoreCase(text.trim())).findFirst().orElse(null);
    }

    public CharacterClass characterClass() {
        return characterClass;
    }

    public String label() {
        return label;
    }

    Set<Proficiency> proficiencies() {
        return proficiencies;
    }

    boolean thirdCaster() {
        return this == CAVALEIRO_ARCANO || this == TRAPACEIRO_ARCANO;
    }
}
