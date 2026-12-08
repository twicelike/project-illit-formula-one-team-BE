package project.illit.smedia.shop.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record MergeCartRequest(
        @NotNull(message = "items is required")
        @Size(max = 50, message = "Cannot merge more than 50 cart items at once")
        List<@Valid AddCartItemRequest> items
) {
}
