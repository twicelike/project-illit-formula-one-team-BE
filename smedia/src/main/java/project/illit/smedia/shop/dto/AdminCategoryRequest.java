package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import project.illit.smedia.common.validation.SafeMediaUrl;

public record AdminCategoryRequest(
        @NotBlank(message = "Category name is required")
        @Size(max = 255, message = "Category name must not exceed 255 characters")
        String name,

        @Size(max = 120, message = "Category slug must not exceed 120 characters")
        String slug,

        @Size(max = 1000, message = "Description must not exceed 1000 characters")
        String description,

        @SafeMediaUrl
        @Size(max = 500, message = "imageUrl must not exceed 500 characters")
        String imageUrl,

        Integer displayOrder,

        Boolean isActive
) {
}
