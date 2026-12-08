package project.illit.smedia.shop.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.shop.config.ShopProperties;
import project.illit.smedia.shop.dto.AddCartItemRequest;
import project.illit.smedia.shop.dto.VoucherPreviewRequest;
import project.illit.smedia.shop.dto.VoucherPreviewResponse;
import project.illit.smedia.shop.dto.VoucherResponse;
import project.illit.smedia.shop.entity.CartItem;
import project.illit.smedia.shop.entity.DiscountType;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductSku;
import project.illit.smedia.shop.entity.Voucher;
import project.illit.smedia.shop.repository.CartItemRepository;
import project.illit.smedia.shop.repository.ProductSkuRepository;
import project.illit.smedia.shop.repository.VoucherRepository;
import project.illit.smedia.shop.repository.VoucherUsageRepository;
import project.illit.smedia.wallet.service.WalletService;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VoucherService {

    private final VoucherRepository voucherRepository;
    private final VoucherUsageRepository voucherUsageRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductSkuRepository skuRepository;
    private final WalletService walletService;
    private final ShopProperties shopProperties;

    public record PricedLine(ProductSku sku, Product product, int quantity, int unitPrice, int lineSubtotal) {
    }

    public record VoucherEvaluation(Voucher voucher, int eligibleSubtotal, int discountAmount) {
    }

    @Transactional(readOnly = true)
    public List<VoucherResponse> listPublicVouchers(Integer fandomId) {
        return voucherRepository.findActivePublicVouchers(LocalDateTime.now(), fandomId)
                .stream()
                .map(VoucherResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public VoucherPreviewResponse previewVoucher(Integer userId, VoucherPreviewRequest request) {
        List<PricedLine> lines = resolvePreviewLines(userId, request.items());
        if (lines.isEmpty()) {
            throw new BadRequestException("No items available to preview");
        }

        int subtotal = lines.stream().mapToInt(PricedLine::lineSubtotal).sum();
        int shippingFee = calculateShippingFee(subtotal);

        if (request.voucherCode() == null || request.voucherCode().isBlank()) {
            int total = subtotal + shippingFee;
            return new VoucherPreviewResponse(
                    subtotal,
                    subtotal,
                    0,
                    shippingFee,
                    total,
                    walletService.calculateRequiredJelly(total),
                    false,
                    null,
                    "No voucher applied"
            );
        }

        VoucherEvaluation eval = evaluateForItems(request.voucherCode(), userId, lines, LocalDateTime.now());
        int total = Math.max(0, subtotal - eval.discountAmount()) + shippingFee;

        return new VoucherPreviewResponse(
                subtotal,
                eval.eligibleSubtotal(),
                eval.discountAmount(),
                shippingFee,
                total,
                walletService.calculateRequiredJelly(total),
                true,
                eval.voucher().getCode(),
                "Voucher applied successfully"
        );
    }

    public VoucherEvaluation evaluateForItems(
            String rawCode,
            Integer userId,
            List<PricedLine> lines,
            LocalDateTime now
    ) {
        String code = rawCode.trim();
        Voucher voucher = voucherRepository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new BadRequestException("Voucher code not found: " + code));

        if (!Boolean.TRUE.equals(voucher.getIsActive())) {
            throw new BadRequestException("Voucher is no longer active");
        }
        if (voucher.getStartAt() != null && now.isBefore(voucher.getStartAt())) {
            throw new BadRequestException("Voucher is not active yet");
        }
        if (voucher.getEndAt() != null && now.isAfter(voucher.getEndAt())) {
            throw new BadRequestException("Voucher has expired");
        }

        int usedCount = voucher.getUsedCount() != null ? voucher.getUsedCount() : 0;
        if (voucher.getTotalUsageLimit() != null && usedCount >= voucher.getTotalUsageLimit()) {
            throw new BadRequestException("Voucher total usage limit has been reached");
        }

        int userLimit = voucher.getUserUsageLimit() != null ? voucher.getUserUsageLimit() : 1;
        long userUsed = voucherUsageRepository.countByVoucher_IdAndUser_Id(voucher.getId(), userId);
        if (userLimit > 0 && userUsed >= userLimit) {
            throw new BadRequestException("You have already reached the usage limit for this voucher");
        }

        int eligibleSubtotal;
        if (voucher.getFandom() != null) {
            Integer targetFandomId = voucher.getFandom().getId();
            eligibleSubtotal = lines.stream()
                    .filter(line -> line.product() != null
                            && line.product().getFandom() != null
                            && targetFandomId.equals(line.product().getFandom().getId()))
                    .mapToInt(PricedLine::lineSubtotal)
                    .sum();
            if (eligibleSubtotal <= 0) {
                throw new BadRequestException(
                        "Voucher " + voucher.getCode() + " applies only to " + voucher.getFandom().getName() + " merchandise"
                );
            }
        } else {
            eligibleSubtotal = lines.stream().mapToInt(PricedLine::lineSubtotal).sum();
        }

        int minOrderValue = voucher.getMinOrderValue() != null ? voucher.getMinOrderValue() : 0;
        if (eligibleSubtotal < minOrderValue) {
            throw new BadRequestException(
                    "Minimum eligible order value for voucher " + voucher.getCode() + " is " + formatCents(minOrderValue)
            );
        }

        DiscountType discountType = DiscountType.fromString(voucher.getDiscountType());
        int discountValue = voucher.getDiscountValue() != null ? voucher.getDiscountValue() : 0;
        int discountAmount;
        if (discountType == DiscountType.PERCENT) {
            long rawDiscount = ((long) eligibleSubtotal * discountValue) / 100L;
            discountAmount = (int) Math.min(rawDiscount, eligibleSubtotal);
            if (voucher.getMaxDiscountAmount() != null && voucher.getMaxDiscountAmount() > 0) {
                discountAmount = Math.min(discountAmount, voucher.getMaxDiscountAmount());
            }
        } else {
            discountAmount = Math.min(discountValue, eligibleSubtotal);
        }

        discountAmount = Math.max(0, Math.min(discountAmount, eligibleSubtotal));
        return new VoucherEvaluation(voucher, eligibleSubtotal, discountAmount);
    }

    public int calculateShippingFee(int subtotal) {
        if (subtotal <= 0) {
            return 0;
        }
        return subtotal >= shopProperties.getFreeShippingThresholdCents()
                ? 0
                : shopProperties.getDefaultShippingFeeCents();
    }

    private List<PricedLine> resolvePreviewLines(Integer userId, List<AddCartItemRequest> explicitItems) {
        List<PricedLine> result = new ArrayList<>();
        if (explicitItems != null && !explicitItems.isEmpty()) {
            Map<Integer, Integer> qtyBySku = new LinkedHashMap<>();
            for (AddCartItemRequest req : explicitItems) {
                qtyBySku.merge(req.skuId(), req.quantity(), Integer::sum);
            }
            for (Map.Entry<Integer, Integer> entry : qtyBySku.entrySet()) {
                ProductSku sku = skuRepository.findWithProductById(entry.getKey())
                        .orElseThrow(() -> new ResourceNotFoundException("SKU not found: " + entry.getKey()));
                int unitPrice = sku.getPrice() != null ? sku.getPrice() : 0;
                result.add(new PricedLine(sku, sku.getProduct(), entry.getValue(), unitPrice, unitPrice * entry.getValue()));
            }
            return result;
        }

        List<CartItem> cartItems = cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(userId);
        for (CartItem item : cartItems) {
            ProductSku sku = item.getSku();
            if (sku != null && sku.getProduct() != null) {
                int unitPrice = sku.getPrice() != null ? sku.getPrice() : 0;
                int qty = item.getQuantity() != null ? item.getQuantity() : 0;
                if (qty > 0) {
                    result.add(new PricedLine(sku, sku.getProduct(), qty, unitPrice, unitPrice * qty));
                }
            }
        }
        return result;
    }

    private String formatCents(int cents) {
        return String.format("$%.2f", cents / 100.0);
    }
}
