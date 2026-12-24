package com.tebm.v3.compendium;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lê a tabela de armas, que na extração vem com uma célula por linha. */
final class WeaponParser {

    private static final Pattern CATEGORY = Pattern.compile("^Armas (Simples|Marciais) (Corpo-a-Corpo|à Distância)$");
    private static final Pattern PRICE = Pattern.compile("^[\\d.]+ p[cpoel]$");
    private static final Pattern DAMAGE = Pattern.compile("^(\\d+d\\d+|1) (cortante|perfurante|concussão)$");
    private static final Pattern RANGE = Pattern.compile("\\((?:distância )?([\\d,]+)/([\\d,]+)\\)");
    private static final Pattern VERSATILE = Pattern.compile("[Vv]ersátil \\((\\d+d\\d+)\\)");

    private WeaponParser() {
    }

    static List<Weapon> parse(SourceText source) {
        List<Weapon> weapons = new ArrayList<>();
        String category = null;
        for (int i = 0; i < source.lines().size(); i++) {
            Matcher c = CATEGORY.matcher(source.text(i));
            if (c.matches()) {
                category = source.text(i);
                continue;
            }
            Matcher damage = DAMAGE.matcher(source.text(i + 2));
            if (category == null || !PRICE.matcher(source.text(i + 1)).matches() || !damage.matches()) {
                continue;
            }
            String name = source.text(i);
            StringBuilder properties = new StringBuilder(source.text(i + 4));
            for (int j = i + 5; j < i + 8 && !PRICE.matcher(source.text(j + 1)).matches()
                    && !CATEGORY.matcher(source.text(j)).matches() && Character.isLowerCase(source.text(j).charAt(0)); j++) {
                properties.append(' ').append(source.text(j));
            }
            String props = properties.toString().equals("–") ? "" : properties.toString();
            String plain = SourceText.plain(props);
            boolean ranged = category.endsWith("Distância");
            Matcher range = RANGE.matcher(props);
            boolean hasRange = range.find();
            Matcher versatile = VERSATILE.matcher(props);
            weapons.add(new Weapon(SourceText.slug(name), name, category, source.text(i + 1), damage.group(1),
                    damage.group(2), source.text(i + 3), props, ranged, plain.contains("acuidade"),
                    versatile.find() ? versatile.group(1) : null,
                    ranged ? null : plain.replaceAll("\\(.*?\\)", "").contains("alcance") ? 3 : 1.5,
                    hasRange ? SourceText.metres(range.group(1)) : null,
                    hasRange ? SourceText.metres(range.group(2)) : null,
                    plain.matches(".*\\bleve\\b.*"), plain.contains("pesada"), plain.contains("duas maos"),
                    plain.contains("recarga"), 0, null, List.of()));
            i += 4;
        }
        return weapons;
    }
}
