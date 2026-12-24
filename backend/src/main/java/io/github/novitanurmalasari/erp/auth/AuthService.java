package io.github.novitanurmalasari.erp.auth;

import java.time.Clock;
import java.util.UUID;

import io.github.novitanurmalasari.erp.audit.AuditAction;
import io.github.novitanurmalasari.erp.audit.AuditLog;
import io.github.novitanurmalasari.erp.auth.AuthDtos.ChangePasswordRequest;
import io.github.novitanurmalasari.erp.auth.AuthDtos.LinkInfo;
import io.github.novitanurmalasari.erp.auth.AuthDtos.LoginRequest;
import io.github.novitanurmalasari.erp.auth.AuthDtos.RegisterRequest;
import io.github.novitanurmalasari.erp.auth.AuthDtos.SetPasswordRequest;
import io.github.novitanurmalasari.erp.auth.AuthDtos.TokenResponse;
import io.github.novitanurmalasari.erp.auth.AuthDtos.UserInfo;
import io.github.novitanurmalasari.erp.common.BusinessException;
import io.github.novitanurmalasari.erp.common.ClientIp;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AuthService {

    /** A new access token for the body and cookie, and a refresh token for its cookie. */
    record Session(TokenResponse tokens, String refreshToken) {
    }

    private final AppUserRepository users;
    private final TenantProvisioning provisioning;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final TokenService tokens;
    private final RefreshTokens refreshTokens;
    private final AccountTokens accountTokens;
    private final AccountLinks links;
    private final AuthRateLimits rateLimits;
    private final SignupProperties signup;
    private final AuditLog audit;
    private final MeterRegistry metrics;
    private final Clock clock;
    /** Checked when the e-mail is unknown, so both cases take the same time. */
    private final String dummyHash;

    AuthService(AppUserRepository users, TenantProvisioning provisioning, PasswordEncoder passwordEncoder,
            PasswordPolicy passwordPolicy, TokenService tokens, RefreshTokens refreshTokens,
            AccountTokens accountTokens, AccountLinks links, AuthRateLimits rateLimits, SignupProperties signup,
            AuditLog audit, MeterRegistry metrics, Clock clock) {
        this.users = users;
        this.provisioning = provisioning;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.tokens = tokens;
        this.refreshTokens = refreshTokens;
        this.accountTokens = accountTokens;
        this.links = links;
        this.rateLimits = rateLimits;
        this.signup = signup;
        this.audit = audit;
        this.metrics = metrics;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("timing-equaliser");
    }

    /** Self sign-up: a new company with the caller as its first administrator. */
    Session register(RegisterRequest request) {
        if (!signup.enabled()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "SIGNUP_DISABLED",
                    "New companies are set up by the platform administrator. Please contact us.");
        }
        passwordPolicy.check(request.password(), request.email());
        rateLimits.startSignup(ClientIp.current());
        AppUser admin = provisioning.createCompany(request.companyName(), request.fullName(), request.email(),
                passwordEncoder.encode(request.password()));
        audit.recordSeparately(AuditAction.COMPANY_REGISTERED, admin.getTenant().getId(), admin.getId(),
                admin.getFullName(), admin.getTenant().getName() + " (self sign-up)");
        return newSession(admin);
    }

    /**
     * Not one transaction: a failed sign-in is written to the audit log in a transaction
     * of its own, so it stays although the request ends with an error.
     */
    Session login(LoginRequest request) {
        String email = request.email().strip();
        String ip = ClientIp.current();
        try {
            rateLimits.startLogin(email, ip);
        } catch (BusinessException e) {
            countLogin("blocked");
            audit.recordSeparately(AuditAction.LOGIN_BLOCKED, null, null, null, email);
            throw e;
        }
        AppUser user = users.findByEmailIgnoreCase(email).orElse(null);
        // An unknown e-mail and an invited user without password are checked against a
        // dummy hash: same answer, same time.
        boolean hasPassword = user != null && !user.isInvited();
        String hash = hasPassword ? user.getPasswordHash() : dummyHash;
        // BCrypt refuses input over 72 bytes; such a password cannot be right anyway.
        boolean matches = !PasswordPolicy.tooLong(request.password())
                && passwordEncoder.matches(request.password(), hash);
        if (!matches || !hasPassword) {
            countLogin("failure");
            audit.recordSeparately(AuditAction.LOGIN_FAILED, user == null ? null : tenantId(user),
                    user == null ? null : user.getId(), null, email);
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                    "E-mail or password is wrong");
        }
        rateLimits.loginSucceeded(email, ip);
        // Only told after the right password, so these answers reveal nothing to a guesser.
        requireUsable(user);
        countLogin("success");
        audit.recordSeparately(AuditAction.LOGIN_SUCCEEDED, tenantId(user), user.getId(), user.getFullName(), email);
        return newSession(user);
    }

    /**
     * Exchanges a refresh token for a new access token and a new refresh token (rotation).
     * The account is checked again, so a deactivated user or suspended company is out at once.
     */
    Session refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw sessionEnded();
        }
        RefreshTokens.Result result = refreshTokens.rotate(refreshToken);
        if (result instanceof RefreshTokens.Superseded) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "REFRESH_SUPERSEDED",
                    "This session was refreshed by another request a moment ago. Retry.");
        }
        if (result instanceof RefreshTokens.Rejected rejected) {
            if (rejected.reuseDetected()) {
                audit.recordSeparately(AuditAction.SESSION_TOKEN_REUSED, null, null, null,
                        "refresh token used twice; every session of that sign-in was ended");
            }
            throw sessionEnded();
        }
        RefreshTokens.Rotated rotated = (RefreshTokens.Rotated) result;
        AppUser user = users.findWithTenantById(rotated.userId()).orElseThrow(AuthService::sessionEnded);
        if (!user.isActive() || user.getSessionVersion() != rotated.sessionVersion() || suspended(user)) {
            refreshTokens.revokeFamily(rotated.familyId());
            throw sessionEnded();
        }
        return new Session(tokenResponse(user), refreshTokens.issue(user, rotated.familyId()));
    }

    /** Ends this browser's session; the access token expires within minutes on its own. */
    void logout(String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokens.revoke(refreshToken);
        }
    }

    @Transactional(readOnly = true)
    UserInfo me(UUID userId) {
        return UserInfo.from(find(userId));
    }

    /** Replaces the password, ends every other session and returns a fresh one for this browser. */
    @Transactional
    Session changePassword(UUID userId, ChangePasswordRequest request) {
        AppUser user = find(userId);
        if (PasswordPolicy.tooLong(request.currentPassword())
                || !passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "WRONG_PASSWORD",
                    "The current password is wrong");
        }
        if (request.newPassword().equals(request.currentPassword())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "SAME_PASSWORD",
                    "Choose a password different from the current one");
        }
        passwordPolicy.check(request.newPassword(), user.getEmail());
        user.changePassword(passwordEncoder.encode(request.newPassword()), clock.instant());
        users.flush();
        refreshTokens.revokeAll(user.getId());
        audit.record(AuditAction.PASSWORD_CHANGED, tenantId(user), user.getEmail());
        return newSession(user);
    }

    /** Who a link is for, so the page can greet them; without using the link up. */
    @Transactional(readOnly = true)
    LinkInfo inspectLink(String token) {
        AccountTokens.Pending pending = accountTokens.find(token).orElseThrow(AuthService::linkInvalid);
        AppUser user = usableLinkOwner(pending);
        return new LinkInfo(pending.purpose(), user.getFullName(), user.getEmail(),
                user.getTenant() == null ? null : user.getTenant().getName());
    }

    /**
     * Sets the password with an invitation or reset link and signs the user in. The password
     * is checked first, so a weak one does not use the link up; using it up is one atomic
     * UPDATE, so the same link sent twice at once works only once.
     */
    @Transactional
    Session setPassword(SetPasswordRequest request) {
        AccountTokens.Pending pending = accountTokens.find(request.token()).orElseThrow(AuthService::linkInvalid);
        AppUser user = usableLinkOwner(pending);
        passwordPolicy.check(request.password(), user.getEmail());
        if (!accountTokens.consume(request.token())) {
            throw linkInvalid();
        }
        accountTokens.invalidateAll(user.getId());
        boolean firstPassword = user.isInvited();
        user.changePassword(passwordEncoder.encode(request.password()), clock.instant());
        users.flush();
        refreshTokens.revokeAll(user.getId());
        audit.recordAs(firstPassword ? AuditAction.ACCOUNT_ACTIVATED : AuditAction.PASSWORD_CHANGED, tenantId(user),
                user.getId(), user.getFullName(), user.getEmail() + (firstPassword ? "" : " (reset link)"));
        return newSession(user);
    }

    /**
     * "Forgot password": e-mails a reset link (or the invitation again, for a user who never
     * chose a password). The answer is the same whether the e-mail is known or not, and the
     * e-mail is sent in the background, so the answer does not tell who has an account.
     */
    @Transactional
    void requestPasswordReset(String email) {
        String address = email.strip();
        rateLimits.startPasswordReset(address, ClientIp.current());
        users.findByEmailIgnoreCase(address)
                .filter(user -> user.isActive() && !suspended(user))
                .ifPresent(user -> {
                    if (user.isInvited()) {
                        links.sendInvitation(user, "Your company administrator");
                    } else {
                        links.sendPasswordReset(user);
                    }
                    audit.recordAs(AuditAction.PASSWORD_RESET_REQUESTED, tenantId(user), user.getId(),
                            user.getFullName(), user.getEmail());
                });
    }

    private AppUser usableLinkOwner(AccountTokens.Pending pending) {
        AppUser user = users.findWithTenantById(pending.userId()).orElseThrow(AuthService::linkInvalid);
        if (!user.isActive() || suspended(user)) {
            throw linkInvalid();
        }
        return user;
    }

    private void requireUsable(AppUser user) {
        if (!user.isActive()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                    "This account has been deactivated. Ask your company administrator.");
        }
        if (suspended(user)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "TENANT_SUSPENDED",
                    "This company's workspace is suspended. Please contact support.");
        }
    }

    private static boolean suspended(AppUser user) {
        return user.getTenant() != null && user.getTenant().getStatus() == TenantStatus.SUSPENDED;
    }

    private AppUser find(UUID userId) {
        return users.findWithTenantById(userId).orElseThrow(() -> BusinessException.notFound("user", userId));
    }

    private static UUID tenantId(AppUser user) {
        return user.getTenant() == null ? null : user.getTenant().getId();
    }

    private Session newSession(AppUser user) {
        return new Session(tokenResponse(user), refreshTokens.issue(user, null));
    }

    private TokenResponse tokenResponse(AppUser user) {
        return new TokenResponse(tokens.issue(user), "Bearer", tokens.ttlSeconds(), UserInfo.from(user));
    }

    private void countLogin(String outcome) {
        metrics.counter("erp.logins", "outcome", outcome).increment();
    }

    private static BusinessException sessionEnded() {
        return new BusinessException(HttpStatus.UNAUTHORIZED, "SESSION_ENDED",
                "Your session has ended. Please sign in again.");
    }

    private static BusinessException linkInvalid() {
        return new BusinessException(HttpStatus.GONE, "LINK_INVALID",
                "This link has expired or was already used. Ask for a new one.");
    }
}
