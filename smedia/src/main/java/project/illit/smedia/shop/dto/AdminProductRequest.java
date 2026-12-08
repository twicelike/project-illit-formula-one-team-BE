package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import project.illit.smedia.common.validation.SafeMediaUrl;

import java.time.LocalDateTime;
import java.util.List;

public record AdminProductRequest(
        @NotBlank(message = "Product name is required")
        @Size(max = 255, message = "Product name must not exceed 255 characters")
        String name,

        @Size(max = 255, message = "Slug must not exceed 255 characters")
        String slug,

        Integer fandomId,

        List<Integer> categoryIds,

        @Size(max = 5000, message = "Description must not exceed 5000 characters")
        String description,

        @NotNull(message = "basePrice is required")
        @Min(value = 0, message = "basePrice must be non-negative")
        Integer basePrice,

        @SafeMediaUrl
        @Size(max = 500, message = "thumbnailUrl must not exceed 500 characters")
        String thumbnailUrl,

        @Size(max = 12, message = "galleryUrls must not exceed 12 items")
        List<@SafeMediaUrl String> galleryUrls,

        @Size(max = 30, message = "saleType must not exceed 30 characters")
        String saleType,

        @Size(max = 8, message = "badges must not exceed 8 items")
        List<@Size(max = 40) String> badges,

        @Min(value = 1, message = "maxPerOrder must be at least 1")
        Integer maxPerOrder,

        LocalDateTime preorderReleaseAt,

        Boolean isPublished
) {
}
