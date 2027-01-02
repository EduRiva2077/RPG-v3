package com.tebm.v3.compendium;

import com.tebm.v3.compendium.SourceText.Line;
import com.tebm.v3.power.Pool;
import com.tebm.v3.power.Power;
import com.tebm.v3.token.CastingSheet;
import com.tebm.v3.token.Condition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * O que uma criatura faz além dos ataques: sopros, presenças, efeitos que pedem resistência, usos por dia, ações
 * lendárias e magias. A nota de cada poder é o texto do livro, para o Mestre resolver o que não vira número.
 */
final class MonsterPowers {

    private static final Pattern ENTRY = Pattern.compile(
            "^(?:\\d{1,2}\\. )?(\\p{Lu}[\\p{L}’'/-]*(?: [\\p{L}’'/-]+){0,7})(?: ?\\(([^)]*)\\))?\\. ?(.*)$");
    private static final Pattern SAVE = Pattern.compile(
            "(?i)resistência de (Força|Destreza|Constituição|Inteligência|Sabedoria|Carisma)(?: com)?,? ?\\(?CD (\\d+)");
    private static final Pattern DAMAGE = Pattern.compile(
            "(\\d+d\\d+)(?: ?([+–−-]) ?(\\d+))?\\)(?: pontos)? de dano (?:de )?(\\p{L}+)");
    private static final Pattern HEALING = Pattern.compile("recupera[^.]{0,30}? \\d+ \\((\\d+d\\d+)(?: ?\\+ ?(\\d+))?\\) pontos de vida");
    private static final Pattern AREA = Pattern.compile("(?i)(?:cone|linha|raio|esfera|cubo) (?:\\p{L}+ )?(?:de|com) ([\\d,]+) ?m");
    private static final Pattern WITHIN = Pattern.compile("(?i)a até ([\\d,]+) ?m");
    private static final Pattern LEGENDARY = Pattern.compile("(?i)pode realizar (\\d+) aç(?:ões|ão) lendárias?");
    private static final Pattern SLOTS = Pattern.compile("(\\d)[°º] nível \\((\\d) espaços?");
    private static final Pattern CASTER = Pattern.compile("conjurador de (\\d+)[°º] nível");
    private static final Pattern CASTING = Pattern.compile(
            "(?i)habilidade (?:chave )?(?:de|para|em) conjura(?:ção|r)[^.]{0,70}? é (Inteligência|Sabedoria|Carisma)");
    /** Nunca são ações lendárias, mesmo quando a extração as põe logo depois delas. */
    private static final Pattern SAVE_ONLY = Pattern.compile("(?:Sopro|Presença) .*|Mudar Forma|Alterar Forma");
    /** Dano mais longe que isso do teste é de outra coisa: uma doença que age depois, por exemplo. */
    private static final int NEAR = 330;
    private static final int NOTE = 900;

    private record Entry(String name, String usage, StringBuilder text) {
    }

    private MonsterPowers() {
    }

    static List<Power> of(List<Line> block) {
        Map<String, Power> found = new LinkedHashMap<>();
        Pool legendary = null;
        boolean inLegendary = false;
        Pool shared = null;
        for (Entry e : entries(block)) {
            String text = e.text().toString().replaceAll("\\s+", " ").strip();
            boolean strike = text.matches("(?s)Ataque (?:Corpo|à|a|com|de).{0,80}?\\+ ?\\d+ .*");
            if (e.name().equals("Ataques Múltiplos") || strike || cost(e.usage()) == 0 || SAVE_ONLY.matcher(e.name()).matches()) {
                inLegendary = false;
            }
            if (!e.name().startsWith("Sopro")) {
                shared = null;
            }
            if (!inLegendary) {
                Pool pool = pool(e);
                if (pool != null && text.matches("(?is).*uma? d[ao]s seguintes.{0,60}")) {
                    shared = pool; // "Armas de Sopro (Recarrega 5–6)": as opções vêm logo abaixo e dividem o uso
                } else {
                    Power p = strike ? rider(e.name(), text) : power(e, text, pool == null ? shared : pool);
                    if (p != null) {
                        found.putIfAbsent(p.id(), p);
                    }
                }
            } else if (!e.name().isEmpty()) {
                found.putIfAbsent("lendaria-" + SourceText.slug(e.name()), read(Power.of("lendaria-" + SourceText.slug(e.name()),
                        e.name(), "Ação lendária", Power.Cost.FREE).pool(legendary).cost(cost(e.usage())), text, text).build());
            }
            Matcher m = LEGENDARY.matcher(text);
            if (m.find()) {
                legendary = Pool.turn("lendarias", "Ações lendárias", Integer.parseInt(m.group(1)));
                inLegendary = true;
            }
        }
        return List.copyOf(found.values());
    }

    /** Uma entrada começa em linha nova, depois de frase terminada: "Nome (Recarrega 5–6). Texto". */
    private static List<Entry> entries(List<Line> block) {
        List<Entry> all = new ArrayList<>();
        String last = ".";
        for (Line line : block) {
            String t = line.text();
            Matcher m = ENTRY.matcher(t);
            boolean intro = LEGENDARY.matcher(t).find();
            if (m.matches() && last.matches("(?s).*[.:!)”]|\\p{Lu}[\\p{Lu} ]+") && !m.group(1).matches("(?:Se|Cada|Quando|Um|Uma|O|A) .*")) {
                all.add(new Entry(m.group(1), m.group(2), new StringBuilder(m.group(3))));
            } else if (intro || t.matches("\\p{Lu}{4,}[\\p{Lu} ]*")) {
                all.add(new Entry("", null, new StringBuilder(intro ? t : "")));
            } else if (!all.isEmpty()) {
                all.getLast().text().append(' ').append(t);
            }
            last = t;
        }
        return all;
    }

    private static int cost(String usage) {
        Matcher m = Pattern.compile("(?i)custa (\\d)").matcher(usage == null ? "" : usage);
        return m.find() ? Integer.parseInt(m.group(1)) : usage == null ? 1 : 0;
    }

    private static Pool pool(Entry e) {
        String usage = e.usage() == null ? "" : e.usage();
        String id = "criatura-" + SourceText.slug(e.name());
        Matcher day = Pattern.compile("(?i)(\\d+) ?/ ?dia").matcher(usage);
        if (day.find()) {
            return new Pool(id, e.name(), Integer.parseInt(day.group(1)), Pool.Rest.LONG);
        }
        if (usage.matches("(?i).*recarrega.*descanso.*")) {
            return new Pool(id, e.name(), 1, Pool.Rest.SHORT);
        }
        Matcher die = Pattern.compile("(?i)recarrega (\\d)").matcher(usage);
        return die.find() ? new Pool(id, e.name() + " (" + die.group(1) + (die.group(1).equals("6") ? "" : " a 6") + " no d6)", 1,
                Pool.Rest.RECHARGE) : null;
    }

    private static Power power(Entry e, String text, Pool pool) {
        if (e.name().isEmpty() || (pool == null && !SAVE.matcher(text).find()) || e.name().startsWith("Conjuração")) {
            return null;
        }
        boolean free = e.name().startsWith("Resistência Lendária");
        return read(Power.of("criatura-" + SourceText.slug(e.name()), e.name(), "Manual dos Monstros",
                free ? Power.Cost.FREE : Power.Cost.ACTION).pool(pool), text, text).build();
    }

    /** Veneno, paralisia e outros efeitos de quem é atingido: resolvidos depois do dano do ataque. */
    private static Power rider(String name, String text) {
        Matcher save = SAVE.matcher(text);
        if (!save.find()) {
            return null;
        }
        int sentence = Math.max(text.lastIndexOf(". ", save.start()), text.lastIndexOf(") de dano", save.start()));
        String effect = text.substring(Math.max(0, sentence));
        return read(Power.of("efeito-" + SourceText.slug(name), "Efeito de " + name, "Manual dos Monstros", Power.Cost.FREE), effect, text)
                .one(1000).build();
    }

    private static Power.Builder read(Power.Builder p, String text, String note) {
        p.note(note.length() > NOTE ? note.substring(0, NOTE) + "…" : note);
        Matcher save = SAVE.matcher(text);
        boolean resisted = save.find();
        Matcher healing = HEALING.matcher(text);
        Matcher damage = DAMAGE.matcher(text);
        Matcher area = AREA.matcher(text);
        Matcher within = WITHIN.matcher(text);
        boolean many = area.find() || text.matches("(?is).*(cada (?:outra )?criatura|todas as (?:outras )?criaturas|criaturas à escolha).*");
        Double range = within.find() ? Double.valueOf(SourceText.metres(within.group(1))) : null;
        if (resisted) {
            p.save(SpellParser.code(save.group(1).substring(0, 3)), Integer.parseInt(save.group(2)));
            Condition c = condition(text);
            if (c != null) {
                p.condition(c);
            }
        }
        if (!resisted && healing.find()) {
            p.heal(healing.group(1), healing.group(2) == null ? 0 : Integer.parseInt(healing.group(2)));
            return text.contains("alvo") || text.contains("outra criatura") ? p.one(range == null ? 1.5 : range) : p;
        }
        boolean hurts = damage.find() && (!resisted || damage.start() - save.end() < NEAR);
        if (hurts) {
            int bonus = damage.group(3) == null ? 0 : Integer.parseInt(damage.group(3)) * (damage.group(2).equals("+") ? 1 : -1);
            p.damage(damage.group(1), bonus, damage.group(4).toLowerCase());
            if (text.contains("metade")) {
                p.half();
            }
        }
        if (!resisted && !hurts) {
            return p;
        }
        double size = many && area.reset().find() ? SourceText.metres(area.group(1)) : 0;
        return many ? p.many(Math.max(size, range == null ? size == 0 ? 1000 : 0 : range)) : p.one(range == null ? 1000 : range);
    }

    /** A primeira condição citada depois do teste de resistência. */
    private static Condition condition(String text) {
        Matcher save = SAVE.matcher(text);
        String after = SourceText.plain(save.find() ? text.substring(save.start()) : text);
        Condition first = null;
        int at = Integer.MAX_VALUE;
        for (Condition c : Condition.values()) {
            String label = SourceText.plain(c.label());
            String stem = label.matches(".*[oa]$") ? label.substring(0, label.length() - 1) + "[oa]s?" : label;
            Matcher m = Pattern.compile("\\b(?:" + stem + (c == Condition.CAIDO ? "|derrubad[oa]s?|cai no chao" : "") + ")\\b").matcher(after);
            if (m.find() && m.start() < at) {
                at = m.start();
                first = c;
            }
        }
        return first;
    }

    /** Magias citadas em Conjuração e Conjuração Inata que existem no Livro do Jogador. */
    static List<String> spells(String text, Map<String, String> known) {
        int from = text.indexOf("Conjuração");
        if (from < 0) {
            return List.of();
        }
        Set<String> found = new LinkedHashSet<>();
        for (String item : text.substring(from).replaceAll("\\([^)]*\\)", " ")
                .split("[,:;.*]|\\d[°º] nível|\\d/[Dd]ia(?: cada)?|À vontade|Truques|(?:RE)?AÇÕES")) {
            String id = known.get(SourceText.slug(item));
            if (id != null) {
                found.add(id);
            }
        }
        return List.copyOf(found);
    }

    static CastingSheet casting(String text) {
        Matcher ability = CASTING.matcher(text);
        if (!ability.find()) {
            return null;
        }
        Integer[] slots = {0, 0, 0, 0, 0, 0, 0, 0, 0};
        Matcher slot = SLOTS.matcher(text);
        while (slot.find()) {
            slots[Integer.parseInt(slot.group(1)) - 1] = Integer.parseInt(slot.group(2));
        }
        Matcher level = CASTER.matcher(text);
        return new CastingSheet(List.of(slots), SpellParser.code(ability.group(1).substring(0, 3)), 0, 0,
                level.find() ? Integer.parseInt(level.group(1)) : 0);
    }
}
