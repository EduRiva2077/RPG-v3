package com.tebm.v3.power;

import com.tebm.v3.character.CharacterClass;
import com.tebm.v3.character.CharacterRules;
import com.tebm.v3.character.CharacterSheet;
import com.tebm.v3.character.ClassLevel;
import com.tebm.v3.character.Subclass;
import com.tebm.v3.homebrew.CustomPower;
import com.tebm.v3.power.Pool.Rest;
import com.tebm.v3.power.Power.Cost;
import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.ActiveEffect;
import com.tebm.v3.token.ActiveEffect.Edge;
import com.tebm.v3.token.Condition;
import com.tebm.v3.token.Defenses;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static com.tebm.v3.power.Power.Cost.ACTION;
import static com.tebm.v3.power.Power.Cost.BONUS;
import static com.tebm.v3.power.Power.Cost.FREE;
import static com.tebm.v3.power.Power.Cost.REACTION;

/**
 * Poderes ativáveis do capítulo 3 do Livro do Jogador, já com os números do personagem. Características passivas
 * que mudam ataques ficam em action.Riders; o resto aparece só como texto na ficha.
 */
public final class ClassPowers {

    private static final int UNLIMITED = 99;

    private final CharacterSheet sheet;
    private final int total;
    private final int proficiency;
    private final AbilityScores scores;
    private final List<Power> found = new ArrayList<>();

    private ClassPowers(CharacterSheet sheet, int total) {
        this.sheet = sheet;
        this.total = total;
        this.proficiency = CharacterRules.proficiency(sheet, total);
        this.scores = sheet.abilities();
    }

    public static List<Power> of(CharacterSheet sheet, int level, List<CustomPower> custom) {
        ClassPowers p = new ClassPowers(sheet, level);
        for (ClassLevel c : sheet.classes(level)) {
            p.add(c);
        }
        p.channelDivinity();
        for (CustomPower c : custom) {
            String ability = c.saveDcAbility();
            p.found.add(c.resolve(p.proficiency + (ability == null ? 0 : p.modifier(ability))));
        }
        return p.found;
    }

    private void add(ClassLevel c) {
        switch (c.characterClass()) {
            case BARBARO -> barbarian(c.level());
            case BARDO -> bard(c.level());
            case BRUXO -> warlock(c.level());
            case CLERIGO -> cleric();
            case DRUIDA -> druid(c.level());
            case FEITICEIRO -> sorcerer(c.level());
            case GUERREIRO -> fighter(c.level());
            case LADINO -> rogue(c.level());
            case MAGO -> wizard(c.level());
            case MONGE -> monk(c.level());
            case PALADINO -> paladin(c.level());
            case PATRULHEIRO, PROPRIA -> {
            }
        }
    }

    private Power.Builder power(String id, String name, String source, Cost economy) {
        return Power.of(id, name, source, economy);
    }

    private void add(Power.Builder p) {
        found.add(p.build());
    }

    private int modifier(String ability) {
        return scores.modifier(ability);
    }

    private int atLeastOne(String ability) {
        return Math.max(1, modifier(ability));
    }

    private int dc(String ability) {
        return 8 + proficiency + modifier(ability);
    }

    private int in(Subclass subclass) {
        return sheet.levelIn(subclass, total);
    }

    private static Pool once(String id, String label, Rest recovery) {
        return new Pool(id, label, 1, recovery);
    }

    private void barbarian(int level) {
        Pool rages = new Pool("furia", "Fúrias", level >= 20 ? UNLIMITED : level >= 17 ? 6 : level >= 12 ? 5 : level >= 6 ? 4
                : level >= 3 ? 3 : 2, Rest.LONG);
        int damage = level >= 16 ? 4 : level >= 9 ? 3 : 2;
        String note = "Vantagem em testes e resistências de Força. Termina antes se passar um turno sem atacar nem sofrer dano.";
        add(power("furia", "Fúria", "Bárbaro", BONUS).pool(rages).effect(ActiveEffect.named("Fúria").rounds(10).damage(damage)
                .strengthOnly().blocksSpells().resist(Defenses.PHYSICAL).note(note)));
        if (in(Subclass.TOTEMICO) >= 3) {
            add(power("furia-urso", "Fúria do Urso", Subclass.TOTEMICO.label(), BONUS).pool(rages).effect(
                    ActiveEffect.named("Fúria").rounds(10).damage(damage).strengthOnly().blocksSpells()
                            .resist(Defenses.TYPES.stream().filter(Predicate.not("psíquico"::equals)).toList()).note(note)));
        }
        if (in(Subclass.FURIOSO) >= 3) {
            add(power("frenesi", "Frenesi", Subclass.FURIOSO.label(), FREE).effect(ActiveEffect.named("Frenesi").rounds(10)
                    .note("Um ataque corpo a corpo como ação bônus em cada turno. Quando a fúria acabar, some 1 nível de exaustão.")));
        }
        if (level >= 2) {
            add(power("descuidado", "Ataque Descuidado", "Bárbaro", FREE).effect(ActiveEffect.named("Ataque Descuidado").rounds(1)
                    .attacks(Edge.ADVANTAGE).attackedBy(Edge.ADVANTAGE).strengthOnly()));
        }
    }

    private void bard(int level) {
        Pool pool = new Pool("inspiracao", "Inspiração de Bardo", atLeastOne("CAR"), level >= 5 ? Rest.SHORT : Rest.LONG);
        String die = "d" + (level >= 15 ? 12 : level >= 10 ? 10 : level >= 5 ? 8 : 6);
        add(power("inspiracao", "Inspiração de Bardo", "Bardo", BONUS).pool(pool).one(18).effect(
                ActiveEffect.named("Inspiração (" + die + ")").rounds(100)
                        .note("Soma 1" + die + " a um teste, ataque ou resistência. Remova quando for usada.")));
        if (level >= 2) {
            add(power("cancao", "Canção de Descanso", "Bardo", FREE).many(18).heal("1d" + (level >= 17 ? 12 : level >= 13 ? 10
                    : level >= 9 ? 8 : 6), 0).note("Em um descanso curto, para quem gastar dados de vida."));
        }
        if (in(Subclass.CONHECIMENTO_BARDO) >= 3) {
            add(power("interrupcao", "Palavras de Interrupção", Subclass.CONHECIMENTO_BARDO.label(), REACTION).pool(pool).one(18)
                    .note("Subtraia 1" + die + " do ataque, teste ou dano do alvo."));
        }
    }

    private void warlock(int level) {
        if (in(Subclass.ARQUIFADA) >= 1) {
            add(power("presenca-feerica", "Presença Feérica", Subclass.ARQUIFADA.label(), ACTION)
                    .pool(once("presenca-feerica", "Presença Feérica", Rest.SHORT)).many(3).save("SAB", dc("CAR"))
                    .condition(Condition.AMEDRONTADO).note("Até o fim do seu próximo turno. Pode enfeitiçar em vez de amedrontar."));
        }
        if (in(Subclass.CORRUPTOR) >= 1) {
            add(power("bencao-obscuro", "Bênção do Obscuro", Subclass.CORRUPTOR.label(), FREE)
                    .temporary(Math.max(1, modifier("CAR") + level)).note("Ao reduzir uma criatura hostil a 0 PV."));
        }
        if (in(Subclass.CORRUPTOR) >= 6) {
            add(power("sorte-obscuro", "Sorte do Próprio Obscuro", Subclass.CORRUPTOR.label(), FREE)
                    .pool(once("sorte-obscuro", "Sorte do Obscuro", Rest.SHORT)).note("Soma 1d10 a um teste ou resistência."));
        }
        if (in(Subclass.GRANDE_ANTIGO) >= 6) {
            add(power("protecao-entropica", "Proteção Entrópica", Subclass.GRANDE_ANTIGO.label(), REACTION)
                    .pool(once("protecao-entropica", "Proteção Entrópica", Rest.SHORT)).one(100)
                    .effect(ActiveEffect.named("Proteção Entrópica").rounds(1).attacks(Edge.DISADVANTAGE).once()));
        }
        for (int spell = 6; spell <= 9; spell++) {
            if (level >= spell * 2 - 1) {
                add(power("arcana-" + spell, "Arcana Mística (" + spell + "º nível)", "Bruxo", ACTION)
                        .pool(once("arcana-" + spell, "Arcana Mística " + spell + "º", Rest.LONG))
                        .note("Conjura a magia escolhida sem gastar espaço."));
            }
        }
    }

    private void cleric() {
        if (in(Subclass.GUERRA) >= 1) {
            add(power("sacerdote-guerra", "Sacerdote da Guerra", Subclass.GUERRA.label(), BONUS)
                    .pool(new Pool("sacerdote-guerra", "Sacerdote da Guerra", atLeastOne("SAB"), Rest.LONG))
                    .note("Depois da ação de Ataque, mais um ataque com arma."));
        }
        if (in(Subclass.TEMPESTADE) >= 1) {
            add(power("ira-tormenta", "Ira da Tormenta", Subclass.TEMPESTADE.label(), REACTION)
                    .pool(new Pool("ira-tormenta", "Ira da Tormenta", atLeastOne("SAB"), Rest.LONG)).one(1.5)
                    .damage("2d8", 0, "elétrico").save("DES", dc("SAB")).half());
        }
        if (in(Subclass.LUZ) >= 1) {
            add(power("labareda", "Labareda Protetora", Subclass.LUZ.label(), REACTION)
                    .pool(new Pool("labareda", "Labareda Protetora", atLeastOne("SAB"), Rest.LONG)).one(9)
                    .effect(ActiveEffect.named("Ofuscado").rounds(1).attacks(Edge.DISADVANTAGE).once()));
        }
    }

    private void druid(int level) {
        if (level >= 2) {
            add(power("forma-selvagem", "Forma Selvagem", "Druida", in(Subclass.LUA) >= 2 ? BONUS : ACTION)
                    .pool(new Pool("forma-selvagem", "Forma Selvagem", level >= 20 ? UNLIMITED : 2, Rest.SHORT))
                    .effect((level >= 18 ? ActiveEffect.named("Forma Selvagem") : ActiveEffect.named("Forma Selvagem").blocksSpells())
                            .note("Dê os PV da fera como PV temporários e use os ataques dela, colocados na forja ou no bestiário.")));
        }
        if (in(Subclass.TERRA) >= 2) {
            add(power("recuperacao-natural", "Recuperação Natural", Subclass.TERRA.label(), FREE)
                    .pool(once("recuperacao-natural", "Recuperação Natural", Rest.LONG))
                    .note("Em um descanso curto, recupere espaços que somem até " + (level + 1) / 2 + " níveis (nenhum de 6º ou mais)."));
        }
    }

    private void sorcerer(int level) {
        if (level >= 2) {
            add(power("feiticaria", "Pontos de Feitiçaria", "Feiticeiro", FREE)
                    .pool(new Pool("feiticaria", "Pontos de Feitiçaria", level, Rest.LONG)).variable()
                    .note("Criar espaço de 1º a 5º nível custa 2, 3, 5, 6 e 7. Metamágica: Acelerada 2, Aumentada 3, "
                            + "Duplicada o nível da magia, as outras 1."));
        }
        if (in(Subclass.SELVAGEM) >= 1) {
            add(power("mares-caos", "Marés de Caos", Subclass.SELVAGEM.label(), FREE)
                    .pool(once("mares-caos", "Marés de Caos", Rest.LONG))
                    .effect(ActiveEffect.named("Marés de Caos").attacks(Edge.ADVANTAGE).once().note("Vale para um ataque, teste ou resistência.")));
        }
    }

    private void fighter(int level) {
        add(power("folego", "Retomar o Fôlego", "Guerreiro", BONUS).pool(once("folego", "Retomar o Fôlego", Rest.SHORT))
                .heal("1d10", level));
        if (level >= 2) {
            add(power("surto", "Surto de Ação", "Guerreiro", FREE)
                    .pool(new Pool("surto", "Surto de Ação", level >= 17 ? 2 : 1, Rest.SHORT)).extraAction());
        }
        if (level >= 9) {
            add(power("indomavel", "Indomável", "Guerreiro", FREE)
                    .pool(new Pool("indomavel", "Indomável", level >= 17 ? 3 : level >= 13 ? 2 : 1, Rest.LONG))
                    .note("Role de novo uma resistência que falhou e fique com o novo resultado."));
        }
        if (in(Subclass.MESTRE_DE_BATALHA) >= 3) {
            int dc = 8 + proficiency + Math.max(modifier("FOR"), modifier("DES"));
            add(power("manobra", "Manobra", Subclass.MESTRE_DE_BATALHA.label(), FREE).pool(superiority(level))
                    .note("Dado de superioridade: 1d" + superiorityDie(level) + ", CD " + dc
                            + ". Para somar ao dano de um ataque, marque na própria jogada."));
        }
    }

    public static Pool superiority(int level) {
        return new Pool("superioridade", "Dados de Superioridade", level >= 15 ? 6 : level >= 7 ? 5 : 4, Rest.SHORT);
    }

    public static int superiorityDie(int level) {
        return level >= 18 ? 12 : level >= 10 ? 10 : 8;
    }

    private void rogue(int level) {
        if (level >= 5) {
            add(power("esquiva", "Esquiva Sobrenatural", "Ladino", REACTION)
                    .note("Contra um ataque que você vê: aplique o dano dele com a opção Metade."));
        }
        if (level >= 20) {
            add(power("golpe-sorte", "Golpe de Sorte", "Ladino", FREE).pool(once("golpe-sorte", "Golpe de Sorte", Rest.SHORT))
                    .note("Transforma um ataque errado em acerto ou um teste falho em 20."));
        }
    }

    private void wizard(int level) {
        add(power("recuperacao-arcana", "Recuperação Arcana", "Mago", FREE)
                .pool(once("recuperacao-arcana", "Recuperação Arcana", Rest.LONG))
                .note("Em um descanso curto, recupere espaços que somem até " + (level + 1) / 2 + " níveis (nenhum de 6º ou mais)."));
        if (in(Subclass.ABJURACAO) >= 2) {
            add(power("protecao-arcana", "Proteção Arcana", Subclass.ABJURACAO.label(), FREE)
                    .pool(once("protecao-arcana", "Proteção Arcana", Rest.LONG)).temporary(Math.max(1, 2 * level + modifier("INT")))
                    .note("Ao conjurar uma abjuração de 1º nível ou mais. A mesa conta a proteção como PV temporários."));
        }
        if (in(Subclass.ADIVINHACAO) >= 2) {
            add(power("prodigio", "Prodígio", Subclass.ADIVINHACAO.label(), FREE)
                    .pool(new Pool("prodigio", "Prodígio", level >= 14 ? 3 : 2, Rest.LONG))
                    .note("Troca o d20 de uma criatura por um dos rolados depois do descanso."));
        }
    }

    private void monk(int level) {
        if (level < 2) {
            return;
        }
        Pool ki = new Pool(Pool.KI, "Chi", level, Rest.SHORT);
        add(power("defesa-paciente", "Defesa Paciente", "Monge", BONUS).pool(ki)
                .effect(ActiveEffect.named("Defesa Paciente").rounds(1).attackedBy(Edge.DISADVANTAGE))
                .note("Esquivar como ação bônus, com vantagem em resistências de DES."));
        add(power("passo-vento", "Passo do Vento", "Monge", BONUS).pool(ki)
                .note("Disparada ou Desengajar como ação bônus: use Liberar outra ação. O salto dobra neste turno."));
        if (level >= 5) {
            add(power("atordoante", "Ataque Atordoante", "Monge", FREE).pool(ki).one(1.5).save("CON", dc("SAB"))
                    .condition(Condition.ATORDOADO).note("Depois de acertar corpo a corpo; dura até o fim do seu próximo turno."));
        }
        if (level >= 18) {
            add(power("corpo-vazio", "Corpo Vazio", "Monge", ACTION).pool(ki).cost(4).condition(Condition.INVISIVEL)
                    .effect(ActiveEffect.named("Corpo Vazio").rounds(10)
                            .resist(Defenses.TYPES.stream().filter(Predicate.not("energia"::equals)).toList())));
        }
        if (in(Subclass.MAO_ABERTA) >= 6) {
            add(power("integridade", "Integridade Corporal", Subclass.MAO_ABERTA.label(), ACTION)
                    .pool(once("integridade", "Integridade Corporal", Rest.LONG)).heal(null, 3 * level));
        }
        if (in(Subclass.MAO_ABERTA) >= 17) {
            add(power("palma-vibrante", "Palma Vibrante", Subclass.MAO_ABERTA.label(), ACTION).pool(ki).cost(3).one(1.5)
                    .note("Ao encerrar as vibrações, resistência de CON (CD " + dc("SAB") + "): falha leva a 0 PV; sucesso causa 10d10 necrótico."));
        }
        if (in(Subclass.SOMBRA) >= 3) {
            add(power("artes-sombrias", "Artes Sombrias", Subclass.SOMBRA.label(), ACTION).pool(ki).cost(2)
                    .note("Conjura Escuridão, Passos sem Pegadas, Silêncio ou Visão no Escuro sem componentes materiais."));
        }
        if (in(Subclass.SOMBRA) >= 11) {
            add(power("manto-monge", "Manto de Sombras", Subclass.SOMBRA.label(), ACTION).condition(Condition.INVISIVEL)
                    .note("Em penumbra ou escuridão, até atacar, conjurar ou ir para a luz."));
        }
        if (in(Subclass.QUATRO_ELEMENTOS) >= 3) {
            add(power("disciplina", "Disciplina Elemental", Subclass.QUATRO_ELEMENTOS.label(), ACTION).pool(ki).variable()
                    .note("Escolha o custo da disciplina. CD " + dc("SAB") + "."));
        }
    }

    private void paladin(int level) {
        add(power("cura-maos", "Cura Pelas Mãos", "Paladino", ACTION)
                .pool(new Pool("cura-maos", "Cura Pelas Mãos", 5 * level, Rest.LONG)).one(1.5).budget(null)
                .note("Gastar 5 pontos também cura uma doença ou um veneno."));
        add(power("sentido-divino", "Sentido Divino", "Paladino", ACTION)
                .pool(new Pool("sentido-divino", "Sentido Divino", Math.max(1, 1 + modifier("CAR")), Rest.LONG))
                .note("Percebe celestiais, corruptores e mortos-vivos a até 18 m."));
        if (level >= 6) {
            double range = level >= 18 ? 9 : 3;
            add(power("aura-protecao", "Aura de Proteção", "Paladino", FREE).many(range).effect(
                    ActiveEffect.named("Aura de Proteção").save(atLeastOne("CAR"))
                            .note("Vale enquanto estiver a " + (int) range + " m do paladino consciente.")));
        }
        if (level >= 14) {
            add(power("toque-purificador", "Toque Purificador", "Paladino", ACTION)
                    .pool(new Pool("toque-purificador", "Toque Purificador", atLeastOne("CAR"), Rest.LONG)).one(1.5)
                    .note("Encerra uma magia no alvo."));
        }
    }

    /** Clérigo e paladino dividem os mesmos usos; o número vem do clérigo quando houver. */
    private void channelDivinity() {
        int cleric = sheet.levelIn(CharacterClass.CLERIGO, total);
        int paladin = sheet.levelIn(CharacterClass.PALADINO, total);
        if (cleric < 2 && paladin < 3) {
            return;
        }
        Pool pool = new Pool("divindade", "Canalizar Divindade", cleric >= 18 ? 3 : cleric >= 6 ? 2 : 1, Rest.SHORT);
        if (cleric >= 2) {
            add(power("expulsar", "Expulsar Mortos-vivos", "Clérigo", ACTION).pool(pool).many(9).save("SAB", dc("SAB"))
                    .condition(Condition.AMEDRONTADO).note("Só mortos-vivos, por 1 minuto ou até sofrerem dano."
                            + (cleric < 5 ? "" : " Destrói os de desafio até " + (cleric >= 17 ? "4" : cleric >= 14 ? "3"
                            : cleric >= 11 ? "2" : cleric >= 8 ? "1" : "1/2") + ".")));
        }
        if (in(Subclass.VIDA) >= 2) {
            add(power("preservar", "Preservar a Vida", Subclass.VIDA.label(), ACTION).pool(pool).many(9).budget(5 * cleric)
                    .note("Ninguém passa da metade dos próprios PV."));
        }
        if (in(Subclass.LUZ) >= 2) {
            add(power("amanhecer", "Radiação do Amanhecer", Subclass.LUZ.label(), ACTION).pool(pool).many(9)
                    .damage("2d10", cleric, "radiante").save("CON", dc("SAB")).half());
        }
        if (in(Subclass.GUERRA) >= 2) {
            ActiveEffect.Builder guided = ActiveEffect.named("Ataque Dirigido").attack(10).once();
            add(power("dirigido", "Ataque Dirigido", Subclass.GUERRA.label(), FREE).pool(pool).effect(guided));
            if (cleric >= 6) {
                add(power("bencao-guerra", "Bênção do Deus da Guerra", Subclass.GUERRA.label(), REACTION).pool(pool).one(9).effect(guided));
            }
        }
        if (in(Subclass.TEMPESTADE) >= 2) {
            add(power("ira-destruidora", "Ira Destruidora", Subclass.TEMPESTADE.label(), FREE).pool(pool)
                    .note("O dano elétrico ou trovejante que você acabou de rolar vale o máximo."));
        }
        if (in(Subclass.ENGANACAO) >= 2) {
            add(power("duplicidade", "Invocar Duplicidade", Subclass.ENGANACAO.label(), ACTION).pool(pool)
                    .effect(ActiveEffect.named("Duplicidade").rounds(10)
                            .note("Vantagem contra alvos a 1,5 m de você e da ilusão. Exige concentração.")));
            if (cleric >= 6) {
                add(power("manto-sombras", "Manto de Sombras", Subclass.ENGANACAO.label(), ACTION).pool(pool)
                        .condition(Condition.INVISIVEL).note("Até o fim do seu próximo turno, ou até atacar ou conjurar."));
            }
        }
        if (in(Subclass.CONHECIMENTO) >= 2) {
            add(power("eras", "Conhecimento das Eras", Subclass.CONHECIMENTO.label(), ACTION).pool(pool)
                    .note("Proficiência em uma perícia ou ferramenta por 10 minutos."));
        }
        if (in(Subclass.CONHECIMENTO) >= 6) {
            add(power("ler-pensamentos", "Ler Pensamentos", Subclass.CONHECIMENTO.label(), ACTION).pool(pool).one(18)
                    .save("SAB", dc("SAB")));
        }
        if (in(Subclass.NATUREZA) >= 2) {
            add(power("animais-plantas", "Enfeitiçar Animais e Plantas", Subclass.NATUREZA.label(), ACTION).pool(pool).many(9)
                    .save("SAB", dc("SAB")).condition(Condition.ENFEITICADO).note("Só bestas e plantas, por 1 minuto ou até sofrerem dano."));
        }
        if (in(Subclass.DEVOCAO) >= 3) {
            add(power("arma-sagrada", "Arma Sagrada", Subclass.DEVOCAO.label(), ACTION).pool(pool)
                    .effect(ActiveEffect.named("Arma Sagrada").rounds(10).attack(atLeastOne("CAR"))));
            add(power("expulsar-profano", "Expulsar o Profano", Subclass.DEVOCAO.label(), ACTION).pool(pool).many(9)
                    .save("SAB", dc("CAR")).condition(Condition.AMEDRONTADO).note("Só corruptores e mortos-vivos."));
        }
        if (in(Subclass.ANCIOES) >= 3) {
            add(power("ira-natureza", "Ira da Natureza", Subclass.ANCIOES.label(), ACTION).pool(pool).one(3)
                    .save("FOR", dc("CAR")).condition(Condition.IMPEDIDO).note("O alvo pode escolher resistir com Destreza."));
        }
        if (in(Subclass.VINGANCA) >= 3) {
            add(power("inimizade", "Voto de Inimizade", Subclass.VINGANCA.label(), BONUS).pool(pool).effect(
                    ActiveEffect.named("Voto de Inimizade").rounds(10).attacks(Edge.ADVANTAGE)
                            .note("Só contra o inimigo jurado: nos outros, force o modo Normal na jogada.")));
            add(power("abjurar", "Abjurar Inimigo", Subclass.VINGANCA.label(), ACTION).pool(pool).one(18).save("SAB", dc("CAR"))
                    .condition(Condition.AMEDRONTADO));
        }
    }
}
