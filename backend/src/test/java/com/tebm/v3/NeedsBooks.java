package com.tebm.v3;

import org.junit.jupiter.api.condition.EnabledIf;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Confere algo que vem dos livros. Eles não estão no repositório: sem a pasta livros, como na CI, o teste é pulado. */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@EnabledIf(value = "com.tebm.v3.Books#present", disabledReason = "Sem os livros em livros/")
public @interface NeedsBooks {
}
