package project.illit.smedia.payment.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.payment.entity.PaymentAttempt;

import java.util.Optional;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, Long> {

    Optional<PaymentAttempt> findByCheckoutSessionId(String checkoutSessionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentAttempt p WHERE p.checkoutSessionId = :sessionId")
    Optional<PaymentAttempt> findByCheckoutSessionIdForUpdate(@Param("sessionId") String sessionId);

    Optional<PaymentAttempt> findByPaymentIntentId(String paymentIntentId);

    Optional<PaymentAttempt> findFirstByReferenceTypeAndReferenceIdAndStatusOrderByIdDesc(
            String referenceType,
            Long referenceId,
            String status
    );
}
