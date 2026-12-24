package io.github.novitanurmalasari.erp.platform;

import java.time.Instant;
import java.util.UUID;

import io.github.novitanurmalasari.erp.auth.TenantStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class PlatformDtos {

    private PlatformDtos() {
    }

    public record OnboardCompanyRequest(
            @NotBlank @Size(max = 150) String companyName,
            @NotBlank @Size(max = 150) String adminName,
            @NotBlank @Email @Size(max = 254) String adminEmail) {
    }

    /**
     * @param schemaVersion  latest migration applied to the company's schema
     * @param pendingMigrations migrations not yet applied (0 when up to date)
     */
    public record CompanyResponse(UUID id, String name, String schemaName, TenantStatus status,
            Instant statusChangedAt, Instant createdAt, long users, String schemaVersion, int pendingMigrations) {
    }

    /** The admin receives an invitation e-mail to choose their password. */
    public record OnboardedCompany(CompanyResponse company, String adminEmail) {
    }
}
