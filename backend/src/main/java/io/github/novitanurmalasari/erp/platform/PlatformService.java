package io.github.novitanurmalasari.erp.platform;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import io.github.novitanurmalasari.erp.audit.AuditAction;
import io.github.novitanurmalasari.erp.audit.AuditLog;
import io.github.novitanurmalasari.erp.auth.AccountLinks;
import io.github.novitanurmalasari.erp.auth.AppUser;
import io.github.novitanurmalasari.erp.auth.AppUserRepository;
import io.github.novitanurmalasari.erp.auth.AppUserRepository.UserCount;
import io.github.novitanurmalasari.erp.auth.Tenant;
import io.github.novitanurmalasari.erp.auth.TenantProvisioning;
import io.github.novitanurmalasari.erp.auth.TenantRepository;
import io.github.novitanurmalasari.erp.auth.TenantStatus;
import io.github.novitanurmalasari.erp.common.BusinessException;
import io.github.novitanurmalasari.erp.platform.PlatformDtos.CompanyResponse;
import io.github.novitanurmalasari.erp.platform.PlatformDtos.OnboardCompanyRequest;
import io.github.novitanurmalasari.erp.platform.PlatformDtos.OnboardedCompany;
import io.github.novitanurmalasari.erp.tenant.TenantSchemas;
import io.github.novitanurmalasari.erp.tenant.TenantSchemas.MigrationState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Work of the platform administrator. It manages companies, never their business data: a
 * platform admin's token carries no company, so it cannot open any company schema.
 */
@Service
class PlatformService {

    private static final Logger log = LoggerFactory.getLogger(PlatformService.class);

    private final TenantRepository tenants;
    private final AppUserRepository users;
    private final TenantProvisioning provisioning;
    private final TenantSchemas schemas;
    private final AccountLinks links;
    private final TransactionTemplate transaction;
    private final AuditLog audit;
    private final Clock clock;

    PlatformService(TenantRepository tenants, AppUserRepository users, TenantProvisioning provisioning,
            TenantSchemas schemas, AccountLinks links, PlatformTransactionManager transactionManager, AuditLog audit, Clock clock) {
        this.tenants = tenants;
        this.users = users;
        this.provisioning = provisioning;
        this.schemas = schemas;
        this.links = links;
        this.transaction = new TransactionTemplate(transactionManager);
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    List<CompanyResponse> list() {
        Map<UUID, Long> userCounts = users.countByTenant().stream()
                .collect(Collectors.toMap(UserCount::getTenantId, UserCount::getUsers));
        return tenants.findAllByOrderByCreatedAtDesc().stream()
                .map(tenant -> response(tenant, userCounts.getOrDefault(tenant.getId(), 0L)))
                .toList();
    }

    /** Sets up a company for a customer; its admin is e-mailed an invitation to choose a password. */
    OnboardedCompany onboard(OnboardCompanyRequest request) {
        AppUser admin = provisioning.createCompany(request.companyName(), request.adminName(), request.adminEmail(),
                null);
        links.sendInvitation(admin, "The Mini ERP team");
        audit.record(AuditAction.COMPANY_ONBOARDED, admin.getTenant().getId(),
                admin.getTenant().getName() + ", admin " + admin.getEmail());
        return new OnboardedCompany(response(admin.getTenant(), 1), admin.getEmail());
    }

    @Transactional
    CompanyResponse changeStatus(UUID id, TenantStatus status) {
        Tenant tenant = tenants.lockById(id).orElseThrow(() -> BusinessException.notFound("company", id));
        if (tenant.getStatus() != status) {
            audit.record(status == TenantStatus.SUSPENDED ? AuditAction.COMPANY_SUSPENDED : AuditAction.COMPANY_ACTIVATED,
                    id, tenant.getName());
        }
        tenant.changeStatus(status, clock.instant());
        return response(tenant, users.findCompanyUsers(id).size());
    }

    /**
     * Deletes a company for good: its users, its record and its schema with all data. Only a
     * suspended company can be deleted, so it always takes two deliberate steps.
     */
    void delete(UUID id) {
        Tenant tenant = transaction.execute(status -> {
            Tenant locked = tenants.lockById(id).orElseThrow(() -> BusinessException.notFound("company", id));
            if (locked.getStatus() != TenantStatus.SUSPENDED) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "COMPANY_NOT_SUSPENDED",
                        "Suspend the company before deleting it");
            }
            users.deleteByTenantId(id);
            audit.record(AuditAction.COMPANY_DELETED, id, locked.getName() + ", schema " + locked.getSchemaName());
            tenants.delete(locked);
            return locked;
        });
        schemas.drop(tenant.getId());
        log.info("Company {} deleted with schema {}", tenant.getName(), tenant.getSchemaName());
    }

    private CompanyResponse response(Tenant tenant, long userCount) {
        MigrationState migrations = schemas.migrationState(tenant.getSchemaName());
        return new CompanyResponse(tenant.getId(), tenant.getName(), tenant.getSchemaName(), tenant.getStatus(),
                tenant.getStatusChangedAt(), tenant.getCreatedAt(), userCount, migrations.version(),
                migrations.pending());
    }
}
