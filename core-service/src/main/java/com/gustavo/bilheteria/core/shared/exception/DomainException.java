package com.gustavo.bilheteria.core.shared.exception;

/**
 * Base de todas as exceções de negócio do sistema.
 */
public abstract class DomainException extends RuntimeException {

    protected DomainException(String message) {
        super(message);
    }

}
