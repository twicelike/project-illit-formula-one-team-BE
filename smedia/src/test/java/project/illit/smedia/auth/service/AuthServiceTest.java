package project.illit.smedia.auth.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import project.illit.smedia.auth.dto.AuthResponse;
import project.illit.smedia.auth.dto.ChangeEmailConfirmRequest;
import project.illit.smedia.auth.dto.DeactivateAccountRequest;
import project.illit.smedia.auth.dto.LoginRequest;
import project.illit.smedia.auth.dto.LogoutRequest;
import project.illit.smedia.auth.dto.OtpChallengeResponse;
import project.illit.smedia.auth.dto.RefreshTokenRequest;
import project.illit.smedia.auth.dto.RegisterRequest;
import project.illit.smedia.auth.dto.ResetPasswordRequest;
import project.illit.smedia.auth.dto.TwoFactorConfirmRequest;
import project.illit.smedia.auth.dto.TwoFactorStatusResponse;
import project.illit.smedia.auth.dto.VerifyLoginOtpRequest;
import project.illit.smedia.auth.entity.OtpPurpose;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.UnauthorizedException;
import project.illit.smedia.common.security.InMemoryTokenBlacklistService;
import project.illit.smedia.common.security.JwtProperties;
import project.illit.smedia.common.security.JwtService;
import project.illit.smedia.user.entity.MemberProfile;
import project.illit.smedia.user.entity.Role;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.MemberProfileRepository;
import project.illit.smedia.user.repository.RoleRepository;
import project.illit.smedia.user.repository.UserRepository;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private MemberProfileRepository memberProfileRepository;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private EmailOtpService emailOtpService;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        JwtProperties properties = new JwtProperties();
        properties.setSecret("c21lZGlhLXdlbGNvbWUtdG8taWxsaXQtZmFuZG9tLXNvY2lhbC1wbGF0Zm9ybS1zZWNyZXQta2V5LTIwMjY=");
        properties.setAccessTokenExpirationMs(900_000L);
        properties.setRefreshTokenExpirationMs(604_800_000L);
        jwtService = new JwtService(properties, new InMemoryTokenBlacklistService());

        authService = new AuthService(
                userRepository,
                roleRepository,
                memberProfileRepository,
                passwordEncoder,
                authenticationManager,
                jwtService,
                emailOtpService
        );
    }

    @Test
    void register_createsFanUserWithEncodedPasswordAndMemberProfile() {
        RegisterRequest request = RegisterRequest.builder()
                .email("NewFan@Example.com")
                .name("New Fan")
                .password("secret123")
                .otpCode("123456")
                .build();

        Role fanRole = Role.builder().id(3).name("FAN").build();
        when(userRepository.existsByEmailIgnoreCase("newfan@example.com")).thenReturn(false);
        when(roleRepository.findByNameIgnoreCase("FAN")).thenReturn(Optional.of(fanRole));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(10);
            return u;
        });

        AuthResponse response = authService.register(request);

        verify(emailOtpService).verifyAndConsume("newfan@example.com", OtpPurpose.REGISTER, "123456");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getAccessToken()).isNotBlank();
        assertThat(response.getRefreshToken()).isNotBlank();
        assertThat(response.getRequiresTwoFactor()).isFalse();
        assertThat(response.getUser().getEmail()).isEqualTo("newfan@example.com");
        assertThat(response.getUser().getRole()).isEqualTo("FAN");
        assertThat(response.getUser().isVerified()).isFalse();
        assertThat(response.getUser().isEmailVerified()).isTrue();
        assertThat(response.getUser().isTwoFactorEnabled()).isFalse();

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(passwordEncoder.matches("secret123", userCaptor.getValue().getPassword())).isTrue();
        assertThat(userCaptor.getValue().getEmailVerified()).isTrue();
        assertThat(userCaptor.getValue().getTwoFactorEnabled()).isFalse();

        ArgumentCaptor<MemberProfile> profileCaptor = ArgumentCaptor.forClass(MemberProfile.class);
        verify(memberProfileRepository).save(profileCaptor.capture());
        assertThat(profileCaptor.getValue().getMembershipTier()).isEqualTo("STANDARD");
        assertThat(profileCaptor.getValue().getTotalLoyaltyPoints()).isZero();
    }

    @Test
    void register_duplicateEmail_throwsConflict() {
        RegisterRequest request = RegisterRequest.builder()
                .email("taken@example.com")
                .name("Taken")
                .password("secret123")
                .otpCode("123456")
                .build();
        when(userRepository.existsByEmailIgnoreCase("taken@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void login_refresh_and_logout_lifecycle() {
        User artist = User.builder()
                .id(2)
                .email("yunah@belift.kr")
                .name("Noh Yunah")
                .password(passwordEncoder.encode("password123"))
                .role(Role.builder().id(2).name("ARTIST").build())
                .isActive(true)
                .build();

        when(userRepository.findByEmailIgnoreCase("yunah@belift.kr")).thenReturn(Optional.of(artist));

        AuthResponse loginRes = authService.login(new LoginRequest("yunah@belift.kr", "password123"));
        assertThat(loginRes.getUser().isVerified()).isTrue();
        assertThat(jwtService.isTokenValid(loginRes.getAccessToken(), JwtService.TOKEN_TYPE_ACCESS)).isTrue();

        // Refresh rotates token and invalidates the old refresh token
        AuthResponse refreshed = authService.refresh(new RefreshTokenRequest(loginRes.getRefreshToken()));
        assertThat(jwtService.isTokenValid(loginRes.getRefreshToken(), JwtService.TOKEN_TYPE_REFRESH)).isFalse();
        assertThat(jwtService.isTokenValid(refreshed.getAccessToken(), JwtService.TOKEN_TYPE_ACCESS)).isTrue();

        // Using old refresh token again must fail
        assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest(loginRes.getRefreshToken())))
                .isInstanceOf(UnauthorizedException.class);

        // Logout revokes both active access and refresh tokens
        authService.logout("Bearer " + refreshed.getAccessToken(), new LogoutRequest(refreshed.getRefreshToken()));
        assertThat(jwtService.isTokenValid(refreshed.getAccessToken(), JwtService.TOKEN_TYPE_ACCESS)).isFalse();
        assertThat(jwtService.isTokenValid(refreshed.getRefreshToken(), JwtService.TOKEN_TYPE_REFRESH)).isFalse();
    }

    @Test
    void refresh_failsWhenUserTokenVersionWasIncremented() {
        User fan = User.builder()
                .id(12)
                .email("fan@example.com")
                .name("GLLIT")
                .password(passwordEncoder.encode("password123"))
                .role(Role.builder().id(3).name("FAN").build())
                .isActive(true)
                .tokenVersion(0)
                .build();

        when(userRepository.findByEmailIgnoreCase("fan@example.com")).thenReturn(Optional.of(fan));

        AuthResponse loginRes = authService.login(new LoginRequest("fan@example.com", "password123"));
        fan.setTokenVersion(1);

        assertThatThrownBy(() -> authService.refresh(loginRes.getRefreshToken()))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Session invalidated");
    }

    @Test
    void login_whenTwoFactorEnabled_returnsChallengeWithoutTokens_andVerifyIssuesTokens() {
        User fan = User.builder()
                .id(15)
                .email("twofa@example.com")
                .name("Secure Fan")
                .password(passwordEncoder.encode("password123"))
                .role(Role.builder().id(3).name("FAN").build())
                .isActive(true)
                .emailVerified(true)
                .twoFactorEnabled(true)
                .build();

        OtpChallengeResponse challenge = OtpChallengeResponse.builder()
                .email("twofa@example.com")
                .maskedEmail("tw***@example.com")
                .purpose(OtpPurpose.LOGIN_2FA.name())
                .expiresInSeconds(300)
                .resendAfterSeconds(60)
                .challengeToken("challenge-abc")
                .build();

        when(userRepository.findByEmailIgnoreCase("twofa@example.com")).thenReturn(Optional.of(fan));
        when(emailOtpService.issueOtp("twofa@example.com", OtpPurpose.LOGIN_2FA, true)).thenReturn(challenge);
        when(emailOtpService.verifyAndConsumeChallenge("challenge-abc", OtpPurpose.LOGIN_2FA, "654321"))
                .thenReturn("twofa@example.com");

        AuthResponse loginRes = authService.login(new LoginRequest("twofa@example.com", "password123"));
        assertThat(loginRes.getRequiresTwoFactor()).isTrue();
        assertThat(loginRes.getChallengeToken()).isEqualTo("challenge-abc");
        assertThat(loginRes.getAccessToken()).isNull();
        assertThat(loginRes.getRefreshToken()).isNull();

        AuthResponse verified = authService.verifyLoginOtp(new VerifyLoginOtpRequest("challenge-abc", "654321"));
        assertThat(verified.getRequiresTwoFactor()).isFalse();
        assertThat(verified.getAccessToken()).isNotBlank();
        assertThat(verified.getRefreshToken()).isNotBlank();
        assertThat(verified.getUser().isTwoFactorEnabled()).isTrue();
    }

    @Test
    void resetPassword_verifiesOtpUpdatesPasswordAndIncrementsTokenVersion() {
        User fan = User.builder()
                .id(20)
                .email("reset@example.com")
                .name("Reset Fan")
                .password(passwordEncoder.encode("oldpass123"))
                .role(Role.builder().id(3).name("FAN").build())
                .isActive(true)
                .tokenVersion(2)
                .build();

        when(userRepository.findByEmailIgnoreCase("reset@example.com")).thenReturn(Optional.of(fan));

        authService.resetPassword(new ResetPasswordRequest("reset@example.com", "112233", "newpass456"));

        verify(emailOtpService).verifyAndConsume("reset@example.com", OtpPurpose.FORGOT_PASSWORD, "112233");
        assertThat(passwordEncoder.matches("newpass456", fan.getPassword())).isTrue();
        assertThat(fan.getTokenVersion()).isEqualTo(3);
        verify(userRepository).save(fan);
    }

    @Test
    void confirmTwoFactor_requiresCurrentPasswordAndOtp() {
        User fan = User.builder()
                .id(25)
                .email("toggle2fa@example.com")
                .name("Toggle Fan")
                .password(passwordEncoder.encode("mySecretPass"))
                .role(Role.builder().id(3).name("FAN").build())
                .isActive(true)
                .twoFactorEnabled(false)
                .build();

        when(userRepository.findById(25)).thenReturn(Optional.of(fan));

        assertThatThrownBy(() -> authService.confirmTwoFactor(
                25,
                new TwoFactorConfirmRequest(true, "123456", "wrongPass")
        )).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Current password");

        TwoFactorStatusResponse status = authService.confirmTwoFactor(
                25,
                new TwoFactorConfirmRequest(true, "123456", "mySecretPass")
        );

        verify(emailOtpService).verifyAndConsume("toggle2fa@example.com", OtpPurpose.ENABLE_2FA, "123456");
        assertThat(status.twoFactorEnabled()).isTrue();
        assertThat(fan.getTwoFactorEnabled()).isTrue();
    }

    @Test
    void logoutAllDevices_incrementsTokenVersionAndRevokesCurrentTokens() {
        User fan = User.builder()
                .id(30)
                .email("fan@example.com")
                .name("Fan")
                .password(passwordEncoder.encode("password123"))
                .role(Role.builder().id(3).name("FAN").build())
                .isActive(true)
                .tokenVersion(1)
                .build();

        when(userRepository.findById(30)).thenReturn(Optional.of(fan));
        String access = jwtService.generateAccessToken(fan);
        String refresh = jwtService.generateRefreshToken(fan);

        authService.logoutAllDevices(30, "Bearer " + access, refresh);

        assertThat(fan.getTokenVersion()).isEqualTo(2);
        verify(userRepository).save(fan);
        assertThat(jwtService.isTokenValid(access, JwtService.TOKEN_TYPE_ACCESS)).isFalse();
        assertThat(jwtService.isTokenValid(refresh, JwtService.TOKEN_TYPE_REFRESH)).isFalse();
    }

    @Test
    void confirmChangeEmail_verifiesOtpUpdatesEmailIncrementsVersionAndIssuesFreshTokens() {
        User fan = User.builder()
                .id(31)
                .email("old@example.com")
                .name("Fan")
                .password(passwordEncoder.encode("mySecretPass"))
                .role(Role.builder().id(3).name("FAN").build())
                .isActive(true)
                .tokenVersion(0)
                .build();

        when(userRepository.findById(31)).thenReturn(Optional.of(fan));
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse res = authService.confirmChangeEmail(
                31,
                new ChangeEmailConfirmRequest("New@Example.com", "654321", "mySecretPass")
        );

        verify(emailOtpService).verifyAndConsume("new@example.com", OtpPurpose.CHANGE_EMAIL, "654321");
        assertThat(fan.getEmail()).isEqualTo("new@example.com");
        assertThat(fan.getEmailVerified()).isTrue();
        assertThat(fan.getTokenVersion()).isEqualTo(1);
        assertThat(res.getUser().getEmail()).isEqualTo("new@example.com");
        assertThat(jwtService.isTokenValid(res.getAccessToken(), JwtService.TOKEN_TYPE_ACCESS)).isTrue();
    }

    @Test
    void deactivateAccount_verifiesOtpAndBlocksAdmin() {
        User admin = User.builder()
                .id(1)
                .email("admin@example.com")
                .name("Admin")
                .password(passwordEncoder.encode("adminPass123"))
                .role(Role.builder().id(1).name("ADMIN").build())
                .isActive(true)
                .build();
        when(userRepository.findById(1)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> authService.deactivateAccount(
                1,
                new DeactivateAccountRequest("adminPass123", "123456"),
                null,
                null
        )).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Admin accounts");

        User fan = User.builder()
                .id(32)
                .email("bye@example.com")
                .name("Bye")
                .password(passwordEncoder.encode("byePass123"))
                .role(Role.builder().id(3).name("FAN").build())
                .isActive(true)
                .tokenVersion(4)
                .build();
        when(userRepository.findById(32)).thenReturn(Optional.of(fan));

        authService.deactivateAccount(
                32,
                new DeactivateAccountRequest("byePass123", "777888"),
                null,
                null
        );

        verify(emailOtpService).verifyAndConsume("bye@example.com", OtpPurpose.DEACTIVATE_ACCOUNT, "777888");
        assertThat(fan.getIsActive()).isFalse();
        assertThat(fan.getTokenVersion()).isEqualTo(5);
    }
}
