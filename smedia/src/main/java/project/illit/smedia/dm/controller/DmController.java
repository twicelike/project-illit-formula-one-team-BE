package project.illit.smedia.dm.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.UnauthorizedException;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.dm.dto.BlockSubscriberRequest;
import project.illit.smedia.dm.dto.DmArtistFanThreadResponse;
import project.illit.smedia.dm.dto.DmArtistItemResponse;
import project.illit.smedia.dm.dto.DmMessageResponse;
import project.illit.smedia.dm.dto.DmMessagesResponse;
import project.illit.smedia.dm.dto.DmRoomSummaryResponse;
import project.illit.smedia.dm.dto.SendDmMessageRequest;
import project.illit.smedia.dm.dto.UpdateArtistDmSettingsRequest;
import project.illit.smedia.dm.dto.UpdateDmMuteRequest;
import project.illit.smedia.dm.service.DmRealtimeHub;
import project.illit.smedia.dm.service.DmService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/dm")
@RequiredArgsConstructor
public class DmController {

    private final DmService dmService;
    private final DmRealtimeHub realtimeHub;

    // ==================== 1. ARTIST DIRECTORY & SUBSCRIPTIONS ====================

    @RateLimit(limit = 60, windowSeconds = 60, name = "dm-artists-list")
    @GetMapping("/artists")
    public ResponseEntity<ApiResponse<List<DmArtistItemResponse>>> listDmArtists(
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestParam(required = false) Integer fandomId,
            @RequestParam(required = false) String keyword
    ) {
        Integer viewerId = usr != null ? usr.getId() : null;
        return ResponseEntity.ok(ApiResponse.ok(dmService.listDmArtists(viewerId, fandomId, keyword)));
    }

    @RateLimit(limit = 10, windowSeconds = 60, name = "dm-subscribe")
    @PostMapping("/artists/{artistId}/subscribe")
    public ResponseEntity<ApiResponse<DmRoomSummaryResponse>> subscribe(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Integer artistId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Subscribed to Weverse DM",
                dmService.subscribeToArtist(usr.getId(), artistId)
        ));
    }

    @RateLimit(limit = 10, windowSeconds = 60, name = "dm-unsubscribe")
    @DeleteMapping("/artists/{artistId}/subscribe")
    public ResponseEntity<ApiResponse<Void>> unsubscribe(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Integer artistId
    ) {
        dmService.unsubscribeFromArtist(usr.getId(), artistId);
        return ResponseEntity.ok(ApiResponse.ok("Unsubscribed from Weverse DM"));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "dm-mute")
    @PatchMapping("/artists/{artistId}/mute")
    public ResponseEntity<ApiResponse<DmArtistItemResponse>> updateMute(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Integer artistId,
            @RequestBody UpdateDmMuteRequest body
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dmService.setMute(usr.getId(), artistId, body.muted())));
    }

    // ==================== 2. ROOMS, MESSAGES & DIRECT 1:1 ====================

    @RateLimit(limit = 60, windowSeconds = 60, name = "dm-rooms-list")
    @GetMapping("/rooms")
    public ResponseEntity<ApiResponse<List<DmRoomSummaryResponse>>> listMyRooms(
            @AuthenticationPrincipal CustomUserDetails usr
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dmService.listMyRooms(usr.getId())));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "dm-unread-count")
    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getTotalUnreadCount(
            @AuthenticationPrincipal CustomUserDetails usr
    ) {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "totalUnreadCount", dmService.getTotalUnreadCount(usr.getId())
        )));
    }

    @RateLimit(limit = 15, windowSeconds = 60, name = "dm-direct-open")
    @PostMapping("/direct/{targetUserId}")
    public ResponseEntity<ApiResponse<DmRoomSummaryResponse>> openDirectRoom(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Integer targetUserId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dmService.openOrCreateDirectRoom(usr.getId(), targetUserId)));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "dm-messages-list")
    @GetMapping("/rooms/{roomId}/messages")
    public ResponseEntity<ApiResponse<DmMessagesResponse>> getRoomMessages(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Long roomId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size
    ) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50));
        return ResponseEntity.ok(ApiResponse.ok(dmService.getRoomMessages(usr.getId(), roomId, pageable)));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "dm-message-send")
    @PostMapping("/rooms/{roomId}/messages")
    public ResponseEntity<ApiResponse<DmMessageResponse>> sendMessage(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Long roomId,
            @Valid @RequestBody SendDmMessageRequest body
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dmService.sendMessage(usr.getId(), roomId, body)));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "dm-room-read")
    @PatchMapping("/rooms/{roomId}/read")
    public ResponseEntity<ApiResponse<Map<String, Long>>> markRoomRead(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Long roomId
    ) {
        long totalUnread = dmService.markRoomRead(usr.getId(), roomId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("totalUnreadCount", totalUnread)));
    }

    // ==================== 3. ARTIST DM STUDIO ====================

    @RateLimit(limit = 30, windowSeconds = 60, name = "dm-artist-studio")
    @PreAuthorize("hasRole('ARTIST')")
    @GetMapping("/artist/studio")
    public ResponseEntity<ApiResponse<DmArtistItemResponse>> getArtistStudio(
            @AuthenticationPrincipal CustomUserDetails usr
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dmService.getOrCreateArtistStudio(usr.getId())));
    }

    @RateLimit(limit = 15, windowSeconds = 60, name = "dm-artist-broadcast")
    @PreAuthorize("hasRole('ARTIST')")
    @PostMapping("/artist/broadcast")
    public ResponseEntity<ApiResponse<DmMessageResponse>> sendBroadcast(
            @AuthenticationPrincipal CustomUserDetails usr,
            @Valid @RequestBody SendDmMessageRequest body
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Broadcast sent", dmService.sendArtistBroadcast(usr.getId(), body)));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "dm-artist-broadcasts-list")
    @PreAuthorize("hasRole('ARTIST')")
    @GetMapping("/artist/broadcasts")
    public ResponseEntity<ApiResponse<PageResponse<DmMessageResponse>>> listBroadcasts(
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size
    ) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50));
        return ResponseEntity.ok(ApiResponse.ok(dmService.listArtistBroadcasts(usr.getId(), pageable)));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "dm-artist-threads-list")
    @PreAuthorize("hasRole('ARTIST')")
    @GetMapping("/artist/threads")
    public ResponseEntity<ApiResponse<List<DmArtistFanThreadResponse>>> listFanThreads(
            @AuthenticationPrincipal CustomUserDetails usr
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dmService.listArtistFanThreads(usr.getId())));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "dm-artist-thread-messages")
    @PreAuthorize("hasRole('ARTIST')")
    @GetMapping("/artist/threads/{fanUserId}/messages")
    public ResponseEntity<ApiResponse<PageResponse<DmMessageResponse>>> getFanThreadMessages(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Integer fanUserId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50));
        return ResponseEntity.ok(ApiResponse.ok(dmService.getArtistFanThreadMessages(usr.getId(), fanUserId, pageable)));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "dm-artist-replies-list")
    @PreAuthorize("hasRole('ARTIST')")
    @GetMapping("/artist/replies")
    public ResponseEntity<ApiResponse<PageResponse<DmMessageResponse>>> listFanReplies(
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size
    ) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50));
        return ResponseEntity.ok(ApiResponse.ok(dmService.listArtistFanReplies(usr.getId(), pageable)));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "dm-artist-reply-fan")
    @PreAuthorize("hasRole('ARTIST')")
    @PostMapping("/artist/replies/{fanUserId}")
    public ResponseEntity<ApiResponse<DmMessageResponse>> replyToFan(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Integer fanUserId,
            @Valid @RequestBody SendDmMessageRequest body
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dmService.replyToFan(usr.getId(), fanUserId, body)));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "dm-message-like")
    @PreAuthorize("hasRole('ARTIST')")
    @PatchMapping("/messages/{messageId}/like")
    public ResponseEntity<ApiResponse<DmMessageResponse>> toggleLikeFanMessage(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Long messageId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dmService.toggleLikeFanMessage(usr.getId(), messageId)));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "dm-artist-settings")
    @PreAuthorize("hasRole('ARTIST')")
    @PatchMapping("/artist/settings")
    public ResponseEntity<ApiResponse<DmArtistItemResponse>> updateArtistSettings(
            @AuthenticationPrincipal CustomUserDetails usr,
            @Valid @RequestBody UpdateArtistDmSettingsRequest body
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dmService.updateArtistSettings(usr.getId(), body)));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "dm-artist-block")
    @PreAuthorize("hasRole('ARTIST')")
    @PatchMapping("/artist/subscribers/{fanUserId}/block")
    public ResponseEntity<ApiResponse<Void>> setSubscriberBlocked(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Integer fanUserId,
            @RequestBody BlockSubscriberRequest body
    ) {
        dmService.setSubscriberBlocked(usr.getId(), fanUserId, body.blocked());
        return ResponseEntity.ok(ApiResponse.ok(body.blocked() ? "Subscriber blocked" : "Subscriber unblocked"));
    }

    // ==================== 4. REALTIME SSE STREAM ====================

    @RateLimit(limit = 20, windowSeconds = 60, name = "dm-sse-ticket")
    @PostMapping("/stream-ticket")
    public ResponseEntity<ApiResponse<Map<String, String>>> createStreamTicket(
            @AuthenticationPrincipal CustomUserDetails usr
    ) {
        return ResponseEntity.ok(ApiResponse.ok(Map.of("ticket", realtimeHub.issueTicket(usr.getId()))));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "dm-sse")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamDmEvents(
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestParam(required = false) String ticket,
            HttpServletRequest request
    ) {
        Integer resolvedUserId = null;
        if (ticket != null && !ticket.isBlank()) {
            resolvedUserId = realtimeHub.consumeTicket(ticket).orElse(null);
        }
        if (resolvedUserId == null && usr != null) {
            resolvedUserId = usr.getId();
        }
        if (resolvedUserId == null) {
            throw new UnauthorizedException("Invalid or expired DM stream ticket");
        }
        long totalUnread = dmService.getTotalUnreadCount(resolvedUserId);
        return realtimeHub.subscribe(resolvedUserId, request.getRemoteAddr(), totalUnread);
    }
}
