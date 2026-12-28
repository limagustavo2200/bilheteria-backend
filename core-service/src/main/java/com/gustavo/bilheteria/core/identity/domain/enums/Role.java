package com.gustavo.bilheteria.core.identity.domain.enums;

import lombok.Getter;

@Getter
public enum Role {

    BUYER("Comprador"),
    ORGANIZER("Organizador"),
    STAFF("Portaria"),
    ADMIN("Administrador");

    private final String label;

    Role(String label) {
        this.label = label;
    }
}