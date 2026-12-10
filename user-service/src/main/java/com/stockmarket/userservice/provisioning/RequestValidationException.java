package com.stockmarket.userservice.provisioning;

/** Error de validación de negocio sobre un campo de la solicitud. Se responde 400 VALIDATION_ERROR. */
public class RequestValidationException extends RuntimeException {

    private final String field;

    public RequestValidationException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
