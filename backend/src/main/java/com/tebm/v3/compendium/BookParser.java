package com.tebm.v3.compendium;

import com.tebm.v3.compendium.SourceText.Line;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Divide um livro em capítulos e seções pelos títulos em maiúsculas. */
final class BookParser {

    private static final Pattern HEADING = Pattern.compile("^\\p{Lu}[\\p{Lu}0-9 ,'’–:/°()-]{3,}$");
    private static final Pattern CHAPTER = Pattern.compile("^(CAPÍTULO \\d+|APÊNDICE \\p{Lu}):.*");
    private static final Pattern SMALL_HEADING_PAGE = Pattern.compile("^PARTE \\d+$");

    private BookParser() {
    }

    static List<Section> parse(String source, SourceText text, int firstPage) {
        List<Section> sections = new ArrayList<>();
        List<Line> body = new ArrayList<>();
        String chapter = "Introdução";
        String title = "Introdução";
        int page = firstPage;
        List<Line> lines = text.lines();
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            if (line.page() < firstPage || SMALL_HEADING_PAGE.matcher(line.text()).matches()) {
                continue;
            }
            if (!HEADING.matcher(line.text()).matches()) {
                body.add(line);
                continue;
            }
            if (!body.isEmpty()) {
                add(sections, source, chapter, title, body, page);
                body = new ArrayList<>();
                title = "";
            } else if (!CHAPTER.matcher(line.text()).matches() && i > 0
                    && !CHAPTER.matcher(lines.get(i - 1).text()).matches() && !title.isEmpty()) {
                // Título quebrado em duas linhas
                title = title + " " + SourceText.titleCase(line.text()).toLowerCase();
                continue;
            }
            title = SourceText.titleCase(line.text());
            page = line.page();
            if (CHAPTER.matcher(line.text()).matches()) {
                chapter = title;
            }
        }
        add(sections, source, chapter, title, body, page);
        return sections;
    }

    private static void add(List<Section> sections, String source, String chapter, String title, List<Line> body, int page) {
        if (!body.isEmpty()) {
            sections.add(new Section(SourceText.slug(source) + "-" + sections.size(), source, chapter,
                    title.isBlank() ? chapter : title, SourceText.paragraphs(body), page));
        }
    }
}
