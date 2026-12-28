package com.gustavo.bilheteria.core.shared.exception;

/**
 * Dado inválido: campo obrigatório ausente, formato incorreto ou valor fora do permitido.
 */
public class ValidationException extends DomainException {

    public ValidationException(String message) {
        super(message);
    }

}
