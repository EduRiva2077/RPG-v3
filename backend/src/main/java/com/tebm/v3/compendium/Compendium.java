package com.tebm.v3.compendium;

import com.tebm.v3.character.Subclass;
import com.tebm.v3.character.CharacterClass;
import com.tebm.v3.divine.DivineTalent;
import com.tebm.v3.common.NotFoundException;
import com.tebm.v3.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Conteúdo dos livros, lido da pasta livros ao iniciar. Os arquivos são a única fonte: nada do texto é
 * copiado para o código nem para o banco. Sem a pasta, a mesa funciona, só que com o compêndio vazio.
 */
@Component
public class Compendium {

    public static final String PLAYERS_HANDBOOK = "Livro do Jogador";
    public static final String MASTERS_GUIDE = "Guia do Mestre";
    /** Suplemento da comunidade: opcional, cada campanha liga. */
    public static final String DIVINE = "Deuses e Divindades";
    public static final String MONSTER_MANUAL = "Manual dos Monstros";

    private static final Logger LOG = LoggerFactory.getLogger(Compendium.class);

    private static final Pattern FEATURE_LEVEL = Pattern.compile("[^•]{0,150}?(\\d{1,2}) ?[°º] nível", Pattern.DOTALL);

    /** Opções do bruxo; não são de nenhum patrono. */
    public static final String INVOCATIONS = "Invocações Místicas";

    private final Path directory;
    private volatile boolean incomplete;
    private final List<Spell> spells;
    private final List<Monster> monsters;
    private final List<Weapon> weapons;
    private final List<Item> items;
    private final Map<String, Item> itemsById;
    private final List<Section> sections;
    private final List<Section> guide;
    private final List<Section> divine;
    private final List<DivineTalent> divineTalents;
    private final Map<String, Spell> spellsById;
    private final Map<String, Weapon> weaponsById;
    private final Map<String, Monster> monstersById;

    public Compendium(@Value("${tebm.rules-dir}") Path directory) {
        this.directory = directory;
        // Os dois livros mais longos não dependem dos outros: são lidos ao mesmo tempo para a mesa abrir antes.
        CompletableFuture<List<Section>> handbook = CompletableFuture.supplyAsync(() ->
                BookParser.parse(PLAYERS_HANDBOOK, read("source/livro-do-jogador-5e-2014.md"), 5));
        CompletableFuture<List<Section>> mastersGuide = CompletableFuture.supplyAsync(() ->
                BookParser.parse(MASTERS_GUIDE, read("source/guia-do-mestre-5e-2014.md"), 5));
        spells = SpellParser.parse(read("content/magias-phb.md"));
        monsters = MonsterParser.parse(read("source/manual-dos-monstros-5e-2014.md"), spells);
        SourceText gear = read("content/equipamentos.md");
        weapons = WeaponParser.parse(gear);
        items = ItemParser.parse(gear, read("content/itens-magicos-e-tesouros.md"), weapons);
        itemsById = items.stream().collect(Collectors.toMap(Item::id, Function.identity(), (a, b) -> a));
        SourceText gods = read("source/deuses-e-divindades-homebrew.md");
        divineTalents = DivineParser.parse(gods);
        divine = DivineParser.sections(gods, divineTalents);
        // As descrições de magias e criaturas já estão em spells e monsters.
        sections = handbook.join().stream().filter(s -> !(s.chapter().startsWith("Capítulo 11") && s.page() >= 213)).toList();
        guide = mastersGuide.join();
        spellsById = spells.stream().collect(Collectors.toMap(Spell::id, Function.identity(), (a, b) -> a));
        weaponsById = weapons.stream().collect(Collectors.toMap(Weapon::id, Function.identity(), (a, b) -> a));
        monstersById = monsters.stream().collect(Collectors.toMap(Monster::id, Function.identity(), (a, b) -> a));
        LOG.info("Compêndio de {}: {} magias, {} monstros, {} armas, {} itens, {} seções do Livro do Jogador, {} do Guia do Mestre",
                directory.toAbsolutePath().normalize(), spells.size(), monsters.size(), weapons.size(), items.size(), sections.size(),
                guide.size());
    }

    private SourceText read(String file) {
        Path path = directory.resolve(file);
        if (!Files.isRegularFile(path)) {
            incomplete = true;
            LOG.warn("Arquivo de regras ausente: {}", path.toAbsolutePath().normalize());
            return SourceText.of("");
        }
        try {
            return SourceText.of(Files.readString(path));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Falta algum livro na pasta: parte do compêndio está vazia. */
    public boolean isIncomplete() {
        return incomplete;
    }

    public List<Spell> spells() {
        return spells;
    }

    public List<Monster> monsters() {
        return monsters;
    }

    public List<Weapon> weapons() {
        return weapons;
    }

    /** Livro do Jogador inteiro, menos as descrições de magias. */
    public List<Section> sections() {
        return sections;
    }

    public List<Section> guide() {
        return guide;
    }

    /** Característica de classe e o nível em que é ganha. */
    /** subclass é o título da subclasse em que a característica aparece; null para as da classe. */
    public record Feature(String subclass, int level, String title, String text, int page) {
    }

    /** Características em ordem de nível, de todas as subclasses: cada uma pertence ao último título de subclasse antes dela. */
    public List<Feature> features(CharacterClass characterClass) {
        if (characterClass == CharacterClass.PROPRIA) {
            return List.of();
        }
        List<Feature> features = new ArrayList<>();
        String group = null;
        for (Section s : sections) {
            if (s.page() < characterClass.firstPage() || s.page() > characterClass.lastPage()
                    || s.title().startsWith("Criando")) {
                continue;
            }
            Subclass subclass = Subclass.find(characterClass, s.title());
            if (subclass != null) {
                group = subclass.label();
            } else if (s.title().equals(INVOCATIONS)) {
                group = s.page() == characterClass.firstPage() + 1 ? null : INVOCATIONS; // a característica e, depois, a lista
            }
            Matcher level = FEATURE_LEVEL.matcher(s.text());
            if (level.lookingAt()) {
                features.add(new Feature(group, Integer.parseInt(level.group(1)), s.title(), s.text(), s.page()));
            }
        }
        features.sort(Comparator.comparingInt(Feature::level));
        return features;
    }

    public Spell spell(String id) {
        Spell spell = spellsById.get(id);
        if (spell == null) {
            throw new NotFoundException("Magia não encontrada no compêndio.");
        }
        return spell;
    }

    /** null quando o id não existe: uma ficha antiga não pode quebrar a mesa. */
    public Spell findSpell(String id) {
        return spellsById.get(id);
    }

    /** O suplemento em seções, talentos incluídos. */
    public List<Section> divine() {
        return divine;
    }

    public List<DivineTalent> divineTalents() {
        return divineTalents;
    }

    public DivineTalent findDivineTalent(String id) {
        return divineTalents.stream().filter(t -> t.id().equals(id)).findFirst().orElse(null);
    }

    /** Pelo nome no mapa: "Goblin 2" é um Goblin. null quando não está no livro. */
    public Monster findMonsterByName(String name) {
        return monstersById.get(SourceText.slug(name.replaceFirst(" \\d+$", "")));
    }

    /** null para criatura inventada pelo Mestre. */
    public Monster findMonster(String id) {
        return id == null ? null : monstersById.get(id);
    }

    /** Equipamento comum e itens mágicos. */
    public List<Item> items() {
        return items;
    }

    public Item findItem(String id) {
        return itemsById.get(id);
    }

    public Weapon findWeapon(String id) {
        return weaponsById.get(id);
    }
}
