package project.illit.smedia.shop.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import project.illit.smedia.user.entity.User;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "\"order\"",
        indexes = {
                @Index(name = "idx_order_user_created", columnList = "user_id, created_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShopOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "order_code", unique = true, length = 50)
    private String orderCode;

    @Column(name = "idempotency_key", unique = true, length = 100)
    private String idempotencyKey;

    @Column(nullable = false)
    private Integer subtotal;

    @Builder.Default
    @Column(name = "discount_amount")
    private Integer discountAmount = 0;

    @Builder.Default
    @Column(name = "shipping_fee")
    private Integer shippingFee = 0;

    @Column(name = "total_amount", nullable = false)
    private Integer totalAmount;

    @Column(name = "jelly_amount")
    private Integer jellyAmount;

    @Builder.Default
    @Column(length = 50)
    private String status = OrderStatus.PENDING_PAYMENT.name();

    @Builder.Default
    @Column(name = "payment_method", length = 30)
    private String paymentMethod = PaymentMethod.WALLET_JELLY.name();

    @Builder.Default
    @Column(name = "payment_status", length = 30)
    private String paymentStatus = PaymentStatus.UNPAID.name();

    @Column(name = "voucher_code", length = 100)
    private String voucherCode;

    @Column(name = "recipient_name", length = 120)
    private String recipientName;

    @Column(name = "recipient_phone", length = 30)
    private String recipientPhone;

    @Column(name = "shipping_address", columnDefinition = "TEXT")
    private String shippingAddress;

    @Column(name = "tracking_number", length = 100)
    private String trackingNumber;

    @Column(name = "stripe_checkout_session_id", length = 120)
    private String stripeCheckoutSessionId;

    @Column(name = "stripe_payment_intent_id", length = 120)
    private String stripePaymentIntentId;

    @Column(columnDefinition = "TEXT")
    private String note;

    @Column(name = "cancel_reason", columnDefinition = "TEXT")
    private String cancelReason;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "shipped_at")
    private LocalDateTime shippedAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.discountAmount == null) {
            this.discountAmount = 0;
        }
        if (this.shippingFee == null) {
            this.shippingFee = 0;
        }
        if (this.status == null || this.status.isBlank()) {
            this.status = OrderStatus.PENDING_PAYMENT.name();
        }
        if (this.paymentMethod == null || this.paymentMethod.isBlank()) {
            this.paymentMethod = PaymentMethod.WALLET_JELLY.name();
        }
        if (this.paymentStatus == null || this.paymentStatus.isBlank()) {
            this.paymentStatus = PaymentStatus.UNPAID.name();
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
