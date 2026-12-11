package project.illit.smedia.notification.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import project.illit.smedia.notification.dto.NotificationSettingsResponse;
import project.illit.smedia.notification.dto.UpdateNotificationSettingsRequest;
import project.illit.smedia.notification.entity.NotificationType;
import project.illit.smedia.notification.entity.UserNotificationSetting;
import project.illit.smedia.notification.repository.UserNotificationSettingRepository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationSettingsServiceTest {

    @Mock
    private UserNotificationSettingRepository settingRepository;

    private NotificationSettingsService settingsService;

    @BeforeEach
    void setUp() {
        settingsService = new NotificationSettingsService(settingRepository);
    }

    @Test
    void getSettings_whenMissing_returnsAllEnabledDefaults() {
        when(settingRepository.findById(42)).thenReturn(Optional.empty());

        NotificationSettingsResponse res = settingsService.getSettings(42);

        assertThat(res.notifySocial()).isTrue();
        assertThat(res.notifyArtistUpdates()).isTrue();
        assertThat(res.notifyDm()).isTrue();
        assertThat(res.notifyShopOrders()).isTrue();
        assertThat(res.notifyEvents()).isTrue();
    }

    @Test
    void updateSettings_persistsFlagsAndFiltersNotifications() {
        when(settingRepository.findById(7)).thenReturn(Optional.empty());
        when(settingRepository.save(any(UserNotificationSetting.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        UpdateNotificationSettingsRequest req = new UpdateNotificationSettingsRequest(
                false, true, false, true, false
        );
        NotificationSettingsResponse updated = settingsService.updateSettings(7, req);

        assertThat(updated.notifySocial()).isFalse();
        assertThat(updated.notifyArtistUpdates()).isTrue();
        assertThat(updated.notifyDm()).isFalse();
        assertThat(updated.notifyShopOrders()).isTrue();
        assertThat(updated.notifyEvents()).isFalse();

        ArgumentCaptor<UserNotificationSetting> captor = ArgumentCaptor.forClass(UserNotificationSetting.class);
        verify(settingRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(7);
        assertThat(captor.getValue().getNotifyDm()).isFalse();
    }

    @Test
    void isTypeEnabledAndFilterRecipients_respectMutedCategoriesAndKeepSystemAlwaysOn() {
        UserNotificationSetting mutedDm = UserNotificationSetting.builder()
                .userId(10)
                .notifySocial(true)
                .notifyArtistUpdates(false)
                .notifyDm(false)
                .notifyShopOrders(true)
                .notifyEvents(true)
                .build();

        when(settingRepository.findById(10)).thenReturn(Optional.of(mutedDm));
        assertThat(settingsService.isTypeEnabled(10, NotificationType.DM_MESSAGE)).isFalse();
        assertThat(settingsService.isTypeEnabled(10, NotificationType.ARTIST_LIVE)).isFalse();
        assertThat(settingsService.isTypeEnabled(10, NotificationType.ORDER_STATUS)).isTrue();
        assertThat(settingsService.isTypeEnabled(10, NotificationType.SYSTEM)).isTrue();

        when(settingRepository.findByUserIdIn(List.of(10, 11))).thenReturn(List.of(mutedDm));
        Set<Integer> allowedForLive = settingsService.filterEnabledRecipients(List.of(10, 11), NotificationType.ARTIST_LIVE);
        assertThat(allowedForLive).containsExactly(11);
    }
}
