package io.github.novitanurmalasari.erp.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

class GlobalExceptionHandlerTests {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/invoices");

    @AfterEach
    void clearContext() {
        MDC.clear();
    }

    @Test
    void anUnexpectedErrorGivesAReferenceToTheLogLineButNoInternals() throws Exception {
        MDC.put("requestId", "6fbc2f0418e8bfef");
        ProblemDetail problem = handler.handleUnexpected(new IllegalStateException("db password is hunter2"), request);

        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(problem.getProperties()).containsEntry("code", "INTERNAL_ERROR").containsEntry("requestId", "6fbc2f0418e8bfef");
        assertThat(problem.getDetail()).contains("6fbc2f0418e8bfef").doesNotContain("hunter2");
    }

    @Test
    void securityExceptionsAreLeftToSpringSecurity() {
        assertThatThrownBy(() -> handler.handleUnexpected(new AccessDeniedException("no"), request))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> handler.handleUnexpected(new BadCredentialsException("no"), request))
                .isInstanceOf(BadCredentialsException.class);
    }
}
