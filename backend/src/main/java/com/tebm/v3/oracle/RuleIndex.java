package com.tebm.v3.oracle;

import com.tebm.v3.compendium.Compendium;
import com.tebm.v3.compendium.Monster;
import com.tebm.v3.compendium.Section;
import com.tebm.v3.compendium.Spell;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Busca textual (BM25) nos livros carregados. Só encontra trechos: não interpreta nem completa regras. */
@Component
class RuleIndex {

    record Document(String source, String chapter, String title, String text, int page, double weight) {
    }

    /**
     * coverage: quanto da pergunta, ponderado pela raridade das palavras, aparece no trecho (0 a 1).
     * focus: quanto do título, ponderado do mesmo jeito, foi perguntado (0 a 1). "Poção de Invulnerabilidade" cobre "beber uma poção",
     * mas quase todo o título é outro assunto.
     */
    record Hit(Document document, double score, double coverage, double focus) {
    }

    private record Posting(int document, int count) {
    }

    private static final int STEM = 6;
    private static final int EXACT = 4;
    private static final Set<String> STOP = new HashSet<>(List.of(("a o as os um uma uns umas de do da dos das em no na nos nas e ou que se por para com "
            + "como qual quais quando quanto quanta quantos quantas onde quem ser esta estao sao foi tem ter pode posso podem eu ele ela eles meu minha "
            + "seu sua ao aos mais mas isso isto esse essa este esta fazer faz funciona acontece sobre regra regras preciso existe entao estar funcionam alguem num numa "
            + "faco fico uso dou ganho consigo quero devo vou tenho estou sou levo").split(" ")));

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern BREAK = Pattern.compile("[^a-z0-9]+");

    /** Como o Mestre fala à mesa → como o livro escreve. Só acrescenta: a palavra original continua valendo. */
    private static final Map<String, List<String>> SPOKEN = Map.ofEntries(
            Map.entry("ca", List.of("armadura")), Map.entry("cd", List.of("dificuldade")), Map.entry("pv", List.of("vida")),
            Map.entry("atacar", List.of("ataque")), Map.entry("curar", List.of("cura")), Map.entry("lutar", List.of("combate")), Map.entry("cavalo", List.of("montaria", "montado")), Map.entry("cair", List.of("queda", "caído")),
            Map.entry("correr", List.of("disparada")), Map.entry("fugir", List.of("desengajar")), Map.entry("segurar", List.of("agarrar")),
            Map.entry("desmaiado", List.of("inconsciente")), Map.entry("envenenar", List.of("envenenado")), Map.entry("slot", List.of("espaço")),
            Map.entry("inimigo", List.of("criatura")), Map.entry("debaixo", List.of("submerso")), Map.entry("embaixo", List.of("submerso")))
            .entrySet().stream().collect(Collectors.toUnmodifiableMap(e -> terms(e.getKey()).getFirst(),
                    e -> e.getValue().stream().flatMap(w -> terms(w).stream()).toList()));

    private final Compendium compendium;
    private volatile Index index;

    RuleIndex(Compendium compendium) {
        this.compendium = compendium;
    }

    /** Montado depois que a mesa já abriu, sem atrasar a partida. */
    @EventListener(ApplicationReadyEvent.class)
    void warmUp() {
        Thread thread = new Thread(this::index, "oraculo");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    boolean isReady() {
        return index != null;
    }

    /** Uma pergunta que chega antes do fim espera o mesmo índice. */
    private Index index() {
        if (index == null) {
            synchronized (this) {
                if (index == null) {
                    index = build(compendium);
                }
            }
        }
        return index;
    }

    private record Index(List<Document> documents, Map<String, List<Posting>> postings, int[] lengths, double averageLength, List<Set<String>> titles, List<Set<String>> names) {
    }

    private static Index build(Compendium compendium) {
        List<Document> documents = new ArrayList<>();
        Map<String, List<Posting>> postings = new HashMap<>();
        for (Section s : compendium.sections()) {
            documents.add(new Document(s.source(), s.chapter(), s.title(), s.text(), s.page(), bookWeight(s)));
        }
        for (Spell s : compendium.spells()) {
            documents.add(new Document(Compendium.PLAYERS_HANDBOOK, "Magias", s.name(),
                    "Alcance: " + s.range() + "\nComponentes: " + s.components() + "\nDuração: " + s.duration()
                            + "\n" + s.description(), s.page(), 0.9));
        }
        for (Monster m : compendium.monsters()) {
            documents.add(new Document(Compendium.MONSTER_MANUAL, "Criaturas", m.name(), m.details(), m.page(), 0.5));
        }
        for (Section s : compendium.guide()) {
            documents.add(new Document(s.source(), s.chapter(), s.title(), s.text(), s.page(), 0.6));
        }
        for (Section s : compendium.divine()) {
            documents.add(new Document(s.source(), s.chapter(), s.title(), s.text(), s.page(), 1));
        }
        // "Proficiências" e "Equipamento" se repetem em cada classe: são partes de outro assunto, e não o assunto.
        Map<String, Long> repeated = documents.stream().collect(Collectors.groupingBy(Document::title, Collectors.counting()));
        documents.replaceAll(d -> repeated.get(d.title()) < 3 ? d
                : new Document(d.source(), d.chapter(), d.title(), d.text(), d.page(), d.weight() / 2));
        int[] lengths = new int[documents.size()];
        for (int d = 0; d < documents.size(); d++) {
            Map<String, Integer> counts = new HashMap<>();
            for (String t : terms(documents.get(d).text())) {
                counts.merge(t, 1, Integer::sum);
                lengths[d]++;
            }
            for (String t : terms(documents.get(d).title())) {
                counts.merge(t, 6, Integer::sum); // o título resume o trecho
            }
            for (var e : counts.entrySet()) {
                postings.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(new Posting(d, e.getValue()));
            }
        }
        return new Index(documents, postings, lengths, Math.max(1, Arrays.stream(lengths).average().orElse(1)),
                documents.stream().map(d -> Set.copyOf(terms(d.title()))).toList(),
                documents.stream().map(d -> Set.copyOf(words(d.title()))).toList());
    }

    /** Capítulos de regra pesam mais que ambientação. */
    private static double bookWeight(Section s) {
        String c = s.chapter();
        return c.matches("(Capítulo ([789]|10):|Apêndice A).*") ? 1.35 : c.startsWith("Capítulo") ? 1 : 0.5;
    }

    /** divine inclui o suplemento Deuses e Divindades, que nem toda campanha usa. */
    List<Hit> search(String question, int limit, boolean divine) {
        Index index = index();
        List<Document> documents = index.documents();
        Set<String> query = new LinkedHashSet<>(terms(question));
        Set<String> name = Set.copyOf(words(question));
        double[] scores = new double[documents.size()];
        double[] covered = new double[documents.size()];
        double total = 0;
        Set<String> asked = new HashSet<>();
        for (String term : query) {
            Map<Integer, Integer> found = new HashMap<>();
            for (String word : spoken(term)) {
                asked.add(word);
                index.postings().getOrDefault(word, List.of()).forEach(p -> found.merge(p.document(), p.count(), Integer::sum));
            }
            double idf = rarity(index, term);
            total += idf;
            found.forEach((document, count) -> {
                double norm = count + 1.2 * (0.25 + 0.75 * index.lengths()[document] / index.averageLength());
                scores[document] += idf * count * 2.2 / norm;
                covered[document] += idf;
            });
        }
        double all = total;
        List<Hit> hits = new ArrayList<>();
        for (int d = 0; d < scores.length; d++) {
            if (scores[d] > 0 && (divine || !documents.get(d).source().equals(Compendium.DIVINE))) {
                double coverage = covered[d] / all;
                Set<String> title = index.titles().get(d);
                double whole = title.stream().mapToDouble(t -> rarity(index, t)).sum();
                double named = title.stream().filter(asked::contains).mapToDouble(t -> rarity(index, t)).sum();
                double focus = whole == 0 ? 0 : named / whole;
                double score = scores[d] * documents.get(d).weight() * (0.4 + 0.6 * coverage) * (1 + focus + Math.min(1, named / all));
                // Quem diz o nome inteiro quer aquilo: "poção de cura" não é "cura", e "teste resistido" não é "teste de resistência".
                hits.add(new Hit(documents.get(d), !name.isEmpty() && index.names().get(d).equals(name) ? score * EXACT : score, coverage, focus));
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::score).reversed());
        return List.copyOf(hits.subList(0, Math.min(limit, hits.size())));
    }

    private static List<String> spoken(String term) {
        List<String> all = new ArrayList<>(List.of(term));
        all.addAll(SPOKEN.getOrDefault(term, List.of()));
        return all;
    }

    private static double rarity(Index index, String term) {
        int n = (int) spoken(term).stream().flatMap(w -> index.postings().getOrDefault(w, List.of()).stream()).map(Posting::document).distinct().count();
        return Math.log(1 + (index.documents().size() - n + 0.5) / (n + 0.5));
    }

    /** Quanto de words aparece em text, de 0 a 1; as palavras raras nos livros pesam mais. */
    double shared(String words, String text) {
        Index index = index();
        Set<String> there = new HashSet<>(terms(text));
        double all = 0;
        double both = 0;
        for (String term : new LinkedHashSet<>(terms(words))) {
            double idf = rarity(index, term);
            all += idf;
            both += spoken(term).stream().anyMatch(there::contains) ? idf : 0;
        }
        return all == 0 ? 0 : both / all;
    }

    /** Palavras sem acento, cortadas no radical: "arremessar" e "arremesso" se encontram. */
    static List<String> terms(String text) {
        return words(text).stream().map(w -> w.length() > STEM ? w.substring(0, STEM) : w).toList();
    }

    /** Palavras inteiras, sem acento, no singular e sem as que não dizem o assunto. */
    private static List<String> words(String text) {
        String plain = MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("").toLowerCase(Locale.ROOT);
        List<String> words = new ArrayList<>();
        for (String w : BREAK.split(plain)) {
            if (w.isEmpty() || STOP.contains(w) || w.length() < 2 && !Character.isDigit(w.charAt(0))) { // "0 pontos de vida" precisa do 0
                continue;
            }
            words.add(w.length() > 4 && w.endsWith("oes") ? w.substring(0, w.length() - 3) + "ao" // poções, ações, condições
                    : w.length() > 3 && w.endsWith("s") ? w.substring(0, w.length() - 1) : w);
        }
        return words;
    }
}
