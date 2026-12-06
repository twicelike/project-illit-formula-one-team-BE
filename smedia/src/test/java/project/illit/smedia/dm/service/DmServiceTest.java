package project.illit.smedia.dm.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.dm.dto.DmArtistFanThreadResponse;
import project.illit.smedia.dm.dto.DmMessageResponse;
import project.illit.smedia.dm.dto.DmMessagesResponse;
import project.illit.smedia.dm.dto.DmRoomSummaryResponse;
import project.illit.smedia.dm.dto.SendDmMessageRequest;
import project.illit.smedia.dm.entity.DmMessage;
import project.illit.smedia.dm.entity.DmRoom;
import project.illit.smedia.dm.entity.DmRoomType;
import project.illit.smedia.dm.entity.DmSubscription;
import project.illit.smedia.dm.entity.DmSubscriptionStatus;
import project.illit.smedia.dm.repository.DmMessageRepository;
import project.illit.smedia.dm.repository.DmReadStateRepository;
import project.illit.smedia.dm.repository.DmRoomRepository;
import project.illit.smedia.dm.repository.DmSubscriptionRepository;
import project.illit.smedia.fandom.entity.FandomMember;
import project.illit.smedia.fandom.entity.FandomStatus;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.notification.entity.NotificationType;
import project.illit.smedia.notification.service.NotificationService;
import project.illit.smedia.user.entity.ArtistProfile;
import project.illit.smedia.user.entity.FollowId;
import project.illit.smedia.user.entity.Role;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.ArtistProfileRepository;
import project.illit.smedia.user.repository.FollowRepository;
import project.illit.smedia.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DmServiceTest {

    @Mock
    private DmSubscriptionRepository subscriptionRepo;
    @Mock
    private DmRoomRepository roomRepo;
    @Mock
    private DmMessageRepository messageRepo;
    @Mock
    private DmReadStateRepository readStateRepo;
    @Mock
    private ArtistProfileRepository artistProfileRepo;
    @Mock
    private UserRepository userRepo;
    @Mock
    private FandomMemberRepository fandomMemberRepo;
    @Mock
    private FollowRepository followRepo;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private NotificationService notificationService;

    private DmRealtimeHub realtimeHub;
    private DmService dmService;

    private User fanUser;
    private User fanUserTwo;
    private User artistUser;
    private ArtistProfile yunahProfile;
    private OfficialFandom illitFandom;
    private DmRoom artistRoom;

    @BeforeEach
    void setUp() {
        realtimeHub = new DmRealtimeHub();
        dmService = new DmService(
                subscriptionRepo,
                roomRepo,
                messageRepo,
                readStateRepo,
                artistProfileRepo,
                userRepo,
                fandomMemberRepo,
                followRepo,
                realtimeHub,
                jdbcTemplate
        );
        dmService.setNotificationService(notificationService);

        Role fanRole = Role.builder().id(3).name("FAN").build();
        Role artistRole = Role.builder().id(2).name("ARTIST").build();

        fanUser = User.builder().id(10).name("Default Minh").email("fan@weverse.local").role(fanRole).isActive(true).build();
        fanUserTwo = User.builder().id(11).name("Fan Two").email("fan2@weverse.local").role(fanRole).isActive(true).build();
        artistUser = User.builder().id(20).name("YUNAH").email("illit.yunah@artist.weverse.local").role(artistRole).isActive(true).build();

        yunahProfile = ArtistProfile.builder().userId(20).user(artistUser).stageName("YUNAH").build();
        illitFandom = OfficialFandom.builder().id(1).name("ILLIT").status(FandomStatus.ACTIVE.name()).build();
        artistRoom = DmRoom.builder()
                .id(100L)
                .type(DmRoomType.ARTIST_CHANNEL.name())
                .artist(yunahProfile)
                .fandom(illitFandom)
                .allowFanReplies(true)
                .build();
    }

    @Test
    void subscribeToArtist_requiresCommunityMembershipFirst() {
        FandomMember artistMembership = FandomMember.builder().fandom(illitFandom).user(artistUser).role("ARTIST").build();

        when(userRepo.findById(10)).thenReturn(Optional.of(fanUser));
        when(artistProfileRepo.findWithDetailsByUserId(20)).thenReturn(Optional.of(yunahProfile));
        when(fandomMemberRepo.findArtistMembershipsByUserId(20)).thenReturn(List.of(artistMembership));
        when(fandomMemberRepo.findByFandom_IdAndUser_Id(1, 10)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> dmService.subscribeToArtist(10, 20))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("join ILLIT community");
    }

    @Test
    void getRoomMessages_personalizesBroadcastTemplateUsingCommunityNickname() {
        DmSubscription sub = DmSubscription.builder()
                .id(1L)
                .user(fanUser)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .status(DmSubscriptionStatus.ACTIVE.name())
                .isMuted(false)
                .build();

        FandomMember fanMembership = FandomMember.builder()
                .fandom(illitFandom)
                .user(fanUser)
                .role("MEMBER")
                .nickname("GLLIT")
                .build();

        DmMessage broadcast = DmMessage.builder()
                .id(50L)
                .room(artistRoom)
                .sender(artistUser)
                .recipient(null)
                .content("{{name}} ơi hôm nay ăn cơm chưa?")
                .createdAt(LocalDateTime.now())
                .build();

        when(userRepo.findById(10)).thenReturn(Optional.of(fanUser));
        when(roomRepo.findWithDetailsById(100L)).thenReturn(Optional.of(artistRoom));
        when(subscriptionRepo.findByUser_IdAndArtist_UserId(10, 20)).thenReturn(Optional.of(sub));
        when(fandomMemberRepo.findByFandom_IdAndUser_Id(1, 10)).thenReturn(Optional.of(fanMembership));
        when(messageRepo.findVisibleArtistChannelMessages(eq(100L), eq(10), any()))
                .thenReturn(new PageImpl<>(List.of(broadcast)));
        when(readStateRepo.findByRoom_IdAndUser_Id(100L, 10)).thenReturn(Optional.empty());
        when(messageRepo.countUnreadArtistChannelMessages(100L, 10, 0L)).thenReturn(1L);

        DmMessagesResponse res = dmService.getRoomMessages(10, 100L, PageRequest.of(0, 20));

        assertThat(res.room().communityNickname()).isEqualTo("GLLIT");
        assertThat(res.messages().getItems()).hasSize(1);
        assertThat(res.messages().getItems().get(0).content()).isEqualTo("GLLIT ơi hôm nay ăn cơm chưa?");
        assertThat(res.messages().getItems().get(0).isBroadcast()).isTrue();
    }

    @Test
    void sendMessage_enforcesThreeConsecutiveFanMessagesLimitAndResetsOnArtistLike() {
        DmSubscription sub = DmSubscription.builder()
                .id(1L)
                .user(fanUser)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .status(DmSubscriptionStatus.ACTIVE.name())
                .build();

        DmMessage m1 = DmMessage.builder().id(1L).room(artistRoom).sender(fanUser).recipient(artistUser).artistLiked(false).build();
        DmMessage m2 = DmMessage.builder().id(2L).room(artistRoom).sender(fanUser).recipient(artistUser).artistLiked(false).build();
        DmMessage m3 = DmMessage.builder().id(3L).room(artistRoom).sender(fanUser).recipient(artistUser).artistLiked(false).build();

        when(userRepo.findById(10)).thenReturn(Optional.of(fanUser));
        when(roomRepo.findWithDetailsById(100L)).thenReturn(Optional.of(artistRoom));
        when(subscriptionRepo.findByUser_IdAndArtist_UserId(10, 20)).thenReturn(Optional.of(sub));
        when(messageRepo.findVisibleArtistChannelMessages(eq(100L), eq(10), any()))
                .thenReturn(new PageImpl<>(List.of(m3, m2, m1)));

        assertThatThrownBy(() -> dmService.sendMessage(10, 100L, new SendDmMessageRequest("4th spam msg", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("3 consecutive messages");

        // Now Artist likes the latest fan message -> resets streak
        when(messageRepo.findWithDetailsById(3L)).thenReturn(Optional.of(m3));
        when(messageRepo.save(any(DmMessage.class))).thenAnswer(inv -> inv.getArgument(0));
        when(fandomMemberRepo.findByFandom_IdAndUser_Id(1, 10)).thenReturn(Optional.empty());

        DmMessageResponse liked = dmService.toggleLikeFanMessage(20, 3L);
        assertThat(liked.artistLiked()).isTrue();
        verify(notificationService).notifyUser(
                eq(10), eq(20), eq(1), eq(NotificationType.DM_LIKED), eq(100), eq("DM_ROOM"), any(), any()
        );
    }

    @Test
    void openOrCreateDirectRoom_requiresMutualFollow() {
        when(userRepo.findById(10)).thenReturn(Optional.of(fanUser));
        when(userRepo.findById(11)).thenReturn(Optional.of(fanUserTwo));
        when(followRepo.existsById(new FollowId(10, 11))).thenReturn(true);
        when(followRepo.existsById(new FollowId(11, 10))).thenReturn(false);

        assertThatThrownBy(() -> dmService.openOrCreateDirectRoom(10, 11))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("mutual followers");

        when(followRepo.existsById(new FollowId(11, 10))).thenReturn(true);
        DmRoom directRoom = DmRoom.builder().id(200L).type(DmRoomType.DIRECT.name()).userA(fanUser).userB(fanUserTwo).build();
        when(roomRepo.findDirectRoomBetween(10, 11)).thenReturn(Optional.empty());
        when(roomRepo.save(any(DmRoom.class))).thenReturn(directRoom);
        when(readStateRepo.findByRoom_IdAndUser_Id(200L, 10)).thenReturn(Optional.empty());
        when(messageRepo.findByRoom_IdAndDeletedAtIsNullOrderByIdDesc(eq(200L), any())).thenReturn(new PageImpl<>(List.of()));

        DmRoomSummaryResponse created = dmService.openOrCreateDirectRoom(10, 11);
        assertThat(created.roomId()).isEqualTo(200L);
        assertThat(created.partnerUserId()).isEqualTo(11);
    }

    @Test
    void realtimeHub_enforcesOneTimeSseTicket() {
        String ticket = realtimeHub.issueTicket(10);
        assertThat(realtimeHub.consumeTicket(ticket)).contains(10);
        assertThat(realtimeHub.consumeTicket(ticket)).isEmpty();
    }

    @Test
    void listArtistFanThreads_groupsMessagesPerFanWithCommunityNickname() {
        FandomMember artistMembership = FandomMember.builder().fandom(illitFandom).user(artistUser).role("ARTIST").build();
        FandomMember fan1Membership = FandomMember.builder().fandom(illitFandom).user(fanUser).role("MEMBER").nickname("GLLIT_Minh").build();
        FandomMember fan2Membership = FandomMember.builder().fandom(illitFandom).user(fanUserTwo).role("MEMBER").nickname("GLLIT_Global").build();

        LocalDateTime now = LocalDateTime.now();
        DmMessage mLatestFan1 = DmMessage.builder()
                .id(30L).room(artistRoom).sender(fanUser).recipient(artistUser).content("Tin mới nhất fan 1").createdAt(now).build();
        DmMessage mOlderArtistToFan1 = DmMessage.builder()
                .id(29L).room(artistRoom).sender(artistUser).recipient(fanUser).content("Chào em").createdAt(now.minusMinutes(1)).build();
        DmMessage mFan2 = DmMessage.builder()
                .id(28L).room(artistRoom).sender(fanUserTwo).recipient(artistUser).content("Hello YUNAH").createdAt(now.minusMinutes(2)).build();

        when(artistProfileRepo.findWithDetailsByUserId(20)).thenReturn(Optional.of(yunahProfile));
        when(fandomMemberRepo.findArtistMembershipsByUserId(20)).thenReturn(List.of(artistMembership));
        when(roomRepo.findByTypeAndArtist_UserId(DmRoomType.ARTIST_CHANNEL.name(), 20)).thenReturn(Optional.of(artistRoom));
        when(messageRepo.findNonBroadcastMessagesInRoom(eq(100L), any()))
                .thenReturn(new PageImpl<>(List.of(mLatestFan1, mOlderArtistToFan1, mFan2)));
        when(fandomMemberRepo.findByFandomIdInAndUserIdIn(any(), any()))
                .thenReturn(List.of(fan1Membership, fan2Membership));
        when(subscriptionRepo.findByArtist_UserId(20)).thenReturn(List.of());

        List<DmArtistFanThreadResponse> threads = dmService.listArtistFanThreads(20);

        assertThat(threads).hasSize(2);
        assertThat(threads.get(0).fanUserId()).isEqualTo(10);
        assertThat(threads.get(0).fanNickname()).isEqualTo("GLLIT_Minh");
        assertThat(threads.get(0).messageCount()).isEqualTo(2L);
        assertThat(threads.get(0).lastMessagePreview()).isEqualTo("Tin mới nhất fan 1");
        assertThat(threads.get(0).lastMessageFromFan()).isTrue();
        assertThat(threads.get(1).fanUserId()).isEqualTo(11);
        assertThat(threads.get(1).fanNickname()).isEqualTo("GLLIT_Global");
        assertThat(threads.get(1).messageCount()).isEqualTo(1L);
    }
}
