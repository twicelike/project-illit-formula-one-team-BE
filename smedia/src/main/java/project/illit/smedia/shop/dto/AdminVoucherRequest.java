package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record AdminVoucherRequest(
        @NotBlank(message = "Voucher code is required")
        @Size(max = 100, message = "Voucher code must not exceed 100 characters")
        String code,

        @Size(max = 1000, message = "Description must not exceed 1000 characters")
        String description,

        Integer fandomId,

        @NotBlank(message = "discountType is required")
        String discountType,

        @NotNull(message = "discountValue is required")
        @Min(value = 1, message = "discountValue must be positive")
        Integer discountValue,

        @Min(value = 0, message = "maxDiscountAmount must be non-negative")
        Integer maxDiscountAmount,

        @Min(value = 0, message = "minOrderValue must be non-negative")
        Integer minOrderValue,

        @Min(value = 1, message = "totalUsageLimit must be positive")
        Integer totalUsageLimit,

        @Min(value = 1, message = "userUsageLimit must be positive")
        Integer userUsageLimit,

        LocalDateTime startAt,

        LocalDateTime endAt,

        Boolean isActive
) {
}
