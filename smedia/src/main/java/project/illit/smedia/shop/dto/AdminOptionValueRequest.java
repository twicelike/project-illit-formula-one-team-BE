package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import project.illit.smedia.common.validation.SafeMediaUrl;

public record AdminOptionValueRequest(
        @NotBlank(message = "Option value is required")
        @Size(max = 255, message = "Option value must not exceed 255 characters")
        String value,

        @SafeMediaUrl
        @Size(max = 500, message = "Image URL must not exceed 500 characters")
        String image,

        Integer displayOrder
) {
}
