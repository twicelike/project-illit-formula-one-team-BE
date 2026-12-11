package project.illit.smedia.notification.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateNotificationSettingsRequest(
        @NotNull(message = "notifySocial is required") Boolean notifySocial,
        @NotNull(message = "notifyArtistUpdates is required") Boolean notifyArtistUpdates,
        @NotNull(message = "notifyDm is required") Boolean notifyDm,
        @NotNull(message = "notifyShopOrders is required") Boolean notifyShopOrders,
        @NotNull(message = "notifyEvents is required") Boolean notifyEvents
) {
}
