package com.tebm.v3.homebrew;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Característica de raça, classe ou subclasse. powerId liga um poder da forja, que chega à mesa com ela. */
public record CustomFeature(@Min(1) @Max(20) int level, @NotBlank @Size(max = 80) String title, @Size(max = 2000) String text,
                            @Size(max = 60) String powerId) {
}
