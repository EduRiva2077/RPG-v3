package com.tebm.v3.action;

import com.tebm.v3.token.Attack;

/**
 * Um ataque que a ficha oferece. blocked diz por que não pode ser usado agora (null = pode).
 * light e monk habilitam os ataques bônus; precise aceita Ataque Furtivo; heavy atrapalha criaturas Pequenas.
 * strength: usa Força, como pedem a fúria e o Ataque Descuidado. weapon: conta como ataque com arma. magical: passa por
 * defesas contra armas comuns.
 */
public record AttackOption(Attack attack, Economy economy, String blocked, boolean light, boolean monk, boolean precise,
                           boolean heavy, boolean loading, String hint, boolean strength, boolean weapon,
                           boolean magical) {

    static AttackOption plain(Attack attack) {
        return new AttackOption(attack, Economy.ACTION, null, false, false, false, false, false, null, true, true, false);
    }

    static AttackOption spell(Attack attack) {
        return new AttackOption(attack, Economy.ACTION, null, false, false, false, false, false, null, false, false, true);
    }

    AttackOption blocked(String reason) {
        return new AttackOption(attack, economy, blocked != null ? blocked : reason, light, monk, precise, heavy, loading, hint, strength,
                weapon, magical);
    }
}
