package project.illit.smedia.shop.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

public record VoucherPreviewRequest(
        @Size(max = 100, message = "voucherCode must not exceed 100 characters")
        String voucherCode,

        @Size(max = 50, message = "Cannot preview more than 50 items")
        List<@Valid AddCartItemRequest> items
) {
}
