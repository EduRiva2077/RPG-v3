package com.tebm.v3.token;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Resistências, imunidades e vulnerabilidades a dano (Livro do Jogador, capítulo 9).
 * onlyNonMagical vale para concussão, cortante e perfurante: ataques mágicos ignoram.
 * divine é a aura dos deuses: metade de todo dano, mesmo mágico, e nenhum de armas comuns.
 */
public record Defenses(Set<String> resist, Set<String> immune, Set<String> vulnerable, boolean onlyNonMagical,
                       boolean magicResistance, Set<String> conditions, boolean divine) {

    public static final List<String> PHYSICAL = List.of("concussão", "cortante", "perfurante");
    public static final List<String> TYPES = List.of("ácido", "concussão", "cortante", "elétrico", "energia", "fogo", "frio",
            "necrótico", "perfurante", "psíquico", "radiante", "trovejante", "veneno");
    /** Em conditions, a imunidade a exaustão; os outros nomes são os de Condition. */
    public static final String EXHAUSTION = "EXAUSTAO";
    public static final Defenses NONE = new Defenses(Set.of(), Set.of(), Set.of(), false, false, Set.of());

    public Defenses {
        resist = known(resist);
        immune = known(immune);
        vulnerable = known(vulnerable);
        conditions = conditions == null ? Set.of() : Set.copyOf(conditions);
    }

    public Defenses(Set<String> resist, Set<String> immune, Set<String> vulnerable, boolean onlyNonMagical,
                    boolean magicResistance, Set<String> conditions) {
        this(resist, immune, vulnerable, onlyNonMagical, magicResistance, conditions, false);
    }

    private static Set<String> known(Set<String> types) {
        return types == null ? Set.of() : Set.copyOf(types.stream().filter(TYPES::contains).toList());
    }

    public Defenses withResistance(Iterable<String> more) {
        Set<String> all = new LinkedHashSet<>(resist);
        more.forEach(all::add);
        return new Defenses(all, immune, vulnerable, onlyNonMagical, magicResistance, conditions, divine);
    }

    /** Junta as defesas de duas fontes. A ressalva "só contra não mágicos" fica apenas quando as duas concordam ou só uma tem algo físico. */
    public Defenses and(Defenses o) {
        if (o.equals(NONE)) {
            return this;
        }
        if (equals(NONE)) {
            return o;
        }
        return new Defenses(union(resist, o.resist), union(immune, o.immune), union(vulnerable, o.vulnerable),
                physical() && o.physical() ? onlyNonMagical && o.onlyNonMagical : physical() ? onlyNonMagical : o.onlyNonMagical,
                magicResistance || o.magicResistance, union(conditions, o.conditions), divine || o.divine);
    }

    private boolean physical() {
        return PHYSICAL.stream().anyMatch(t -> resist.contains(t) || immune.contains(t));
    }

    private static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> all = new LinkedHashSet<>(a);
        all.addAll(b);
        return all;
    }

    /** 0, 0,5, 1 ou 2; null quando o dano mistura tipos com efeitos diferentes e o Mestre precisa decidir. */
    public Double factor(String damageType, boolean magical) {
        if (damageType == null || damageType.isBlank()) {
            return 1.0;
        }
        List<Double> each = Arrays.stream(damageType.split(" \\+ ")).map(String::trim).map(t -> single(t, magical))
                .distinct().toList();
        return each.size() == 1 ? each.getFirst() : null;
    }

    private double single(String type, boolean magical) {
        boolean bypassed = onlyNonMagical && magical && PHYSICAL.contains(type);
        if ((immune.contains(type) && !bypassed) || (divine && !magical && PHYSICAL.contains(type))) {
            return 0;
        }
        // Resistência e vulnerabilidade ao mesmo tipo se aplicam uma depois da outra e se anulam.
        return (divine || (resist.contains(type) && !bypassed) ? 0.5 : 1) * (vulnerable.contains(type) ? 2 : 1);
    }
}
