package project.illit.smedia.shop.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.notification.entity.NotificationType;
import project.illit.smedia.notification.service.NotificationService;
import project.illit.smedia.payment.service.StripeRefundExecutor;
import project.illit.smedia.shop.config.ShopProperties;
import project.illit.smedia.shop.dto.AddCartItemRequest;
import project.illit.smedia.shop.dto.CancelOrderRequest;
import project.illit.smedia.shop.dto.CreateOrderRequest;
import project.illit.smedia.shop.dto.OrderItemResponse;
import project.illit.smedia.shop.dto.OrderResponse;
import project.illit.smedia.shop.dto.PayOrderRequest;
import project.illit.smedia.shop.entity.CartItem;
import project.illit.smedia.shop.entity.OrderItem;
import project.illit.smedia.shop.entity.OrderStatus;
import project.illit.smedia.shop.entity.PaymentMethod;
import project.illit.smedia.shop.entity.PaymentStatus;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductReview;
import project.illit.smedia.shop.entity.ProductSku;
import project.illit.smedia.shop.entity.SaleType;
import project.illit.smedia.shop.entity.ShopOrder;
import project.illit.smedia.shop.entity.Voucher;
import project.illit.smedia.shop.entity.VoucherUsage;
import project.illit.smedia.shop.repository.CartItemRepository;
import project.illit.smedia.shop.repository.OrderItemRepository;
import project.illit.smedia.shop.repository.ProductRepository;
import project.illit.smedia.shop.repository.ProductReviewRepository;
import project.illit.smedia.shop.repository.ProductSkuRepository;
import project.illit.smedia.shop.repository.ShopOrderRepository;
import project.illit.smedia.shop.repository.VoucherRepository;
import project.illit.smedia.shop.repository.VoucherUsageRepository;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.UserRepository;
import project.illit.smedia.wallet.service.WalletService;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderService {

    private static final DateTimeFormatter ORDER_CODE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> USER_CANCELLABLE_STATUSES = Set.of(
            OrderStatus.PENDING_PAYMENT.name(),
            OrderStatus.PAID.name(),
            OrderStatus.CONFIRMED.name()
    );

    private final ShopOrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductSkuRepository skuRepository;
    private final ProductRepository productRepository;
    private final ProductReviewRepository reviewRepository;
    private final VoucherRepository voucherRepository;
    private final VoucherUsageRepository voucherUsageRepository;
    private final UserRepository userRepository;
    private final FandomMemberRepository fandomMemberRepository;
    private final VoucherService voucherService;
    private final WalletService walletService;
    private final ShopProperties shopProperties;
    private NotificationService notificationService;
    private StripeRefundExecutor stripeRefundExecutor;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Autowired(required = false)
    public void setStripeRefundExecutor(StripeRefundExecutor stripeRefundExecutor) {
        this.stripeRefundExecutor = stripeRefundExecutor;
    }

    @Transactional
    public OrderResponse createOrder(Integer userId, CreateOrderRequest request, String headerIdempotencyKey) {
        String idempotencyKey = resolveIdempotencyKey(headerIdempotencyKey, request.idempotencyKey());

        Optional<ShopOrder> existingOpt = orderRepository.findByIdempotencyKey(idempotencyKey);
        if (existingOpt.isPresent()) {
            ShopOrder existing = existingOpt.get();
            if (existing.getUser() == null || !userId.equals(existing.getUser().getId())) {
                throw new ConflictException("Idempotency key is already used by another order");
            }
            return toOrderResponse(existing);
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        boolean isBuyNow = request.items() != null && !request.items().isEmpty();
        Map<Integer, Integer> requestedQtyBySku = resolveRequestedItems(userId, request.items(), isBuyNow);
        if (requestedQtyBySku.isEmpty()) {
            throw new BadRequestException("Your cart is empty");
        }

        // Load & validate every SKU/product, then sort by skuId ASC to eliminate deadlocks
        List<VoucherService.PricedLine> lines = new ArrayList<>();
        Map<Integer, Integer> qtyByProduct = new HashMap<>();

        List<Integer> sortedSkuIds = new ArrayList<>(requestedQtyBySku.keySet());
        sortedSkuIds.sort(Comparator.naturalOrder());

        for (Integer skuId : sortedSkuIds) {
            int qty = requestedQtyBySku.get(skuId);
            ProductSku sku = skuRepository.findWithProductById(skuId)
                    .orElseThrow(() -> new ResourceNotFoundException("Product variant (SKU) not found: " + skuId));
            Product product = sku.getProduct();
            if (product == null || product.getDeletedAt() != null || !Boolean.TRUE.equals(product.getIsPublished())) {
                throw new BadRequestException("Product is no longer available for purchase");
            }
            if (!Boolean.TRUE.equals(sku.getIsActive())) {
                throw new BadRequestException("Selected variant is no longer active: " + sku.getCode());
            }
            if (SaleType.MEMBERSHIP_ONLY.name().equalsIgnoreCase(product.getSaleType()) && product.getFandom() != null) {
                boolean isMember = fandomMemberRepository.existsByFandom_IdAndUser_Id(
                        product.getFandom().getId(),
                        userId
                );
                if (!isMember) {
                    throw new ForbiddenException(
                            "This item is exclusive to " + product.getFandom().getName()
                                    + " community members. Please join the community first."
                    );
                }
            }

            int nextProdQty = qtyByProduct.merge(product.getId(), qty, Integer::sum);
            int maxPerOrder = product.getMaxPerOrder() != null && product.getMaxPerOrder() > 0
                    ? product.getMaxPerOrder()
                    : 10;
            if (nextProdQty > maxPerOrder) {
                throw new BadRequestException(
                        "Maximum purchase limit for \"" + product.getName() + "\" is " + maxPerOrder + " per order"
                );
            }

            int unitPrice = sku.getPrice() != null ? sku.getPrice() : 0;
            lines.add(new VoucherService.PricedLine(sku, product, qty, unitPrice, unitPrice * qty));
        }

        LocalDateTime now = LocalDateTime.now();

        // Atomic stock decrement in ascending skuId order
        for (VoucherService.PricedLine line : lines) {
            int updated = skuRepository.decrementStockAtomic(line.sku().getId(), line.quantity(), now);
            if (updated == 0) {
                throw new ConflictException(
                        "Insufficient stock for \"" + line.product().getName() + "\" (" + line.sku().getCode() + ")"
                );
            }
            productRepository.incrementSoldCountAtomic(line.product().getId(), line.quantity(), now);
        }

        int subtotal = lines.stream().mapToInt(VoucherService.PricedLine::lineSubtotal).sum();
        int shippingFee = voucherService.calculateShippingFee(subtotal);

        Voucher appliedVoucher = null;
        int discountAmount = 0;
        if (request.voucherCode() != null && !request.voucherCode().isBlank()) {
            VoucherService.VoucherEvaluation eval = voucherService.evaluateForItems(
                    request.voucherCode(), userId, lines, now
            );
            int voucherUpdated = voucherRepository.incrementUsedCountAtomic(eval.voucher().getId(), now);
            if (voucherUpdated == 0) {
                throw new ConflictException("Voucher usage limit has been reached: " + eval.voucher().getCode());
            }
            appliedVoucher = eval.voucher();
            discountAmount = eval.discountAmount();
        }

        int totalAmount = Math.max(0, subtotal - discountAmount) + shippingFee;
        PaymentMethod paymentMethod = PaymentMethod.fromString(request.paymentMethod());

        String initialStatus;
        String initialPaymentStatus = PaymentStatus.UNPAID.name();
        LocalDateTime expiresAt = null;
        if (paymentMethod == PaymentMethod.COD) {
            initialStatus = OrderStatus.CONFIRMED.name();
        } else {
            initialStatus = OrderStatus.PENDING_PAYMENT.name();
            expiresAt = now.plusMinutes(Math.max(1, shopProperties.getOrderExpirationMinutes()));
        }

        String orderCode = generateOrderCode(now);

        ShopOrder order = ShopOrder.builder()
                .user(user)
                .orderCode(orderCode)
                .idempotencyKey(idempotencyKey)
                .subtotal(subtotal)
                .discountAmount(discountAmount)
                .shippingFee(shippingFee)
                .totalAmount(totalAmount)
                .status(initialStatus)
                .paymentMethod(paymentMethod.name())
                .paymentStatus(initialPaymentStatus)
                .voucherCode(appliedVoucher != null ? appliedVoucher.getCode() : null)
                .recipientName(request.recipientName().trim())
                .recipientPhone(request.recipientPhone().trim())
                .shippingAddress(request.shippingAddress().trim())
                .note(request.note() != null && !request.note().isBlank() ? request.note().trim() : null)
                .expiresAt(expiresAt)
                .build();

        ShopOrder savedOrder;
        try {
            savedOrder = orderRepository.save(order);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Duplicate checkout request detected");
        }

        List<OrderItem> savedItems = new ArrayList<>(lines.size());
        for (VoucherService.PricedLine line : lines) {
            ProductSku sku = line.sku();
            Product product = line.product();
            String thumb = (sku.getImageUrl() != null && !sku.getImageUrl().isBlank())
                    ? sku.getImageUrl()
                    : product.getThumbnailUrl();
            Map<String, String> attrSnapshot = sku.getAttributeCombination() != null
                    ? new LinkedHashMap<>(sku.getAttributeCombination())
                    : new LinkedHashMap<>();

            savedItems.add(orderItemRepository.save(OrderItem.builder()
                    .order(savedOrder)
                    .sku(sku)
                    .product(product)
                    .productName(product.getName())
                    .skuCode(sku.getCode())
                    .skuAttributesSnapshot(attrSnapshot)
                    .thumbnailUrl(thumb)
                    .quantity(line.quantity())
                    .unitPrice(line.unitPrice())
                    .subtotal(line.lineSubtotal())
                    .build()));
        }

        if (appliedVoucher != null) {
            voucherUsageRepository.save(VoucherUsage.builder()
                    .voucher(appliedVoucher)
                    .user(user)
                    .order(savedOrder)
                    .discountApplied(discountAmount)
                    .build());
        }

        if (paymentMethod == PaymentMethod.WALLET_JELLY) {
            int requiredJelly = walletService.calculateRequiredJelly(totalAmount);
            if (requiredJelly > 0) {
                walletService.debitForOrder(
                        userId,
                        requiredJelly,
                        savedOrder.getId(),
                        savedOrder.getOrderCode(),
                        "Payment for Weverse Shop order " + savedOrder.getOrderCode()
                );
            }
            savedOrder.setJellyAmount(requiredJelly);
            savedOrder.setStatus(OrderStatus.PAID.name());
            savedOrder.setPaymentStatus(PaymentStatus.PAID.name());
            savedOrder.setPaidAt(now);
            savedOrder.setExpiresAt(null);
            savedOrder = orderRepository.save(savedOrder);
        }

        if (!isBuyNow) {
            cartItemRepository.deleteAllByCart_UserId(userId);
        }

        notifyOrderStatus(
                userId,
                savedOrder,
                "Order " + savedOrder.getOrderCode() + " Placed",
                "Your order " + savedOrder.getOrderCode() + " is now " + savedOrder.getStatus() + "."
        );

        List<OrderItemResponse> itemDtos = savedItems.stream()
                .map(item -> OrderItemResponse.from(item, false))
                .toList();
        return OrderResponse.from(savedOrder, itemDtos);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> getMyOrders(Integer userId, String status, Pageable pageable) {
        Page<ShopOrder> page;
        if (status != null && !status.isBlank()) {
            String normalizedStatus = OrderStatus.fromString(status).name();
            page = orderRepository.findByUser_IdAndStatusIgnoreCaseOrderByCreatedAtDescIdDesc(
                    userId, normalizedStatus, pageable
            );
        } else {
            page = orderRepository.findByUser_IdOrderByCreatedAtDescIdDesc(userId, pageable);
        }
        return buildOrderPageResponse(page);
    }

    @Transactional(readOnly = true)
    public OrderResponse getMyOrderDetail(Integer userId, Long orderId) {
        ShopOrder order = orderRepository.findWithUserById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        if (order.getUser() == null || !userId.equals(order.getUser().getId())) {
            throw new ForbiddenException("You do not have permission to view this order");
        }
        return toOrderResponse(order);
    }

    @Transactional
    public OrderResponse payOrder(Integer userId, Long orderId, PayOrderRequest request) {
        ShopOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        if (order.getUser() == null || !userId.equals(order.getUser().getId())) {
            throw new ForbiddenException("You do not have permission to pay for this order");
        }
        if (!OrderStatus.PENDING_PAYMENT.name().equalsIgnoreCase(order.getStatus())) {
            throw new BadRequestException("Only orders in PENDING_PAYMENT status can be paid");
        }

        LocalDateTime now = LocalDateTime.now();
        if (order.getExpiresAt() != null && now.isAfter(order.getExpiresAt())) {
            cancelAndRestoreOrder(order, "Payment window expired", now);
            throw new ConflictException("Order payment window has expired and the order was cancelled");
        }

        PaymentMethod method = (request != null && request.paymentMethod() != null && !request.paymentMethod().isBlank())
                ? PaymentMethod.fromString(request.paymentMethod())
                : PaymentMethod.fromString(order.getPaymentMethod());

        if (method == PaymentMethod.COD) {
            throw new BadRequestException("Cannot pay an online pending order with COD");
        }
        if (method == PaymentMethod.STRIPE) {
            throw new BadRequestException("Stripe payments must be completed via /api/v1/payments/stripe checkout session");
        }

        if (method == PaymentMethod.WALLET_JELLY) {
            int requiredJelly = walletService.calculateRequiredJelly(order.getTotalAmount());
            if (requiredJelly > 0) {
                walletService.debitForOrder(
                        userId,
                        requiredJelly,
                        order.getId(),
                        order.getOrderCode(),
                        "Payment for Weverse Shop order " + order.getOrderCode()
                );
            }
            order.setJellyAmount(requiredJelly);
        }

        order.setPaymentMethod(method.name());
        order.setPaymentStatus(PaymentStatus.PAID.name());
        order.setStatus(OrderStatus.PAID.name());
        order.setPaidAt(now);
        order.setExpiresAt(null);
        ShopOrder saved = orderRepository.save(order);

        notifyOrderStatus(
                userId,
                saved,
                "Payment Confirmed: " + saved.getOrderCode(),
                "Payment for order " + saved.getOrderCode() + " succeeded. We will prepare your shipment soon."
        );

        return toOrderResponse(saved);
    }

    /**
     * Marks a Stripe order as PAID from verified Webhook or Checkout Session sync.
     * If the order was already auto-cancelled by timeout, refunds the paid amount as Jelly to prevent fund loss.
     */
    @Transactional
    public ShopOrder markOrderPaidFromStripe(Long orderId, String sessionId, String paymentIntentId) {
        ShopOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));

        if (PaymentStatus.PAID.name().equalsIgnoreCase(order.getPaymentStatus())) {
            if (paymentIntentId != null && !paymentIntentId.isBlank() && order.getStripePaymentIntentId() == null) {
                order.setStripePaymentIntentId(paymentIntentId);
                return orderRepository.save(order);
            }
            return order;
        }

        LocalDateTime now = LocalDateTime.now();
        if (OrderStatus.CANCELLED.name().equalsIgnoreCase(order.getStatus())
                || OrderStatus.REFUNDED.name().equalsIgnoreCase(order.getStatus())) {
            int fallbackJelly = walletService.calculateRequiredJelly(order.getTotalAmount() != null ? order.getTotalAmount() : 0);
            if (fallbackJelly > 0 && order.getUser() != null) {
                walletService.creditRefund(
                        order.getUser().getId(),
                        fallbackJelly,
                        order.getId(),
                        order.getOrderCode(),
                        "Auto-refund as Jelly for late Stripe payment on cancelled order " + order.getOrderCode()
                );
            }
            if (sessionId != null && !sessionId.isBlank()) {
                order.setStripeCheckoutSessionId(sessionId);
            }
            if (paymentIntentId != null && !paymentIntentId.isBlank()) {
                order.setStripePaymentIntentId(paymentIntentId);
            }
            order.setPaymentStatus(PaymentStatus.REFUNDED.name());
            return orderRepository.save(order);
        }

        order.setPaymentMethod(PaymentMethod.STRIPE.name());
        order.setPaymentStatus(PaymentStatus.PAID.name());
        order.setStatus(OrderStatus.PAID.name());
        if (sessionId != null && !sessionId.isBlank()) {
            order.setStripeCheckoutSessionId(sessionId);
        }
        if (paymentIntentId != null && !paymentIntentId.isBlank()) {
            order.setStripePaymentIntentId(paymentIntentId);
        }
        order.setPaidAt(now);
        order.setExpiresAt(null);
        ShopOrder saved = orderRepository.save(order);

        if (saved.getUser() != null) {
            notifyOrderStatus(
                    saved.getUser().getId(),
                    saved,
                    "Stripe Payment Confirmed: " + saved.getOrderCode(),
                    "Your Stripe payment for order " + saved.getOrderCode() + " succeeded."
            );
        }
        return saved;
    }

    @Transactional
    public OrderResponse cancelOrderByUser(Integer userId, Long orderId, CancelOrderRequest request) {
        ShopOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        if (order.getUser() == null || !userId.equals(order.getUser().getId())) {
            throw new ForbiddenException("You do not have permission to cancel this order");
        }
        String currentStatus = order.getStatus() != null ? order.getStatus().toUpperCase(Locale.ROOT) : "";
        if (!USER_CANCELLABLE_STATUSES.contains(currentStatus)) {
            throw new BadRequestException("Order cannot be cancelled in status: " + order.getStatus());
        }

        String reason = (request != null && request.reason() != null && !request.reason().isBlank())
                ? request.reason().trim()
                : "Cancelled by customer";

        ShopOrder updated = cancelAndRestoreOrder(order, reason, LocalDateTime.now());
        notifyOrderStatus(
                userId,
                updated,
                "Order Cancelled: " + updated.getOrderCode(),
                "Your order " + updated.getOrderCode() + " has been cancelled"
                        + (PaymentStatus.REFUNDED.name().equals(updated.getPaymentStatus()) ? " and refunded." : ".")
        );
        return toOrderResponse(updated);
    }

    @Transactional
    public OrderResponse confirmDelivery(Integer userId, Long orderId) {
        ShopOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        if (order.getUser() == null || !userId.equals(order.getUser().getId())) {
            throw new ForbiddenException("You do not have permission to confirm delivery for this order");
        }
        if (!OrderStatus.DELIVERED.name().equalsIgnoreCase(order.getStatus())) {
            throw new BadRequestException("Only DELIVERED orders can be confirmed as completed");
        }

        order.setStatus(OrderStatus.COMPLETED.name());
        order.setCompletedAt(LocalDateTime.now());
        if (PaymentMethod.COD.name().equalsIgnoreCase(order.getPaymentMethod())
                && !PaymentStatus.PAID.name().equalsIgnoreCase(order.getPaymentStatus())) {
            order.setPaymentStatus(PaymentStatus.PAID.name());
            order.setPaidAt(order.getCompletedAt());
        }
        ShopOrder saved = orderRepository.save(order);
        return toOrderResponse(saved);
    }

    @Transactional
    public void expirePendingOrder(Long orderId) {
        ShopOrder order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        if (!OrderStatus.PENDING_PAYMENT.name().equalsIgnoreCase(order.getStatus())) {
            return;
        }
        if (order.getExpiresAt() != null && now.isBefore(order.getExpiresAt())) {
            return;
        }

        ShopOrder cancelled = cancelAndRestoreOrder(order, "Automatically cancelled after payment timeout", now);
        if (cancelled.getUser() != null) {
            notifyOrderStatus(
                    cancelled.getUser().getId(),
                    cancelled,
                    "Order Expired: " + cancelled.getOrderCode(),
                    "Your unpaid order " + cancelled.getOrderCode() + " expired and reserved items were released."
            );
        }
    }

    @Transactional
    public void autoCompleteDeliveredOrder(Long orderId) {
        ShopOrder order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null || !OrderStatus.DELIVERED.name().equalsIgnoreCase(order.getStatus())) {
            return;
        }
        order.setStatus(OrderStatus.COMPLETED.name());
        order.setCompletedAt(LocalDateTime.now());
        if (PaymentMethod.COD.name().equalsIgnoreCase(order.getPaymentMethod())
                && !PaymentStatus.PAID.name().equalsIgnoreCase(order.getPaymentStatus())) {
            order.setPaymentStatus(PaymentStatus.PAID.name());
            order.setPaidAt(order.getCompletedAt());
        }
        orderRepository.save(order);
    }

    /**
     * Shared atomic cancellation & restoration helper (used by user cancel, admin cancel, and expiration scheduler).
     */
    public ShopOrder cancelAndRestoreOrder(ShopOrder order, String reason, LocalDateTime now) {
        List<OrderItem> items = orderItemRepository.findByOrder_IdOrderByIdAsc(order.getId());
        List<OrderItem> sortedBySku = new ArrayList<>(items);
        sortedBySku.sort(Comparator.comparing(item -> item.getSku() != null ? item.getSku().getId() : 0));

        for (OrderItem item : sortedBySku) {
            if (item.getSku() != null) {
                skuRepository.incrementStockAtomic(item.getSku().getId(), item.getQuantity(), now);
            }
            if (item.getProduct() != null) {
                productRepository.decrementSoldCountAtomic(item.getProduct().getId(), item.getQuantity(), now);
            }
        }

        voucherUsageRepository.findByOrder_Id(order.getId()).ifPresent(usage -> {
            if (usage.getVoucher() != null) {
                voucherRepository.decrementUsedCountAtomic(usage.getVoucher().getId(), now);
            }
            voucherUsageRepository.delete(usage);
        });

        boolean wasPaid = PaymentStatus.PAID.name().equalsIgnoreCase(order.getPaymentStatus());
        if (wasPaid) {
            if (PaymentMethod.WALLET_JELLY.name().equalsIgnoreCase(order.getPaymentMethod())
                    && order.getJellyAmount() != null
                    && order.getJellyAmount() > 0
                    && order.getUser() != null) {
                walletService.creditRefund(
                        order.getUser().getId(),
                        order.getJellyAmount(),
                        order.getId(),
                        order.getOrderCode(),
                        "Refund for cancelled order " + order.getOrderCode()
                );
            } else if (PaymentMethod.STRIPE.name().equalsIgnoreCase(order.getPaymentMethod())
                    && order.getStripePaymentIntentId() != null
                    && !order.getStripePaymentIntentId().isBlank()
                    && stripeRefundExecutor != null) {
                stripeRefundExecutor.refundPaymentIntent(
                        order.getStripePaymentIntentId(),
                        "refund-order-" + order.getId(),
                        reason
                );
            }
            order.setPaymentStatus(PaymentStatus.REFUNDED.name());
            order.setStatus(OrderStatus.REFUNDED.name());
        } else {
            order.setStatus(OrderStatus.CANCELLED.name());
        }

        order.setCancelReason(reason);
        order.setCancelledAt(now);
        order.setExpiresAt(null);
        return orderRepository.save(order);
    }

    public PageResponse<OrderResponse> buildOrderPageResponse(Page<ShopOrder> page) {
        List<Long> orderIds = page.getContent().stream().map(ShopOrder::getId).toList();
        if (orderIds.isEmpty()) {
            return PageResponse.from(page.map(o -> OrderResponse.from(o, List.of())));
        }

        List<OrderItem> allItems = orderItemRepository.findByOrder_IdInOrderByIdAsc(orderIds);
        List<Long> itemIds = allItems.stream().map(OrderItem::getId).toList();
        Set<Long> reviewedItemIds = itemIds.isEmpty()
                ? Collections.emptySet()
                : new HashSet<>(reviewRepository.findByOrderItem_IdIn(itemIds).stream()
                .map(ProductReview::getOrderItem)
                .filter(oi -> oi != null && oi.getId() != null)
                .map(OrderItem::getId)
                .toList());

        Map<Long, List<OrderItemResponse>> itemsByOrder = new HashMap<>();
        for (OrderItem item : allItems) {
            if (item.getOrder() != null) {
                itemsByOrder.computeIfAbsent(item.getOrder().getId(), ignored -> new ArrayList<>())
                        .add(OrderItemResponse.from(item, reviewedItemIds.contains(item.getId())));
            }
        }

        Page<OrderResponse> mapped = page.map(o ->
                OrderResponse.from(o, itemsByOrder.getOrDefault(o.getId(), List.of()))
        );
        return PageResponse.from(mapped);
    }

    public OrderResponse toOrderResponse(ShopOrder order) {
        List<OrderItem> items = orderItemRepository.findByOrder_IdOrderByIdAsc(order.getId());
        List<Long> itemIds = items.stream().map(OrderItem::getId).toList();
        Set<Long> reviewedItemIds = itemIds.isEmpty()
                ? Collections.emptySet()
                : new HashSet<>(reviewRepository.findByOrderItem_IdIn(itemIds).stream()
                .map(ProductReview::getOrderItem)
                .filter(oi -> oi != null && oi.getId() != null)
                .map(OrderItem::getId)
                .toList());

        List<OrderItemResponse> itemDtos = items.stream()
                .map(item -> OrderItemResponse.from(item, reviewedItemIds.contains(item.getId())))
                .toList();
        return OrderResponse.from(order, itemDtos);
    }

    private Map<Integer, Integer> resolveRequestedItems(
            Integer userId,
            List<AddCartItemRequest> explicitItems,
            boolean isBuyNow
    ) {
        Map<Integer, Integer> qtyBySku = new LinkedHashMap<>();
        if (isBuyNow) {
            for (AddCartItemRequest item : explicitItems) {
                if (item.skuId() != null && item.quantity() != null && item.quantity() > 0) {
                    qtyBySku.merge(item.skuId(), item.quantity(), Integer::sum);
                }
            }
            return qtyBySku;
        }

        List<CartItem> cartItems = cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(userId);
        for (CartItem item : cartItems) {
            if (item.getSku() != null && item.getQuantity() != null && item.getQuantity() > 0) {
                qtyBySku.merge(item.getSku().getId(), item.getQuantity(), Integer::sum);
            }
        }
        return qtyBySku;
    }

    private String resolveIdempotencyKey(String headerKey, String bodyKey) {
        String resolved = (headerKey != null && !headerKey.isBlank()) ? headerKey : bodyKey;
        if (resolved == null || resolved.isBlank()) {
            throw new BadRequestException("idempotencyKey is required");
        }
        String trimmed = resolved.trim();
        if (trimmed.length() > 100) {
            throw new BadRequestException("idempotencyKey must not exceed 100 characters");
        }
        return trimmed;
    }

    private String generateOrderCode(LocalDateTime now) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
        return "WEV-SH-" + now.format(ORDER_CODE_DATE) + "-" + suffix;
    }

    public void notifyOrderStatus(Integer userId, ShopOrder order, String title, String message) {
        if (notificationService == null || userId == null || order == null) {
            return;
        }
        Integer targetId = (order.getId() != null && order.getId() <= Integer.MAX_VALUE)
                ? order.getId().intValue()
                : null;
        notificationService.notifyUser(
                userId,
                null,
                null,
                NotificationType.ORDER_STATUS,
                targetId,
                "SHOP_ORDER",
                title,
                message
        );
    }
}
