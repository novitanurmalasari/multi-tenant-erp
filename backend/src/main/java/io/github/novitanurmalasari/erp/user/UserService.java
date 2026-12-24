package io.github.novitanurmalasari.erp.user;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.github.novitanurmalasari.erp.audit.AuditAction;
import io.github.novitanurmalasari.erp.audit.AuditLog;
import io.github.novitanurmalasari.erp.auth.AccountLinks;
import io.github.novitanurmalasari.erp.auth.AppUser;
import io.github.novitanurmalasari.erp.auth.AppUserRepository;
import io.github.novitanurmalasari.erp.auth.CurrentUser;
import io.github.novitanurmalasari.erp.auth.Role;
import io.github.novitanurmalasari.erp.auth.Tenant;
import io.github.novitanurmalasari.erp.auth.TenantProvisioning;
import io.github.novitanurmalasari.erp.auth.TenantRepository;
import io.github.novitanurmalasari.erp.common.BusinessException;
import io.github.novitanurmalasari.erp.tenant.CurrentTenant;
import io.github.novitanurmalasari.erp.user.UserDtos.InviteUserRequest;
import io.github.novitanurmalasari.erp.user.UserDtos.UpdateUserRequest;
import io.github.novitanurmalasari.erp.user.UserDtos.UserResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A company admin manages the users of their own company. Users live in the shared control
 * schema, so every query here is limited to the signed-in admin's company explicitly.
 */
@Service
class UserService {

    private final AppUserRepository users;
    private final TenantRepository tenants;
    private final AccountLinks links;
    private final AuditLog audit;
    private final Clock clock;

    UserService(AppUserRepository users, TenantRepository tenants, AccountLinks links, AuditLog audit, Clock clock) {
        this.users = users;
        this.tenants = tenants;
        this.links = links;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    List<UserResponse> list() {
        return users.findCompanyUsers(CurrentTenant.require()).stream().map(UserResponse::from).toList();
    }

    /** Adds the user without a password and e-mails them an invitation link to choose one. */
    @Transactional
    UserResponse invite(InviteUserRequest request) {
        if (!request.role().isCompanyRole()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ROLE", "A company user is ADMIN or STAFF");
        }
        String email = request.email().strip().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw TenantProvisioning.emailTaken();
        }
        Tenant company = tenants.findById(CurrentTenant.require()).orElseThrow();
        AppUser user = new AppUser(company, request.fullName().strip(), email, null, request.role(), clock.instant());
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw TenantProvisioning.emailTaken();
        }
        links.sendInvitation(user, CurrentUser.name());
        audit.record(AuditAction.USER_ADDED, company.getId(), email + " as " + request.role());
        return UserResponse.from(user);
    }

    /**
     * Changes a colleague's role or deactivates them. The company row is locked first, so two
     * admins demoting each other at the same moment cannot leave the company without an admin.
     */
    @Transactional
    UserResponse update(UUID id, UpdateUserRequest request) {
        if (request.role() != null && !request.role().isCompanyRole()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ROLE", "A company user is ADMIN or STAFF");
        }
        UUID companyId = CurrentTenant.require();
        tenants.lockById(companyId).orElseThrow(); // lock first, so the user and the count below are current
        AppUser user = colleague(id, "change");
        boolean staysAdmin = (request.role() == null ? user.getRole() : request.role()) == Role.ADMIN
                && (request.active() == null ? user.isActive() : request.active());
        if (!staysAdmin && users.countOtherActiveAdmins(companyId, user.getId()) == 0) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "LAST_ADMIN",
                    "The company needs at least one active admin");
        }
        Instant now = clock.instant();
        if (request.role() != null && request.role() != user.getRole()) {
            audit.record(AuditAction.USER_ROLE_CHANGED, companyId, user.getEmail() + ": " + user.getRole() + " -> "
                    + request.role());
            user.changeRole(request.role(), now);
        }
        if (request.active() != null && request.active() != user.isActive()) {
            audit.record(request.active() ? AuditAction.USER_REACTIVATED : AuditAction.USER_DEACTIVATED, companyId,
                    user.getEmail());
            user.changeActive(request.active(), now);
        }
        return UserResponse.from(user);
    }

    /** Sends the invitation again, with a new link; the earlier link stops working. */
    @Transactional
    UserResponse resendInvitation(UUID id) {
        AppUser user = colleague(id, "invite");
        if (!user.isInvited()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "ALREADY_ACTIVE",
                    "This user has already chosen a password. Send a password reset link instead.");
        }
        links.sendInvitation(user, CurrentUser.name());
        audit.record(AuditAction.USER_INVITATION_RESENT, CurrentTenant.require(), user.getEmail());
        return UserResponse.from(user);
    }

    /**
     * E-mails a colleague a link to choose a new password. The admin never sees or chooses the
     * password. Their current password and sessions stay until the new one is set; to lock
     * someone out at once, deactivate them.
     */
    @Transactional
    UserResponse sendPasswordReset(UUID id) {
        AppUser user = colleague(id, "reset the password of");
        if (user.isInvited()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "STILL_INVITED",
                    "This user has not chosen a password yet. Send the invitation again instead.");
        }
        if (!user.isActive()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "USER_INACTIVE",
                    "Reactivate this user before sending a reset link.");
        }
        links.sendPasswordReset(user);
        audit.record(AuditAction.USER_PASSWORD_RESET, CurrentTenant.require(), user.getEmail());
        return UserResponse.from(user);
    }

    /** A user of the signed-in admin's company, but not the admin themselves. */
    private AppUser colleague(UUID id, String action) {
        if (id.equals(CurrentUser.id())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "OWN_ACCOUNT",
                    "You cannot %s your own account here".formatted(action));
        }
        return users.findCompanyUser(id, CurrentTenant.require())
                .orElseThrow(() -> BusinessException.notFound("user", id));
    }
}
