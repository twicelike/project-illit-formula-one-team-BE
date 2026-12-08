package project.illit.smedia.shop.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AdminProductOptionRequest(
        @NotBlank(message = "Option name is required")
        @Size(max = 255, message = "Option name must not exceed 255 characters")
        String name,

        Integer position,

        @Size(max = 50, message = "Cannot define more than 50 values per option")
        List<@Valid AdminOptionValueRequest> values
) {
}
