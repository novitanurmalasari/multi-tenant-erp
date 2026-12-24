package io.github.novitanurmalasari.erp.auth;

import io.github.novitanurmalasari.erp.auth.AuthDtos.AuthOptions;
import io.github.novitanurmalasari.erp.auth.AuthDtos.ChangePasswordRequest;
import io.github.novitanurmalasari.erp.auth.AuthDtos.LinkInfo;
import io.github.novitanurmalasari.erp.auth.AuthDtos.LinkRequest;
import io.github.novitanurmalasari.erp.auth.AuthDtos.LoginRequest;
import io.github.novitanurmalasari.erp.auth.AuthDtos.PasswordResetRequest;
import io.github.novitanurmalasari.erp.auth.AuthDtos.RegisterRequest;
import io.github.novitanurmalasari.erp.auth.AuthDtos.SessionResponse;
import io.github.novitanurmalasari.erp.auth.AuthDtos.SetPasswordRequest;
import io.github.novitanurmalasari.erp.auth.AuthDtos.TokenResponse;
import io.github.novitanurmalasari.erp.auth.AuthDtos.UserInfo;
import io.github.novitanurmalasari.erp.auth.AuthService.Session;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Auth")
public class AuthController {

    private final AuthService auth;
    private final SignupProperties signup;
    private final SessionCookies cookies;

    AuthController(AuthService auth, SignupProperties signup, SessionCookies cookies) {
        this.auth = auth;
        this.signup = signup;
        this.cookies = cookies;
    }

    @GetMapping("/api/auth/options")
    @SecurityRequirements
    @Operation(summary = "Whether self sign-up is open, so the sign-in page can offer it")
    AuthOptions options() {
        return new AuthOptions(signup.enabled());
    }

    @PostMapping("/api/auth/register")
    @SecurityRequirements
    @Operation(summary = "Register a company and its first admin (if self sign-up is enabled)")
    ResponseEntity<TokenResponse> register(@Valid @RequestBody RegisterRequest request) {
        return withCookies(HttpStatus.CREATED, auth.register(request));
    }

    @PostMapping("/api/auth/login")
    @SecurityRequirements
    @Operation(summary = "Sign in: sets the session cookies; the access token is also in the body for API clients")
    ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return withCookies(HttpStatus.OK, auth.login(request));
    }

    @PostMapping("/api/auth/refresh")
    @SecurityRequirements
    @Operation(summary = "Exchange the refresh cookie for new session cookies (the old refresh token stops working)")
    ResponseEntity<SessionResponse> refresh(@CookieValue(name = SessionCookies.REFRESH, required = false) String token) {
        Session session = auth.refresh(token);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookies.access(session.tokens().accessToken()).toString())
                .header(HttpHeaders.SET_COOKIE, cookies.refresh(session.refreshToken()).toString())
                .body(new SessionResponse(session.tokens().expiresIn(), session.tokens().user()));
    }

    @PostMapping("/api/auth/logout")
    @SecurityRequirements
    @Operation(summary = "Sign out this browser: revokes its refresh token and clears the cookies")
    ResponseEntity<Void> logout(@CookieValue(name = SessionCookies.REFRESH, required = false) String token) {
        auth.logout(token);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clearAccess().toString())
                .header(HttpHeaders.SET_COOKIE, cookies.clearRefresh().toString())
                .build();
    }

    @PostMapping("/api/auth/password-reset")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @SecurityRequirements
    @Operation(summary = "E-mail a password reset link; the same answer whether the e-mail is known or not")
    void requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        auth.requestPasswordReset(request.email());
    }

    @PostMapping("/api/auth/link")
    @SecurityRequirements
    @Operation(summary = "Who an invitation or reset link is for (410 if expired or used)")
    LinkInfo inspectLink(@Valid @RequestBody LinkRequest request) {
        return auth.inspectLink(request.token());
    }

    @PostMapping("/api/auth/password")
    @SecurityRequirements
    @Operation(summary = "Choose a password with an invitation or reset link, and sign in")
    ResponseEntity<TokenResponse> setPassword(@Valid @RequestBody SetPasswordRequest request) {
        return withCookies(HttpStatus.OK, auth.setPassword(request));
    }

    @GetMapping("/api/account")
    @Operation(summary = "The signed-in user")
    UserInfo me() {
        return auth.me(CurrentUser.id());
    }

    @PostMapping("/api/account/password")
    @Operation(summary = "Change the own password; ends every other session")
    ResponseEntity<TokenResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        return withCookies(HttpStatus.OK, auth.changePassword(CurrentUser.id(), request));
    }

    private ResponseEntity<TokenResponse> withCookies(HttpStatus status, Session session) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookies.access(session.tokens().accessToken()).toString())
                .header(HttpHeaders.SET_COOKIE, cookies.refresh(session.refreshToken()).toString())
                .body(session.tokens());
    }
}
