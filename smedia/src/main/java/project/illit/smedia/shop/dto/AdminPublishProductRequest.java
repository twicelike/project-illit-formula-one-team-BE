package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.NotNull;

public record AdminPublishProductRequest(
        @NotNull(message = "isPublished is required")
        Boolean isPublished
) {
}
