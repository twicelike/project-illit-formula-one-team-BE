package project.illit.smedia.auth.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import project.illit.smedia.auth.dto.AuthResponse;
import project.illit.smedia.auth.dto.LoginRequest;
import project.illit.smedia.auth.dto.LogoutRequest;
import project.illit.smedia.auth.dto.RefreshTokenRequest;
import project.illit.smedia.auth.dto.RegisterRequest;
import project.illit.smedia.auth.service.AuthService;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.ratelimit.RateLimit;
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
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(response.getRefreshToken(), httpRequest).toString())
                .body(ApiResponse.ok("Login successful", response));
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
