package io.github.novitanurmalasari.erp.platform;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import io.github.novitanurmalasari.erp.auth.TenantStatus;
import io.github.novitanurmalasari.erp.platform.PlatformDtos.CompanyResponse;
import io.github.novitanurmalasari.erp.platform.PlatformDtos.OnboardCompanyRequest;
import io.github.novitanurmalasari.erp.platform.PlatformDtos.OnboardedCompany;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Platform administrators only (see SecurityConfig). */
@RestController
@RequestMapping("/api/platform/companies")
@Tag(name = "Platform administration")
class PlatformController {

    private final PlatformService platform;

    PlatformController(PlatformService platform) {
        this.platform = platform;
    }

    @GetMapping
    @Operation(summary = "All companies with status, user count and schema migration state")
    List<CompanyResponse> list() {
        return platform.list();
    }

    @PostMapping
    @Operation(summary = "Onboard a company: create its schema and invite its first admin by e-mail")
    ResponseEntity<OnboardedCompany> onboard(@Valid @RequestBody OnboardCompanyRequest request) {
        OnboardedCompany created = platform.onboard(request);
        return ResponseEntity.created(URI.create("/api/platform/companies/" + created.company().id())).body(created);
    }

    @PostMapping("/{id}/suspend")
    @Operation(summary = "Suspend a company: its users cannot sign in and current sessions end")
    CompanyResponse suspend(@PathVariable UUID id) {
        return platform.changeStatus(id, TenantStatus.SUSPENDED);
    }

    @PostMapping("/{id}/activate")
    @Operation(summary = "Reactivate a suspended company")
    CompanyResponse activate(@PathVariable UUID id) {
        return platform.changeStatus(id, TenantStatus.ACTIVE);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a suspended company with all its data")
    ResponseEntity<Void> delete(@PathVariable UUID id) {
        platform.delete(id);
        return ResponseEntity.noContent().build();
    }
}
