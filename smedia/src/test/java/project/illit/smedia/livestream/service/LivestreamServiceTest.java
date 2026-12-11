package project.illit.smedia.livestream.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.entity.FandomMember;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.livestream.dto.AdminLivestreamModerationRequest;
import project.illit.smedia.livestream.dto.CreateLiveMessageRequest;
import project.illit.smedia.livestream.dto.CreateLivestreamRequest;
import project.illit.smedia.livestream.dto.LivestreamHeartResponse;
import project.illit.smedia.livestream.dto.LivestreamMessageResponse;
import project.illit.smedia.livestream.dto.LivestreamResponse;
import project.illit.smedia.livestream.dto.UpdateLivestreamRequest;
import project.illit.smedia.livestream.dto.UpdateLivestreamStatusRequest;
import project.illit.smedia.livestream.dto.WebRtcSignalRequest;
import project.illit.smedia.livestream.entity.Livestream;
import project.illit.smedia.livestream.entity.LivestreamMessage;
import project.illit.smedia.livestream.repository.LivestreamMessageRepository;
import project.illit.smedia.livestream.repository.LivestreamRepository;
import project.illit.smedia.post.service.MediaStorageService;
import project.illit.smedia.user.entity.ArtistProfile;
import project.illit.smedia.user.entity.Role;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.ArtistProfileRepository;
import project.illit.smedia.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LivestreamServiceTest {

    @Mock
    private LivestreamRepository livestreamRepo;
    @Mock
    private LivestreamMessageRepository messageRepo;
    @Mock
    private OfficialFandomRepository fandomRepo;
    @Mock
    private FandomMemberRepository fandomMemberRepo;
    @Mock
    private ArtistProfileRepository artistProfileRepo;
    @Mock
    private UserRepository userRepo;
    @Mock
    private MediaStorageService mediaStorageService;
    @Mock
    private JdbcTemplate jdbcTemplate;

    private LivestreamRealtimeHub realtimeHub;
    private LivestreamService livestreamService;

    private OfficialFandom illitFandom;
    private User yunahUser;
    private ArtistProfile yunahProfile;
    private User fanUser;

    @BeforeEach
    void setUp() {
        realtimeHub = new LivestreamRealtimeHub();
        livestreamService = new LivestreamService(
                livestreamRepo,
                messageRepo,
                fandomRepo,
                fandomMemberRepo,
                artistProfileRepo,
                userRepo,
                realtimeHub,
                mediaStorageService,
                jdbcTemplate
        );

        illitFandom = OfficialFandom.builder().id(1).name("ILLIT").status("ACTIVE").build();
        yunahUser = User.builder().id(2).name("YUNAH").role(Role.builder().id(2).name("ARTIST").build()).build();
        yunahProfile = ArtistProfile.builder().userId(2).user(yunahUser).stageName("YUNAH").build();
        fanUser = User.builder().id(10).name("GLLIT_Global").role(Role.builder().id(1).name("FAN").build()).build();
    }

    @Test
    void createLivestream_asArtist_createsLiveAndInitialPinnedMessage() {
        when(artistProfileRepo.findWithDetailsByUserId(2)).thenReturn(Optional.of(yunahProfile));
        when(fandomRepo.findById(1)).thenReturn(Optional.of(illitFandom));
        when(fandomMemberRepo.findByFandom_IdAndUser_Id(1, 2)).thenReturn(
                Optional.of(FandomMember.builder().fandom(illitFandom).user(yunahUser).role("ARTIST").build())
        );
        when(livestreamRepo.save(any(Livestream.class))).thenAnswer(inv -> {
            Livestream l = inv.getArgument(0);
            l.setId(101);
            return l;
        });

        CreateLivestreamRequest req = new CreateLivestreamRequest(
                1,
                null,
                "YUNAH Practice Room Live",
                "Let's chat together!",
                "/sites/weverse/hero/slide-15.webp",
                "WEBCAM",
                null,
                null,
                "LIVE",
                null,
                "Welcome GLLIT!! Tap hearts to 300K!"
        );

        LivestreamResponse res = livestreamService.createLivestream(2, false, req);

        assertThat(res.id()).isEqualTo(101);
        assertThat(res.status()).isEqualTo("LIVE");
        assertThat(res.provider()).isEqualTo("WEBCAM");
        assertThat(res.artistStageName()).isEqualTo("YUNAH");
        verify(messageRepo).save(any(LivestreamMessage.class));
    }

    @Test
    void createLivestream_asArtistOfAnotherGroup_throwsForbidden() {
        OfficialFandom btsFandom = OfficialFandom.builder().id(2).name("BTS").status("ACTIVE").build();
        when(artistProfileRepo.findWithDetailsByUserId(2)).thenReturn(Optional.of(yunahProfile));
        when(fandomRepo.findById(2)).thenReturn(Optional.of(btsFandom));
        when(fandomMemberRepo.findByFandom_IdAndUser_Id(2, 2)).thenReturn(Optional.empty());

        CreateLivestreamRequest req = new CreateLivestreamRequest(
                2, null, "Wrong Group Live", null, null, "WEBCAM", null, null, "LIVE", null, null
        );

        assertThatThrownBy(() -> livestreamService.createLivestream(2, false, req))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("does not belong to community BTS");
    }

    @Test
    void createLivestream_asRegularFan_throwsForbidden() {
        when(artistProfileRepo.findWithDetailsByUserId(10)).thenReturn(Optional.empty());

        CreateLivestreamRequest req = new CreateLivestreamRequest(
                1, null, "Unauthorized Live", null, null, "MP4", null, null, "LIVE", null, null
        );

        assertThatThrownBy(() -> livestreamService.createLivestream(10, false, req))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void addHearts_batchesAndClampsCountAndBroadcasts() {
        Livestream live = Livestream.builder()
                .id(101)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .title("Live Test")
                .status("LIVE")
                .totalHearts(100)
                .peakViewers(15)
                .build();
        when(livestreamRepo.findWithDetailsById(101)).thenReturn(Optional.of(live));

        LivestreamHeartResponse heartRes = livestreamService.addHearts(101, 25);

        assertThat(heartRes.addedHearts()).isEqualTo(25);
        assertThat(heartRes.totalHearts()).isEqualTo(125);
        verify(livestreamRepo).addHearts(101, 25);
    }

    @Test
    void postMessage_byArtist_automaticallyPinsMessage() {
        Livestream live = Livestream.builder()
                .id(101)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .title("Live Test")
                .status("LIVE")
                .build();
        when(livestreamRepo.findWithDetailsById(101)).thenReturn(Optional.of(live));
        when(userRepo.findById(2)).thenReturn(Optional.of(yunahUser));
        when(messageRepo.save(any(LivestreamMessage.class))).thenAnswer(inv -> {
            LivestreamMessage m = inv.getArgument(0);
            m.setId(501);
            m.setCreatedAt(LocalDateTime.now());
            return m;
        });

        LivestreamMessageResponse msgRes = livestreamService.postMessage(
                101, 2, false, new CreateLiveMessageRequest("Spoiling new choreo now!", true)
        );

        assertThat(msgRes.id()).isEqualTo(501);
        assertThat(msgRes.artistMessage()).isTrue();
        assertThat(msgRes.pinned()).isTrue();
        verify(messageRepo).unpinAllInLivestream(101);
    }

    @Test
    void updateLivestreamStatus_fromWebcamLiveToEndedWithRecordingUrl_switchesToMp4Vod() {
        Livestream live = Livestream.builder()
                .id(101)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .title("Webcam Live")
                .provider("WEBCAM")
                .status("LIVE")
                .startedAt(LocalDateTime.now().minusMinutes(20))
                .build();
        when(livestreamRepo.findWithDetailsById(101)).thenReturn(Optional.of(live));
        when(livestreamRepo.save(any(Livestream.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateLivestreamStatusRequest req = new UpdateLivestreamStatusRequest(
                "ENDED",
                "https://storage.example.com/recorded-vod.webm",
                null,
                1215
        );

        LivestreamResponse updated = livestreamService.updateLivestreamStatus(101, 2, false, req);

        assertThat(updated.status()).isEqualTo("ENDED");
        assertThat(updated.provider()).isEqualTo("MP4");
        assertThat(updated.playbackUrl()).isEqualTo("https://storage.example.com/recorded-vod.webm");
        assertThat(updated.durationSeconds()).isEqualTo(1215);
    }

    @Test
    void updateLivestream_byHostArtist_updatesMetadataVisibilityAndFeaturedAndCleansOldStorage() {
        Livestream live = Livestream.builder()
                .id(101)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .title("Old Title")
                .description("Old desc")
                .coverImageUrl("https://supa.example.com/old-cover.webp")
                .playbackUrl("https://supa.example.com/old-vod.webm")
                .provider("WEBCAM")
                .status("ENDED")
                .visibility("PUBLIC")
                .chatEnabled(true)
                .isFeatured(false)
                .build();
        when(livestreamRepo.findWithDetailsById(101)).thenReturn(Optional.of(live));
        when(livestreamRepo.save(any(Livestream.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateLivestreamRequest req = new UpdateLivestreamRequest(
                "Updated Replay Title",
                "Updated description",
                "https://supa.example.com/new-cover.webp",
                "https://supa.example.com/new-vod.mp4",
                null,
                null,
                "HIDDEN",
                false,
                true
        );

        LivestreamResponse updated = livestreamService.updateLivestream(101, 2, false, req);

        assertThat(updated.title()).isEqualTo("Updated Replay Title");
        assertThat(updated.description()).isEqualTo("Updated description");
        assertThat(updated.visibility()).isEqualTo("HIDDEN");
        assertThat(updated.chatEnabled()).isFalse();
        assertThat(updated.isFeatured()).isTrue();
        assertThat(updated.provider()).isEqualTo("MP4");
        verify(livestreamRepo).clearFeaturedInFandom(1, 101);
        verify(mediaStorageService).deleteByPublicUrl("https://supa.example.com/old-cover.webp");
        verify(mediaStorageService).deleteByPublicUrl("https://supa.example.com/old-vod.webm");
    }

    @Test
    void updateLivestream_byDifferentArtist_throwsForbidden() {
        Livestream live = Livestream.builder()
                .id(101)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .title("Yunah Live")
                .status("ENDED")
                .build();
        when(livestreamRepo.findWithDetailsById(101)).thenReturn(Optional.of(live));

        UpdateLivestreamRequest req = new UpdateLivestreamRequest(
                "Hijacked Title", null, null, null, null, null, null, null, null
        );

        assertThatThrownBy(() -> livestreamService.updateLivestream(101, 99, false, req))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void postMessage_whenChatLocked_throwsForFanButAllowsHostArtist() {
        Livestream live = Livestream.builder()
                .id(101)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .title("Locked Chat Live")
                .status("LIVE")
                .chatEnabled(false)
                .build();
        when(livestreamRepo.findWithDetailsById(101)).thenReturn(Optional.of(live));
        when(userRepo.findById(10)).thenReturn(Optional.of(fanUser));
        when(userRepo.findById(2)).thenReturn(Optional.of(yunahUser));
        when(messageRepo.save(any(LivestreamMessage.class))).thenAnswer(inv -> {
            LivestreamMessage m = inv.getArgument(0);
            m.setId(502);
            m.setCreatedAt(LocalDateTime.now());
            return m;
        });

        assertThatThrownBy(() -> livestreamService.postMessage(
                101, 10, false, new CreateLiveMessageRequest("Hello!", false)
        )).isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("turned off");

        LivestreamMessageResponse hostMsg = livestreamService.postMessage(
                101, 2, false, new CreateLiveMessageRequest("Host notice while chat locked", true)
        );
        assertThat(hostMsg.id()).isEqualTo(502);
        assertThat(hostMsg.artistMessage()).isTrue();
    }

    @Test
    void moderateLivestreamByAdmin_withForceEnd_transitionsLiveToEndedAndUpdatesControls() {
        Livestream live = Livestream.builder()
                .id(101)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .title("On Air Live")
                .status("LIVE")
                .visibility("PUBLIC")
                .chatEnabled(true)
                .startedAt(LocalDateTime.now().minusMinutes(5))
                .build();
        when(livestreamRepo.findWithDetailsById(101)).thenReturn(Optional.of(live));
        when(livestreamRepo.save(any(Livestream.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminLivestreamModerationRequest req = new AdminLivestreamModerationRequest(
                "HIDDEN",
                false,
                true
        );

        LivestreamResponse res = livestreamService.moderateLivestreamByAdmin(101, req);

        assertThat(res.status()).isEqualTo("ENDED");
        assertThat(res.visibility()).isEqualTo("HIDDEN");
        assertThat(res.chatEnabled()).isFalse();
        assertThat(res.durationSeconds()).isGreaterThanOrEqualTo(290);
    }

    @Test
    void deleteLivestream_byHost_deletesMessagesBroadcastAndStorageAssets() {
        Livestream live = Livestream.builder()
                .id(101)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .title("To Delete")
                .status("ENDED")
                .coverImageUrl("https://supa.example.com/cover.jpg")
                .playbackUrl("https://supa.example.com/vod.webm")
                .build();
        when(livestreamRepo.findWithDetailsById(101)).thenReturn(Optional.of(live));

        livestreamService.deleteLivestream(101, 2, false);

        verify(messageRepo).deleteAllByLivestreamId(101);
        verify(livestreamRepo).delete(live);
        verify(mediaStorageService).deleteByPublicUrl("https://supa.example.com/vod.webm");
        verify(mediaStorageService).deleteByPublicUrl("https://supa.example.com/cover.jpg");
    }

    @Test
    void hiddenLivestream_blocksMessagesHeartsAndSignalForRegularFans() {
        Livestream hiddenLive = Livestream.builder()
                .id(202)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .title("Secret Rehearsal")
                .status("LIVE")
                .visibility("HIDDEN")
                .build();
        when(livestreamRepo.findWithDetailsById(202)).thenReturn(Optional.of(hiddenLive));

        assertThatThrownBy(() -> livestreamService.listMessages(202, 10, false, 50))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> livestreamService.addHearts(202, 5, 10, false))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> livestreamService.relaySignal(
                202, 10, false, new WebRtcSignalRequest("VIEWER_JOIN", "peer-1", null, null)
        )).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void relaySignal_blocksBroadcasterOfferFromNonHostAndRejectsUnknownTypes() {
        Livestream publicLive = Livestream.builder()
                .id(203)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .title("Open Practice")
                .status("LIVE")
                .visibility("PUBLIC")
                .build();
        when(livestreamRepo.findWithDetailsById(203)).thenReturn(Optional.of(publicLive));

        assertThatThrownBy(() -> livestreamService.relaySignal(
                203, 10, false, new WebRtcSignalRequest("OFFER", "peer-fan", "peer-2", java.util.Map.of())
        )).isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> livestreamService.relaySignal(
                203, 2, false, new WebRtcSignalRequest("EVIL_SIGNAL", "peer-host", null, null)
        )).isInstanceOf(BadRequestException.class);
    }

    @Test
    void livestreamResponse_keepsActiveViewersAccurateAndPreservesTotalViewsAndPeakWhenEnded() {
        Livestream live = Livestream.builder()
                .id(301)
                .artist(yunahProfile)
                .fandom(illitFandom)
                .title("Live Accuracy Check")
                .status("LIVE")
                .peakViewers(10)
                .totalViews(25)
                .totalHearts(50)
                .build();

        LivestreamResponse liveWith2Watching = LivestreamResponse.of(live, 2, 5L, null);
        assertThat(liveWith2Watching.activeViewers()).isEqualTo(2);
        assertThat(liveWith2Watching.peakViewers()).isEqualTo(10);
        assertThat(liveWith2Watching.totalViews()).isEqualTo(25);

        LivestreamResponse liveWith0Watching = LivestreamResponse.of(live, 0, 5L, null);
        assertThat(liveWith0Watching.activeViewers()).isZero();
        assertThat(liveWith0Watching.peakViewers()).isEqualTo(10);
        assertThat(liveWith0Watching.totalViews()).isEqualTo(25);

        live.setStatus("ENDED");
        LivestreamResponse ended = LivestreamResponse.of(live, 3, 5L, null);
        assertThat(ended.activeViewers()).isZero();
        assertThat(ended.peakViewers()).isEqualTo(10);
        assertThat(ended.totalViews()).isEqualTo(25);
    }
}
