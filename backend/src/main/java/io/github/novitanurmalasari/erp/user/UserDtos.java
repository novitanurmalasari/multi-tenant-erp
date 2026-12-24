package io.github.novitanurmalasari.erp.user;

import java.time.Instant;
import java.util.UUID;

import io.github.novitanurmalasari.erp.auth.AppUser;
import io.github.novitanurmalasari.erp.auth.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class UserDtos {

    private UserDtos() {
    }

    public record InviteUserRequest(
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull Role role) {
    }

    /** Both fields optional: only what is given changes. */
    public record UpdateUserRequest(Role role, Boolean active) {
    }

    /** @param invited true until the user has chosen a password through their invitation */
    public record UserResponse(UUID id, String fullName, String email, Role role, boolean active, boolean invited,
            Instant createdAt) {

        static UserResponse from(AppUser user) {
            return new UserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole(), user.isActive(),
                    user.isInvited(), user.getCreatedAt());
        }
    }
}
