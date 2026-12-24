package com.tebm.v3.bestiary;

import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.CreatureSize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.tebm.v3.token.CreatureSize.LARGE;
import static com.tebm.v3.token.CreatureSize.MEDIUM;
import static com.tebm.v3.token.CreatureSize.SMALL;

/** Seleção curta de inimigos prontos. Valores de docs/rules/source/manual-dos-monstros-5e-2014.md. */
@RestController
public class BestiaryController {

    public record Creature(String name, String subtitle, CreatureSize size, String icon, int armorClass,
                           int hitPoints, double speedM, AbilityScores abilities) {
    }

    private static final List<Creature> CREATURES = List.of(
            creature("Bandido", "Humanoide Médio", MEDIUM, "sword", 12, 11, 9, 11, 12, 12, 10, 10, 10),
            creature("Esqueleto", "Morto-vivo Médio", MEDIUM, "skull", 13, 13, 9, 10, 14, 15, 6, 8, 5),
            creature("Goblin", "Humanoide Pequeno", SMALL, "bow", 15, 7, 9, 8, 14, 10, 10, 8, 8),
            creature("Kobold", "Humanoide Pequeno", SMALL, "claw", 12, 5, 9, 7, 15, 9, 8, 7, 8),
            creature("Lobo", "Besta Média", MEDIUM, "paw", 13, 11, 12, 12, 15, 12, 3, 12, 6),
            creature("Ogro", "Gigante Grande", LARGE, "horns", 11, 59, 12, 19, 8, 16, 5, 7, 7),
            creature("Orc", "Humanoide Médio", MEDIUM, "axe", 13, 15, 9, 16, 12, 16, 7, 11, 10),
            creature("Troll", "Gigante Grande", LARGE, "claw", 15, 84, 9, 18, 13, 20, 7, 9, 7),
            creature("Urso-coruja", "Monstruosidade Grande", LARGE, "paw", 13, 59, 12, 20, 12, 17, 3, 12, 7),
            creature("Zumbi", "Morto-vivo Médio", MEDIUM, "skull", 8, 22, 6, 13, 6, 16, 3, 6, 5)
    );

    @GetMapping("/api/v1/bestiary")
    public List<Creature> list() {
        return CREATURES;
    }

    private static Creature creature(String name, String subtitle, CreatureSize size, String icon, int ac, int hp,
                                     double speed, int str, int dex, int con, int intel, int wis, int cha) {
        return new Creature(name, subtitle, size, icon, ac, hp, speed,
                new AbilityScores(str, dex, con, intel, wis, cha));
    }
}
