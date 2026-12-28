package com.gustavo.bilheteria.core.shared.exception;

/**
 * Regra de negócio violada: os dados são válidos, mas a operação não é permitida no estado atual.
 */
public class BusinessRuleException extends DomainException {

    public BusinessRuleException(String message) {
        super(message);
    }

}
