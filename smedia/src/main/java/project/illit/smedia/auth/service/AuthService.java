package project.illit.smedia.auth.service;

import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.auth.dto.AuthResponse;
import project.illit.smedia.auth.dto.AuthUserSummary;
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
import project.illit.smedia.auth.dto.TwoFactorStatusResponse;
import project.illit.smedia.auth.dto.VerifyLoginOtpRequest;
import project.illit.smedia.auth.entity.OtpPurpose;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.common.exception.UnauthorizedException;
import project.illit.smedia.common.security.JwtService;
import project.illit.smedia.user.entity.MemberProfile;
import project.illit.smedia.user.entity.Role;
import project.illit.smedia.user.entity.RoleName;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.MemberProfileRepository;
import project.illit.smedia.user.repository.RoleRepository;
import project.illit.smedia.user.repository.UserRepository;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final EmailOtpService emailOtpService;

    @Transactional
    public OtpChallengeResponse sendRegisterOtp(SendOtpRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("Email is already registered");
        }
        return emailOtpService.issueOtp(normalizedEmail, OtpPurpose.REGISTER, false);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("Email is already registered");
        }

        emailOtpService.verifyAndConsume(normalizedEmail, OtpPurpose.REGISTER, request.getOtpCode());

        Role fanRole = roleRepository.findByNameIgnoreCase(RoleName.FAN.name())
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.FAN.name()).build()));

        User user = User.builder()
                .role(fanRole)
                .email(normalizedEmail)
                .name(request.getName().trim())
                .password(passwordEncoder.encode(request.getPassword()))
                .avatar(request.getAvatar())
                .totalFollower(0)
                .totalFollowing(0)
                .isActive(true)
                .emailVerified(true)
                .twoFactorEnabled(false)
                .build();

        User savedUser = userRepository.save(user);

        MemberProfile memberProfile = MemberProfile.builder()
                .user(savedUser)
                .membershipTier("STANDARD")
                .totalLoyaltyPoints(0)
                .build();
        memberProfileRepository.save(memberProfile);

        return buildAuthResponse(savedUser);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.getPassword())
        );

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new ForbiddenException("Account is disabled");
        }

        if (Boolean.TRUE.equals(user.getTwoFactorEnabled())) {
            OtpChallengeResponse challenge = emailOtpService.issueOtp(
                    user.getEmail(),
                    OtpPurpose.LOGIN_2FA,
                    true
            );
            return AuthResponse.builder()
                    .requiresTwoFactor(true)
                    .challengeToken(challenge.getChallengeToken())
                    .maskedEmail(challenge.getMaskedEmail())
                    .expiresInSeconds(challenge.getExpiresInSeconds())
                    .resendAfterSeconds(challenge.getResendAfterSeconds())
                    .build();
        }

        return buildAuthResponse(user);
    }

    @Transactional
    public AuthResponse verifyLoginOtp(VerifyLoginOtpRequest request) {
        String verifiedEmail = emailOtpService.verifyAndConsumeChallenge(
                request.getChallengeToken(),
                OtpPurpose.LOGIN_2FA,
                request.getOtpCode()
        );
        User user = userRepository.findByEmailIgnoreCase(verifiedEmail)
                .orElseThrow(() -> new UnauthorizedException("Account not found"));
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new ForbiddenException("Account is disabled");
        }
        return buildAuthResponse(user);
    }

    @Transactional
    public OtpChallengeResponse resendLoginOtp(ResendLoginOtpRequest request) {
        return emailOtpService.resendChallenge(request.getChallengeToken(), OtpPurpose.LOGIN_2FA);
    }

    @Transactional
    public OtpChallengeResponse forgotPassword(SendOtpRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        return userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(user -> Boolean.TRUE.equals(user.getIsActive()))
                .map(user -> {
                    OtpChallengeResponse challenge = emailOtpService.issueOtp(
                            user.getEmail(),
                            OtpPurpose.FORGOT_PASSWORD,
                            false
                    );
                    return OtpChallengeResponse.builder()
                            .maskedEmail(challenge.getMaskedEmail())
                            .purpose(challenge.getPurpose())
                            .expiresInSeconds(challenge.getExpiresInSeconds())
                            .resendAfterSeconds(challenge.getResendAfterSeconds())
                            .build();
                })
                .orElseGet(() -> emailOtpService.buildSilentChallenge(normalizedEmail, OtpPurpose.FORGOT_PASSWORD));
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        emailOtpService.verifyAndConsume(normalizedEmail, OtpPurpose.FORGOT_PASSWORD, request.getOtpCode());

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new BadRequestException("Account not found"));
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new ForbiddenException("Account is disabled");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        int currentVersion = user.getTokenVersion() != null ? user.getTokenVersion() : 0;
        user.setTokenVersion(currentVersion + 1);
        userRepository.save(user);
    }

    @Transactional
    public OtpChallengeResponse sendTwoFactorOtp(Integer userId, boolean enable) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        boolean currentlyEnabled = Boolean.TRUE.equals(user.getTwoFactorEnabled());
        if (currentlyEnabled == enable) {
            throw new BadRequestException(
                    enable ? "Two-factor authentication is already enabled" : "Two-factor authentication is already disabled"
            );
        }
        OtpPurpose purpose = enable ? OtpPurpose.ENABLE_2FA : OtpPurpose.DISABLE_2FA;
        return emailOtpService.issueOtp(user.getEmail(), purpose, false);
    }

    @Transactional
    public TwoFactorStatusResponse confirmTwoFactor(Integer userId, TwoFactorConfirmRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password is incorrect");
        }

        boolean enable = Boolean.TRUE.equals(request.getEnable());
        OtpPurpose purpose = enable ? OtpPurpose.ENABLE_2FA : OtpPurpose.DISABLE_2FA;
        emailOtpService.verifyAndConsume(user.getEmail(), purpose, request.getOtpCode());

        user.setTwoFactorEnabled(enable);
        userRepository.save(user);
        return new TwoFactorStatusResponse(enable);
    }

    @Transactional
    public void logoutAllDevices(Integer userId, String authorizationHeader, String rawRefreshToken) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        int currentVersion = user.getTokenVersion() != null ? user.getTokenVersion() : 0;
        user.setTokenVersion(currentVersion + 1);
        userRepository.save(user);
        logout(authorizationHeader, rawRefreshToken);
    }

    @Transactional
    public OtpChallengeResponse sendChangeEmailOtp(Integer userId, ChangeEmailOtpRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password is incorrect");
        }
        String newEmail = request.getNewEmail().trim().toLowerCase();
        if (newEmail.equalsIgnoreCase(user.getEmail())) {
            throw new BadRequestException("New email must be different from current email");
        }
        if (userRepository.existsByEmailIgnoreCase(newEmail)) {
            throw new ConflictException("Email is already registered");
        }
        return emailOtpService.issueOtp(newEmail, OtpPurpose.CHANGE_EMAIL, false);
    }

    @Transactional
    public AuthResponse confirmChangeEmail(Integer userId, ChangeEmailConfirmRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password is incorrect");
        }
        String newEmail = request.getNewEmail().trim().toLowerCase();
        if (newEmail.equalsIgnoreCase(user.getEmail())) {
            throw new BadRequestException("New email must be different from current email");
        }
        if (userRepository.existsByEmailIgnoreCase(newEmail)) {
            throw new ConflictException("Email is already registered");
        }

        emailOtpService.verifyAndConsume(newEmail, OtpPurpose.CHANGE_EMAIL, request.getOtpCode());

        user.setEmail(newEmail);
        user.setEmailVerified(true);
        int currentVersion = user.getTokenVersion() != null ? user.getTokenVersion() : 0;
        user.setTokenVersion(currentVersion + 1);
        User saved = userRepository.save(user);
        return buildAuthResponse(saved);
    }

    @Transactional
    public OtpChallengeResponse sendDeactivateAccountOtp(Integer userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        if (user.getRole() != null && RoleName.ADMIN.name().equalsIgnoreCase(user.getRole().getName())) {
            throw new BadRequestException("Admin accounts cannot be self-deactivated");
        }
        return emailOtpService.issueOtp(user.getEmail(), OtpPurpose.DEACTIVATE_ACCOUNT, false);
    }

    @Transactional
    public void deactivateAccount(
            Integer userId,
            DeactivateAccountRequest request,
            String authorizationHeader,
            String rawRefreshToken
    ) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        if (user.getRole() != null && RoleName.ADMIN.name().equalsIgnoreCase(user.getRole().getName())) {
            throw new BadRequestException("Admin accounts cannot be self-deactivated");
        }
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password is incorrect");
        }

        emailOtpService.verifyAndConsume(user.getEmail(), OtpPurpose.DEACTIVATE_ACCOUNT, request.getOtpCode());

        user.setIsActive(false);
        int currentVersion = user.getTokenVersion() != null ? user.getTokenVersion() : 0;
        user.setTokenVersion(currentVersion + 1);
        userRepository.save(user);
        logout(authorizationHeader, rawRefreshToken);
    }

    @Transactional(readOnly = true)
    public AuthResponse refresh(RefreshTokenRequest request) {
        return refresh(request != null ? request.getRefreshToken() : null);
    }

    @Transactional(readOnly = true)
    public AuthResponse refresh(String rawRefreshToken) {
        String refreshToken = rawRefreshToken != null ? rawRefreshToken.trim() : "";
        if (refreshToken.isBlank() || !jwtService.isTokenValid(refreshToken, JwtService.TOKEN_TYPE_REFRESH)) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }

        Claims claims = jwtService.parseClaims(refreshToken);
        String email = jwtService.extractEmail(claims);

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException("User associated with token no longer exists"));

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new ForbiddenException("Account is disabled");
        }

        int tokenVer = jwtService.extractTokenVersion(claims);
        int currentVer = user.getTokenVersion() != null ? user.getTokenVersion() : 0;
        if (tokenVer != currentVer) {
            throw new UnauthorizedException("Session invalidated, please sign in again");
        }

        // Rotate refresh token so old one cannot be reused
        jwtService.revokeToken(refreshToken);
        return buildAuthResponse(user);
    }

    public void logout(String authorizationHeader, LogoutRequest request) {
        logout(authorizationHeader, request != null ? request.getRefreshToken() : null);
    }

    public void logout(String authorizationHeader, String rawRefreshToken) {
        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            String accessToken = authorizationHeader.substring(7).trim();
            jwtService.revokeToken(accessToken);
        }
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            jwtService.revokeToken(rawRefreshToken.trim());
        }
    }

    private AuthResponse buildAuthResponse(User user) {
        return AuthResponse.builder()
                .accessToken(jwtService.generateAccessToken(user))
                .refreshToken(jwtService.generateRefreshToken(user))
                .tokenType("Bearer")
                .expiresIn(jwtService.getAccessTokenExpirationSeconds())
                .user(AuthUserSummary.from(user))
                .requiresTwoFactor(false)
                .build();
    }
}
