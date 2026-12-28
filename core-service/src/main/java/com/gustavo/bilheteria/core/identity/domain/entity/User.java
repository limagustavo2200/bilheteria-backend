package com.gustavo.bilheteria.core.identity.domain.entity;

import com.gustavo.bilheteria.core.identity.domain.enums.Role;
import com.gustavo.bilheteria.core.identity.domain.valueobject.Email;
import com.gustavo.bilheteria.core.shared.exception.ValidationException;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Getter
@EqualsAndHashCode(of = "id")
public class User {

    private static final int NAME_MAX_LENGTH = 120;

    private final UUID id;
    private final String name;
    private final Email email;
    private final String passwordHash;
    private Role role;
    private boolean active;

    // --- Metadados ---

    private final Instant createdAt;
    private Instant updatedAt;

    // --- Constructor ---

    private User(
            UUID id,
            String name,
            Email email,
            String passwordHash,
            Role role,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = Objects.requireNonNull(id, "User.id não pode ser nulo");
        this.name = validateName(name);
        this.email = validateEmail(email);
        this.passwordHash = validatePasswordHash(passwordHash);
        this.role = validateRole(role);
        this.active = active;
        this.createdAt = Objects.requireNonNull(createdAt, "User.createdAt não pode ser nulo");
        this.updatedAt = Objects.requireNonNull(updatedAt, "User.updatedAt não pode ser nulo");
    }

    // --- Factory Methods ---

    /**
     * Cria um usuário novo. Gera o id e a data de criação, e todo cadastro começa ativo e como {@link Role#BUYER}.
     * As demais roles são atribuídas depois, por {@link #changeRole(Role)}.
     */
    public static User register(String name, Email email, String passwordHash) {
        var now = Instant.now();

        return new User(UUID.randomUUID(), name, email, passwordHash, Role.BUYER, true, now, now);
    }

    /**
     * Reconstrói um usuário que já existe, a partir dos dados persistidos. Usado pela infraestrutura ao converter a entidade JPA em entidade de domínio;
     * não deve ser usado para criar usuários novos.
     */
    public static User restore(
            UUID id,
            String name,
            Email email,
            String passwordHash,
            Role role,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
        return new User(id, name, email, passwordHash, role, active, createdAt, updatedAt);
    }

    // --- Domain Methods ---

    /**
     * Troca a role do usuário. Quem pode fazer a troca é decidido no caso de uso, não aqui.
     * Informar a role que o usuário já tem não altera nada.
     */
    public void changeRole(Role newRole) {
        validateRole(newRole);

        if (this.role == newRole) {
            return;
        }

        this.role = newRole;
        touch();
    }

    /**
     * Desativa a conta. Um usuário inativo não consegue se autenticar, mas seus dados são mantidos.
     * Desativar uma conta que já está inativa não altera nada.
     */
    public void deactivate() {
        if (!this.active) {
            return;
        }

        this.active = false;
        touch();
    }

    /**
     * Reativa a conta. Ativar uma conta que já está ativa não altera nada.
     */
    public void activate() {
        if (this.active) {
            return;
        }

        this.active = true;
        touch();
    }

    // --- Private Domain Methods ---

    private void touch() {
        this.updatedAt = Instant.now();
    }

    // --- Validation Methods ---

    private static String validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("O nome é obrigatório.");
        }

        var trimmed = name.trim();

        if (trimmed.length() > NAME_MAX_LENGTH) {
            throw new ValidationException("O nome deve ter no máximo " + NAME_MAX_LENGTH + " caracteres.");
        }

        return trimmed;
    }

    private static Email validateEmail(Email email) {
        if (email == null) {
            throw new ValidationException("O e-mail é obrigatório.");
        }

        return email;
    }

    private static String validatePasswordHash(String passwordHash) {
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new ValidationException("A senha é obrigatória.");
        }

        return passwordHash;
    }

    private static Role validateRole(Role role) {
        if (role == null) {
            throw new ValidationException("A role é obrigatória.");
        }

        return role;
    }

}