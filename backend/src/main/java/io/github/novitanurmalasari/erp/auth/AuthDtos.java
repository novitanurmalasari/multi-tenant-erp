package io.github.novitanurmalasari.erp.auth;

import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(max = 150) String companyName,
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password) {
    }

    public record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {
    }

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 72) String currentPassword,
            @NotBlank @Size(min = 8, max = 72) String newPassword) {
    }

    /** Asks for a password reset link; answered the same whether the e-mail is known or not. */
    public record PasswordResetRequest(@NotBlank @Email @Size(max = 254) String email) {
    }

    /** The token from an invitation or password reset link. */
    public record LinkRequest(@NotBlank @Size(max = 100) String token) {
    }

    public record SetPasswordRequest(
            @NotBlank @Size(max = 100) String token,
            @NotBlank @Size(min = 8, max = 72) String password) {
    }

    /** What the page behind a link shows before the password is chosen. */
    public record LinkInfo(AccountTokens.Purpose purpose, String fullName, String email, String companyName) {
    }

    /** What the sign-in page needs to know before anyone signs in. */
    public record AuthOptions(boolean signupEnabled) {
    }

    /**
     * The access token is also in the body for API clients (Swagger, scripts); the web app
     * ignores it and relies on the HttpOnly cookie, which scripts in the page cannot read.
     */
    public record TokenResponse(String accessToken, String tokenType, long expiresIn, UserInfo user) {
    }

    /** Answer to a refresh: deliberately without the token, which only travels in the cookie. */
    public record SessionResponse(long expiresIn, UserInfo user) {
    }

    /** tenantId and companyName are null for a SUPER_ADMIN. */
    public record UserInfo(UUID id, String fullName, String email, Role role, UUID tenantId, String companyName) {

        public static UserInfo from(AppUser user) {
            Tenant tenant = user.getTenant();
            return new UserInfo(user.getId(), user.getFullName(), user.getEmail(), user.getRole(),
                    tenant == null ? null : tenant.getId(), tenant == null ? null : tenant.getName());
        }
    }
}
