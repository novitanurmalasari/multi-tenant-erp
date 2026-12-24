package io.github.novitanurmalasari.erp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.novitanurmalasari.erp.common.BusinessException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class PasswordPolicyTests {

    private final PasswordPolicy policy = new PasswordPolicy();

    @ParameterizedTest
    @ValueSource(strings = { "short1", "password", "Password123", "12345678", "aaaaaaaaaa", "ababababab",
            "rahasia123", "BISMILLAH" })
    void refusesShortCommonAndRepetitivePasswords(String password) {
        assertWeak(password, "ana@example.com");
    }

    @Test
    void refusesThePartOfTheEmailBeforeTheAt() {
        assertWeak("novita2026!", "novita@example.com");
    }

    @Test
    void countsTheLimitInBytesNotCharacters() {
        String emoji = "🔒".repeat(19); // 19 characters, 76 bytes in UTF-8
        assertThat(PasswordPolicy.tooLong(emoji)).isTrue();
        assertWeak(emoji, "ana@example.com");
        assertThat(PasswordPolicy.tooLong("a".repeat(72))).isFalse();
    }

    @Test
    void acceptsAReasonablePassword() {
        assertThatCode(() -> policy.check("kopi-susu-tiga-gelas", "ana@example.com")).doesNotThrowAnyException();
        assertThatCode(() -> policy.check("Kucing#Oren7", null)).doesNotThrowAnyException();
    }

    private void assertWeak(String password, String email) {
        assertThatThrownBy(() -> policy.check(password, email))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.code()).isEqualTo("WEAK_PASSWORD"));
    }
}
