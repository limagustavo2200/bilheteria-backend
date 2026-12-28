package com.gustavo.bilheteria.core.shared.exception;

/**
 * Recurso não encontrado.
 */
public class NotFoundException extends DomainException {

    public NotFoundException(String message) {
        super(message);
    }

}
