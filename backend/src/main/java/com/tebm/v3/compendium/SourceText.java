package com.tebm.v3.compendium;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Um arquivo de docs/rules como linhas que sabem de que página do PDF vieram. */
record SourceText(List<Line> lines) {

    record Line(String text, int page) {
    }

    private static final Pattern FOOTER = Pattern.compile("\\d{1,3}");
    private static final Pattern PAGE = Pattern.compile("^## (?:Fonte - )?PDF p\\. (\\d+)$");

    static SourceText of(String markdown) {
        List<Line> lines = new ArrayList<>();
        int page = 0;
        boolean pageStart = false;
        for (String raw : markdown.split("\\R")) {
            String text = raw.replace('\u00a0', ' ').replace('\uf0b7', '•')
                    .replace('―', '“').replace('‖', '”').replace('‗', '‘').strip();
            Matcher m = PAGE.matcher(text);
            if (m.matches()) {
                page = Integer.parseInt(m.group(1));
                pageStart = true;
            } else if (pageStart && FOOTER.matcher(text).matches()) {
                pageStart = false; // número impresso no rodapé
            } else if (page > 0 && !text.isEmpty() && !text.equals("---")) {
                pageStart = false;
                lines.add(new Line(text, page));
            }
        }
        return new SourceText(lines);
    }

    String text(int i) {
        return i >= 0 && i < lines.size() ? lines.get(i).text() : "";
    }

    /** Remonta parágrafos: linhas cheias continuam na próxima; linhas curtas são tabela ou fim de parágrafo. */
    static String paragraphs(List<Line> lines) {
        StringBuilder out = new StringBuilder();
        for (Line line : lines) {
            String t = line.text();
            boolean bullet = t.startsWith("•");
            if (!out.isEmpty() && out.charAt(out.length() - 1) != '\n') {
                out.append(bullet ? '\n' : ' ');
            }
            out.append(t);
            if (t.length() < 38 && !t.equals("•")) { // o marcador vem sozinho em uma linha
                out.append('\n');
            }
        }
        return out.toString().strip();
    }

    static String flat(List<Line> lines) {
        StringBuilder out = new StringBuilder();
        for (Line line : lines) {
            out.append(line.text()).append(' ');
        }
        return out.toString().replaceAll("\\s+", " ").strip();
    }

    static String plain(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    static String slug(String s) {
        return plain(s).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }

    /** TÍTULOS do livro viram "Título do Livro". */
    static String titleCase(String s) {
        StringBuilder out = new StringBuilder();
        for (String word : s.toLowerCase(Locale.ROOT).split(" ")) {
            if (!out.isEmpty()) {
                out.append(' ');
            }
            boolean small = !out.isEmpty() && word.matches("d[aeo]s?|e|a|o|as|os|em|n[ao]s?|com|contra|por|para|ou|à|às|ao");
            int i = word.startsWith("(") ? 1 : 0;
            out.append(small || word.length() <= i ? word
                    : word.substring(0, i) + Character.toUpperCase(word.charAt(i)) + word.substring(i + 1));
        }
        return out.toString();
    }

    static double metres(String number) {
        return Double.parseDouble(number.replace(".", "").replace(',', '.'));
    }
}
