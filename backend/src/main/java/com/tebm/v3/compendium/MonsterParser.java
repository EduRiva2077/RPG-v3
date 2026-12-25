package com.tebm.v3.compendium;

import java.util.stream.Collectors;
import java.util.Set;
import java.util.HashSet;
import com.tebm.v3.token.Condition;
import com.tebm.v3.token.Defenses;
import com.tebm.v3.compendium.SourceText.Line;
import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.Attack;
import com.tebm.v3.token.CreatureSize;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Só devolve blocos completos; o que a extração em colunas embaralhou fica para o Mestre digitar. */
final class MonsterParser {

    private static final Pattern TYPE = Pattern.compile(
            "^\\p{Lu}[\\p{L}-]+(?: \\p{L}+)* ((?i:Miúd|Pequen|Médi|Grande|Enorme|Imens))[oa]?s?\\b[^.:]*,[^.:]*$");
    private static final Pattern NAME = Pattern.compile("^\\p{Lu}[\\p{Lu} ,'’()/–-]{2,60}$");
    /** "ELFOS: DROW" abre um texto de ambientação, não um bloco. */
    private static final Pattern CHAPTER = Pattern.compile("^\\p{Lu}{3,}[\\p{Lu} ]*: ?[\\p{Lu} -]{3,}$");
    private static final String SECTIONS = "A[ÇC][ÕO]ES.*|REA[ÇC].*|TAMANHO|TIPO|A[ÇC][ÕO]ES LEND.*|FOR|DES|CO[NM]|INT|SAB|CAR";
    private static final Pattern AC = Pattern.compile("Classe de Armadura:? (\\d+)");
    private static final Pattern HP = Pattern.compile("Pontos de Vida:? (\\d+)");
    private static final Pattern SPEED = Pattern.compile("Deslocamento:? ([\\d,]+) ?m");
    private static final Pattern SCORE = Pattern.compile("(\\d{1,2}) ?\\([+–−-]? ?\\d*\\)");
    private static final Pattern CHALLENGE = Pattern.compile("Nível de Desafio:? ([\\d/]+)(?: \\(([\\d.]+) XP\\))?");
    private static final Pattern SAVES = Pattern.compile("Testes de Resistência:? ((?:\\p{L}{3} ?\\+\\d+,? ?)+)");
    private static final Pattern ATTACK = Pattern.compile(
            "(\\p{Lu}[\\p{L} '’()/-]{2,45}?)(?: \\([^)]*\\))?\\. Ataque ([^:.]{5,60}): ?\\+(\\d+) (?:para|de)[^,]*,"
                    + "(.{0,160}?)Acerto: ?(.{0,220})");
    private static final Pattern REACH = Pattern.compile("alcance (?:de )?([\\d,]+) ?m");
    private static final Pattern DISTANCE = Pattern.compile("(?:distância (?:de )?|ou (?=\\d+/))([\\d,]+)(?: ?m)?(?: ?/ ?([\\d,]+))? ?m");
    private static final Pattern DAMAGE = Pattern.compile(
            "\\d+ \\((\\d+d\\d+)(?: ?([+–−-]) ?(\\d+))?\\)(?: pontos)? de dano (?:de )?(\\p{L}+)");

    private static final Pattern CONDITION_IMMUNITY = Pattern.compile(
            "(?i)Imunidades? a Condiç(?:ão|ões):?(.{0,200}?)(?=Sentidos|Idiomas|Nível de Desafio|$)");
    private static final Pattern FLAT = Pattern.compile("^(\\d+) de dano (?:de )?(\\p{L}+)");

    private MonsterParser() {
    }

    /** Onde o bloco começa, a linha da CA e onde ele acaba. */
    private record Block(String name, int from, int armor, int to) {
    }

    /**
     * Todo bloco tem uma linha "Classe de Armadura N". O nome é o título mais próximo acima dela e o bloco vai até o
     * próximo título que não seja uma seção: a extração em colunas às vezes põe as ações antes dos atributos.
     */
    static List<Monster> parse(SourceText source, List<Spell> spells) {
        Map<String, String> spellIds = new HashMap<>();
        spells.forEach(s -> spellIds.putIfAbsent(SourceText.slug(s.name()), s.id()));
        List<Block> blocks = new ArrayList<>();
        for (int i = 1; i < source.lines().size(); i++) {
            if (!AC.matcher(source.text(i)).lookingAt()) {
                continue;
            }
            int title = i - 1;
            while (title > 0 && i - title < 170 && !isTitle(source.text(title))) {
                title--;
            }
            int end = i + 1;
            while (end < source.lines().size() && end - i < 170 && !isTitle(source.text(end)) && !CHAPTER.matcher(source.text(end)).matches()) {
                end++;
            }
            if (isTitle(source.text(title))) {
                blocks.add(new Block(SourceText.titleCase(source.text(title)), title + 1, i, end));
            }
        }
        Map<String, Monster> monsters = new LinkedHashMap<>();
        for (Block b : blocks) {
            monster(source, b, spellIds).ifPresent(m -> monsters.putIfAbsent(m.id(), m));
        }
        return monsters.values().stream().sorted((a, b) -> SourceText.plain(a.name()).compareTo(SourceText.plain(b.name())))
                .toList();
    }

    private static boolean isTitle(String line) {
        return NAME.matcher(line).matches() && !line.matches(SECTIONS);
    }

    private static Optional<Monster> monster(SourceText source, Block b, Map<String, String> spellIds) {
        String name = b.name();
        List<Line> block = new ArrayList<>(source.lines().subList(b.armor(), b.to()));
        List<Line> before = source.lines().subList(b.from(), b.armor());
        String type = Stream.concat(before.reversed().stream(), block.stream()).map(Line::text)
                .filter(t -> t.length() < 110 && TYPE.matcher(t).matches()).findFirst().orElse(null);
        if (type == null) {
            return Optional.empty();
        }
        block.addAll(before.stream().filter(l -> !l.text().equals(type)).toList());
        block.removeIf(l -> l.text().equals(type));
        String text = SourceText.flat(block);
        Matcher ac = AC.matcher(text);
        if (!ac.find()) {
            return Optional.empty();
        }
        String stats = text;
        Matcher hp = HP.matcher(stats);
        Matcher speed = SPEED.matcher(stats);
        Matcher score = SCORE.matcher(stats);
        if (!hp.find() || !speed.find() || !score.find(speed.end())) {
            return Optional.empty();
        }
        int[] scores = new int[6];
        for (int i = 0; i < 6; i++) {
            scores[i] = Integer.parseInt(score.group(1));
            if (scores[i] < 1 || scores[i] > 30 || (i < 5 && !score.find())) {
                return Optional.empty();
            }
        }
        Matcher cr = CHALLENGE.matcher(stats);
        boolean rated = cr.find();
        String challenge = rated ? cr.group(1) : null;
        int experience = rated && cr.group(2) != null ? Integer.parseInt(cr.group(2).replace(".", "")) : 0;
        Map<String, Integer> saves = new LinkedHashMap<>();
        Matcher save = SAVES.matcher(stats);
        if (save.find()) {
            Matcher each = Pattern.compile("(\\p{L}{3}) ?\\+(\\d+)").matcher(save.group(1));
            while (each.find()) {
                saves.put(SpellParser.code(each.group(1)), Integer.parseInt(each.group(2)));
            }
        }
        Matcher size = TYPE.matcher(type);
        size.matches();
        int cut = stats.indexOf("Deslocamento");
        int scoresAt = stats.indexOf(" FOR", cut);
        String details = SourceText.paragraphs(block);
        return Optional.of(new Monster(SourceText.slug(name), name, type, size(size.group(1)),
                Integer.parseInt(ac.group(1)), Integer.parseInt(hp.group(1)), SourceText.metres(speed.group(1)),
                scoresAt > cut ? stats.substring(cut + 12, scoresAt).strip() : speed.group(1) + " m",
                new AbilityScores(scores[0], scores[1], scores[2], scores[3], scores[4], scores[5]),
                challenge, experience, proficiency(challenge), saves, attacks(text), defenses(stats, text),
                MonsterPowers.of(block), MonsterPowers.spells(text, spellIds), MonsterPowers.casting(text),
                details.length() > 3900 ? details.substring(0, 3900) + "…" : details, block.getFirst().page()));
    }

    /** "Resistência a Dano fogo; cortante de armas não-mágicas": a ressalva só alcança os tipos físicos. */
    private static Defenses defenses(String stats, String text) {
        String block = stats;
        Set<String> conditions = new HashSet<>();
        Matcher immune = CONDITION_IMMUNITY.matcher(block);
        if (immune.find()) {
            String list = SourceText.plain(immune.group(1));
            for (Condition c : Condition.values()) {
                if (list.contains(SourceText.plain(c.label()))) {
                    conditions.add(c.name());
                }
            }
            if (list.contains("exaust")) {
                conditions.add(Defenses.EXHAUSTION);
            }
        }
        String all = damage(block, "Resistências?") + damage(block, "Imunidades?") + damage(block, "Vulnerabilidades?");
        return new Defenses(types(damage(block, "Resistências?")), types(damage(block, "Imunidades?")),
                types(damage(block, "Vulnerabilidades?")), SourceText.plain(all).matches(".*nao[- ]?magic.*"),
                text.contains("Resistência à Magia."), conditions);
    }

    private static String damage(String block, String kind) {
        Matcher m = Pattern.compile(kind + "(?i) (?:a|à) (?:Danos?|" + String.join("|", Defenses.TYPES) + ")\\b:?(.{0,200}?)"
                + "(?=(?:Resistências?|Imunidades?|Vulnerabilidades?) (?:a|à)|Sentidos|Idiomas|Nível de Desafio|$)").matcher(block);
        return m.find() ? m.group() : "";
    }

    private static Set<String> types(String list) {
        return Defenses.TYPES.stream().filter(t -> list.toLowerCase().contains(t)).collect(Collectors.toSet());
    }

    private static List<Attack> attacks(String text) {
        List<Attack> attacks = new ArrayList<>();
        Matcher m = ATTACK.matcher(text);
        int at = 0;
        while (m.find(at)) {
            at = m.end(4);
            String name = m.group(1).strip().replaceFirst("^XP\\) ", "")
                    .replaceFirst("^.*(?:AÇÕES|REAÇÕES|LENDÁRIAS) ", "");
            if (name.matches("\\p{Lu}{3,} .*")) {
                break; // título de outra criatura: daqui em diante o texto é dela
            }
            String hit = m.group(5);
            int nextAttack = hit.indexOf(". Ataque ");
            Matcher damage = DAMAGE.matcher(nextAttack > 0 ? hit.substring(0, nextAttack) : hit);
            StringBuilder dice = new StringBuilder();
            StringBuilder type = new StringBuilder();
            int bonus = 0;
            int end = -1;
            while (damage.find()) {
                String between = end < 0 ? "" : hit.substring(end, damage.start());
                if (end >= 0 && !between.matches("(?:,)? (?:mais|e) ")) {
                    break; // "ou 8 (1d10+3) se usada com duas mãos", dano de salvaguarda etc.
                }
                dice.append(dice.isEmpty() ? "" : " + ").append(damage.group(1));
                type.append(type.isEmpty() ? "" : " + ").append(damage.group(4));
                if (damage.group(3) != null) {
                    bonus += Integer.parseInt(damage.group(3)) * (damage.group(2).equals("+") ? 1 : -1);
                }
                end = damage.end();
            }
            Matcher flat = FLAT.matcher(hit);
            if (dice.isEmpty() && flat.find()) {
                bonus = Integer.parseInt(flat.group(1));
                type.append(flat.group(2));
            }
            Matcher reach = REACH.matcher(m.group(4));
            Matcher distance = DISTANCE.matcher(m.group(4));
            Double reachM = reach.find() ? SourceText.metres(reach.group(1)) : null;
            Double rangeM = null;
            Double longM = null;
            if (distance.find()) {
                rangeM = SourceText.metres(distance.group(1));
                longM = distance.group(2) == null ? rangeM : Double.valueOf(SourceText.metres(distance.group(2)));
            }
            if (reachM == null && rangeM == null) {
                reachM = 1.5;
            }
            attacks.add(new Attack(name, reachM, rangeM, longM, Integer.parseInt(m.group(3)),
                    dice.isEmpty() ? null : dice.toString(), bonus, type.isEmpty() ? null : type.toString()));
        }
        return attacks;
    }

    static int proficiency(String challenge) {
        int cr = challenge == null || challenge.contains("/") ? 0 : Integer.parseInt(challenge);
        return 2 + Math.max(0, cr - 1) / 4;
    }

    private static CreatureSize size(String stem) {
        return switch (Character.toUpperCase(stem.charAt(0)) + stem.substring(1).toLowerCase()) {
            case "Miúd" -> CreatureSize.TINY;
            case "Pequen" -> CreatureSize.SMALL;
            case "Grande" -> CreatureSize.LARGE;
            case "Enorme" -> CreatureSize.HUGE;
            case "Imens" -> CreatureSize.GARGANTUAN;
            default -> CreatureSize.MEDIUM;
        };
    }
}
