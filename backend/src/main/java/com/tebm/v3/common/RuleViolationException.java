package com.tebm.v3.common;

/** O comando é válido, mas as regras (ou o estado da mesa) não permitem executá-lo. */
public class RuleViolationException extends RuntimeException {
    public RuleViolationException(String message) {
        super(message);
    }
}
