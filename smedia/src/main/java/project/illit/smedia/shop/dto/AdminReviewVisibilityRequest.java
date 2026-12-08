package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.NotNull;

public record AdminReviewVisibilityRequest(
        @NotNull(message = "isHidden is required")
        Boolean isHidden
) {
}
