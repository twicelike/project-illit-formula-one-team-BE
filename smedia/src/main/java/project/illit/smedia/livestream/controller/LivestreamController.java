package project.illit.smedia.livestream.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.livestream.dto.AdminLivestreamModerationRequest;
import project.illit.smedia.livestream.dto.ArtistLivestreamDashboardResponse;
import project.illit.smedia.livestream.dto.CreateLiveMessageRequest;
import project.illit.smedia.livestream.dto.CreateLivestreamRequest;
import project.illit.smedia.livestream.dto.LivestreamHeartRequest;
import project.illit.smedia.livestream.dto.LivestreamHeartResponse;
import project.illit.smedia.livestream.dto.LivestreamMessageResponse;
import project.illit.smedia.livestream.dto.LivestreamResponse;
import project.illit.smedia.livestream.dto.UpdateLivestreamRequest;
import project.illit.smedia.livestream.dto.UpdateLivestreamStatusRequest;
import project.illit.smedia.livestream.dto.WebRtcSignalRequest;
import project.illit.smedia.livestream.service.LivestreamRealtimeHub;
import project.illit.smedia.livestream.service.LivestreamService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class LivestreamController {

    private final LivestreamService livestreamService;
    private final LivestreamRealtimeHub realtimeHub;

    @RateLimit(limit = 60, windowSeconds = 60, name = "livestream-list")
    @GetMapping("/livestreams")
    public ResponseEntity<ApiResponse<PageResponse<LivestreamResponse>>> listLivestreams(
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestParam(required = false) Integer fandomId,
            @RequestParam(required = false) String fandomName,
            @RequestParam(required = false) Integer artistId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String visibility,
            @RequestParam(defaultValue = "false") boolean includeHidden,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "24") int size
    ) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100));
        Integer viewerId = usr != null ? usr.getId() : null;
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        return ResponseEntity.ok(ApiResponse.ok(
                livestreamService.browseLivestreams(
                        fandomId, fandomName, artistId, status, visibility,
                        includeHidden, viewerId, isAdmin, keyword, pageable
                )
        ));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "livestream-fandom-list")
    @GetMapping("/fandoms/{fandomId}/livestreams")
    public ResponseEntity<ApiResponse<PageResponse<LivestreamResponse>>> listFandomLivestreams(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Integer fandomId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "false") boolean includeHidden,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "24") int size
    ) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100));
        Integer viewerId = usr != null ? usr.getId() : null;
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        return ResponseEntity.ok(ApiResponse.ok(
                livestreamService.browseLivestreams(
                        fandomId, null, null, status, null,
                        includeHidden, viewerId, isAdmin, null, pageable
                )
        ));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "livestream-detail")
    @GetMapping("/livestreams/{liveId}")
    public ResponseEntity<ApiResponse<LivestreamResponse>> getLivestreamDetail(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Integer liveId,
            @RequestParam(required = false) String viewerSession
    ) {
        Integer viewerId = usr != null ? usr.getId() : null;
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        return ResponseEntity.ok(ApiResponse.ok(
                livestreamService.getLivestreamAndRecordView(liveId, viewerId, isAdmin, viewerSession)
        ));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "livestream-sse-ticket")
    @PostMapping("/livestreams/{liveId}/events-ticket")
    public ResponseEntity<ApiResponse<Map<String, String>>> createRealtimeTicket(
            @PathVariable Integer liveId,
            @AuthenticationPrincipal CustomUserDetails usr
    ) {
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        livestreamService.requireAccessibleLivestream(liveId, usr.getId(), isAdmin);
        String ticket = realtimeHub.issueSseTicket(liveId, usr.getId(), isAdmin);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("ticket", ticket)));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "livestream-sse")
    @GetMapping(value = "/livestreams/{liveId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamRealtimeEvents(
            @PathVariable Integer liveId,
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestParam(required = false) String ticket,
            @RequestParam(required = false) String viewerSession,
            HttpServletRequest request
    ) {
        Integer viewerId = usr != null ? usr.getId() : null;
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        if (ticket != null && !ticket.isBlank()) {
            var verifiedTicket = realtimeHub.consumeSseTicket(ticket, liveId);
            if (verifiedTicket.isPresent()) {
                viewerId = verifiedTicket.get().userId();
                isAdmin = verifiedTicket.get().isAdmin();
            }
        }
        return livestreamService.subscribeToLiveEvents(liveId, viewerId, isAdmin, viewerSession, request.getRemoteAddr());
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "livestream-leave")
    @PostMapping("/livestreams/{liveId}/leave")
    public ResponseEntity<ApiResponse<Void>> leaveLivestream(
            @PathVariable Integer liveId,
            @RequestParam(required = false) String clientId,
            @RequestBody(required = false) Map<String, String> body
    ) {
        String resolvedClientId = (clientId != null && !clientId.isBlank())
                ? clientId
                : (body != null ? body.get("clientId") : null);
        realtimeHub.leave(liveId, resolvedClientId);
        return ResponseEntity.ok(ApiResponse.ok("Left livestream"));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "livestream-hearts")
    @PostMapping("/livestreams/{liveId}/hearts")
    public ResponseEntity<ApiResponse<LivestreamHeartResponse>> sendHearts(
            @PathVariable Integer liveId,
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestBody(required = false) LivestreamHeartRequest body
    ) {
        int count = body != null ? body.resolvedCount() : 1;
        Integer viewerId = usr != null ? usr.getId() : null;
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        return ResponseEntity.ok(ApiResponse.ok(
                livestreamService.addHearts(liveId, count, viewerId, isAdmin)
        ));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "livestream-messages-get")
    @GetMapping("/livestreams/{liveId}/messages")
    public ResponseEntity<ApiResponse<List<LivestreamMessageResponse>>> getMessages(
            @PathVariable Integer liveId,
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestParam(defaultValue = "80") int limit
    ) {
        Integer viewerId = usr != null ? usr.getId() : null;
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        return ResponseEntity.ok(ApiResponse.ok(
                livestreamService.listMessages(liveId, viewerId, isAdmin, limit)
        ));
    }

    @RateLimit(limit = 25, windowSeconds = 60, name = "livestream-messages-post")
    @PostMapping("/livestreams/{liveId}/messages")
    public ResponseEntity<ApiResponse<LivestreamMessageResponse>> postMessage(
            @PathVariable Integer liveId,
            @AuthenticationPrincipal CustomUserDetails usr,
            @Valid @RequestBody CreateLiveMessageRequest body
    ) {
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        LivestreamMessageResponse created = livestreamService.postMessage(liveId, usr.getId(), isAdmin, body);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Message sent", created));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "livestream-messages-delete")
    @DeleteMapping("/livestreams/{liveId}/messages/{messageId}")
    public ResponseEntity<ApiResponse<Void>> deleteMessage(
            @PathVariable Integer liveId,
            @PathVariable Integer messageId,
            @AuthenticationPrincipal CustomUserDetails usr
    ) {
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        livestreamService.deleteMessage(liveId, messageId, usr.getId(), isAdmin);
        return ResponseEntity.ok(ApiResponse.ok("Message deleted"));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "livestream-unpin")
    @PreAuthorize("hasAnyRole('ARTIST', 'ADMIN')")
    @DeleteMapping("/livestreams/{liveId}/pin")
    public ResponseEntity<ApiResponse<Void>> unpinMessage(
            @PathVariable Integer liveId,
            @AuthenticationPrincipal CustomUserDetails usr
    ) {
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        livestreamService.unpinMessage(liveId, usr.getId(), isAdmin);
        return ResponseEntity.ok(ApiResponse.ok("Pinned message removed"));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "livestream-artist-dashboard")
    @PreAuthorize("hasAnyRole('ARTIST', 'ADMIN')")
    @GetMapping("/artists/me/livestreams")
    public ResponseEntity<ApiResponse<ArtistLivestreamDashboardResponse>> getMyLivestreamsDashboard(
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestParam(required = false) Integer artistId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String visibility,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size
    ) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100));
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        return ResponseEntity.ok(ApiResponse.ok(
                livestreamService.getArtistDashboard(
                        usr.getId(), isAdmin, artistId, status, visibility, keyword, pageable
                )
        ));
    }

    @RateLimit(limit = 10, windowSeconds = 60, name = "livestream-create")
    @PreAuthorize("hasAnyRole('ARTIST', 'ADMIN')")
    @PostMapping("/artists/me/livestreams")
    public ResponseEntity<ApiResponse<LivestreamResponse>> createLivestream(
            @AuthenticationPrincipal CustomUserDetails usr,
            @Valid @RequestBody CreateLivestreamRequest body
    ) {
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        LivestreamResponse created = livestreamService.createLivestream(usr.getId(), isAdmin, body);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Livestream broadcast created", created));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "livestream-update")
    @PreAuthorize("hasAnyRole('ARTIST', 'ADMIN')")
    @PutMapping("/artists/me/livestreams/{liveId}")
    public ResponseEntity<ApiResponse<LivestreamResponse>> updateLivestream(
            @PathVariable Integer liveId,
            @AuthenticationPrincipal CustomUserDetails usr,
            @Valid @RequestBody UpdateLivestreamRequest body
    ) {
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        LivestreamResponse updated = livestreamService.updateLivestream(liveId, usr.getId(), isAdmin, body);
        return ResponseEntity.ok(ApiResponse.ok("Livestream updated", updated));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "livestream-status-update")
    @PreAuthorize("hasAnyRole('ARTIST', 'ADMIN')")
    @PatchMapping("/artists/me/livestreams/{liveId}/status")
    public ResponseEntity<ApiResponse<LivestreamResponse>> updateStatus(
            @PathVariable Integer liveId,
            @AuthenticationPrincipal CustomUserDetails usr,
            @Valid @RequestBody UpdateLivestreamStatusRequest body
    ) {
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        LivestreamResponse updated = livestreamService.updateLivestreamStatus(liveId, usr.getId(), isAdmin, body);
        return ResponseEntity.ok(ApiResponse.ok("Livestream status updated", updated));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "livestream-admin-list")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/livestreams")
    public ResponseEntity<ApiResponse<PageResponse<LivestreamResponse>>> listLivestreamsForAdmin(
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestParam(required = false) Integer fandomId,
            @RequestParam(required = false) String fandomName,
            @RequestParam(required = false) Integer artistId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String visibility,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "40") int size
    ) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100));
        return ResponseEntity.ok(ApiResponse.ok(
                livestreamService.browseLivestreams(
                        fandomId, fandomName, artistId, status, visibility,
                        true, usr.getId(), true, keyword, pageable
                )
        ));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "livestream-admin-moderate")
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/admin/livestreams/{liveId}/moderation")
    public ResponseEntity<ApiResponse<LivestreamResponse>> moderateLivestreamByAdmin(
            @PathVariable Integer liveId,
            @RequestBody AdminLivestreamModerationRequest body
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Livestream moderation updated",
                livestreamService.moderateLivestreamByAdmin(liveId, body)
        ));
    }

    @RateLimit(limit = 120, windowSeconds = 60, name = "livestream-webrtc-signal")
    @PostMapping("/livestreams/{liveId}/signal")
    public ResponseEntity<ApiResponse<Void>> relaySignal(
            @PathVariable Integer liveId,
            @AuthenticationPrincipal CustomUserDetails usr,
            @Valid @RequestBody WebRtcSignalRequest body
    ) {
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        livestreamService.relaySignal(liveId, usr.getId(), isAdmin, body);
        return ResponseEntity.ok(ApiResponse.ok("Signal relayed"));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "livestream-delete")
    @PreAuthorize("hasAnyRole('ARTIST', 'ADMIN')")
    @DeleteMapping({"/admin/livestreams/{liveId}", "/artists/me/livestreams/{liveId}"})
    public ResponseEntity<ApiResponse<Void>> deleteLivestream(
            @PathVariable Integer liveId,
            @AuthenticationPrincipal CustomUserDetails usr
    ) {
        boolean isAdmin = hasRole(usr, "ROLE_ADMIN");
        livestreamService.deleteLivestream(liveId, usr.getId(), isAdmin);
        return ResponseEntity.ok(ApiResponse.ok("Livestream removed"));
    }

    private boolean hasRole(CustomUserDetails user, String authority) {
        if (user == null || user.getAuthorities() == null) {
            return false;
        }
        for (GrantedAuthority ga : user.getAuthorities()) {
            if (authority.equalsIgnoreCase(ga.getAuthority())) {
                return true;
            }
        }
        return false;
    }
}
