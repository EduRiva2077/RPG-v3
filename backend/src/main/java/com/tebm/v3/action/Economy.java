package com.tebm.v3.action;

/** O que um ataque gasta no turno. */
public enum Economy {
    /** Um dos ataques da ação de Ataque. */
    ACTION,
    /** Ação bônus sem outro requisito. */
    BONUS,
    /** Golpe desarmado extra do monge, depois de atacar com arma de monge ou desarmado. */
    MARTIAL_ARTS,
    /** Rajada de Golpes: 1 ponto de chi, dois golpes desarmados. */
    FLURRY,
    /** Segunda arma leve, depois de atacar com uma arma leve. */
    OFF_HAND
}
