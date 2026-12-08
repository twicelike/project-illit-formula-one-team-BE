package project.illit.smedia.shop.dto;

public record VoucherPreviewResponse(
        int subtotal,
        int eligibleSubtotal,
        int discountAmount,
        int shippingFee,
        int totalAmount,
        int requiredJelly,
        boolean voucherApplied,
        String voucherCode,
        String message
) {
}
