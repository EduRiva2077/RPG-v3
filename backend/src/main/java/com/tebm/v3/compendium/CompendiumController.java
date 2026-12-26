package com.tebm.v3.compendium;

import com.tebm.v3.character.Subclass;
import com.tebm.v3.character.CharacterClass;
import com.tebm.v3.divine.DivineTalent;
import com.tebm.v3.item.Item;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/v1/compendium")
public class CompendiumController {

    public record ClassResponse(CharacterClass id, String label, int hitDie, boolean caster, int skillChoices,
                                List<String> saves, List<String> subclasses) {
    }

    private final Compendium compendium;

    public CompendiumController(Compendium compendium) {
        this.compendium = compendium;
    }

    @GetMapping("/spells")
    public ResponseEntity<List<Spell>> spells() {
        return cached(compendium.spells());
    }

    @GetMapping("/monsters")
    public ResponseEntity<List<Monster>> monsters() {
        return cached(compendium.monsters());
    }

    @GetMapping("/weapons")
    public ResponseEntity<List<Weapon>> weapons() {
        return cached(compendium.weapons());
    }

    @GetMapping("/items")
    public ResponseEntity<List<Item>> items() {
        return cached(compendium.items());
    }

    @GetMapping("/divine-talents")
    public ResponseEntity<List<DivineTalent>> divineTalents() {
        return cached(compendium.divineTalents());
    }

    /** O Livro do Jogador em seções, na ordem do livro. */
    @GetMapping("/book")
    public ResponseEntity<List<Section>> book() {
        return cached(compendium.sections());
    }

    @GetMapping("/classes")
    public List<ClassResponse> classes() {
        return CharacterClass.official().stream()
                .map(c -> new ClassResponse(c, c.label(), c.hitDie(), c.spellAbility() != null,
                        c.skillChoices(), c.saves(), Arrays.stream(Subclass.values())
                                .filter(s -> s.characterClass() == c).map(Subclass::label).toList())).toList();
    }

    /** O conteúdo só muda quando o backend reinicia; revalidar evita servir um livro antigo. */
    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noCache().cachePrivate()).body(body);
    }
}
