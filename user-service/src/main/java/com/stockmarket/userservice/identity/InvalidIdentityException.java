package com.stockmarket.userservice.identity;

/**
 * El JWT tiene firma, emisor y audiencia válidos, pero la identidad que declara no es aceptable para resolver un
 * usuario (p. ej. el claim de userId no coincide con la vinculación). Se responde 401 con {@code code}.
 */
public class InvalidIdentityException extends RuntimeException {

    private final String code;

    public InvalidIdentityException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
