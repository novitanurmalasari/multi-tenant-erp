package io.github.novitanurmalasari.erp.auth;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import io.github.novitanurmalasari.erp.common.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Rules for a password a person chooses. BCrypt only reads the first 72 bytes and refuses
 * longer input, so the limit is counted in UTF-8 bytes, not characters: 30 emoji are 30
 * characters but 120 bytes.
 */
@Component
public class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_BYTES = 72;

    /** The most used passwords, which every guessing tool tries first. */
    private static final Set<String> COMMON = Set.of("password", "password1", "password12", "password123",
            "passw0rd", "12345678", "123456789", "1234567890", "87654321", "11111111", "00000000", "88888888",
            "qwerty12", "qwerty123", "qwertyuiop", "asdfghjkl", "abc12345", "abcd1234", "iloveyou", "welcome1",
            "letmein1", "admin123", "admin1234", "administrator", "sayang123", "bismillah", "indonesia",
            "jakarta123", "rahasia123", "changeme", "default1");

    public static boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES;
    }

    /** @param email the account's e-mail; a password built from it is easy to guess */
    public void check(String password, String email) {
        if (password.length() < MIN_LENGTH) {
            throw weak("Use at least %d characters.".formatted(MIN_LENGTH));
        }
        if (tooLong(password)) {
            throw weak("Use at most %d bytes (fewer when using emoji or non-Latin letters).".formatted(MAX_BYTES));
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (COMMON.contains(lower) || lower.chars().distinct().count() < 3) {
            throw weak("This password is too common. Choose a less predictable one.");
        }
        String name = email == null ? "" : email.toLowerCase(Locale.ROOT).split("@")[0];
        if (name.length() >= 4 && lower.contains(name)) {
            throw weak("Do not use your e-mail address in the password.");
        }
    }

    private static BusinessException weak(String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "WEAK_PASSWORD", message);
    }
}
