package project.illit.smedia.auth.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import project.illit.smedia.auth.dto.AuthResponse;
import project.illit.smedia.auth.dto.ChangeEmailConfirmRequest;
import project.illit.smedia.auth.dto.ChangeEmailOtpRequest;
import project.illit.smedia.auth.dto.DeactivateAccountRequest;
import project.illit.smedia.auth.dto.LoginRequest;
import project.illit.smedia.auth.dto.LogoutRequest;
import project.illit.smedia.auth.dto.OtpChallengeResponse;
import project.illit.smedia.auth.dto.RefreshTokenRequest;
import project.illit.smedia.auth.dto.RegisterRequest;
import project.illit.smedia.auth.dto.ResendLoginOtpRequest;
import project.illit.smedia.auth.dto.ResetPasswordRequest;
import project.illit.smedia.auth.dto.SendOtpRequest;
import project.illit.smedia.auth.dto.TwoFactorConfirmRequest;
import project.illit.smedia.auth.dto.TwoFactorOtpRequest;
import project.illit.smedia.auth.dto.TwoFactorStatusResponse;
import project.illit.smedia.auth.dto.VerifyLoginOtpRequest;
import project.illit.smedia.auth.service.AuthService;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.common.security.JwtService;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    public static final String REFRESH_COOKIE_NAME = "smedia_refresh_token";

    private final AuthService authService;
    private final JwtService jwtService;

    @Value("${app.cookie.secure:false}")
    private boolean secureCookie;

    @RateLimit(limit = 5, windowSeconds = 60, keyType = RateLimit.KeyType.IP)
    @PostMapping("/register/otp")
    public ResponseEntity<ApiResponse<OtpChallengeResponse>> sendRegisterOtp(
            @Valid @RequestBody SendOtpRequest request
    ) {
        OtpChallengeResponse response = authService.sendRegisterOtp(request);
        return ResponseEntity.ok(ApiResponse.ok("Verification code sent to your email", response));
    }

    @RateLimit(limit = 5, windowSeconds = 60, keyType = RateLimit.KeyType.IP)
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(response.getRefreshToken(), httpRequest).toString())
                .body(ApiResponse.ok("Registration successful", response));
    }

    @RateLimit(limit = 10, windowSeconds = 60, keyType = RateLimit.KeyType.IP)
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthResponse response = authService.login(request);
        if (Boolean.TRUE.equals(response.getRequiresTwoFactor()) || response.getRefreshToken() == null) {
            return ResponseEntity.ok(ApiResponse.ok("Verification code sent to your email", response));
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(response.getRefreshToken(), httpRequest).toString())
                .body(ApiResponse.ok("Login successful", response));
    }

    @RateLimit(limit = 10, windowSeconds = 60, keyType = RateLimit.KeyType.IP)
    @PostMapping("/login/verify-otp")
    public ResponseEntity<ApiResponse<AuthResponse>> verifyLoginOtp(
            @Valid @RequestBody VerifyLoginOtpRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthResponse response = authService.verifyLoginOtp(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(response.getRefreshToken(), httpRequest).toString())
                .body(ApiResponse.ok("Login successful", response));
    }

    @RateLimit(limit = 5, windowSeconds = 60, keyType = RateLimit.KeyType.IP)
    @PostMapping("/login/resend-otp")
    public ResponseEntity<ApiResponse<OtpChallengeResponse>> resendLoginOtp(
            @Valid @RequestBody ResendLoginOtpRequest request
    ) {
        OtpChallengeResponse response = authService.resendLoginOtp(request);
        return ResponseEntity.ok(ApiResponse.ok("Verification code resent to your email", response));
    }

    @RateLimit(limit = 5, windowSeconds = 60, keyType = RateLimit.KeyType.IP)
    @PostMapping("/password/forgot")
    public ResponseEntity<ApiResponse<OtpChallengeResponse>> forgotPassword(
            @Valid @RequestBody SendOtpRequest request
    ) {
        OtpChallengeResponse response = authService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.ok("If your email is registered, a verification code has been sent", response));
    }

    @RateLimit(limit = 5, windowSeconds = 60, keyType = RateLimit.KeyType.IP)
    @PostMapping("/password/reset")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request
    ) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.ok("Password reset successful"));
    }

    @RateLimit(limit = 5, windowSeconds = 60)
    @PostMapping("/2fa/send-otp")
    public ResponseEntity<ApiResponse<OtpChallengeResponse>> sendTwoFactorOtp(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody TwoFactorOtpRequest request
    ) {
        OtpChallengeResponse response = authService.sendTwoFactorOtp(principal.getId(), Boolean.TRUE.equals(request.getEnable()));
        return ResponseEntity.ok(ApiResponse.ok("Verification code sent to your email", response));
    }

    @RateLimit(limit = 10, windowSeconds = 60)
    @PostMapping("/2fa/confirm")
    public ResponseEntity<ApiResponse<TwoFactorStatusResponse>> confirmTwoFactor(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody TwoFactorConfirmRequest request
    ) {
        TwoFactorStatusResponse response = authService.confirmTwoFactor(principal.getId(), request);
        String msg = response.twoFactorEnabled()
                ? "Two-factor authentication enabled"
                : "Two-factor authentication disabled";
        return ResponseEntity.ok(ApiResponse.ok(msg, response));
    }

    @RateLimit(limit = 20, windowSeconds = 60, keyType = RateLimit.KeyType.IP)
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @RequestBody(required = false) RefreshTokenRequest request,
            @CookieValue(name = REFRESH_COOKIE_NAME, required = false) String cookieRefreshToken,
            HttpServletRequest httpRequest
    ) {
        String rawToken = (request != null && request.getRefreshToken() != null && !request.getRefreshToken().isBlank())
                ? request.getRefreshToken()
                : cookieRefreshToken;
        AuthResponse response = authService.refresh(rawToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(response.getRefreshToken(), httpRequest).toString())
                .body(ApiResponse.ok("Token refreshed", response));
    }

    @RateLimit(limit = 20, windowSeconds = 60)
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestBody(required = false) LogoutRequest request,
            @CookieValue(name = REFRESH_COOKIE_NAME, required = false) String cookieRefreshToken,
            HttpServletRequest httpRequest
    ) {
        String rawToken = (request != null && request.getRefreshToken() != null && !request.getRefreshToken().isBlank())
                ? request.getRefreshToken()
                : cookieRefreshToken;
        authService.logout(authorizationHeader, rawToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearRefreshCookie(httpRequest).toString())
                .body(ApiResponse.ok("Logout successful"));
    }

    @RateLimit(limit = 5, windowSeconds = 60)
    @PostMapping("/logout-all")
    public ResponseEntity<ApiResponse<Void>> logoutAllDevices(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestBody(required = false) LogoutRequest request,
            @CookieValue(name = REFRESH_COOKIE_NAME, required = false) String cookieRefreshToken,
            HttpServletRequest httpRequest
    ) {
        String rawToken = (request != null && request.getRefreshToken() != null && !request.getRefreshToken().isBlank())
                ? request.getRefreshToken()
                : cookieRefreshToken;
        authService.logoutAllDevices(principal.getId(), authorizationHeader, rawToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearRefreshCookie(httpRequest).toString())
                .body(ApiResponse.ok("Signed out of all devices"));
    }

    @RateLimit(limit = 5, windowSeconds = 60)
    @PostMapping("/email/change-otp")
    public ResponseEntity<ApiResponse<OtpChallengeResponse>> sendChangeEmailOtp(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody ChangeEmailOtpRequest request
    ) {
        OtpChallengeResponse response = authService.sendChangeEmailOtp(principal.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Verification code sent to your new email", response));
    }

    @RateLimit(limit = 10, windowSeconds = 60)
    @PostMapping("/email/confirm")
    public ResponseEntity<ApiResponse<AuthResponse>> confirmChangeEmail(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody ChangeEmailConfirmRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthResponse response = authService.confirmChangeEmail(principal.getId(), request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(response.getRefreshToken(), httpRequest).toString())
                .body(ApiResponse.ok("Account email updated", response));
    }

    @RateLimit(limit = 3, windowSeconds = 300)
    @PostMapping("/account/deactivate-otp")
    public ResponseEntity<ApiResponse<OtpChallengeResponse>> sendDeactivateAccountOtp(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        OtpChallengeResponse response = authService.sendDeactivateAccountOtp(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Verification code sent to your email", response));
    }

    @RateLimit(limit = 5, windowSeconds = 300)
    @PostMapping("/account/deactivate")
    public ResponseEntity<ApiResponse<Void>> deactivateAccount(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody DeactivateAccountRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @CookieValue(name = REFRESH_COOKIE_NAME, required = false) String cookieRefreshToken,
            HttpServletRequest httpRequest
    ) {
        authService.deactivateAccount(principal.getId(), request, authorizationHeader, cookieRefreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearRefreshCookie(httpRequest).toString())
                .body(ApiResponse.ok("Account deactivated"));
    }

    private ResponseCookie buildRefreshCookie(String refreshToken, HttpServletRequest request) {
        boolean isSecure = secureCookie || (request != null && request.isSecure());
        return ResponseCookie.from(REFRESH_COOKIE_NAME, refreshToken != null ? refreshToken : "")
                .httpOnly(true)
                .secure(isSecure)
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(jwtService.getRefreshTokenExpirationSeconds())
                .build();
    }

    private ResponseCookie clearRefreshCookie(HttpServletRequest request) {
        boolean isSecure = secureCookie || (request != null && request.isSecure());
        return ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(isSecure)
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(0)
                .build();
    }
}
