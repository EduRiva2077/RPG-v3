package com.tebm.v3.homebrew;

import java.util.List;

/**
 * Conteúdo da forja que a ficha usa, copiado pelo backend ao salvar. As regras leem daqui; apagar da forja não quebra
 * a ficha e editar atualiza todas.
 */
public record Forged(CustomRace race, CustomClass characterClass, List<CustomSubclass> subclasses) {

    public static final Forged NONE = new Forged(null, null, List.of());

    public Forged {
        subclasses = subclasses == null ? List.of() : List.copyOf(subclasses);
    }

    public CustomSubclass subclass(String ofClass, String name) {
        return name == null ? null : subclasses.stream()
                .filter(s -> s.ofClass().equals(ofClass) && s.name().equalsIgnoreCase(name.trim())).findFirst().orElse(null);
    }
}
