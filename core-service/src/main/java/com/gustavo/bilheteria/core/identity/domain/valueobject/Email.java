package com.gustavo.bilheteria.core.identity.domain.valueobject;

import com.gustavo.bilheteria.core.shared.exception.ValidationException;

import java.util.regex.Pattern;

public record Email(String value) {

    private static final Pattern FORMAT = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    public Email {
        if (value == null || value.isBlank()) {
            throw new ValidationException("O e-mail é obrigatório.");
        }

        value = value.trim().toLowerCase();

        if (!FORMAT.matcher(value).matches()) {
            throw new ValidationException("O e-mail informado é inválido.");
        }
    }

}
