package project.illit.smedia.notification.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.notification.dto.NotificationResponse;
import project.illit.smedia.notification.entity.Notification;
import project.illit.smedia.notification.entity.NotificationType;
import project.illit.smedia.notification.repository.NotificationRepository;
import project.illit.smedia.user.entity.Role;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.ArtistProfileRepository;
import project.illit.smedia.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private OfficialFandomRepository fandomRepository;
    @Mock
    private FandomMemberRepository fandomMemberRepository;
    @Mock
    private ArtistProfileRepository artistProfileRepository;

    private NotificationRealtimeHub realtimeHub;
    private NotificationService notificationService;

    private User fanUser;
    private User artistUser;
    private OfficialFandom fandom;

    @BeforeEach
    void setUp() {
        realtimeHub = new NotificationRealtimeHub();
        notificationService = new NotificationService(
                notificationRepository,
                userRepository,
                fandomRepository,
                fandomMemberRepository,
                artistProfileRepository,
                realtimeHub
        );

        fanUser = User.builder()
                .id(10)
                .name("GLLIT Fan")
                .email("fan@weverse.local")
                .role(Role.builder().id(3).name("FAN").build())
                .isActive(true)
                .build();

        artistUser = User.builder()
                .id(20)
                .name("YUNAH")
                .email("yunah@belift.kr")
                .role(Role.builder().id(2).name("ARTIST").build())
                .isActive(true)
                .build();

        fandom = OfficialFandom.builder().id(1).name("ILLIT").status("ACTIVE").build();
    }

    @Test
    void notifyUser_skipsSelfNotification() {
        notificationService.notifyUser(
                10,
                10,
                1,
                NotificationType.POST_REACTION,
                99,
                "POST",
                "Self cheer",
                "Ignored"
        );

        verifyNoInteractions(notificationRepository);
    }

    @Test
    void notifyUser_deduplicatesRecentReactionNotifications() {
        Notification existing = Notification.builder()
                .id(5L)
                .recipient(fanUser)
                .actor(artistUser)
                .fandom(fandom)
                .type(NotificationType.POST_REACTION.name())
                .targetId(100)
                .targetType("POST")
                .title("Artist cheered")
                .message("Artist liked your post.")
                .isRead(true)
                .readAt(LocalDateTime.now().minusMinutes(1))
                .createdAt(LocalDateTime.now().minusMinutes(2))
                .build();

        when(notificationRepository
                .findFirstByRecipient_IdAndActor_IdAndTypeAndTargetIdAndTargetTypeAndCreatedAtAfterOrderByCreatedAtDesc(
                        eq(10), eq(20), eq("POST_REACTION"), eq(100), eq("POST"), any(LocalDateTime.class)
                )).thenReturn(Optional.of(existing));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        notificationService.notifyUser(
                10,
                20,
                1,
                NotificationType.POST_REACTION,
                100,
                "POST",
                "Artist YUNAH cheered your post",
                "Artist YUNAH liked your post."
        );

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(5L);
        assertThat(captor.getValue().getIsRead()).isFalse();
        assertThat(captor.getValue().getReadAt()).isNull();
    }

    @Test
    void notifyFandomMembers_savesInBatchAndSkipsOfflineUnreadCountQueries() {
        User secondFan = User.builder().id(11).name("Fan 2").email("f2@test.com").isActive(true).build();
        when(fandomMemberRepository.findMemberUserIdsByFandomIdExcluding(1, 20)).thenReturn(List.of(10, 11));
        when(userRepository.findAllById(List.of(10, 11))).thenReturn(List.of(fanUser, secondFan));
        when(userRepository.findById(20)).thenReturn(Optional.of(artistUser));
        when(fandomRepository.findById(1)).thenReturn(Optional.of(fandom));
        when(artistProfileRepository.findWithDetailsByUserId(20)).thenReturn(Optional.empty());
        when(notificationRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        notificationService.notifyFandomMembers(
                1,
                20,
                NotificationType.ARTIST_LIVE,
                77,
                "LIVESTREAM",
                "YUNAH is LIVE now!",
                "Practice room stream"
        );

        verify(notificationRepository).saveAll(anyList());
        // Neither user has active SSE subscribers, so no per-recipient count queries are executed
        verify(notificationRepository, never()).countByRecipient_IdAndIsReadFalse(any());
    }

    @Test
    void markAsReadAndDelete_enforceRecipientOwnership() {
        Notification own = Notification.builder()
                .id(12L)
                .recipient(fanUser)
                .actor(artistUser)
                .type(NotificationType.NEW_FOLLOWER.name())
                .message("Following you")
                .isRead(false)
                .createdAt(LocalDateTime.now())
                .build();

        when(notificationRepository.findByIdAndRecipient_Id(12L, 10)).thenReturn(Optional.of(own));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));
        when(notificationRepository.countByRecipient_IdAndIsReadFalse(10)).thenReturn(0L);
        when(notificationRepository.findByIdAndRecipient_Id(12L, 999)).thenReturn(Optional.empty());

        NotificationResponse read = notificationService.markAsRead(10, 12L);
        assertThat(read.isRead()).isTrue();

        assertThatThrownBy(() -> notificationService.deleteNotification(999, 12L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void realtimeHub_enforcesOneTimeSseTicket() {
        String ticket = realtimeHub.issueTicket(10);
        assertThat(realtimeHub.consumeTicket(ticket)).contains(10);
        assertThat(realtimeHub.consumeTicket(ticket)).isEmpty();
        assertThat(realtimeHub.consumeTicket("missing-ticket")).isEmpty();
    }
}
