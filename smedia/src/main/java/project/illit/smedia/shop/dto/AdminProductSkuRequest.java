package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import project.illit.smedia.common.validation.SafeMediaUrl;

import java.util.Map;

public record AdminProductSkuRequest(
        @NotBlank(message = "SKU code is required")
        @Size(max = 100, message = "SKU code must not exceed 100 characters")
        String code,

        @NotNull(message = "SKU price is required")
        @Min(value = 0, message = "SKU price must be non-negative")
        Integer price,

        @NotNull(message = "SKU stock is required")
        @Min(value = 0, message = "SKU stock must be non-negative")
        Integer stock,

        Map<String, String> attributeCombination,

        @SafeMediaUrl
        @Size(max = 500, message = "imageUrl must not exceed 500 characters")
        String imageUrl,

        Boolean isActive
) {
}
