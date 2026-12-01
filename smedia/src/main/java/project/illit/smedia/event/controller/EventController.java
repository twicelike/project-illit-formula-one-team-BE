package project.illit.smedia.event.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.event.dto.*;
import project.illit.smedia.event.service.EventService;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class EventController {

    private final EventService svc;

    @RateLimit(limit = 100, windowSeconds = 60, name = "events-list")
    @GetMapping("/events")
    public ResponseEntity<ApiResponse<PageResponse<EventResponse>>> listPublicEvents(
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestParam(required = false) Integer fandomId,
            @RequestParam(required = false) String fandomName,
            @RequestParam(defaultValue = "true") boolean includeGlobal,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size
    ) {
        var pg = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        Integer uid = usr != null ? usr.getId() : null;
        return ResponseEntity.ok(ApiResponse.ok(svc.browseEvents(fandomId, fandomName, includeGlobal, type, keyword, uid, pg)));
    }

    @RateLimit(limit = 100, windowSeconds = 60, name = "events-detail")
    @GetMapping("/events/{eventId}")
    public ResponseEntity<ApiResponse<EventResponse>> viewEvent(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Integer eventId
    ) {
        Integer uid = usr != null ? usr.getId() : null;
        return ResponseEntity.ok(ApiResponse.ok(svc.fetchEventById(eventId, uid)));
    }

    @RateLimit(limit = 5, windowSeconds = 60, name = "events-apply")
    @PostMapping("/events/{eventId}/apply")
    public ResponseEntity<ApiResponse<EventApplicationResponse>> applyEvent(
            @AuthenticationPrincipal CustomUserDetails usr,
            @PathVariable Integer eventId
    ) {
        var ticket = svc.registerForEvent(eventId, usr.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Ticket application submitted", ticket));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "events-my-tickets")
    @GetMapping("/events/applications/me")
    public ResponseEntity<ApiResponse<PageResponse<EventApplicationResponse>>> myTickets(
            @AuthenticationPrincipal CustomUserDetails usr,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size
    ) {
        var pg = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        return ResponseEntity.ok(ApiResponse.ok(svc.listMyApplications(usr.getId(), pg)));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "admin-events-create")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/admin/events")
    public ResponseEntity<ApiResponse<EventResponse>> addEvent(
            @AuthenticationPrincipal CustomUserDetails adm,
            @Valid @RequestBody EventRequest body
    ) {
        var created = svc.createByAdmin(adm.getId(), body);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Event published", created));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "admin-events-update")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/admin/events/{eventId}")
    public ResponseEntity<ApiResponse<EventResponse>> editEvent(
            @PathVariable Integer eventId,
            @Valid @RequestBody EventRequest body
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Event updated", svc.updateByAdmin(eventId, body)));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "admin-events-delete")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/admin/events/{eventId}")
    public ResponseEntity<ApiResponse<Void>> dropEvent(@PathVariable Integer eventId) {
        svc.removeByAdmin(eventId);
        return ResponseEntity.ok(ApiResponse.ok("Event removed"));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-event-apps-list")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/event-applications")
    public ResponseEntity<ApiResponse<PageResponse<EventApplicationResponse>>> browseTickets(
            @RequestParam(required = false) Integer eventId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "40") int size
    ) {
        var pg = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        return ResponseEntity.ok(ApiResponse.ok(svc.listApplicationsForAdmin(eventId, status, pg)));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "admin-event-apps-status")
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/admin/event-applications/{applicationId}/status")
    public ResponseEntity<ApiResponse<EventApplicationResponse>> reviewTicket(
            @PathVariable Integer applicationId,
            @Valid @RequestBody UpdateEventApplicationStatusRequest body
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Ticket status updated",
                svc.changeApplicationStatus(applicationId, body.status())
        ));
    }
}
