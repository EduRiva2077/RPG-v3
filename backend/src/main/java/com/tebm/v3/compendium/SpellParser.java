package com.tebm.v3.compendium;

import com.tebm.v3.compendium.SourceText.Line;
import com.tebm.v3.compendium.Spell.Shape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class SpellParser {

    private static final int I = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern LEVEL = Pattern.compile("^(?:(\\d)[°º] ?n[íi]vel de|(?-i:Truque) de) ([\\p{L}]+)(.*)$", I);
    private static final String N = "(\\d+(?:,\\d+)?)";
    private static final Pattern RANGE = Pattern.compile("^" + N + " (metro|quil[ôo]metro)", I);
    private static final Pattern SHAPE =
            Pattern.compile("(esfera|cone|cubo|linha|cilindro)[^.]{0,60}?" + N + "[ -]metros?(?: de (raio))?", I);
    private static final Pattern RADIUS = Pattern.compile(N + " metros de raio|raio de " + N + " metros", I);
    private static final Pattern SAVE = Pattern.compile(
            "(?:teste[s]? de resistência|resistência) de (Força|Destreza|Constituição|Inteligência|Sabedoria|Carisma)", I);
    private static final Pattern ATTACK =
            Pattern.compile("(?:faça|realize|realizar|fazer|faz)[^.]{0,30}ataques?[^.]{0,30}(?:com|de) magia", I);
    private static final Pattern DAMAGE = Pattern.compile(
            "(\\d+d\\d+)(?: ?\\+ ?(\\d+))?(?: pontos)? de dano(?: (?:de )?(ácido|fogo|frio|gélido|elétrico|trovejante|"
                    + "radiante|necrótico|psíquico|veneno|venenoso|energia|força|energético|cortante|perfurante|"
                    + "contundente|concussão|concussivo))?", I);
    private static final Pattern HEAL = Pattern.compile("recupera[^.]{0,60}?(\\d+d\\d+)", I);
    private static final Pattern SCALING = Pattern.compile("aument\\w* em (\\d+d\\d+)", I);
    private static final Pattern CLASS_LIST = Pattern.compile("^MAGIAS DE (\\p{Lu}+)$");
    private static final Pattern LISTED = Pattern.compile("^(.+?) \\(\\p{L}+(?:, ritual)?\\)?$");

    private SpellParser() {
    }

    static List<Spell> parse(SourceText source) {
        List<Line> lines = source.lines();
        List<Integer> starts = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            if (LEVEL.matcher(source.text(i)).matches() && follows(source, i)) {
                starts.add(i - 1);
            }
        }
        if (starts.isEmpty()) {
            return List.of();
        }
        Map<String, TreeSet<String>> classes = classLists(lines.subList(0, starts.getFirst()));
        List<Spell> spells = new ArrayList<>();
        for (int s = 0; s < starts.size(); s++) {
            int from = starts.get(s);
            int to = s + 1 < starts.size() ? starts.get(s + 1) : lines.size();
            spells.add(spell(source, from, to, classes));
        }
        return spells;
    }

    private static boolean follows(SourceText source, int i) {
        return source.text(i + 1).startsWith("Tempo de Conjuração")
                || source.text(i + 2).startsWith("Tempo de Conjuração");
    }

    private static Spell spell(SourceText source, int from, int to, Map<String, TreeSet<String>> classes) {
        String name = SourceText.titleCase(source.text(from).replaceAll("\\s*\\(.*\\)$", ""));
        Matcher level = LEVEL.matcher(source.text(from + 1));
        level.matches();
        // Cabeçalho em campos; um campo pode ocupar mais de uma linha.
        String[] labels = {"Tempo de Conjuração:", "Alcance:", "Componentes:", "Duração:"};
        String[] fields = {"", "", "", ""};
        int field = -1;
        int i = from + 2;
        for (; i < to; i++) {
            String t = source.text(i);
            int found = -1;
            for (int f = 0; f < labels.length; f++) {
                if (t.startsWith(labels[f])) {
                    found = f;
                }
            }
            if (found >= 0) {
                field = found;
                fields[field] = t.substring(labels[found].length()).strip();
            } else if (field == 3 || field < 0) {
                if (field == 3 && fields[3].endsWith("até")) {
                    fields[3] += " " + t;
                    i++;
                }
                break;
            } else {
                fields[field] += " " + t;
            }
        }
        List<Line> body = source.lines().subList(Math.min(i, to), to);
        String text = SourceText.flat(body);
        int higher = text.indexOf("Em Níveis Superiores");
        String main = higher > 0 ? text.substring(0, higher) : text;
        int spellLevel = level.group(1) == null ? 0 : Integer.parseInt(level.group(1));

        Matcher range = RANGE.matcher(fields[1]);
        Double rangeM = null;
        if (range.find()) {
            rangeM = SourceText.metres(range.group(1)) * (range.group(2).toLowerCase().startsWith("q") ? 1000 : 1);
        } else if (fields[1].startsWith("Toque")) {
            rangeM = 1.5;
        } else if (fields[1].startsWith("Pessoal")) {
            rangeM = 0d;
        }

        Shape shape = null;
        Double size = null;
        for (String where : List.of(fields[1], main)) {
            Matcher m = SHAPE.matcher(where);
            Matcher r = RADIUS.matcher(where);
            if (m.find()) {
                shape = switch (SourceText.plain(m.group(1))) {
                    case "cone" -> Shape.CONE;
                    case "cubo" -> Shape.CUBE;
                    case "linha" -> Shape.LINE;
                    case "cilindro" -> Shape.CYLINDER;
                    default -> Shape.SPHERE;
                };
                size = SourceText.metres(m.group(2));
                if (shape == Shape.CYLINDER && r.find(m.start())) {
                    size = SourceText.metres(r.group(1) != null ? r.group(1) : r.group(2));
                }
                break;
            }
            if (r.find()) {
                shape = Shape.SPHERE;
                size = SourceText.metres(r.group(1) != null ? r.group(1) : r.group(2));
                break;
            }
        }

        Matcher save = SAVE.matcher(main);
        String saveAbility = save.find() ? code(save.group(1)) : null;
        Matcher heal = HEAL.matcher(main);
        Matcher damage = DAMAGE.matcher(main);
        boolean hasDamage = damage.find();
        boolean healing = heal.find() && (!hasDamage || heal.start() < damage.start());
        String dice = healing ? heal.group(1) : hasDamage ? damage.group(1) : null;
        String plainMain = SourceText.plain(main);
        boolean addsModifier = healing && plainMain.contains("modificador d");
        Matcher scaling = SCALING.matcher(text);
        String id = SourceText.slug(name);
        return new Spell(id, name, spellLevel, level.group(2).toLowerCase(),
                level.group(3).toLowerCase().contains("ritual"), fields[0], fields[1], rangeM, fields[2], fields[3],
                SourceText.plain(fields[3]).startsWith("concentra"),
                List.copyOf(classes.getOrDefault(id, new TreeSet<>())),
                shape, size, saveAbility, plainMain.contains("metade d"), ATTACK.matcher(main).find(),
                dice, healing, addsModifier,
                !healing && hasDamage && damage.group(2) != null ? Integer.parseInt(damage.group(2)) : 0,
                !healing && hasDamage ? damage.group(3) : null,
                dice != null && scaling.find() ? scaling.group(1) : null,
                SourceText.paragraphs(body), source.lines().get(from).page());
    }

    private static Map<String, TreeSet<String>> classLists(List<Line> lines) {
        Map<String, TreeSet<String>> classes = new HashMap<>();
        String current = null;
        for (Line line : lines) {
            Matcher header = CLASS_LIST.matcher(line.text());
            Matcher listed = LISTED.matcher(line.text());
            if (header.matches()) {
                current = SourceText.titleCase(header.group(1));
            } else if (current != null && listed.matches()) {
                classes.computeIfAbsent(SourceText.slug(listed.group(1)), k -> new TreeSet<>()).add(current);
            } else if (current != null) {
                // "Nome longo" em uma linha e "(escola)" na seguinte
                classes.computeIfAbsent(SourceText.slug(line.text()), k -> new TreeSet<>()).add(current);
            }
        }
        return classes;
    }

    static String code(String ability) {
        return SourceText.plain(ability).substring(0, 3).toUpperCase();
    }
}
