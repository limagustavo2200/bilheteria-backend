package com.gustavo.bilheteria.core.identity.domain.entity;

import com.gustavo.bilheteria.core.identity.domain.enums.Role;
import com.gustavo.bilheteria.core.identity.domain.valueobject.Email;
import com.gustavo.bilheteria.core.shared.exception.ValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserTest {

    private static final Email EMAIL = new Email("ana@exemplo.com");
    private static final String PASSWORD_HASH = "$2a$10$hash-de-exemplo";
    private static final Instant CREATED_AT = Instant.parse("2026-12-01T10:15:30Z");

    // --- register ---

    @Test
    @DisplayName("o cadastro cria um comprador ativo, com id e datas preenchidos")
    void registerCreatesActiveBuyer() {
        var before = Instant.now();

        var user = User.register("Ana Souza", EMAIL, PASSWORD_HASH);

        assertThat(user.getId()).isNotNull();
        assertThat(user.getName()).isEqualTo("Ana Souza");
        assertThat(user.getEmail()).isEqualTo(EMAIL);
        assertThat(user.getPasswordHash()).isEqualTo(PASSWORD_HASH);
        assertThat(user.getRole()).isEqualTo(Role.BUYER);
        assertThat(user.isActive()).isTrue();
        assertThat(user.getCreatedAt()).isBetween(before, Instant.now());
        assertThat(user.getUpdatedAt()).isEqualTo(user.getCreatedAt());
    }

    @Test
    @DisplayName("cada cadastro gera um id diferente")
    void registerGeneratesDistinctIds() {
        var first = User.register("Ana Souza", EMAIL, PASSWORD_HASH);
        var second = User.register("Ana Souza", EMAIL, PASSWORD_HASH);

        assertThat(first.getId()).isNotEqualTo(second.getId());
    }

    @Test
    @DisplayName("remove espaços das pontas do nome")
    void trimsName() {
        var user = User.register("  Ana Souza  ", EMAIL, PASSWORD_HASH);

        assertThat(user.getName()).isEqualTo("Ana Souza");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    @DisplayName("rejeita nome nulo ou vazio")
    void rejectsBlankName(String name) {
        assertThatThrownBy(() -> User.register(name, EMAIL, PASSWORD_HASH))
                .isInstanceOf(ValidationException.class)
                .hasMessage("O nome é obrigatório.");
    }

    @Test
    @DisplayName("aceita nome com exatamente 120 caracteres")
    void acceptsNameAtMaxLength() {
        var name = "a".repeat(120);

        var user = User.register(name, EMAIL, PASSWORD_HASH);

        assertThat(user.getName()).hasSize(120);
    }

    @Test
    @DisplayName("rejeita nome com mais de 120 caracteres")
    void rejectsNameAboveMaxLength() {
        var name = "a".repeat(121);

        assertThatThrownBy(() -> User.register(name, EMAIL, PASSWORD_HASH))
                .isInstanceOf(ValidationException.class)
                .hasMessage("O nome deve ter no máximo 120 caracteres.");
    }

    @Test
    @DisplayName("rejeita e-mail nulo")
    void rejectsNullEmail() {
        assertThatThrownBy(() -> User.register("Ana Souza", null, PASSWORD_HASH))
                .isInstanceOf(ValidationException.class)
                .hasMessage("O e-mail é obrigatório.");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    @DisplayName("rejeita hash de senha nulo ou vazio")
    void rejectsBlankPasswordHash(String passwordHash) {
        assertThatThrownBy(() -> User.register("Ana Souza", EMAIL, passwordHash))
                .isInstanceOf(ValidationException.class)
                .hasMessage("A senha é obrigatória.");
    }

    // --- restore ---

    @Test
    @DisplayName("restore reconstrói o usuário com os dados informados")
    void restoreKeepsAllFields() {
        var id = UUID.randomUUID();
        var updatedAt = Instant.parse("2026-12-05T08:00:00Z");

        var user = User.restore(id, "Ana Souza", EMAIL, PASSWORD_HASH, Role.ADMIN, false, CREATED_AT, updatedAt);

        assertThat(user.getId()).isEqualTo(id);
        assertThat(user.getName()).isEqualTo("Ana Souza");
        assertThat(user.getEmail()).isEqualTo(EMAIL);
        assertThat(user.getPasswordHash()).isEqualTo(PASSWORD_HASH);
        assertThat(user.getRole()).isEqualTo(Role.ADMIN);
        assertThat(user.isActive()).isFalse();
        assertThat(user.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(user.getUpdatedAt()).isEqualTo(updatedAt);
    }

    // --- changeRole ---

    @Test
    @DisplayName("changeRole altera a role e atualiza a data de alteração")
    void changeRoleUpdatesRoleAndTimestamp() {
        var user = existingUser(Role.BUYER, true);

        user.changeRole(Role.ORGANIZER);

        assertThat(user.getRole()).isEqualTo(Role.ORGANIZER);
        assertThat(user.getUpdatedAt()).isAfter(CREATED_AT);
        assertThat(user.getCreatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    @DisplayName("changeRole com a mesma role não altera nada")
    void changeRoleToSameRoleDoesNothing() {
        var user = existingUser(Role.BUYER, true);

        user.changeRole(Role.BUYER);

        assertThat(user.getRole()).isEqualTo(Role.BUYER);
        assertThat(user.getUpdatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    @DisplayName("changeRole rejeita role nula")
    void changeRoleRejectsNull() {
        var user = existingUser(Role.BUYER, true);

        assertThatThrownBy(() -> user.changeRole(null))
                .isInstanceOf(ValidationException.class)
                .hasMessage("A role é obrigatória.");
    }

    // --- deactivate / activate ---

    @Test
    @DisplayName("deactivate desativa a conta e atualiza a data de alteração")
    void deactivateTurnsUserInactive() {
        var user = existingUser(Role.BUYER, true);

        user.deactivate();

        assertThat(user.isActive()).isFalse();
        assertThat(user.getUpdatedAt()).isAfter(CREATED_AT);
    }

    @Test
    @DisplayName("deactivate em conta já inativa não altera nada")
    void deactivateInactiveUserDoesNothing() {
        var user = existingUser(Role.BUYER, false);

        user.deactivate();

        assertThat(user.isActive()).isFalse();
        assertThat(user.getUpdatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    @DisplayName("activate reativa a conta e atualiza a data de alteração")
    void activateTurnsUserActive() {
        var user = existingUser(Role.BUYER, false);

        user.activate();

        assertThat(user.isActive()).isTrue();
        assertThat(user.getUpdatedAt()).isAfter(CREATED_AT);
    }

    @Test
    @DisplayName("activate em conta já ativa não altera nada")
    void activateActiveUserDoesNothing() {
        var user = existingUser(Role.BUYER, true);

        user.activate();

        assertThat(user.isActive()).isTrue();
        assertThat(user.getUpdatedAt()).isEqualTo(CREATED_AT);
    }

    // --- equals ---

    @Test
    @DisplayName("dois usuários com o mesmo id são iguais")
    void equalsById() {
        var id = UUID.randomUUID();

        var first = User.restore(id, "Ana Souza", EMAIL, PASSWORD_HASH, Role.BUYER, true, CREATED_AT, CREATED_AT);
        var second = User.restore(id, "Outro Nome", EMAIL, PASSWORD_HASH, Role.ADMIN, false, CREATED_AT, CREATED_AT);

        assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
    }

    // --- Helpers ---

    private static User existingUser(Role role, boolean active) {
        return User.restore(UUID.randomUUID(), "Ana Souza", EMAIL, PASSWORD_HASH, role, active, CREATED_AT, CREATED_AT);
    }

}
