package project.illit.smedia.notification.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import project.illit.smedia.common.exception.UnauthorizedException;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.notification.dto.NotificationResponse;
import project.illit.smedia.notification.dto.NotificationSettingsResponse;
import project.illit.smedia.notification.dto.UnreadCountResponse;
import project.illit.smedia.notification.dto.UpdateNotificationSettingsRequest;
import project.illit.smedia.notification.service.NotificationRealtimeHub;
import project.illit.smedia.notification.service.NotificationService;
import project.illit.smedia.notification.service.NotificationSettingsService;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationRealtimeHub realtimeHub;
    private final NotificationSettingsService notificationSettingsService;

    @RateLimit(limit = 60, windowSeconds = 60, name = "notification-list")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> listMyNotifications(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestParam(required = false) Boolean unreadOnly,
            @RequestParam(required = false) String types,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50));
        return ResponseEntity.ok(ApiResponse.ok(
                notificationService.getMyNotifications(user.getId(), unreadOnly, types, pageable)
        ));
    }

    @RateLimit(limit = 120, windowSeconds = 60, name = "notification-unread-count")
    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> getUnreadCount(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(notificationService.getUnreadCount(user.getId())));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "notification-sse-ticket")
    @PostMapping("/stream-ticket")
    public ResponseEntity<ApiResponse<Map<String, String>>> createStreamTicket(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        String ticket = realtimeHub.issueTicket(user.getId());
        return ResponseEntity.ok(ApiResponse.ok(Map.of("ticket", ticket)));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "notification-sse")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamNotifications(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestParam(required = false) String ticket,
            HttpServletRequest request
    ) {
        Integer resolvedUserId = null;
        if (ticket != null && !ticket.isBlank()) {
            resolvedUserId = realtimeHub.consumeTicket(ticket).orElse(null);
        }
        if (resolvedUserId == null && user != null) {
            resolvedUserId = user.getId();
        }
        if (resolvedUserId == null) {
            throw new UnauthorizedException("Invalid or expired notification stream ticket");
        }
        long initialUnread = notificationService.getUnreadCount(resolvedUserId).unreadCount();
        return realtimeHub.subscribe(resolvedUserId, request.getRemoteAddr(), initialUnread);
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "notification-read-one")
    @PatchMapping("/{id}/read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markAsRead(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(notificationService.markAsRead(user.getId(), id)));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "notification-read-all")
    @PatchMapping("/read-all")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> markAllAsRead(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.ok("All notifications marked as read", notificationService.markAllAsRead(user.getId())));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "notification-delete-one")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteNotification(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id
    ) {
        notificationService.deleteNotification(user.getId(), id);
        return ResponseEntity.ok(ApiResponse.ok("Notification removed"));
    }

    @RateLimit(limit = 15, windowSeconds = 60, name = "notification-clear-read")
    @DeleteMapping("/read")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> clearReadNotifications(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        int deleted = notificationService.clearReadNotifications(user.getId());
        return ResponseEntity.ok(ApiResponse.ok("Read notifications cleared", Map.of("deletedCount", deleted)));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "notification-settings-get")
    @GetMapping("/settings")
    public ResponseEntity<ApiResponse<NotificationSettingsResponse>> getNotificationSettings(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(notificationSettingsService.getSettings(user.getId())));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "notification-settings-update")
    @PutMapping("/settings")
    public ResponseEntity<ApiResponse<NotificationSettingsResponse>> updateNotificationSettings(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody UpdateNotificationSettingsRequest request
    ) {
        NotificationSettingsResponse updated = notificationSettingsService.updateSettings(user.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Notification settings updated", updated));
    }
}
