package com.tebm.v3.action;

import com.tebm.v3.character.PlayerCharacter;
import com.tebm.v3.homebrew.Arsenal;
import com.tebm.v3.power.ClassPowers;
import com.tebm.v3.power.Pool;
import com.tebm.v3.power.Power;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/** Poderes ativáveis de um personagem: os das classes e os da forja escolhidos na ficha. */
@Component
public class Powers {

    private final Arsenal arsenal;

    Powers(Arsenal arsenal) {
        this.arsenal = arsenal;
    }

    public List<Power> of(PlayerCharacter c) {
        return c == null ? List.of() : ClassPowers.of(c.getSheet(), c.getLevel(),
                c.getSheet().powers().stream().map(arsenal::findPower).filter(Objects::nonNull).toList());
    }

    /** Reservas que voltam no descanso curto. */
    List<String> shortRestPools(PlayerCharacter c) {
        return of(c).stream().map(Power::pool).filter(p -> p != null && p.recovery() == Pool.Rest.SHORT).map(Pool::id)
                .distinct().toList();
    }
}
