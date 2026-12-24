package io.github.novitanurmalasari.erp.auth;

import java.time.Clock;
import java.time.Instant;

import io.github.novitanurmalasari.erp.common.BusinessException;
import io.github.novitanurmalasari.erp.tenant.TenantSchemas;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Creates a company, for self sign-up and for onboarding by the platform admin alike: its
 * schema with all business tables, then the tenant row and its first administrator.
 * Creating the schema (DDL) happens outside the transaction, so if saving the company fails
 * afterwards, the new schema is dropped again and nothing is left behind.
 */
@Component
public class TenantProvisioning {

    private final TenantRepository tenants;
    private final AppUserRepository users;
    private final TenantSchemas schemas;
    private final TransactionTemplate transaction;
    private final Clock clock;

    TenantProvisioning(TenantRepository tenants, AppUserRepository users, TenantSchemas schemas,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.tenants = tenants;
        this.users = users;
        this.schemas = schemas;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * @param passwordHash the admin's password hash, or null to invite the admin: they choose
     *                     their password through the link sent to them
     */
    public AppUser createCompany(String companyName, String adminName, String adminEmail, String passwordHash) {
        String email = adminEmail.strip().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw emailTaken();
        }
        Instant now = clock.instant();
        Tenant tenant = new Tenant(companyName.strip(), now);
        schemas.create(tenant.getId());
        try {
            return transaction.execute(status -> {
                tenants.save(tenant);
                return users.saveAndFlush(new AppUser(tenant, adminName.strip(), email, passwordHash, Role.ADMIN,
                        now));
            });
        } catch (DataIntegrityViolationException e) {
            schemas.drop(tenant.getId());
            throw emailTaken(); // registered by a parallel request a moment ago
        } catch (RuntimeException e) {
            schemas.drop(tenant.getId());
            throw e;
        }
    }

    public static BusinessException emailTaken() {
        return new BusinessException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "This e-mail is already registered");
    }
}
