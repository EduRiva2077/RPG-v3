package com.tebm.v3.divine;

import com.tebm.v3.power.Pool;
import com.tebm.v3.power.Power;
import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.Condition;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Ações Divinas, Aura Divina e os talentos divinos que o sistema resolve; os outros são só texto na ficha. */
public final class DivinePowers {

    private static final String PREFIX = "divino-";
    private static final String ACTION = PREFIX + "acao-";
    private static final String BOOK = "Deuses e Divindades";

    private DivinePowers() {
    }

    /** Efeitos divinos não encontram resistência à magia e não alcançam quem tem posto igual ou maior. */
    public static boolean isDivine(Power p) {
        return p.id().startsWith(PREFIX);
    }

    /** Dá mais um ataque, magia ou manobra, mesmo fora do turno. */
    public static boolean isAction(Power p) {
        return p.id().startsWith(ACTION);
    }

    /** proficiency é o bônus total; spellModifier, o da habilidade de conjuração. */
    public static List<Power> of(Divinity d, AbilityScores scores, int proficiency, int spellModifier) {
        if (d == null) {
            return List.of();
        }
        List<Power> found = new ArrayList<>();
        Pool actions = Pool.turn("acoes-divinas", "Ações divinas", d.actions());
        if (d.actions() > 0) {
            String when = " Use no fim do turno de outra criatura.";
            found.add(power("acao-ataque", "Ação divina: atacar").pool(actions).extraAction()
                    .note("Um ataque, um truque ou uma ação bônus." + when).build());
            found.add(power("acao-manobra", "Ação divina: manobra").pool(actions).cost(2).extraAction()
                    .note("Desengajar, Esconder, Esquivar ou Ajudar." + when).build());
            found.add(power("acao-magia", "Ação divina: magia").pool(actions).cost(3).extraAction()
                    .note("Conjura uma magia." + when).build());
            aura(found, d, d.auraDc(scores, proficiency));
        }
        int dc = 8 + proficiency + d.half() + scores.modifier("CAR");
        if (d.has("resistencia-divina") && d.rank() > 0) {
            int uses = d.rank() < 6 ? 1 : d.rank() < 10 ? 3 : d.rank() < 16 ? 5 : 5 + Math.max(0, scores.modifier("CAR"));
            found.add(power("resistencia", "Resistência Divina").pool(new Pool(PREFIX + "resistencia", "Resistência Divina", uses, Pool.Rest.LONG))
                    .note("Passa automaticamente em um teste de resistência.").build());
        }
        if (d.has("ataque-aniquilador")) {
            found.add(power("aniquilador", "Ataque Aniquilador")
                    .pool(new Pool(PREFIX + "aniquilador", "Ataque Aniquilador", Math.max(1, d.rank()), Pool.Rest.SHORT)).one(1000)
                    .save("CON", 8 + d.half() + scores.modifier("FOR")).fell()
                    .note("Depois de acertar um golpe: quem falha cai a 0 PV. Seres divinos de posto menor têm vantagem.").build());
        }
        if (d.has("recuperacao-divina")) {
            Power.Builder heal = d.actions() > 0 ? power("recuperacao", "Recuperação Divina").pool(actions)
                    : Power.of(PREFIX + "recuperacao", "Recuperação Divina", BOOK, Power.Cost.ACTION);
            found.add(heal.heal(null, 8 + spellModifier).note("Curar Ferimentos com o dado no máximo, em si.").build());
        }
        if (d.has("transcender-o-bem")) {
            found.add(power("bem", "Transcender o Bem").many(1000).save("CON", dc).condition(Condition.CEGO)
                    .note("Luz solar: quem falha fica cego por " + Math.max(1, d.rank())
                            + " h; criaturas más, para sempre. O livro não traz a CD; vale a de magia. Dobre também as curas recebidas.").build());
        }
        if (d.has("transcender-a-neutralidade")) {
            found.add(power("neutralidade", "Transcender a Neutralidade").pool(new Pool(PREFIX + "neutralidade", "Transcender a Neutralidade",
                            Math.max(1, proficiency / 2 + scores.modifier("CAR")), Pool.Rest.LONG))
                    .note("Os escolhidos têm vantagem ou desvantagem em tudo até o fim do seu próximo turno.").build());
        }
        if (d.has("transcender-a-materia")) {
            found.add(power("materia", "Transcender a Matéria")
                    .pool(new Pool(PREFIX + "materia", "Transcender a Matéria", 1, Pool.Rest.SHORT))
                    .note("Fica intangível por " + d.rank() + (d.rank() == 1 ? " turno." : " turnos.")).build());
        }
        return found;
    }

    private static void aura(List<Power> found, Divinity d, int dc) {
        Map<String, Condition> effects = new TreeMap<>(Map.of("adormecer", Condition.INCONSCIENTE, "amedrontar", Condition.AMEDRONTADO,
                "atordoar", Condition.ATORDOADO, "cegar", Condition.CEGO, "encantar", Condition.ENFEITICADO));
        effects.forEach((verb, condition) -> found.add(power("aura-" + verb, "Aura Divina: " + verb)
                .pool(Pool.turn(PREFIX + "aura-" + verb, "Aura: " + verb, 1)).many(d.auraRadiusM()).save("SAB", dc).condition(condition)
                .note("Dura enquanto o alvo estiver na aura. Quem resiste fica imune por 24 horas.").build()));
    }

    private static Power.Builder power(String id, String name) {
        return Power.of(PREFIX + id, name, BOOK, Power.Cost.FREE);
    }
}
