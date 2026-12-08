package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.NotNull;

public record AdminToggleActiveRequest(
        @NotNull(message = "isActive is required")
        Boolean isActive
) {
}
