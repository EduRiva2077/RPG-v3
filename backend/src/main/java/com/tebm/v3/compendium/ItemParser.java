package com.tebm.v3.compendium;

import com.tebm.v3.character.Armor;
import com.tebm.v3.compendium.SourceText.Line;
import com.tebm.v3.item.Item;
import com.tebm.v3.item.Item.Type;
import com.tebm.v3.item.ItemArmor;
import com.tebm.v3.token.Defenses;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Itens dos livros: armas, armaduras e as tabelas de equipamento do capítulo 5, e os itens mágicos do Guia do Mestre.
 * Só vira número o bônus que o texto dá sem condição; o resto o Mestre lê na descrição.
 */
final class ItemParser {

    private static final Pattern PRICE = Pattern.compile("^[\\d.]+ p[cpoel]$");
    private static final Pattern WEIGHT = Pattern.compile("^(–|[\\d,./]+ kg)$");
    private static final Pattern KIND = Pattern.compile("^(Anel|Arma|Armadura|Bastão|Cajado|Item maravilhoso|Pergaminho|Poção|Varinha)\\b(?: \\(([^)]*)\\))?,? .*");
    private static final Pattern RARITY = Pattern.compile("(?i)(raridade vari\\p{L}+|muito rar[oa]|incomum|comum|rar[oa]|lendári[oa]|artefato)");
    private static final Pattern PROTECTION = Pattern.compile(
            "^(?:Enquanto [^.,]{0,90}, )?[Vv]ocê recebe \\+(\\d) de bônus na CA( e (?:nos|em) tes\\p{L}+ de resistência)?(?: enquanto [^.]*)?\\.");
    private static final Pattern LUCK = Pattern.compile("recebe \\+(\\d) de bônus em testes de habilidade e testes de resistência\\.");
    private static final Pattern ABILITY = Pattern.compile("^Seu valor de (Força|Destreza|Constituição|Inteligência|Sabedoria|Carisma) é (\\d+) enquanto");
    private static final Pattern HEALS = Pattern.compile("^Quando bebe esta poção, você recupera (\\d+) pontos de vida");
    private static final Pattern DICE = Pattern.compile("^(\\d+d\\d+) \\+ (\\d+)$");
    private static final Pattern ENTRY = Pattern.compile("^\\p{Lu}[\\p{L}' -]{2,40}\\. .*");
    private static final Map<String, String> CODES = Map.of("Força", "FOR", "Destreza", "DES", "Constituição", "CON",
            "Inteligência", "INT", "Sabedoria", "SAB", "Carisma", "CAR");
    private static final List<String> BONUS_RARITY = List.of("Raro", "Muito raro", "Lendário");
    private static final List<String> SHIELD_RARITY = List.of("Incomum", "Raro", "Muito raro");

    private static final int MAX_TEXT = 5000;
    /** Na tabela de montaria, a linha só diz o tipo de sela. */
    private static final Set<String> SADDLES = Set.of("Compacta", "Exótica", "Militar", "Viagem");

    private final Map<String, Item> found = new LinkedHashMap<>();

    private ItemParser() {
    }

    static List<Item> parse(SourceText gear, SourceText magic, List<Weapon> weapons) {
        ItemParser p = new ItemParser();
        if (!gear.lines().isEmpty()) {
            p.weapons(weapons);
            p.armor(gear);
            p.table(gear);
        }
        p.magic(magic, weapons);
        return List.copyOf(p.found.values());
    }

    private void add(Item item) {
        found.putIfAbsent(item.id(), item);
    }

    private static Item plain(String id, String name, Type type, String rarity, double weight, String price, int bonus, ItemArmor armor,
                              boolean shield, String weaponId, String description, int page) {
        return new Item(id, name, type, rarity, false, weight, price, bonus, 0, 0, Map.of(), Defenses.NONE, armor, shield, weaponId, null,
                false, null, 0, description, page);
    }

    private void weapons(List<Weapon> weapons) {
        for (Weapon w : weapons) {
            add(plain("item-" + w.id(), w.name(), Type.ARMA, null, weight(w.weight()), w.price(), 0, null, false, w.id(),
                    w.dice() + " " + w.damageType() + (w.properties().isBlank() ? "" : ", " + w.properties()), 0));
        }
    }

    /** As CAs vêm de Armor; do livro, preço e peso. */
    private void armor(SourceText source) {
        for (Armor a : Armor.values()) {
            if (a.proficiency() == null) {
                continue;
            }
            int row = row(source, a.label());
            double weight = 0;
            for (int i = row + 2; row >= 0 && i < row + 9 && weight == 0; i++) {
                weight = WEIGHT.matcher(source.text(i)).matches() ? weight(source.text(i)) : 0;
            }
            String price = row < 0 ? null : source.text(row + 1);
            int page = row < 0 ? 0 : source.lines().get(row).page();
            String id = "item-" + SourceText.slug(a.label());
            add(plain(id, a.label(), Type.ARMADURA, null, weight, price, 0, ItemArmor.of(a), false, null, null, page));
            for (int bonus = 1; bonus <= 3; bonus++) {
                add(plain(id + "-mais-" + bonus, a.label() + " +" + bonus, Type.ARMADURA, BONUS_RARITY.get(bonus - 1), weight, null, bonus,
                        ItemArmor.of(a), false, null, null, 0));
            }
        }
        add(plain("item-escudo", "Escudo", Type.ESCUDO, null, 3, "10 po", 0, null, true, null, null, 0));
        for (int bonus = 1; bonus <= 3; bonus++) {
            add(plain("item-escudo-mais-" + bonus, "Escudo +" + bonus, Type.ESCUDO, SHIELD_RARITY.get(bonus - 1), 3, null, bonus, null, true,
                    null, null, 0));
        }
    }

    private static int row(SourceText source, String label) {
        for (int i = 0; i < source.lines().size(); i++) {
            if (source.text(i).equalsIgnoreCase(label) && PRICE.matcher(source.text(i + 1)).matches()) {
                return i;
            }
        }
        return -1;
    }

    /** Tabelas de equipamento: nome, custo e peso, uma célula por linha. */
    private void table(SourceText source) {
        for (int i = 1; i < source.lines().size() - 1; i++) {
            String name = source.text(i - 1);
            if (!PRICE.matcher(source.text(i)).matches() || !WEIGHT.matcher(source.text(i + 1)).matches() || !name.matches("\\p{Lu}.{1,60}")) {
                continue;
            }
            name = SADDLES.contains(name) ? "Sela " + (name.equals("Viagem") ? "de viagem" : name.toLowerCase()) : name;
            String id = "item-" + SourceText.slug(name);
            boolean potion = name.equals("Poção de cura");
            add(new Item(id, name, potion ? Type.POCAO : Type.EQUIPAMENTO, potion ? "Comum" : null, false, weight(source.text(i + 1)),
                    source.text(i), 0, 0, 0, Map.of(), Defenses.NONE, null, false, null, null, potion, potion ? "2d4" : null, potion ? 2 : 0,
                    describe(source, i, name.replaceAll(" \\(.*", "")), source.lines().get(i).page()));
        }
    }

    /** "Algemas. Essas algemas…", nas páginas depois da tabela. */
    private static String describe(SourceText source, int from, String name) {
        for (int i = from; i < source.lines().size(); i++) {
            String line = source.text(i);
            if (line.regionMatches(true, 0, name + ". ", 0, name.length() + 2)) {
                List<Line> body = new ArrayList<>(List.of(new Line(line.substring(name.length() + 2), 0)));
                for (int j = i + 1; j < Math.min(i + 30, source.lines().size()) && !ENTRY.matcher(source.text(j)).matches()
                        && !title(source.text(j)); j++) {
                    body.add(source.lines().get(j));
                }
                return SourceText.flat(body);
            }
        }
        return null;
    }

    private static boolean title(String line) {
        return line.length() > 3 && line.equals(line.toUpperCase()) && line.matches(".*\\p{Lu}{3}.*");
    }

    private static boolean starts(SourceText source, int i) {
        return title(source.text(i)) && KIND.matcher(source.text(i + 1) + " ").matches()
                && RARITY.matcher(source.text(i + 1) + " " + source.text(i + 2)).find();
    }

    private void magic(SourceText source, List<Weapon> weapons) {
        int size = source.lines().size();
        for (int i = 0; i < size; i++) {
            if (!starts(source, i)) {
                continue;
            }
            StringBuilder header = new StringBuilder(source.text(i + 1));
            int body = i + 2;
            while (body < i + 6 && (open(header) || !RARITY.matcher(header).find() || source.text(body).matches("[\\p{Ll}(].*"))) {
                header.append(' ').append(source.text(body++));
            }
            int end = body;
            while (end < size && !starts(source, end)) {
                end++;
            }
            boolean split = source.text(i - 1).matches("\\p{Lu}[\\p{Lu} ]+ (?:E|OU|D[AEO]S?)"); // título em duas linhas
            String name = SourceText.titleCase((split ? source.text(i - 1) + " " : "") + source.text(i));
            if (!name.contains("+1, +2")) {
                read(name, header.toString(), source.lines().subList(body, end), source.lines().get(i).page(), weapons);
            }
            i = end - 1;
        }
    }

    private static boolean open(CharSequence s) {
        return s.chars().filter(c -> c == '(').count() > s.chars().filter(c -> c == ')').count();
    }

    private void read(String name, String header, List<Line> body, int page, List<Weapon> weapons) {
        Matcher kind = KIND.matcher(header + " ");
        Matcher rarity = RARITY.matcher(header);
        if (!kind.matches() || !rarity.find()) {
            return;
        }
        String base = kind.group(2) == null ? "" : kind.group(2);
        boolean shield = base.contains("escudo");
        Type type = shield ? Type.ESCUDO : type(kind.group(1));
        Armor armor = type != Type.ARMADURA ? null : Arrays.stream(Armor.values())
                .filter(a -> a.proficiency() != null && a.label().equalsIgnoreCase(base)).findFirst().orElse(null);
        String weapon = type != Type.ARMA ? null : weapons.stream().filter(w -> w.name().equalsIgnoreCase(base)).map(Weapon::id).findFirst()
                .orElse(null);
        String text = SourceText.flat(body);
        Matcher protection = PROTECTION.matcher(text);
        boolean protects = protection.find();
        Matcher luck = LUCK.matcher(text);
        Matcher ability = ABILITY.matcher(text);
        Matcher heals = HEALS.matcher(text);
        int bonus = protects ? Integer.parseInt(protection.group(1)) : 0;
        int saves = protects && protection.group(2) != null ? bonus : luck.find() ? Integer.parseInt(luck.group(1)) : 0;
        String rank = rarity.group(1).substring(0, 1).toUpperCase() + rarity.group(1).substring(1).toLowerCase();
        String id = "item-" + SourceText.slug(name);
        String description = SourceText.paragraphs(body);
        if (description.length() > MAX_TEXT) {
            description = description.substring(0, MAX_TEXT).strip() + "…";
        }
        Item item = new Item(id, name, type, rank, header.contains("sintoniza"), type == Type.POCAO ? 0.25 : 0, null, bonus, saves, 0,
                ability.find() ? Map.of(CODES.get(ability.group(1)), Integer.parseInt(ability.group(2))) : Map.of(), Defenses.NONE,
                armor == null ? null : ItemArmor.of(armor), shield, weapon, null,
                type == Type.POCAO || type == Type.PERGAMINHO, null, heals.find() ? Integer.parseInt(heals.group(1)) : 0, description, page);
        if (!variants(item, body)) {
            found.put(id, item);
        }
    }

    /** Poção de Cura e Cinturão de Força do Gigante trazem uma tabela com um item por linha. */
    private boolean variants(Item item, List<Line> body) {
        boolean any = false;
        for (int i = 0; i + 2 < body.size(); i++) {
            String name = body.get(i).text();
            String second = body.get(i + 1).text();
            String third = body.get(i + 2).text();
            Matcher dice = DICE.matcher(third);
            if (item.id().equals("item-pocao-de-cura") && dice.matches()) {
                any = true;
                String own = "Poção de " + name.toLowerCase();
                String id = "item-" + SourceText.slug(own);
                Item table = found.get(id);
                found.put(id, new Item(id, own, Type.POCAO, second, false, 0.25, table == null ? null : table.price(), 0, 0, 0, Map.of(),
                        Defenses.NONE, null, false, null, null, true, dice.group(1), Integer.parseInt(dice.group(2)), item.description(), item.page()));
            } else if (name.startsWith("Gigante ") && second.matches("2\\d") && item.id().startsWith("item-cinturao")) {
                any = true;
                String own = "Cinturão de Força do " + name;
                String id = "item-" + SourceText.slug(own);
                found.put(id, new Item(id, own, item.type(), third, true, 0, null, 0, 0, 0, Map.of("FOR", Integer.parseInt(second)), Defenses.NONE,
                        null, false, null, null, false, null, 0, item.description(), item.page()));
            }
        }
        return any;
    }

    private static Type type(String word) {
        return switch (word) {
            case "Anel" -> Type.ANEL;
            case "Arma" -> Type.ARMA;
            case "Armadura" -> Type.ARMADURA;
            case "Bastão" -> Type.BASTAO;
            case "Cajado" -> Type.CAJADO;
            case "Varinha" -> Type.VARINHA;
            case "Poção" -> Type.POCAO;
            case "Pergaminho" -> Type.PERGAMINHO;
            default -> Type.MARAVILHOSO;
        };
    }

    private static double weight(String cell) {
        String number = cell == null ? "" : cell.replace(" kg", "");
        if (number.matches("\\d+/\\d+")) {
            String[] parts = number.split("/");
            return Double.parseDouble(parts[0]) / Double.parseDouble(parts[1]);
        }
        return number.matches("[\\d.,]+") ? SourceText.metres(number) : 0;
    }
}
