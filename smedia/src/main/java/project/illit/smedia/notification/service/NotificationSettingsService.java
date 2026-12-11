package project.illit.smedia.notification.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.notification.dto.NotificationSettingsResponse;
import project.illit.smedia.notification.dto.UpdateNotificationSettingsRequest;
import project.illit.smedia.notification.entity.NotificationType;
import project.illit.smedia.notification.entity.UserNotificationSetting;
import project.illit.smedia.notification.repository.UserNotificationSettingRepository;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class NotificationSettingsService {

    private final UserNotificationSettingRepository settingRepository;

    @Transactional(readOnly = true)
    public NotificationSettingsResponse getSettings(Integer userId) {
        if (userId == null) {
            return NotificationSettingsResponse.defaultSettings();
        }
        return settingRepository.findById(userId)
                .map(NotificationSettingsResponse::from)
                .orElseGet(NotificationSettingsResponse::defaultSettings);
    }

    @Transactional
    public NotificationSettingsResponse updateSettings(Integer userId, UpdateNotificationSettingsRequest request) {
        UserNotificationSetting setting = settingRepository.findById(userId)
                .orElseGet(() -> UserNotificationSetting.builder().userId(userId).build());
        setting.setNotifySocial(Boolean.TRUE.equals(request.notifySocial()));
        setting.setNotifyArtistUpdates(Boolean.TRUE.equals(request.notifyArtistUpdates()));
        setting.setNotifyDm(Boolean.TRUE.equals(request.notifyDm()));
        setting.setNotifyShopOrders(Boolean.TRUE.equals(request.notifyShopOrders()));
        setting.setNotifyEvents(Boolean.TRUE.equals(request.notifyEvents()));
        UserNotificationSetting saved = settingRepository.save(setting);
        return NotificationSettingsResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public boolean isTypeEnabled(Integer userId, NotificationType type) {
        if (userId == null || type == null || type == NotificationType.SYSTEM) {
            return true;
        }
        return settingRepository.findById(userId)
                .map(setting -> isEnabledForSetting(setting, type))
                .orElse(true);
    }

    @Transactional(readOnly = true)
    public Set<Integer> filterEnabledRecipients(Collection<Integer> userIds, NotificationType type) {
        if (userIds == null || userIds.isEmpty()) {
            return Set.of();
        }
        if (type == null || type == NotificationType.SYSTEM) {
            return new HashSet<>(userIds);
        }
        Map<Integer, UserNotificationSetting> byUserId = new HashMap<>();
        for (UserNotificationSetting row : settingRepository.findByUserIdIn(userIds)) {
            byUserId.put(row.getUserId(), row);
        }
        Set<Integer> allowed = new HashSet<>(userIds.size());
        for (Integer userId : userIds) {
            if (userId == null) {
                continue;
            }
            UserNotificationSetting row = byUserId.get(userId);
            if (row == null || isEnabledForSetting(row, type)) {
                allowed.add(userId);
            }
        }
        return allowed;
    }

    private boolean isEnabledForSetting(UserNotificationSetting setting, NotificationType type) {
        return switch (type) {
            case POST_REACTION, COMMENT_REACTION, POST_COMMENT, COMMENT_REPLY, NEW_FOLLOWER, FAN_LETTER ->
                    Boolean.TRUE.equals(setting.getNotifySocial());
            case ARTIST_POST, ARTIST_LIVE ->
                    Boolean.TRUE.equals(setting.getNotifyArtistUpdates());
            case DM_MESSAGE, DM_LIKED ->
                    Boolean.TRUE.equals(setting.getNotifyDm());
            case ORDER_STATUS, WALLET_ACTIVITY ->
                    Boolean.TRUE.equals(setting.getNotifyShopOrders());
            case EVENT_STATUS ->
                    Boolean.TRUE.equals(setting.getNotifyEvents());
            case SYSTEM -> true;
        };
    }
}
