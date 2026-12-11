package project.illit.smedia.wallet.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.notification.entity.NotificationType;
import project.illit.smedia.notification.service.NotificationService;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.UserRepository;
import project.illit.smedia.wallet.dto.JellyPackResponse;
import project.illit.smedia.wallet.dto.TopupRequest;
import project.illit.smedia.wallet.dto.TopupResponse;
import project.illit.smedia.wallet.dto.TransactionResponse;
import project.illit.smedia.wallet.dto.WalletResponse;
import project.illit.smedia.wallet.entity.TransactionReferenceType;
import project.illit.smedia.wallet.entity.TransactionStatus;
import project.illit.smedia.wallet.entity.TransactionType;
import project.illit.smedia.wallet.entity.Wallet;
import project.illit.smedia.wallet.entity.WalletTransaction;
import project.illit.smedia.wallet.repository.WalletRepository;
import project.illit.smedia.wallet.repository.WalletTransactionRepository;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class WalletServiceImpl implements WalletService {

    private static final String DEFAULT_GATEWAY = "SANDBOX";
    private static final String DEV_SEED_GATEWAY = "DEV_SEED";
    private static final Set<String> ALLOWED_GATEWAYS = Set.of("SANDBOX", "SANDBOX_CARD", "SANDBOX_BANK");

    private static final List<JellyPackResponse> OFFICIAL_PACKS = List.of(
            new JellyPackResponse("jelly_20", "20 Jelly Pack", 20, 0, 20, 500, null),
            new JellyPackResponse("jelly_50", "50 Jelly Pack", 50, 5, 55, 1250, "POPULAR"),
            new JellyPackResponse("jelly_120", "120 Jelly Pack", 120, 15, 135, 3000, "BEST VALUE"),
            new JellyPackResponse("jelly_300", "300 Jelly Pack", 300, 50, 350, 7500, "SUPER FAN")
    );

    private static final Map<String, JellyPackResponse> PACK_BY_ID = OFFICIAL_PACKS.stream()
            .collect(Collectors.toUnmodifiableMap(
                    pack -> pack.packId().toLowerCase(Locale.ROOT),
                    Function.identity()
            ));

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private NotificationService notificationService;

    @Value("${app.shop.jelly-rate-cents:25}")
    private int jellyRateCents = 25;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Override
    @Transactional
    public WalletResponse getMyWallet(Integer userId) {
        Wallet wallet = walletRepository.findByUser_Id(userId)
                .orElseGet(() -> createWalletSafely(userId));
        return WalletResponse.from(wallet, effectiveJellyRateCents());
    }

    @Override
    public List<JellyPackResponse> getOfficialPacks() {
        return OFFICIAL_PACKS;
    }

    @Override
    @Transactional
    public TopupResponse topup(Integer userId, TopupRequest request, String headerIdempotencyKey) {
        String packKey = request.packId().trim().toLowerCase(Locale.ROOT);
        JellyPackResponse pack = PACK_BY_ID.get(packKey);
        if (pack == null) {
            throw new BadRequestException("Unknown Jelly pack: " + request.packId());
        }

        String idempotencyKey = resolveIdempotencyKey(headerIdempotencyKey, request.idempotencyKey());
        String gatewayName = resolveGatewayName(request.gatewayName());

        Optional<WalletTransaction> existingOpt = transactionRepository
                .findByGatewayNameAndExternalTransactionId(gatewayName, idempotencyKey);
        if (existingOpt.isPresent()) {
            WalletTransaction existing = existingOpt.get();
            if (existing.getUser() == null || !userId.equals(existing.getUser().getId())) {
                throw new ConflictException("Idempotency key is already used by another transaction");
            }
            Wallet wallet = walletRepository.findByUser_Id(userId)
                    .orElseGet(() -> createWalletSafely(userId));
            return new TopupResponse(
                    WalletResponse.from(wallet, effectiveJellyRateCents()),
                    TransactionResponse.from(existing)
            );
        }

        Wallet wallet = lockOrCreateWallet(userId);
        int currentBalance = wallet.getBalance() != null ? wallet.getBalance() : 0;
        int nextBalance = Math.addExact(currentBalance, pack.totalJelly());
        wallet.setBalance(nextBalance);
        Wallet savedWallet = walletRepository.save(wallet);

        WalletTransaction savedTxn = saveTransactionHandlingDuplicate(WalletTransaction.builder()
                .wallet(savedWallet)
                .user(savedWallet.getUser())
                .gatewayName(gatewayName)
                .externalTransactionId(idempotencyKey)
                .paymentContent("Top-up " + pack.name() + " (+" + pack.totalJelly() + " J)")
                .type(TransactionType.TOPUP.name())
                .amount(pack.totalJelly())
                .balanceAfter(nextBalance)
                .status(TransactionStatus.COMPLETED.name())
                .referenceType(TransactionReferenceType.WALLET_TOPUP.name())
                .referenceId(null)
                .build());

        notifyWalletActivity(
                userId,
                savedWallet.getId(),
                "Jelly Top-Up Successful",
                "Added " + pack.totalJelly() + " J to your Weverse Jelly Wallet. Current balance: " + nextBalance + " J."
        );

        return new TopupResponse(
                WalletResponse.from(savedWallet, effectiveJellyRateCents()),
                TransactionResponse.from(savedTxn)
        );
    }

    @Override
    @Transactional
    public TopupResponse creditFromStripeTopup(
            Integer userId,
            String packId,
            String sessionId,
            String paymentIntentId
    ) {
        String packKey = packId != null ? packId.trim().toLowerCase(Locale.ROOT) : "";
        JellyPackResponse pack = PACK_BY_ID.get(packKey);
        if (pack == null) {
            throw new BadRequestException("Unknown Jelly pack: " + packId);
        }
        if (sessionId == null || sessionId.isBlank()) {
            throw new BadRequestException("Stripe sessionId is required");
        }
        String externalId = sessionId.trim();

        Optional<WalletTransaction> existingOpt = transactionRepository
                .findByGatewayNameAndExternalTransactionId("STRIPE", externalId);
        if (existingOpt.isPresent()) {
            WalletTransaction existing = existingOpt.get();
            if (existing.getUser() == null || !userId.equals(existing.getUser().getId())) {
                throw new ConflictException("Stripe session is already recorded for another user");
            }
            Wallet wallet = walletRepository.findByUser_Id(userId)
                    .orElseGet(() -> createWalletSafely(userId));
            return new TopupResponse(
                    WalletResponse.from(wallet, effectiveJellyRateCents()),
                    TransactionResponse.from(existing)
            );
        }

        Wallet wallet = lockOrCreateWallet(userId);
        int currentBalance = wallet.getBalance() != null ? wallet.getBalance() : 0;
        int nextBalance = Math.addExact(currentBalance, pack.totalJelly());
        wallet.setBalance(nextBalance);
        Wallet savedWallet = walletRepository.save(wallet);

        String content = "Stripe Top-up " + pack.name() + " (+" + pack.totalJelly() + " J)"
                + (paymentIntentId != null && !paymentIntentId.isBlank() ? " [" + paymentIntentId + "]" : "");

        WalletTransaction savedTxn = saveTransactionHandlingDuplicate(WalletTransaction.builder()
                .wallet(savedWallet)
                .user(savedWallet.getUser())
                .gatewayName("STRIPE")
                .externalTransactionId(externalId)
                .paymentContent(content)
                .type(TransactionType.TOPUP.name())
                .amount(pack.totalJelly())
                .balanceAfter(nextBalance)
                .status(TransactionStatus.COMPLETED.name())
                .referenceType(TransactionReferenceType.WALLET_TOPUP.name())
                .referenceId(null)
                .build());

        notifyWalletActivity(
                userId,
                savedWallet.getId(),
                "Stripe Jelly Top-Up Successful",
                "Added " + pack.totalJelly() + " J via Stripe. Current balance: " + nextBalance + " J."
        );

        return new TopupResponse(
                WalletResponse.from(savedWallet, effectiveJellyRateCents()),
                TransactionResponse.from(savedTxn)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> getMyTransactions(Integer userId, String type, Pageable pageable) {
        Page<WalletTransaction> page;
        if (type != null && !type.isBlank()) {
            String normalizedType = parseTransactionType(type).name();
            page = transactionRepository.findByUser_IdAndTypeIgnoreCaseOrderByCreatedAtDescIdDesc(
                    userId,
                    normalizedType,
                    pageable
            );
        } else {
            page = transactionRepository.findByUser_IdOrderByCreatedAtDescIdDesc(userId, pageable);
        }
        return PageResponse.from(page.map(TransactionResponse::from));
    }

    @Override
    @Transactional
    public WalletTransaction debitForOrder(
            Integer userId,
            int jellyAmount,
            Long orderId,
            String orderCode,
            String description
    ) {
        if (jellyAmount <= 0) {
            throw new BadRequestException("Debit Jelly amount must be positive");
        }
        Wallet wallet = lockOrCreateWallet(userId);
        int currentBalance = wallet.getBalance() != null ? wallet.getBalance() : 0;
        if (currentBalance < jellyAmount) {
            throw new ConflictException(
                    "Insufficient Jelly balance. Required: " + jellyAmount + " J, available: " + currentBalance + " J"
            );
        }

        int nextBalance = currentBalance - jellyAmount;
        wallet.setBalance(nextBalance);
        Wallet savedWallet = walletRepository.save(wallet);

        String content = (description != null && !description.isBlank())
                ? description
                : "Payment for Weverse Shop order " + (orderCode != null ? orderCode : "#" + orderId);

        return transactionRepository.save(WalletTransaction.builder()
                .wallet(savedWallet)
                .user(savedWallet.getUser())
                .gatewayName("WALLET_JELLY")
                .externalTransactionId(null)
                .paymentContent(content)
                .type(TransactionType.ORDER_PAYMENT.name())
                .amount(jellyAmount)
                .balanceAfter(nextBalance)
                .status(TransactionStatus.COMPLETED.name())
                .referenceType(TransactionReferenceType.ORDER.name())
                .referenceId(orderId)
                .build());
    }

    @Override
    @Transactional
    public WalletTransaction creditRefund(
            Integer userId,
            int jellyAmount,
            Long orderId,
            String orderCode,
            String description
    ) {
        if (jellyAmount <= 0) {
            throw new BadRequestException("Refund Jelly amount must be positive");
        }
        Wallet wallet = lockOrCreateWallet(userId);
        int currentBalance = wallet.getBalance() != null ? wallet.getBalance() : 0;
        int nextBalance = Math.addExact(currentBalance, jellyAmount);
        wallet.setBalance(nextBalance);
        Wallet savedWallet = walletRepository.save(wallet);

        String content = (description != null && !description.isBlank())
                ? description
                : "Refund for cancelled Weverse Shop order " + (orderCode != null ? orderCode : "#" + orderId);

        WalletTransaction savedTxn = transactionRepository.save(WalletTransaction.builder()
                .wallet(savedWallet)
                .user(savedWallet.getUser())
                .gatewayName("WALLET_JELLY")
                .externalTransactionId(null)
                .paymentContent(content)
                .type(TransactionType.ORDER_REFUND.name())
                .amount(jellyAmount)
                .balanceAfter(nextBalance)
                .status(TransactionStatus.COMPLETED.name())
                .referenceType(TransactionReferenceType.ORDER_REFUND.name())
                .referenceId(orderId)
                .build());

        notifyWalletActivity(
                userId,
                savedWallet.getId(),
                "Jelly Refund Received",
                "Refunded " + jellyAmount + " J for order " + (orderCode != null ? orderCode : "#" + orderId)
                        + ". Current balance: " + nextBalance + " J."
        );

        return savedTxn;
    }

    @Override
    @Transactional
    public WalletTransaction debitForFeature(
            Integer userId,
            int jellyAmount,
            String referenceType,
            Long referenceId,
            String description
    ) {
        if (jellyAmount <= 0) {
            throw new BadRequestException("Feature debit Jelly amount must be positive");
        }
        Wallet wallet = lockOrCreateWallet(userId);
        int currentBalance = wallet.getBalance() != null ? wallet.getBalance() : 0;
        if (currentBalance < jellyAmount) {
            throw new ConflictException(
                    "Insufficient Jelly balance. Required: " + jellyAmount + " J, available: " + currentBalance + " J"
            );
        }

        int nextBalance = currentBalance - jellyAmount;
        wallet.setBalance(nextBalance);
        Wallet savedWallet = walletRepository.save(wallet);

        String normalizedRefType = (referenceType != null && !referenceType.isBlank())
                ? referenceType.trim().toUpperCase(Locale.ROOT)
                : TransactionReferenceType.FAN_LETTER.name();

        return transactionRepository.save(WalletTransaction.builder()
                .wallet(savedWallet)
                .user(savedWallet.getUser())
                .gatewayName("WALLET_JELLY")
                .externalTransactionId(null)
                .paymentContent(description != null && !description.isBlank() ? description : "Feature purchase")
                .type(TransactionType.FEATURE_PURCHASE.name())
                .amount(jellyAmount)
                .balanceAfter(nextBalance)
                .status(TransactionStatus.COMPLETED.name())
                .referenceType(normalizedRefType)
                .referenceId(referenceId)
                .build());
    }

    @Override
    @Transactional
    public void creditDevSeedBalance(Integer userId, int jellyAmount, String externalTxnId, String description) {
        if (userId == null || jellyAmount <= 0 || externalTxnId == null || externalTxnId.isBlank()) {
            return;
        }
        if (transactionRepository.findByGatewayNameAndExternalTransactionId(DEV_SEED_GATEWAY, externalTxnId).isPresent()) {
            return;
        }
        Wallet wallet = lockOrCreateWallet(userId);
        int currentBalance = wallet.getBalance() != null ? wallet.getBalance() : 0;
        int nextBalance = Math.addExact(currentBalance, jellyAmount);
        wallet.setBalance(nextBalance);
        Wallet savedWallet = walletRepository.save(wallet);

        saveTransactionHandlingDuplicate(WalletTransaction.builder()
                .wallet(savedWallet)
                .user(savedWallet.getUser())
                .gatewayName(DEV_SEED_GATEWAY)
                .externalTransactionId(externalTxnId)
                .paymentContent(description != null ? description : "Development seed Jelly balance")
                .type(TransactionType.TOPUP.name())
                .amount(jellyAmount)
                .balanceAfter(nextBalance)
                .status(TransactionStatus.COMPLETED.name())
                .referenceType(TransactionReferenceType.DEV_SEED.name())
                .referenceId(null)
                .build());
    }

    @Override
    public int calculateRequiredJelly(int amountCents) {
        if (amountCents <= 0) {
            return 0;
        }
        int rate = effectiveJellyRateCents();
        return (amountCents + rate - 1) / rate;
    }

    private Wallet lockOrCreateWallet(Integer userId) {
        Optional<Wallet> locked = walletRepository.findByUserIdForUpdate(userId);
        if (locked.isPresent()) {
            return locked.get();
        }
        createWalletSafely(userId);
        return walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found for user: " + userId));
    }

    private Wallet createWalletSafely(Integer userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        try {
            return walletRepository.save(Wallet.builder()
                    .user(user)
                    .balance(0)
                    .build());
        } catch (DataIntegrityViolationException ex) {
            return walletRepository.findByUser_Id(userId).orElseThrow(() -> ex);
        }
    }

    private WalletTransaction saveTransactionHandlingDuplicate(WalletTransaction candidate) {
        try {
            return transactionRepository.save(candidate);
        } catch (DataIntegrityViolationException ex) {
            if (candidate.getGatewayName() != null && candidate.getExternalTransactionId() != null) {
                Optional<WalletTransaction> existing = transactionRepository
                        .findByGatewayNameAndExternalTransactionId(
                                candidate.getGatewayName(),
                                candidate.getExternalTransactionId()
                        );
                if (existing.isPresent()) {
                    throw new ConflictException("Duplicate transaction detected for idempotency key");
                }
            }
            throw ex;
        }
    }

    private String resolveIdempotencyKey(String headerKey, String bodyKey) {
        String resolved = (headerKey != null && !headerKey.isBlank()) ? headerKey : bodyKey;
        if (resolved == null || resolved.isBlank()) {
            throw new BadRequestException("idempotencyKey is required");
        }
        String trimmed = resolved.trim();
        if (trimmed.length() > 120) {
            throw new BadRequestException("idempotencyKey must not exceed 120 characters");
        }
        return trimmed;
    }

    private String resolveGatewayName(String rawGateway) {
        if (rawGateway == null || rawGateway.isBlank()) {
            return DEFAULT_GATEWAY;
        }
        String normalized = rawGateway.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_GATEWAYS.contains(normalized)) {
            throw new BadRequestException("Unsupported payment gateway: " + rawGateway);
        }
        return normalized;
    }

    private TransactionType parseTransactionType(String rawType) {
        try {
            return TransactionType.valueOf(rawType.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported wallet transaction type: " + rawType);
        }
    }

    private int effectiveJellyRateCents() {
        return jellyRateCents > 0 ? jellyRateCents : 25;
    }

    private void notifyWalletActivity(Integer userId, Integer walletId, String title, String message) {
        if (notificationService == null) {
            return;
        }
        notificationService.notifyUser(
                userId,
                null,
                null,
                NotificationType.WALLET_ACTIVITY,
                walletId,
                "WALLET",
                title,
                message
        );
    }
}
