package project.illit.smedia.event.service;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.audit.entity.AuditAction;
import project.illit.smedia.audit.service.AuditLogService;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.event.dto.EventApplicationResponse;
import project.illit.smedia.event.dto.EventRequest;
import project.illit.smedia.event.dto.EventResponse;
import project.illit.smedia.event.entity.Event;
import project.illit.smedia.event.entity.EventApplication;
import project.illit.smedia.event.entity.EventApplicationStatus;
import project.illit.smedia.event.entity.EventType;
import project.illit.smedia.event.repository.EventApplicationRepository;
import project.illit.smedia.event.repository.EventRepository;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.notification.entity.NotificationType;
import project.illit.smedia.notification.service.NotificationService;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EventService {

    private final EventRepository eventRepo;
    private final EventApplicationRepository appRepo;
    private final OfficialFandomRepository fandomRepo;
    private final UserRepository userRepo;
    private final JdbcTemplate jdbcTemplate;
    private AuditLogService auditLogService;
    private NotificationService notificationService;

    @Autowired(required = false)
    public void setAuditLogService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostConstruct
    public void ensureEventSchema() {
        try {
            jdbcTemplate.execute(
                    "ALTER TABLE public.event ADD COLUMN IF NOT EXISTS fandom_id INTEGER REFERENCES public.official_fandom(id) ON DELETE SET NULL"
            );
        } catch (Exception ignored) {
            // Ignore if already exists or insufficient DDL privilege
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<EventResponse> browseEvents(
            Integer fandomId,
            boolean includeGlobal,
            String rawType,
            String rawKeyword,
            Integer viewerUserId,
            Pageable pageable
    ) {
        return browseEvents(fandomId, null, includeGlobal, rawType, rawKeyword, viewerUserId, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<EventResponse> browseEvents(
            Integer fandomId,
            String fandomName,
            boolean includeGlobal,
            String rawType,
            String rawKeyword,
            Integer viewerUserId,
            Pageable pageable
    ) {
        Integer effectiveFandomId = fandomId;
        boolean hasFandomName = fandomName != null && !fandomName.isBlank();
        if (effectiveFandomId == null && hasFandomName) {
            effectiveFandomId = fandomRepo.findByNameIgnoreCase(fandomName.trim())
                    .map(OfficialFandom::getId)
                    .orElse(-1);
        }

        boolean filterByFandom = effectiveFandomId != null || hasFandomName;
        int safeFandomId = effectiveFandomId != null ? effectiveFandomId : -1;

        boolean filterByType = rawType != null && !rawType.isBlank();
        String safeType = filterByType
                ? EventType.parseOrDefault(rawType).name()
                : "NOTICE";

        boolean filterByKeyword = rawKeyword != null && !rawKeyword.isBlank();
        String safePattern = filterByKeyword
                ? "%" + rawKeyword.trim().toLowerCase() + "%"
                : "%";

        Page<EventResponse> mapped = eventRepo.searchEvents(
                        filterByFandom,
                        safeFandomId,
                        includeGlobal,
                        filterByType,
                        safeType,
                        filterByKeyword,
                        safePattern,
                        pageable
                )
                .map(ev -> toDetailDto(ev, viewerUserId));
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public EventResponse fetchEventById(Integer eventId, Integer viewerUserId) {
        Event ev = findEventOrThrow(eventId);
        return toDetailDto(ev, viewerUserId);
    }

    @Transactional
    public EventApplicationResponse registerForEvent(Integer eventId, Integer userId) {
        Event ev = eventRepo.findByIdForUpdate(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + eventId));
        User applicant = userRepo.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        if (appRepo.existsByEvent_IdAndUser_Id(eventId, userId)) {
            throw new ConflictException("You already hold a registration ticket for this event");
        }

        LocalDateTime now = LocalDateTime.now();
        if (ev.getApplyStartTime() != null && now.isBefore(ev.getApplyStartTime())) {
            throw new BadRequestException("Registration window has not started yet");
        }
        if (ev.getApplyEndTime() != null && now.isAfter(ev.getApplyEndTime())) {
            throw new BadRequestException("Registration window has already closed");
        }

        long activeTotal = appRepo.countActiveByEventId(eventId);
        Integer limit = ev.getCapacity();
        if (limit != null && limit > 0 && activeTotal >= limit) {
            throw new BadRequestException("All spots for this event have been claimed");
        }

        String code = issueUniqueTicketCode();
        try {
            EventApplication saved = appRepo.save(EventApplication.builder()
                    .event(ev)
                    .user(applicant)
                    .ticketCode(code)
                    .status(EventApplicationStatus.PENDING.name())
                    .build());
            return EventApplicationResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("You already hold a registration ticket for this event");
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<EventApplicationResponse> listMyApplications(Integer userId, Pageable pageable) {
        Page<EventApplicationResponse> page = appRepo.findByUser_Id(userId, pageable)
                .map(EventApplicationResponse::from);
        return PageResponse.from(page);
    }

    @Transactional
    public EventResponse createByAdmin(Integer adminUserId, EventRequest req) {
        User admin = userRepo.findById(adminUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin account not found"));
        OfficialFandom fandom = resolveFandomOrNull(req.fandomId());
        Event saved = eventRepo.save(Event.builder()
                .admin(admin)
                .fandom(fandom)
                .type(EventType.parseOrDefault(req.type()).name())
                .title(req.title().trim())
                .description(req.description())
                .applyStartTime(req.applyStartTime())
                .applyEndTime(req.applyEndTime())
                .eventStartTime(req.eventStartTime())
                .eventEndTime(req.eventEndTime())
                .capacity(req.capacity())
                .build());
        if (auditLogService != null) {
            auditLogService.recordForAdmin(adminUserId, AuditAction.CREATE_EVENT, "event", saved.getId(), null, eventSnapshot(saved));
        }
        return toDetailDto(saved, adminUserId);
    }

    @Transactional
    public EventResponse updateByAdmin(Integer eventId, EventRequest req) {
        Event ev = findEventOrThrow(eventId);
        java.util.Map<String, Object> before = eventSnapshot(ev);
        ev.setFandom(resolveFandomOrNull(req.fandomId()));
        ev.setType(EventType.parseOrDefault(req.type()).name());
        ev.setTitle(req.title().trim());
        ev.setDescription(req.description());
        ev.setApplyStartTime(req.applyStartTime());
        ev.setApplyEndTime(req.applyEndTime());
        ev.setEventStartTime(req.eventStartTime());
        ev.setEventEndTime(req.eventEndTime());
        ev.setCapacity(req.capacity());
        Event saved = eventRepo.save(ev);
        if (auditLogService != null) {
            auditLogService.record(AuditAction.UPDATE_EVENT, "event", saved.getId(), before, eventSnapshot(saved));
        }
        return toDetailDto(saved, null);
    }

    private OfficialFandom resolveFandomOrNull(Integer fandomId) {
        if (fandomId == null) {
            return null;
        }
        return fandomRepo.findById(fandomId)
                .orElseThrow(() -> new ResourceNotFoundException("Community not found: " + fandomId));
    }

    @Transactional
    public void removeByAdmin(Integer eventId) {
        Event ev = findEventOrThrow(eventId);
        java.util.Map<String, Object> before = eventSnapshot(ev);
        eventRepo.delete(ev);
        if (auditLogService != null) {
            auditLogService.record(AuditAction.DELETE_EVENT, "event", eventId, before, null);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<EventApplicationResponse> listApplicationsForAdmin(
            Integer eventId,
            String status,
            Pageable pageable
    ) {
        boolean filterByEvent = eventId != null;
        int safeEventId = eventId != null ? eventId : -1;

        boolean filterByStatus = status != null && !status.isBlank();
        String safeStatus = filterByStatus
                ? EventApplicationStatus.parseRequired(status).name()
                : "PENDING";

        Page<EventApplicationResponse> page = appRepo.filterApplications(
                        filterByEvent,
                        safeEventId,
                        filterByStatus,
                        safeStatus,
                        pageable
                )
                .map(EventApplicationResponse::from);
        return PageResponse.from(page);
    }

    @Transactional
    public EventApplicationResponse changeApplicationStatus(Integer applicationId, String rawStatus) {
        EventApplication app = appRepo.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket application not found"));
        String previousStatus = app.getStatus();
        EventApplicationStatus parsed = EventApplicationStatus.parseRequired(rawStatus);
        app.setStatus(parsed.name());
        EventApplication saved = appRepo.save(app);
        if (auditLogService != null) {
            Integer eventId = saved.getEvent() != null ? saved.getEvent().getId() : null;
            Integer userId = saved.getUser() != null ? saved.getUser().getId() : null;
            java.util.Map<String, Object> oldValues = new java.util.LinkedHashMap<>();
            oldValues.put("status", previousStatus);
            oldValues.put("eventId", eventId);
            oldValues.put("userId", userId);
            oldValues.put("ticketCode", saved.getTicketCode());

            java.util.Map<String, Object> newValues = new java.util.LinkedHashMap<>();
            newValues.put("status", saved.getStatus());
            newValues.put("eventId", eventId);
            newValues.put("userId", userId);
            newValues.put("ticketCode", saved.getTicketCode());

            auditLogService.record(AuditAction.UPDATE_EVENT_APPLICATION_STATUS, "event_application", applicationId, oldValues, newValues);
        }
        if (notificationService != null
                && (parsed == EventApplicationStatus.APPROVED || parsed == EventApplicationStatus.REJECTED)
                && !parsed.name().equalsIgnoreCase(previousStatus)
                && saved.getUser() != null
                && saved.getEvent() != null) {
            Event ev = saved.getEvent();
            Integer fandomId = ev.getFandom() != null ? ev.getFandom().getId() : null;
            String title = parsed == EventApplicationStatus.APPROVED
                    ? "Event ticket approved!"
                    : "Event ticket application updated";
            String msg = "Your application (" + saved.getTicketCode() + ") for \"" + ev.getTitle() + "\" is now " + parsed.name() + ".";
            notificationService.notifyUser(
                    saved.getUser().getId(),
                    null,
                    fandomId,
                    NotificationType.EVENT_STATUS,
                    ev.getId(),
                    "EVENT",
                    title,
                    msg
            );
        }
        return EventApplicationResponse.from(saved);
    }

    private java.util.Map<String, Object> eventSnapshot(Event ev) {
        java.util.Map<String, Object> snap = new java.util.LinkedHashMap<>();
        snap.put("id", ev.getId());
        snap.put("fandomId", ev.getFandom() != null ? ev.getFandom().getId() : null);
        snap.put("type", ev.getType());
        snap.put("title", ev.getTitle());
        snap.put("capacity", ev.getCapacity());
        snap.put("applyStartTime", ev.getApplyStartTime());
        snap.put("applyEndTime", ev.getApplyEndTime());
        snap.put("eventStartTime", ev.getEventStartTime());
        snap.put("eventEndTime", ev.getEventEndTime());
        return snap;
    }

    private Event findEventOrThrow(Integer eventId) {
        return eventRepo.findWithDetailsById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + eventId));
    }

    private EventResponse toDetailDto(Event ev, Integer viewerUserId) {
        long activeCount = appRepo.countActiveByEventId(ev.getId());
        EventApplicationResponse mine = null;
        if (viewerUserId != null) {
            mine = appRepo.findByEvent_IdAndUser_Id(ev.getId(), viewerUserId)
                    .map(EventApplicationResponse::from)
                    .orElse(null);
        }
        return EventResponse.of(ev, activeCount, mine);
    }

    private String issueUniqueTicketCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            String suffix = UUID.randomUUID().toString()
                    .replace("-", "")
                    .substring(0, 6)
                    .toUpperCase();
            String candidate = "WEV-2026-" + suffix;
            if (!appRepo.existsByTicketCode(candidate)) {
                return candidate;
            }
        }
        return "WEV-2026-" + System.currentTimeMillis();
    }
}
