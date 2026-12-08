package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import project.illit.smedia.common.validation.SafeMediaUrl;

import java.util.List;

public record CreateReviewRequest(
        @NotNull(message = "rating is required")
        @Min(value = 1, message = "rating must be between 1 and 5")
        @Max(value = 5, message = "rating must be between 1 and 5")
        Integer rating,

        @Size(max = 2000, message = "Review content must not exceed 2000 characters")
        String content,

        @Size(max = 5, message = "You can attach up to 5 images per review")
        List<@SafeMediaUrl String> images
) {
}
