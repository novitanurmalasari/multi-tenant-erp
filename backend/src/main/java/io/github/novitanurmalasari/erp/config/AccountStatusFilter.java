package io.github.novitanurmalasari.erp.config;

import java.io.IOException;
import java.util.List;

import io.github.novitanurmalasari.erp.auth.TokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * A JWT stays valid until it expires, so on its own it cannot be taken back. This filter
 * checks, for every request with a token, the current state of the account in the
 * database (one primary-key lookup): a deactivated user, a suspended company, or a token
 * issued before the last password change, reset or role change (an older session
 * version) is refused straight away.
 *
 * <p>It also puts the user and company into the log context (MDC), so every log line of
 * the request can be traced to them.
 */
class AccountStatusFilter extends OncePerRequestFilter {

    private final JdbcTemplate jdbc;
    private final ProblemWriter problems;

    AccountStatusFilter(JdbcTemplate jdbc, ProblemWriter problems) {
        this.jdbc = jdbc;
        this.problems = problems;
    }

    private record AccountState(boolean active, int sessionVersion, String tenantId, String companyStatus) {
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            chain.doFilter(request, response);
            return;
        }
        List<AccountState> found = jdbc.query("""
                SELECT u.active, u.session_version, u.tenant_id, t.status
                FROM public.users u LEFT JOIN public.tenants t ON t.id = u.tenant_id
                WHERE u.id = ?::uuid
                """, (rs, row) -> new AccountState(rs.getBoolean(1), rs.getInt(2), rs.getString(3), rs.getString(4)),
                token.getToken().getSubject());
        Object session = token.getToken().getClaims().get(TokenService.SESSION_CLAIM);

        if (found.isEmpty() || !found.getFirst().active() || !(session instanceof Number number)
                || number.intValue() != found.getFirst().sessionVersion()) {
            reject(request, response, HttpStatus.UNAUTHORIZED, "SESSION_ENDED",
                    "Your session has ended. Please sign in again.");
            return;
        }
        AccountState account = found.getFirst();
        if ("SUSPENDED".equals(account.companyStatus())) {
            reject(request, response, HttpStatus.UNAUTHORIZED, "TENANT_SUSPENDED",
                    "This company's workspace is suspended. Please contact support.");
            return;
        }
        MDC.put("userId", token.getToken().getSubject());
        if (account.tenantId() != null) {
            MDC.put("tenantId", account.tenantId());
        }
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove("userId");
            MDC.remove("tenantId");
        }
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String code,
            String detail) throws IOException {
        SecurityContextHolder.clearContext();
        problems.write(request, response, status, code, detail);
    }
}
