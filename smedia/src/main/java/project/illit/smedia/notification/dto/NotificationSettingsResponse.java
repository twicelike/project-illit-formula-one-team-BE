package project.illit.smedia.notification.dto;

import project.illit.smedia.notification.entity.UserNotificationSetting;

public record NotificationSettingsResponse(
        boolean notifySocial,
        boolean notifyArtistUpdates,
        boolean notifyDm,
        boolean notifyShopOrders,
        boolean notifyEvents
) {
    public static NotificationSettingsResponse defaultSettings() {
        return new NotificationSettingsResponse(true, true, true, true, true);
    }

    public static NotificationSettingsResponse from(UserNotificationSetting entity) {
        if (entity == null) {
            return defaultSettings();
        }
        return new NotificationSettingsResponse(
                Boolean.TRUE.equals(entity.getNotifySocial()),
                Boolean.TRUE.equals(entity.getNotifyArtistUpdates()),
                Boolean.TRUE.equals(entity.getNotifyDm()),
                Boolean.TRUE.equals(entity.getNotifyShopOrders()),
                Boolean.TRUE.equals(entity.getNotifyEvents())
        );
    }
}
