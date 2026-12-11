package project.illit.smedia.auth.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import project.illit.smedia.auth.config.OtpProperties;
import project.illit.smedia.auth.dto.OtpChallengeResponse;
import project.illit.smedia.auth.entity.EmailOtp;
import project.illit.smedia.auth.entity.OtpPurpose;
import project.illit.smedia.auth.repository.EmailOtpRepository;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.TooManyRequestsException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailOtpServiceTest {

    @Mock
    private EmailOtpRepository emailOtpRepository;
    @Mock
    private OtpEmailSender otpEmailSender;

    private PasswordEncoder passwordEncoder;
    private OtpProperties otpProperties;
    private EmailOtpService emailOtpService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        otpProperties = new OtpProperties();
        otpProperties.setExpirationSeconds(300);
        otpProperties.setResendCooldownSeconds(60);
        otpProperties.setMaxAttempts(5);
        emailOtpService = new EmailOtpService(
                emailOtpRepository,
                passwordEncoder,
                otpEmailSender,
                otpProperties,
                null
        );
    }

    @Test
    void issueOtp_hashesCodeInvalidatesOldOtpsAndSendsEmail() {
        EmailOtp previous = EmailOtp.builder()
                .id(1L)
                .email("fan@example.com")
                .purpose(OtpPurpose.REGISTER)
                .codeHash("old-hash")
                .createdAt(LocalDateTime.now().minusMinutes(3))
                .build();

        when(emailOtpRepository.findFirstByEmailIgnoreCaseAndPurposeOrderByCreatedAtDesc("fan@example.com", OtpPurpose.REGISTER))
                .thenReturn(Optional.of(previous));
        when(emailOtpRepository.findAllByEmailIgnoreCaseAndPurposeAndConsumedAtIsNull("fan@example.com", OtpPurpose.REGISTER))
                .thenReturn(List.of(previous));

        OtpChallengeResponse res = emailOtpService.issueOtp("Fan@Example.com", OtpPurpose.REGISTER, false);

        assertThat(res.getEmail()).isEqualTo("fan@example.com");
        assertThat(res.getMaskedEmail()).isEqualTo("fa***@example.com");
        assertThat(res.getChallengeToken()).isNull();
        assertThat(previous.getConsumedAt()).isNotNull();

        ArgumentCaptor<String> sentCodeCaptor = ArgumentCaptor.forClass(String.class);
        verify(otpEmailSender).sendOtpEmail(eq("fan@example.com"), sentCodeCaptor.capture(), eq(OtpPurpose.REGISTER), eq(300));
        String plainCode = sentCodeCaptor.getValue();
        assertThat(plainCode).matches("^\\d{6}$");

        ArgumentCaptor<EmailOtp> savedCaptor = ArgumentCaptor.forClass(EmailOtp.class);
        verify(emailOtpRepository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getCodeHash()).isNotEqualTo(plainCode);
        assertThat(passwordEncoder.matches(plainCode, savedCaptor.getValue().getCodeHash())).isTrue();
    }

    @Test
    void issueOtp_withinCooldown_throwsTooManyRequests() {
        EmailOtp recent = EmailOtp.builder()
                .id(2L)
                .email("fan@example.com")
                .purpose(OtpPurpose.REGISTER)
                .createdAt(LocalDateTime.now().minusSeconds(15))
                .build();

        when(emailOtpRepository.findFirstByEmailIgnoreCaseAndPurposeOrderByCreatedAtDesc("fan@example.com", OtpPurpose.REGISTER))
                .thenReturn(Optional.of(recent));

        assertThatThrownBy(() -> emailOtpService.issueOtp("fan@example.com", OtpPurpose.REGISTER, false))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void verifyAndConsume_validCodeMarksConsumed() {
        EmailOtp otp = EmailOtp.builder()
                .id(3L)
                .email("fan@example.com")
                .purpose(OtpPurpose.REGISTER)
                .codeHash(passwordEncoder.encode("482910"))
                .attempts(0)
                .maxAttempts(5)
                .expiresAt(LocalDateTime.now().plusMinutes(4))
                .createdAt(LocalDateTime.now().minusSeconds(20))
                .build();

        when(emailOtpRepository.findFirstByEmailIgnoreCaseAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
                "fan@example.com", OtpPurpose.REGISTER
        )).thenReturn(Optional.of(otp));

        emailOtpService.verifyAndConsume("fan@example.com", OtpPurpose.REGISTER, "482910");

        assertThat(otp.getConsumedAt()).isNotNull();
        verify(emailOtpRepository).save(otp);
    }

    @Test
    void verifyAndConsume_wrongCodeIncrementsAttemptsAndLocksOutAtMax() {
        EmailOtp otp = EmailOtp.builder()
                .id(4L)
                .email("fan@example.com")
                .purpose(OtpPurpose.FORGOT_PASSWORD)
                .codeHash(passwordEncoder.encode("111222"))
                .attempts(4)
                .maxAttempts(5)
                .expiresAt(LocalDateTime.now().plusMinutes(4))
                .createdAt(LocalDateTime.now().minusSeconds(10))
                .build();

        when(emailOtpRepository.findFirstByEmailIgnoreCaseAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
                "fan@example.com", OtpPurpose.FORGOT_PASSWORD
        )).thenReturn(Optional.of(otp));

        assertThatThrownBy(() -> emailOtpService.verifyAndConsume("fan@example.com", OtpPurpose.FORGOT_PASSWORD, "999999"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Maximum verification attempts exceeded");

        assertThat(otp.getAttempts()).isEqualTo(5);
        assertThat(otp.getConsumedAt()).isNotNull();
        verify(emailOtpRepository).save(any(EmailOtp.class));
    }

    @Test
    void verifyAndConsume_expiredOtpThrowsBadRequest() {
        EmailOtp otp = EmailOtp.builder()
                .id(5L)
                .email("fan@example.com")
                .purpose(OtpPurpose.REGISTER)
                .codeHash(passwordEncoder.encode("123456"))
                .attempts(0)
                .maxAttempts(5)
                .expiresAt(LocalDateTime.now().minusSeconds(5))
                .createdAt(LocalDateTime.now().minusMinutes(6))
                .build();

        when(emailOtpRepository.findFirstByEmailIgnoreCaseAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
                "fan@example.com", OtpPurpose.REGISTER
        )).thenReturn(Optional.of(otp));

        assertThatThrownBy(() -> emailOtpService.verifyAndConsume("fan@example.com", OtpPurpose.REGISTER, "123456"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("expired");
    }
}
