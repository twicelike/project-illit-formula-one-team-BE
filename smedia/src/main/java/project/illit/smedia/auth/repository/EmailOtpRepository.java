package project.illit.smedia.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import project.illit.smedia.auth.entity.EmailOtp;
import project.illit.smedia.auth.entity.OtpPurpose;

import java.util.List;
import java.util.Optional;

public interface EmailOtpRepository extends JpaRepository<EmailOtp, Long> {

    Optional<EmailOtp> findFirstByEmailIgnoreCaseAndPurposeOrderByCreatedAtDesc(String email, OtpPurpose purpose);

    Optional<EmailOtp> findFirstByEmailIgnoreCaseAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(String email, OtpPurpose purpose);

    Optional<EmailOtp> findByChallengeTokenAndPurposeAndConsumedAtIsNull(String challengeToken, OtpPurpose purpose);

    List<EmailOtp> findAllByEmailIgnoreCaseAndPurposeAndConsumedAtIsNull(String email, OtpPurpose purpose);
}
