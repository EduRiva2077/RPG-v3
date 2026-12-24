package com.tebm.v3.action;

import com.tebm.v3.token.Attack;

/**
 * Um ataque que a ficha oferece. blocked diz por que não pode ser usado agora (null = pode).
 * light e monk habilitam os ataques bônus; precise aceita Ataque Furtivo; heavy atrapalha criaturas Pequenas.
 */
public record AttackOption(Attack attack, Economy economy, String blocked, boolean light, boolean monk, boolean precise,
                           boolean heavy, boolean loading, String hint) {

    static AttackOption plain(Attack attack) {
        return new AttackOption(attack, Economy.ACTION, null, false, false, false, false, false, null);
    }

    AttackOption blocked(String reason) {
        return new AttackOption(attack, economy, blocked != null ? blocked : reason, light, monk, precise, heavy, loading, hint);
    }
}
