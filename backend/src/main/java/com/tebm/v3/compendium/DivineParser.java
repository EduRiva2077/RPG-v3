package com.tebm.v3.compendium;

import com.tebm.v3.character.CharacterClass;
import com.tebm.v3.compendium.SourceText.Line;
import com.tebm.v3.divine.DivineTalent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Talentos do suplemento Deuses e Divindades. O livro não marca títulos, então eles são reconhecidos pelo nome. */
final class DivineParser {

    private static final int FIRST_PAGE = 14;
    private static final int LAST_PAGE = 23;
    private static final Set<String> TITLES = Stream.of("Alterar Realidade", "Alterar Forma", "Arquétipo Divino", "Ataque Aniquilador",
            "Ataque da Ruína", "Arquearia Divina", "Avatar", "Bárbaro Divino", "Bardo Divino", "Bruxo Divino", "Chamado das Criaturas",
            "Clarividência", "Clérigo Divino", "Comandar Plantas", "Concentração Cósmica", "Controlar Criaturas", "Criação Divina",
            "Druida Divino", "Feiticeiro Divino", "Ladino Divino", "Guerreiro Divino", "Mago Divino", "Manipulação Arcana", "Monge Divino",
            "Necro Aura", "Paladino Divino", "Patrulheiro Divino", "Pacto Transcendental", "Poderio Divino", "Recuperação Divina",
            "Resistência Divina", "Sentidos de batalha", "Transcender a Matéria", "Transcender a Neutralidade", "Transcender o Bem",
            "Transcender o Mal", "Zéfiro da Criação").map(SourceText::slug).collect(Collectors.toUnmodifiableSet());
    private static final Pattern REQUIREMENT = Pattern.compile("(?is)^\\s*Pré-requisitos: (.*?)\\.\\s*(.*)$");
    private static final Pattern RANK = Pattern.compile("(?i)(?:Posto Divino|PD) (\\d+)");
    private static final Pattern SCORE = Pattern.compile(
            "((?:(?:Força|Destreza|Constituição|Inteligência|Sabedoria|Carisma)(?:, | ou )?)+) (\\d{2})");

    private DivineParser() {
    }

    static List<DivineTalent> parse(SourceText source) {
        List<DivineTalent> talents = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String name = null;
        int page = 0;
        List<Line> body = new ArrayList<>();
        for (Line line : source.lines()) {
            if (line.page() < FIRST_PAGE || line.page() > LAST_PAGE || line.text().matches("Talentos Divinos|\\d{1,2}")) {
                continue;
            }
            String title = line.text().replaceAll("\\s+", " ");
            // Um título repetido é o de uma tabela dentro do próprio talento.
            if (Character.isUpperCase(title.charAt(0)) && TITLES.contains(SourceText.slug(title)) && !title.endsWith(".")
                    && seen.add(SourceText.slug(title))) {
                add(talents, name, body, page);
                name = title;
                page = line.page();
                body = new ArrayList<>();
            } else if (name != null) {
                body.add(line);
            }
        }
        add(talents, name, body, page);
        return List.copyOf(talents);
    }

    /** Título curto depois de frase terminada; só para citar o trecho no Oráculo. */
    static List<Section> sections(SourceText source, List<DivineTalent> talents) {
        List<Section> found = new ArrayList<>();
        String title = null;
        int page = 0;
        String last = ".";
        List<Line> body = new ArrayList<>();
        for (Line line : source.lines()) {
            String t = line.text();
            boolean ended = last.matches("(?s).*[.!?”]");
            last = t;
            if (line.page() < 2 || (line.page() >= FIRST_PAGE && line.page() <= LAST_PAGE)) {
                continue;
            }
            if (ended && t.matches("\\p{Lu}[\\p{L} -]{4,40}") && !t.equals(title)) {
                section(found, title, body, page);
                title = t;
                page = line.page();
                body = new ArrayList<>();
            } else {
                body.add(line);
            }
        }
        section(found, title, body, page);
        for (DivineTalent x : talents) {
            found.add(new Section("divino-" + x.id(), Compendium.DIVINE, "Talentos Divinos", x.name(),
                    (x.requirement() == null ? "" : "Pré-requisitos: " + x.requirement() + ".\n") + x.text(), x.page()));
        }
        return List.copyOf(found);
    }

    private static void section(List<Section> found, String title, List<Line> body, int page) {
        if (title != null && !body.isEmpty()) {
            found.add(new Section("divino-" + found.size(), Compendium.DIVINE, "Características Divinas", title,
                    SourceText.paragraphs(body), page));
        }
    }

    private static void add(List<DivineTalent> talents, String name, List<Line> body, int page) {
        if (name == null) {
            return;
        }
        Matcher m = REQUIREMENT.matcher(SourceText.paragraphs(body));
        boolean required = m.matches();
        String requirement = required ? m.group(1).replaceAll("\\s+", " ") : null;
        Matcher rank = RANK.matcher(required ? requirement : "");
        Matcher score = SCORE.matcher(required ? requirement : "");
        boolean scored = score.find();
        Set<String> abilities = scored ? Arrays.stream(score.group(1).split(", | ou ")).map(String::strip)
                .map(a -> SpellParser.code(a.substring(0, 3))).collect(Collectors.toUnmodifiableSet()) : Set.of();
        talents.add(new DivineTalent(SourceText.slug(name), name, requirement, rank.find() ? Integer.parseInt(rank.group(1)) : 0, abilities,
                scored ? Integer.parseInt(score.group(2)) : 0, classOf(name, requirement),
                required ? m.group(2) : SourceText.paragraphs(body), page));
    }

    /** "Monge Divino" pede 20 níveis de monge. */
    private static CharacterClass classOf(String name, String requirement) {
        Map<String, CharacterClass> classes = Arrays.stream(CharacterClass.values())
                .collect(Collectors.toMap(c -> SourceText.slug(c.label() + " Divino"), c -> c));
        return requirement == null ? null : classes.get(SourceText.slug(name));
    }
}
