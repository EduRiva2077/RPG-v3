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

/** Busca textual (BM25) nos livros carregados. Só encontra trechos: não interpreta nem completa regras. */
@Component
class RuleIndex {

    record Document(String source, String chapter, String title, String text, int page, double weight) {
    }

    /** coverage: quanto da pergunta, ponderado pela raridade das palavras, aparece no trecho (0 a 1). */
    record Hit(Document document, double score, double coverage) {
    }

    private record Posting(int document, int count) {
    }

    private static final int STEM = 6;
    private static final Set<String> STOP = new HashSet<>(List.of(("a o as os um uma uns umas de do da dos das em no na nos nas e ou que se por para com "
            + "como qual quais quando quanto quanta quantos quantas onde quem ser esta estao sao foi tem ter pode posso podem eu ele ela eles meu minha "
            + "seu sua ao aos mais mas isso isto esse essa este esta fazer faz funciona acontece sobre regra regras preciso existe entao").split(" ")));

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern BREAK = Pattern.compile("[^a-z0-9]+");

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

    private record Index(List<Document> documents, Map<String, List<Posting>> postings, int[] lengths, double averageLength) {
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
        return new Index(documents, postings, lengths, Math.max(1, Arrays.stream(lengths).average().orElse(1)));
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
        double[] scores = new double[documents.size()];
        double[] covered = new double[documents.size()];
        double total = 0;
        for (String term : query) {
            List<Posting> list = index.postings().getOrDefault(term, List.of());
            double idf = Math.log(1 + (documents.size() - list.size() + 0.5) / (list.size() + 0.5));
            total += idf;
            for (Posting p : list) {
                double norm = p.count() + 1.2 * (0.25 + 0.75 * index.lengths()[p.document()] / index.averageLength());
                scores[p.document()] += idf * p.count() * 2.2 / norm;
                covered[p.document()] += idf;
            }
        }
        double all = total;
        List<Hit> hits = new ArrayList<>();
        for (int d = 0; d < scores.length; d++) {
            if (scores[d] > 0 && (divine || !documents.get(d).source().equals(Compendium.DIVINE))) {
                double coverage = covered[d] / all;
                hits.add(new Hit(documents.get(d), scores[d] * documents.get(d).weight() * (0.4 + 0.6 * coverage), coverage));
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::score).reversed());
        return List.copyOf(hits.subList(0, Math.min(limit, hits.size())));
    }

    /** Palavras sem acento, cortadas no radical: "arremessar" e "arremesso" se encontram. */
    static List<String> terms(String text) {
        String plain = MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("").toLowerCase(Locale.ROOT);
        List<String> terms = new ArrayList<>();
        for (String w : BREAK.split(plain)) {
            if (w.length() < 2 || STOP.contains(w)) {
                continue;
            }
            String t = w.length() > 3 && w.endsWith("s") ? w.substring(0, w.length() - 1) : w;
            terms.add(t.length() > STEM ? t.substring(0, STEM) : t);
        }
        return terms;
    }
}
