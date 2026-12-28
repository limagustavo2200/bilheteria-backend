package com.gustavo.bilheteria.core.identity.domain.valueobject;

import com.gustavo.bilheteria.core.shared.exception.ValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmailTest {

    @Test
    @DisplayName("aceita um e-mail válido")
    void acceptsValidEmail() {
        var email = new Email("ana@exemplo.com");

        assertThat(email.value()).isEqualTo("ana@exemplo.com");
    }

    @Test
    @DisplayName("remove espaços das pontas e converte para minúsculas")
    void normalizesValue() {
        var email = new Email("  Ana@Exemplo.COM ");

        assertThat(email.value()).isEqualTo("ana@exemplo.com");
    }

    @Test
    @DisplayName("dois e-mails com o mesmo valor normalizado são iguais")
    void equalsByNormalizedValue() {
        assertThat(new Email("ANA@exemplo.com")).isEqualTo(new Email("ana@exemplo.com"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    @DisplayName("rejeita valor nulo ou vazio")
    void rejectsNullOrBlank(String value) {
        assertThatThrownBy(() -> new Email(value))
                .isInstanceOf(ValidationException.class)
                .hasMessage("O e-mail é obrigatório.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ana", "ana@", "@exemplo.com", "ana@exemplo", "ana exemplo@teste.com", "ana@@exemplo.com", "anaexemplo.com.br"})
    @DisplayName("rejeita formato inválido")
    void rejectsInvalidFormat(String value) {
        assertThatThrownBy(() -> new Email(value))
                .isInstanceOf(ValidationException.class)
                .hasMessage("O e-mail informado é inválido.");
    }

}