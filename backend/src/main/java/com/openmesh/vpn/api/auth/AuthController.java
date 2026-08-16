package com.openmesh.vpn.api.auth;

import com.openmesh.vpn.application.auth.AuthRequestContext;
import com.openmesh.vpn.application.auth.DeleteAccountService;
import com.openmesh.vpn.application.auth.EmailVerificationService;
import com.openmesh.vpn.application.auth.LoginUserService;
import com.openmesh.vpn.application.auth.LogoutService;
import com.openmesh.vpn.application.auth.PasswordResetService;
import com.openmesh.vpn.application.auth.RefreshSessionService;
import com.openmesh.vpn.application.auth.RegisterUserService;
import com.openmesh.vpn.api.users.UserProfile;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.user.UserAccount;
import com.openmesh.vpn.domain.user.UserId;
import com.openmesh.vpn.api.common.AuthenticatedPrincipal;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String REFRESH_COOKIE = "refresh_token";
    private static final String REFRESH_COOKIE_PATH = "/api/v1/auth";

    private final RegisterUserService registerService;
    private final LoginUserService loginService;
    private final RefreshSessionService refreshService;
    private final LogoutService logoutService;
    private final PasswordResetService passwordResetService;
    private final EmailVerificationService emailVerificationService;
    private final DeleteAccountService deleteAccountService;
    private final boolean cookieSecure;

    public AuthController(RegisterUserService registerService, LoginUserService loginService,
                          RefreshSessionService refreshService, LogoutService logoutService,
                          PasswordResetService passwordResetService,
                          EmailVerificationService emailVerificationService,
                          DeleteAccountService deleteAccountService,
                          @Value("${openmesh.auth.cookie-secure}") boolean cookieSecure) {
        this.registerService = registerService;
        this.loginService = loginService;
        this.refreshService = refreshService;
        this.logoutService = logoutService;
        this.passwordResetService = passwordResetService;
        this.emailVerificationService = emailVerificationService;
        this.deleteAccountService = deleteAccountService;
        this.cookieSecure = cookieSecure;
    }

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(@Valid @RequestBody RegisterRequest request,
                                                     HttpServletRequest http) {
        var outcome = registerService.register(
                new RegisterUserService.RegisterRequest(request.email(), request.password(), request.displayName()),
                context(http));
        return ResponseEntity.status(HttpStatus.CREATED).body(
                new RegisterResponse(outcome.userId().value(), outcome.email().value(),
                        outcome.displayName(), outcome.emailVerified()));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                               HttpServletRequest http, HttpServletResponse response) {
        var session = loginService.login(
                new LoginUserService.LoginRequest(request.email(), request.password()), context(http));
        setRefreshCookie(response, session.refreshToken(), session.refreshTokenExpiresInSeconds());
        return ResponseEntity.ok(new LoginResponse(session.accessToken(),
                session.accessTokenExpiresInSeconds(), UserProfile.of(session.user())));
    }

    @PostMapping("/refresh")
    public ResponseEntity<RefreshResponse> refresh(
            @CookieValue(value = REFRESH_COOKIE, required = false) String refreshToken,
            HttpServletRequest http, HttpServletResponse response) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new DomainException(DomainErrorCode.UNAUTHORIZED, "Refresh token cookie missing");
        }
        var session = refreshService.refresh(refreshToken, context(http));
        setRefreshCookie(response, session.refreshToken(), session.refreshTokenExpiresInSeconds());
        return ResponseEntity.ok(new RefreshResponse(session.accessToken(),
                session.accessTokenExpiresInSeconds()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(Authentication authentication, HttpServletRequest http,
                                       @CookieValue(value = REFRESH_COOKIE, required = false) String refreshToken,
                                       HttpServletResponse response) {
        var principal = principal(authentication);
        logoutService.logout(new UserId(principal.userId()), refreshToken, principal.jti(), context(http));
        clearRefreshCookie(response);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password/reset-request")
    public ResponseEntity<Void> requestPasswordReset(@Valid @RequestBody RequestResetRequest request,
                                                     HttpServletRequest http) {
        passwordResetService.requestReset(request.email(), context(http));
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/password/reset")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetRequest request,
                                              HttpServletRequest http) {
        passwordResetService.reset(request.token(), request.newPassword(), context(http));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/email/verify")
    public ResponseEntity<Void> verifyEmail(@Valid @RequestBody VerifyEmailRequest request,
                                            HttpServletRequest http) {
        emailVerificationService.verify(request.token(), context(http));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/account")
    public ResponseEntity<Void> deleteAccount(Authentication authentication,
                                              @Valid @RequestBody DeleteAccountRequest request,
                                              HttpServletRequest http, HttpServletResponse response) {
        var principal = principal(authentication);
        deleteAccountService.delete(new UserId(principal.userId()), request.password(), context(http));
        clearRefreshCookie(response);
        return ResponseEntity.noContent().build();
    }

    private static AuthenticatedPrincipal principal(Authentication authentication) {
        return (AuthenticatedPrincipal) authentication.getPrincipal();
    }

    private void setRefreshCookie(HttpServletResponse response, String token, long ttlSeconds) {
        Cookie cookie = new Cookie(REFRESH_COOKIE, token);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath(REFRESH_COOKIE_PATH);
        cookie.setMaxAge((int) ttlSeconds);
        cookie.setAttribute("SameSite", "Strict");
        response.addCookie(cookie);
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        Cookie cookie = new Cookie(REFRESH_COOKIE, "");
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath(REFRESH_COOKIE_PATH);
        cookie.setMaxAge(0);
        response.addCookie(cookie);
    }

    private static AuthRequestContext context(HttpServletRequest request) {
        return new AuthRequestContext(clientIp(request), request.getHeader("User-Agent"));
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        return forwarded != null && !forwarded.isBlank()
                ? forwarded.split(",")[0].trim()
                : request.getRemoteAddr();
    }

    public record RegisterRequest(
            @Email @NotBlank String email,
            @NotBlank @Size(min = 10, max = 128) String password,
            @NotBlank @Size(max = 100) String displayName) {
    }

    public record LoginRequest(@Email @NotBlank String email, @NotBlank String password) {
    }

    public record RequestResetRequest(@Email(message = "must be a valid email") @NotBlank String email) {
    }

    public record ResetRequest(@NotBlank String token,
                               @NotBlank @Size(min = 10, max = 128) String newPassword) {
    }

    public record VerifyEmailRequest(@NotBlank String token) {
    }

    public record DeleteAccountRequest(@NotBlank String password) {
    }

    public record RegisterResponse(UUID userId, String email, String displayName, boolean emailVerified) {
    }

    public record LoginResponse(String accessToken, long expiresIn, UserProfile user) {
    }

    public record RefreshResponse(String accessToken, long expiresIn) {
    }
}