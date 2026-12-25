package com.tebm.v3.action;

import com.tebm.v3.character.CharacterRules;
import com.tebm.v3.character.CharacterSheet;
import com.tebm.v3.character.PlayerCharacter;
import com.tebm.v3.compendium.Compendium;
import com.tebm.v3.compendium.Monster;
import com.tebm.v3.divine.DivinePowers;
import com.tebm.v3.divine.Divinity;
import com.tebm.v3.homebrew.Arsenal;
import com.tebm.v3.power.ClassPowers;
import com.tebm.v3.power.Pool;
import com.tebm.v3.power.Power;
import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.Token;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** Poderes ativáveis: os das classes e da forja na ficha, os do bestiário nas criaturas e os divinos nos dois. */
@Component
public class Powers {

    private final Arsenal arsenal;

    private final Compendium compendium;

    Powers(Arsenal arsenal, Compendium compendium) {
        this.compendium = compendium;
        this.arsenal = arsenal;
    }

    public List<Power> of(PlayerCharacter c) {
        CharacterSheet s = c.getSheet();
        String casting = CharacterRules.spellAbility(s, c.getLevel(), null);
        return with(s.divinity(), ClassPowers.of(s, c.getLevel(), s.powers().stream().map(arsenal::findPower).filter(Objects::nonNull).toList()),
                s.abilities(), CharacterRules.proficiency(s, c.getLevel()), casting == null ? "CAR" : casting);
    }

    /** c é a ficha persistente do token, ou null para criaturas. */
    List<Power> of(Token token, PlayerCharacter c) {
        if (c != null) {
            return of(c);
        }
        Monster monster = compendium.findMonster(token.getCreatureId());
        return with(token.divinity(), monster == null ? List.of() : monster.powers(), token.getAbilities(), token.getProficiencyBonus(),
                token.spellAbility());
    }

    /** Criatura do livro com o nome do token, quando ele ainda não veio dela. */
    ActionDtos.Book unlinked(Token token) {
        Monster m = token.getCharacterId() != null || token.getCreatureId() != null ? null : compendium.findMonsterByName(token.getName());
        return m == null || (m.powers().isEmpty() && m.casting() == null) ? null : new ActionDtos.Book(m.id(), m.name());
    }

    private static List<Power> with(Divinity divinity, List<Power> own, AbilityScores scores, int proficiency, String spellAbility) {
        if (divinity == null) {
            return own;
        }
        Stream<Power> all = Stream.concat(own.stream(),
                DivinePowers.of(divinity, scores, proficiency, scores.modifier(spellAbility)).stream());
        return (divinity.effortless() ? all.map(Power::maximized) : all).toList();
    }

    /** Reservas que voltam no descanso curto. */
    List<String> shortRestPools(Token token, PlayerCharacter c) {
        return of(token, c).stream().map(Power::pool).filter(p -> p != null && p.recovery() == Pool.Rest.SHORT).map(Pool::id)
                .distinct().toList();
    }
}
