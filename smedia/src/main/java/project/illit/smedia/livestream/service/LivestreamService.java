package project.illit.smedia.livestream.service;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import project.illit.smedia.audit.entity.AuditAction;
import project.illit.smedia.audit.service.AuditLogService;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.entity.FandomMember;
import project.illit.smedia.fandom.entity.FandomMemberRole;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.livestream.dto.AdminLivestreamModerationRequest;
import project.illit.smedia.livestream.dto.ArtistLivestreamDashboardResponse;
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
import project.illit.smedia.livestream.entity.LivestreamProvider;
import project.illit.smedia.livestream.entity.LivestreamStatus;
import project.illit.smedia.livestream.repository.LivestreamMessageRepository;
import project.illit.smedia.livestream.repository.LivestreamRepository;
import project.illit.smedia.notification.entity.NotificationType;
import project.illit.smedia.notification.service.NotificationService;
import project.illit.smedia.post.service.MediaStorageService;
import project.illit.smedia.user.entity.ArtistProfile;
import project.illit.smedia.user.entity.RoleName;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.ArtistProfileRepository;
import project.illit.smedia.user.repository.UserRepository;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class LivestreamService {

    private final LivestreamRepository livestreamRepo;
    private final LivestreamMessageRepository messageRepo;
    private final OfficialFandomRepository fandomRepo;
    private final FandomMemberRepository fandomMemberRepo;
    private final ArtistProfileRepository artistProfileRepo;
    private final UserRepository userRepo;
    private final LivestreamRealtimeHub realtimeHub;
    private final MediaStorageService mediaStorageService;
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
    public void ensureLivestreamSchema() {
        String[] statements = {
                "ALTER TABLE public.livestream ADD COLUMN IF NOT EXISTS fandom_id INTEGER REFERENCES public.official_fandom(id) ON DELETE SET NULL",
                "ALTER TABLE public.livestream ADD COLUMN IF NOT EXISTS description TEXT",
                "ALTER TABLE public.livestream ADD COLUMN IF NOT EXISTS cover_image_url VARCHAR(500)",
                "ALTER TABLE public.livestream ADD COLUMN IF NOT EXISTS duration_seconds INTEGER DEFAULT 0",
                "ALTER TABLE public.livestream ADD COLUMN IF NOT EXISTS total_views INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE public.livestream ADD COLUMN IF NOT EXISTS visibility VARCHAR(20) DEFAULT 'PUBLIC'",
                "ALTER TABLE public.livestream ADD COLUMN IF NOT EXISTS chat_enabled BOOLEAN DEFAULT TRUE",
                "ALTER TABLE public.livestream ADD COLUMN IF NOT EXISTS is_featured BOOLEAN DEFAULT FALSE",
                "ALTER TABLE public.livestream ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP",
                "UPDATE public.livestream SET visibility = 'PUBLIC' WHERE visibility IS NULL",
                "UPDATE public.livestream SET chat_enabled = TRUE WHERE chat_enabled IS NULL",
                "UPDATE public.livestream SET is_featured = FALSE WHERE is_featured IS NULL",
                "UPDATE public.livestream SET updated_at = COALESCE(created_at, CURRENT_TIMESTAMP) WHERE updated_at IS NULL",
                "ALTER TABLE public.livestream DROP CONSTRAINT IF EXISTS livestream_provider_check",
                "ALTER TABLE public.livestream DROP CONSTRAINT IF EXISTS livestream_status_check",
                "CREATE INDEX IF NOT EXISTS idx_livestream_fandom_status_created ON public.livestream (fandom_id, status, created_at DESC)",
                "CREATE INDEX IF NOT EXISTS idx_livestream_artist_created ON public.livestream (artist_id, created_at DESC)",
                "CREATE INDEX IF NOT EXISTS idx_livestream_fandom_vis_status ON public.livestream (fandom_id, visibility, status, created_at DESC)",
                "CREATE INDEX IF NOT EXISTS idx_livestream_artist_vis_created ON public.livestream (artist_id, visibility, created_at DESC)",
                """
                CREATE TABLE IF NOT EXISTS public.livestream_viewer (
                    livestream_id INTEGER NOT NULL REFERENCES public.livestream(id) ON DELETE CASCADE,
                    viewer_key VARCHAR(120) NOT NULL,
                    first_joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    last_seen_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (livestream_id, viewer_key)
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_livestream_viewer_live_id ON public.livestream_viewer (livestream_id)"
        };
        for (String sql : statements) {
            try {
                jdbcTemplate.execute(sql);
            } catch (Exception ignored) {
            }
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<LivestreamResponse> browseLivestreams(
            Integer fandomId,
            Integer artistId,
            String rawStatus,
            String rawKeyword,
            Pageable pageable
    ) {
        return browseLivestreams(fandomId, null, artistId, rawStatus, null, false, null, false, rawKeyword, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<LivestreamResponse> browseLivestreams(
            Integer fandomId,
            String fandomName,
            Integer artistId,
            String rawStatus,
            String rawKeyword,
            Pageable pageable
    ) {
        return browseLivestreams(fandomId, fandomName, artistId, rawStatus, null, false, null, false, rawKeyword, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<LivestreamResponse> browseLivestreams(
            Integer fandomId,
            String fandomName,
            Integer artistId,
            String rawStatus,
            String rawVisibility,
            boolean includeHidden,
            Integer viewerUserId,
            boolean isAdmin,
            String rawKeyword,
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

        boolean filterByArtist = artistId != null;
        int safeArtistId = artistId != null ? artistId : -1;

        boolean canViewHidden = isAdmin;
        if (!canViewHidden && includeHidden && viewerUserId != null) {
            boolean viewingOwnArtistStreams = artistId != null && artistId.equals(viewerUserId);
            boolean isCommunityArtist = effectiveFandomId != null && effectiveFandomId > 0
                    && fandomMemberRepo.findByFandom_IdAndUser_Id(effectiveFandomId, viewerUserId)
                            .map(m -> FandomMemberRole.ARTIST.name().equalsIgnoreCase(m.getRole()))
                            .orElse(false);
            canViewHidden = viewingOwnArtistStreams || isCommunityArtist;
        }

        boolean filterByVisibility = rawVisibility != null && !rawVisibility.isBlank()
                && !"ALL".equalsIgnoreCase(rawVisibility.trim());
        String safeVisibility = filterByVisibility
                ? ("HIDDEN".equalsIgnoreCase(rawVisibility.trim()) ? "HIDDEN" : "PUBLIC")
                : "PUBLIC";

        if (filterByVisibility && "HIDDEN".equals(safeVisibility) && !canViewHidden) {
            return PageResponse.from(Page.empty(pageable));
        }

        boolean filterByStatus = rawStatus != null && !rawStatus.isBlank() && !"ALL".equalsIgnoreCase(rawStatus.trim());
        String safeStatus = filterByStatus
                ? LivestreamStatus.parseOrDefault(rawStatus, LivestreamStatus.LIVE).name()
                : "LIVE";

        boolean filterByKeyword = rawKeyword != null && !rawKeyword.isBlank();
        String safePattern = filterByKeyword
                ? "%" + rawKeyword.trim().toLowerCase() + "%"
                : "%";

        Page<LivestreamResponse> mapped = livestreamRepo.searchLivestreams(
                        filterByFandom,
                        safeFandomId,
                        filterByArtist,
                        safeArtistId,
                        filterByStatus,
                        safeStatus,
                        canViewHidden,
                        filterByVisibility,
                        safeVisibility,
                        filterByKeyword,
                        safePattern,
                        pageable
                )
                .map(this::toDetailResponse);
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public Livestream requireAccessibleLivestream(Integer liveId, Integer viewerUserId, boolean isAdmin) {
        Livestream live = findLivestreamOrThrow(liveId);
        if ("HIDDEN".equalsIgnoreCase(live.getVisibility())) {
            boolean isHost = viewerUserId != null && live.getArtist() != null
                    && live.getArtist().getUserId().equals(viewerUserId);
            if (!isAdmin && !isHost) {
                throw new ResourceNotFoundException("Livestream not found with id: " + liveId);
            }
        }
        return live;
    }

    @Transactional
    public LivestreamResponse getLivestreamAndRecordView(Integer liveId) {
        return getLivestreamAndRecordView(liveId, null, false, null);
    }

    @Transactional
    public LivestreamResponse getLivestreamAndRecordView(Integer liveId, Integer viewerUserId, boolean isAdmin) {
        return getLivestreamAndRecordView(liveId, viewerUserId, isAdmin, null);
    }

    @Transactional
    public LivestreamResponse getLivestreamAndRecordView(
            Integer liveId,
            Integer viewerUserId,
            boolean isAdmin,
            String viewerSessionId
    ) {
        Livestream live = requireAccessibleLivestream(liveId, viewerUserId, isAdmin);
        String viewerKey = resolveOptionalViewerKey(viewerUserId, viewerSessionId);
        int active = realtimeHub.getActiveViewers(liveId);
        if (viewerKey != null) {
            boolean firstJoin = recordUniqueParticipantSafe(liveId, viewerKey);
            if (firstJoin) {
                int currentTotal = live.getTotalViews() != null ? live.getTotalViews() : 0;
                live.setTotalViews(currentTotal + 1);
            }
        }
        return toDetailResponse(live, active);
    }

    public SseEmitter subscribeToLiveEvents(
            Integer liveId,
            Integer viewerUserId,
            boolean isAdmin,
            String viewerSessionId,
            String remoteIp
    ) {
        requireAccessibleLivestream(liveId, viewerUserId, isAdmin);
        String viewerKey = resolveOptionalViewerKey(viewerUserId, viewerSessionId);
        return realtimeHub.subscribe(
                liveId,
                remoteIp,
                viewerKey,
                activeCount -> {
                    if (viewerKey != null) {
                        recordUniqueParticipantSafe(liveId, viewerKey);
                    }
                    updatePeakIfHigherSafe(liveId, activeCount);
                    return buildViewerSnapshotSafe(liveId, activeCount);
                },
                remainingCount -> buildViewerSnapshotSafe(liveId, remainingCount)
        );
    }

    private String resolveOptionalViewerKey(Integer viewerUserId, String viewerSessionId) {
        if (viewerUserId != null) {
            return "user:" + viewerUserId;
        }
        if (viewerSessionId != null) {
            String trimmed = viewerSessionId.trim();
            if (!trimmed.isEmpty() && trimmed.length() <= 80 && trimmed.matches("^[A-Za-z0-9._-]+$")) {
                return "guest:" + trimmed;
            }
        }
        return null;
    }

    private boolean recordUniqueParticipantSafe(Integer liveId, String viewerKey) {
        try {
            int inserted = jdbcTemplate.update(
                    """
                    INSERT INTO public.livestream_viewer (livestream_id, viewer_key, first_joined_at, last_seen_at)
                    VALUES (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    ON CONFLICT (livestream_id, viewer_key) DO NOTHING
                    """,
                    liveId,
                    viewerKey
            );
            if (inserted > 0) {
                jdbcTemplate.update(
                        "UPDATE public.livestream SET total_views = COALESCE(total_views, 0) + 1 WHERE id = ?",
                        liveId
                );
                return true;
            }
            jdbcTemplate.update(
                    "UPDATE public.livestream_viewer SET last_seen_at = CURRENT_TIMESTAMP WHERE livestream_id = ? AND viewer_key = ?",
                    liveId,
                    viewerKey
            );
        } catch (Exception ignored) {
        }
        return false;
    }

    private void updatePeakIfHigherSafe(Integer liveId, int activeCount) {
        if (activeCount <= 0) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "UPDATE public.livestream SET peak_viewers = ? WHERE id = ? AND COALESCE(peak_viewers, 0) < ?",
                    activeCount,
                    liveId,
                    activeCount
            );
        } catch (Exception ignored) {
        }
    }

    private LivestreamRealtimeHub.ViewerSnapshot buildViewerSnapshotSafe(Integer liveId, int activeCount) {
        try {
            return livestreamRepo.findById(liveId)
                    .map(l -> {
                        int peak = Math.max(l.getPeakViewers() != null ? l.getPeakViewers() : 0, activeCount);
                        int total = Math.max(l.getTotalViews() != null ? l.getTotalViews() : 0, peak);
                        return new LivestreamRealtimeHub.ViewerSnapshot(activeCount, peak, total);
                    })
                    .orElseGet(() -> new LivestreamRealtimeHub.ViewerSnapshot(activeCount, activeCount, activeCount));
        } catch (Exception ex) {
            return new LivestreamRealtimeHub.ViewerSnapshot(activeCount, activeCount, activeCount);
        }
    }

    @Transactional
    public LivestreamHeartResponse addHearts(Integer liveId, int rawCount) {
        return addHearts(liveId, rawCount, null, false);
    }

    @Transactional
    public LivestreamHeartResponse addHearts(Integer liveId, int rawCount, Integer viewerUserId, boolean isAdmin) {
        Livestream live = requireAccessibleLivestream(liveId, viewerUserId, isAdmin);
        int delta = Math.max(1, Math.min(rawCount, 50));
        livestreamRepo.addHearts(liveId, delta);

        int updatedTotal = (live.getTotalHearts() != null ? live.getTotalHearts() : 0) + delta;
        live.setTotalHearts(updatedTotal);

        int active = realtimeHub.getActiveViewers(liveId);
        int peak = Math.max(live.getPeakViewers() != null ? live.getPeakViewers() : 0, active);
        int totalViews = Math.max(live.getTotalViews() != null ? live.getTotalViews() : 0, peak);

        LivestreamHeartResponse response = new LivestreamHeartResponse(
                liveId,
                delta,
                updatedTotal,
                active,
                peak,
                totalViews
        );

        realtimeHub.broadcast(liveId, "HEART_BURST", response);
        return response;
    }

    @Transactional(readOnly = true)
    public List<LivestreamMessageResponse> listMessages(Integer liveId, int limit) {
        return listMessages(liveId, null, false, limit);
    }

    @Transactional(readOnly = true)
    public List<LivestreamMessageResponse> listMessages(Integer liveId, Integer viewerUserId, boolean isAdmin, int limit) {
        Livestream live = requireAccessibleLivestream(liveId, viewerUserId, isAdmin);
        int bounded = Math.max(1, Math.min(limit, 120));
        List<LivestreamMessage> latestFirst = messageRepo.findRecentByLivestreamId(
                liveId, PageRequest.of(0, bounded)
        );
        List<LivestreamMessage> chronological = new ArrayList<>(latestFirst);
        Collections.reverse(chronological);

        Map<Integer, String> nicknames = new java.util.HashMap<>();
        if (live.getFandom() != null && !chronological.isEmpty()) {
            Set<Integer> userIds = new java.util.HashSet<>();
            for (LivestreamMessage m : chronological) {
                if (m.getUser() != null && !Boolean.TRUE.equals(m.getIsArtist())) {
                    userIds.add(m.getUser().getId());
                }
            }
            if (!userIds.isEmpty()) {
                for (FandomMember fm : fandomMemberRepo.findByFandomIdInAndUserIdIn(List.of(live.getFandom().getId()), userIds)) {
                    if (fm.getUser() != null && fm.getNickname() != null && !fm.getNickname().isBlank()) {
                        nicknames.put(fm.getUser().getId(), fm.getNickname());
                    }
                }
            }
        }

        return chronological.stream()
                .map(msg -> LivestreamMessageResponse.from(
                        msg,
                        msg.getUser() != null ? nicknames.get(msg.getUser().getId()) : null
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public void relaySignal(Integer liveId, Integer actorUserId, boolean isAdmin, WebRtcSignalRequest body) {
        Livestream live = requireAccessibleLivestream(liveId, actorUserId, isAdmin);
        String type = body.type() != null ? body.type().trim().toUpperCase() : "";
        if (!Set.of("OFFER", "ANSWER", "ICE_CANDIDATE", "VIEWER_JOIN", "BROADCASTER_READY").contains(type)) {
            throw new BadRequestException("Unsupported WebRTC signal type");
        }
        if ("OFFER".equals(type) || "BROADCASTER_READY".equals(type)) {
            boolean isHost = actorUserId != null && live.getArtist() != null
                    && live.getArtist().getUserId().equals(actorUserId);
            if (!isAdmin && !isHost) {
                throw new ForbiddenException("Only the host artist or admin can broadcast WebRTC offers");
            }
        }
        Map<String, Object> payload = body.payload();
        if (payload != null && (payload.size() > 20 || payload.toString().length() > 16_384)) {
            throw new BadRequestException("Signal payload exceeds maximum allowed size");
        }
        realtimeHub.sendSignal(liveId, new WebRtcSignalRequest(
                type,
                body.senderId().trim(),
                body.targetId() != null ? body.targetId().trim() : null,
                payload
        ));
    }

    @Transactional
    public LivestreamMessageResponse postMessage(
            Integer liveId,
            Integer userId,
            boolean isAdmin,
            CreateLiveMessageRequest req
    ) {
        Livestream live = findLivestreamOrThrow(liveId);
        User sender = userRepo.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        String trimmed = req.content() != null ? req.content().trim() : "";
        if (trimmed.isEmpty()) {
            throw new BadRequestException("Message content must not be empty");
        }

        boolean hasArtistSystemRole = sender.getRole() != null
                && RoleName.ARTIST.name().equalsIgnoreCase(sender.getRole().getName());
        boolean isHostArtist = live.getArtist() != null
                && live.getArtist().getUserId().equals(userId);
        if (Boolean.FALSE.equals(live.getChatEnabled()) && !isHostArtist && !isAdmin) {
            throw new ForbiddenException("Live chat is currently turned off for this broadcast");
        }
        boolean isFandomArtist = hasArtistSystemRole
                && live.getFandom() != null
                && fandomMemberRepo.findByFandom_IdAndUser_Id(live.getFandom().getId(), userId)
                        .map(m -> FandomMemberRole.ARTIST.name().equalsIgnoreCase(m.getRole()))
                        .orElse(false);
        boolean isCommunityArtist = isHostArtist || isFandomArtist;
        boolean shouldPin = isCommunityArtist || (Boolean.TRUE.equals(req.pin()) && (isAdmin || isHostArtist));

        if (shouldPin) {
            messageRepo.unpinAllInLivestream(liveId);
        }

        LivestreamMessage saved = messageRepo.save(LivestreamMessage.builder()
                .livestream(live)
                .user(sender)
                .content(trimmed)
                .isArtist(isCommunityArtist)
                .isPinned(shouldPin)
                .build());

        String communityNickname = (!isCommunityArtist && live.getFandom() != null)
                ? fandomMemberRepo.findByFandom_IdAndUser_Id(live.getFandom().getId(), userId)
                        .map(FandomMember::getNickname)
                        .orElse(null)
                : null;
        LivestreamMessageResponse dto = LivestreamMessageResponse.from(saved, communityNickname);
        realtimeHub.broadcast(liveId, "CHAT_MESSAGE", dto);
        if (shouldPin) {
            realtimeHub.broadcast(liveId, "MESSAGE_PINNED", dto);
        }
        return dto;
    }

    @Transactional
    public void deleteMessage(Integer liveId, Integer messageId, Integer userId, boolean isAdmin) {
        Livestream live = findLivestreamOrThrow(liveId);
        LivestreamMessage msg = messageRepo.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("Chat message not found: " + messageId));

        if (!msg.getLivestream().getId().equals(liveId)) {
            throw new BadRequestException("Message does not belong to this livestream");
        }

        boolean isAuthor = msg.getUser() != null && msg.getUser().getId().equals(userId);
        boolean isHostArtist = live.getArtist() != null && live.getArtist().getUserId().equals(userId);
        if (!isAuthor && !isHostArtist && !isAdmin) {
            throw new ForbiddenException("You do not have permission to delete this chat message");
        }

        messageRepo.delete(msg);
        realtimeHub.broadcast(liveId, "MESSAGE_DELETED", Map.of(
                "livestreamId", liveId,
                "messageId", messageId
        ));
    }

    @Transactional
    public void unpinMessage(Integer liveId, Integer actorUserId, boolean isAdmin) {
        Livestream live = findLivestreamOrThrow(liveId);
        boolean isHost = live.getArtist() != null && live.getArtist().getUserId().equals(actorUserId);
        if (!isHost && !isAdmin) {
            throw new ForbiddenException("Only the host artist or an admin can unpin messages");
        }
        messageRepo.unpinAllInLivestream(liveId);
        realtimeHub.broadcast(liveId, "MESSAGE_UNPINNED", Map.of(
                "livestreamId", liveId
        ));
    }

    @Transactional
    public LivestreamResponse createLivestream(
            Integer actorUserId,
            boolean isAdmin,
            CreateLivestreamRequest req
    ) {
        ArtistProfile artistProfile = resolveHostArtist(actorUserId, isAdmin, req.artistId(), req.fandomId());
        OfficialFandom fandom = resolveTargetFandom(req.fandomId(), artistProfile.getUserId());

        LivestreamStatus status = LivestreamStatus.parseOrDefault(req.status(), LivestreamStatus.LIVE);
        LivestreamProvider provider = LivestreamProvider.parseOrDefault(req.provider());
        LocalDateTime now = LocalDateTime.now();

        LocalDateTime startedAt = (status == LivestreamStatus.LIVE) ? now : null;
        LocalDateTime scheduledAt = req.scheduledAt() != null
                ? req.scheduledAt()
                : (status == LivestreamStatus.SCHEDULED ? now.plusHours(2) : now);

        String defaultCover = (req.coverImageUrl() != null && !req.coverImageUrl().isBlank())
                ? req.coverImageUrl().trim()
                : (artistProfile.getAvatar() != null ? artistProfile.getAvatar() : (fandom != null ? fandom.getBannerUrl() : "/sites/weverse/hero/slide-15.webp"));

        String channelId = (req.providerChannelId() != null && !req.providerChannelId().isBlank())
                ? req.providerChannelId().trim()
                : "room-" + artistProfile.getUserId() + "-" + System.currentTimeMillis();

        Livestream saved = livestreamRepo.save(Livestream.builder()
                .artist(artistProfile)
                .fandom(fandom)
                .title(req.title().trim())
                .description(req.description() != null ? req.description().trim() : null)
                .coverImageUrl(defaultCover)
                .provider(provider.name())
                .providerChannelId(channelId)
                .playbackUrl(req.playbackUrl() != null && !req.playbackUrl().isBlank() ? req.playbackUrl().trim() : null)
                .status(status.name())
                .scheduledAt(scheduledAt)
                .startedAt(startedAt)
                .peakViewers(0)
                .totalViews(0)
                .totalHearts(0)
                .durationSeconds(0)
                .build());

        if (req.initialPinnedMessage() != null && !req.initialPinnedMessage().isBlank()) {
            User hostUser = artistProfile.getUser();
            if (hostUser != null) {
                messageRepo.save(LivestreamMessage.builder()
                        .livestream(saved)
                        .user(hostUser)
                        .content(req.initialPinnedMessage().trim())
                        .isArtist(true)
                        .isPinned(true)
                        .build());
            }
        }

        if (status == LivestreamStatus.LIVE) {
            notifyLiveStarted(saved);
        }

        return toDetailResponse(saved);
    }

    @Transactional
    public LivestreamResponse updateLivestreamStatus(
            Integer liveId,
            Integer actorUserId,
            boolean isAdmin,
            UpdateLivestreamStatusRequest req
    ) {
        Livestream live = findLivestreamOrThrow(liveId);
        String previousStatus = live.getStatus();
        boolean isHost = live.getArtist() != null && live.getArtist().getUserId().equals(actorUserId);
        boolean isFandomArtist = live.getFandom() != null && fandomMemberRepo
                .findByFandom_IdAndUser_Id(live.getFandom().getId(), actorUserId)
                .map(m -> FandomMemberRole.ARTIST.name().equalsIgnoreCase(m.getRole()))
                .orElse(false);

        if (!isHost && !isFandomArtist && !isAdmin) {
            throw new ForbiddenException("Only the host artist or an admin can change livestream status");
        }

        LivestreamStatus nextStatus = LivestreamStatus.parseOrDefault(req.status(), LivestreamStatus.LIVE);
        LocalDateTime now = LocalDateTime.now();

        if (nextStatus == LivestreamStatus.LIVE) {
            if (live.getStartedAt() == null) {
                live.setStartedAt(now);
            }
            live.setEndedAt(null);
        } else if (nextStatus == LivestreamStatus.ENDED) {
            live.setEndedAt(now);
            if (req.durationSeconds() != null && req.durationSeconds() > 0) {
                live.setDurationSeconds(req.durationSeconds());
            } else if (live.getStartedAt() != null && now.isAfter(live.getStartedAt())) {
                int elapsed = (int) Math.max(10L, Duration.between(live.getStartedAt(), now).getSeconds());
                live.setDurationSeconds(elapsed);
            } else if (live.getDurationSeconds() == null || live.getDurationSeconds() <= 0) {
                live.setDurationSeconds(1200);
            }
        }

        if (req.playbackUrl() != null && !req.playbackUrl().isBlank()) {
            live.setPlaybackUrl(req.playbackUrl().trim());
            // When a webcam stream finishes and uploads its recorded video URL, switch provider to MP4 for VOD playback
            if (nextStatus == LivestreamStatus.ENDED && LivestreamProvider.WEBCAM.name().equalsIgnoreCase(live.getProvider())) {
                live.setProvider(LivestreamProvider.MP4.name());
            }
        }

        if (req.coverImageUrl() != null && !req.coverImageUrl().isBlank()) {
            live.setCoverImageUrl(req.coverImageUrl().trim());
        }

        live.setStatus(nextStatus.name());
        Livestream updated = livestreamRepo.save(live);
        if (nextStatus == LivestreamStatus.LIVE && !LivestreamStatus.LIVE.name().equalsIgnoreCase(previousStatus)) {
            notifyLiveStarted(updated);
        }
        LivestreamResponse dto = toDetailResponse(updated);
        realtimeHub.broadcast(liveId, "STATUS_CHANGED", dto);
        if (nextStatus == LivestreamStatus.ENDED) {
            realtimeHub.closeRoom(liveId);
        }
        return dto;
    }

    private void notifyLiveStarted(Livestream live) {
        if (notificationService == null || live.getFandom() == null || live.getArtist() == null) {
            return;
        }
        String stageName = live.getArtist().getStageName() != null
                ? live.getArtist().getStageName()
                : (live.getArtist().getUser() != null ? live.getArtist().getUser().getName() : "Artist");
        notificationService.notifyFandomMembers(
                live.getFandom().getId(),
                live.getArtist().getUserId(),
                NotificationType.ARTIST_LIVE,
                live.getId(),
                "LIVESTREAM",
                stageName + " is LIVE now!",
                live.getTitle()
        );
    }

    @Transactional
    public LivestreamResponse updateLivestream(
            Integer liveId,
            Integer actorUserId,
            boolean isAdmin,
            UpdateLivestreamRequest req
    ) {
        Livestream live = findLivestreamOrThrow(liveId);
        boolean isHost = live.getArtist() != null && live.getArtist().getUserId().equals(actorUserId);
        if (!isHost && !isAdmin) {
            throw new ForbiddenException("Only the host artist or an admin can edit this livestream");
        }

        if (req.title() != null) {
            String trimmedTitle = req.title().trim();
            if (trimmedTitle.isEmpty()) {
                throw new BadRequestException("Broadcast title must not be empty");
            }
            live.setTitle(trimmedTitle);
        }

        if (req.description() != null) {
            String trimmedDesc = req.description().trim();
            live.setDescription(trimmedDesc.isEmpty() ? null : trimmedDesc);
        }

        if (req.coverImageUrl() != null && !req.coverImageUrl().isBlank()) {
            String newCover = req.coverImageUrl().trim();
            if (live.getCoverImageUrl() != null && !live.getCoverImageUrl().equals(newCover)) {
                mediaStorageService.deleteByPublicUrl(live.getCoverImageUrl());
            }
            live.setCoverImageUrl(newCover);
        }

        if (req.playbackUrl() != null) {
            String trimmedPlay = req.playbackUrl().trim();
            if (!trimmedPlay.isEmpty()) {
                if (live.getPlaybackUrl() != null && !live.getPlaybackUrl().equals(trimmedPlay)) {
                    mediaStorageService.deleteByPublicUrl(live.getPlaybackUrl());
                }
                live.setPlaybackUrl(trimmedPlay);
                if (LivestreamStatus.ENDED.name().equalsIgnoreCase(live.getStatus())
                        && LivestreamProvider.WEBCAM.name().equalsIgnoreCase(live.getProvider())) {
                    live.setProvider(LivestreamProvider.MP4.name());
                }
            }
        }

        if (req.provider() != null && !req.provider().isBlank()) {
            live.setProvider(LivestreamProvider.parseOrDefault(req.provider()).name());
        }

        if (req.scheduledAt() != null && LivestreamStatus.SCHEDULED.name().equalsIgnoreCase(live.getStatus())) {
            live.setScheduledAt(req.scheduledAt());
        }

        if (req.visibility() != null && !req.visibility().isBlank()) {
            String normalizedVis = "HIDDEN".equalsIgnoreCase(req.visibility().trim()) ? "HIDDEN" : "PUBLIC";
            live.setVisibility(normalizedVis);
        }

        if (req.chatEnabled() != null) {
            live.setChatEnabled(req.chatEnabled());
        }

        if (req.isFeatured() != null) {
            live.setIsFeatured(req.isFeatured());
            if (Boolean.TRUE.equals(req.isFeatured()) && live.getFandom() != null) {
                livestreamRepo.clearFeaturedInFandom(live.getFandom().getId(), live.getId());
            }
        }

        live.setUpdatedAt(LocalDateTime.now());
        Livestream saved = livestreamRepo.save(live);
        LivestreamResponse dto = toDetailResponse(saved);
        realtimeHub.broadcast(liveId, "BROADCAST_UPDATED", dto);
        return dto;
    }

    @Transactional(readOnly = true)
    public ArtistLivestreamDashboardResponse getArtistDashboard(
            Integer actorUserId,
            boolean isAdmin,
            Integer requestedArtistId,
            String rawStatus,
            String rawVisibility,
            String rawKeyword,
            Pageable pageable
    ) {
        Integer targetArtistId;
        if (isAdmin && requestedArtistId != null) {
            targetArtistId = requestedArtistId;
        } else {
            if (!isAdmin && !artistProfileRepo.existsById(actorUserId)) {
                throw new ForbiddenException("Only official artist accounts can access the livestream studio dashboard");
            }
            targetArtistId = actorUserId;
        }

        List<Livestream> all = livestreamRepo.findAllByArtist_UserIdOrderByCreatedAtDesc(targetArtistId);
        long liveCount = 0;
        long scheduledCount = 0;
        long replayCount = 0;
        long hiddenCount = 0;
        long totalViews = 0;
        long totalHearts = 0;

        for (Livestream item : all) {
            String st = item.getStatus() != null ? item.getStatus().toUpperCase() : "SCHEDULED";
            switch (st) {
                case "LIVE" -> liveCount++;
                case "SCHEDULED" -> scheduledCount++;
                default -> replayCount++;
            }
            if ("HIDDEN".equalsIgnoreCase(item.getVisibility())) {
                hiddenCount++;
            }
            int itemPeak = item.getPeakViewers() != null ? item.getPeakViewers() : 0;
            int itemTotal = item.getTotalViews() != null ? item.getTotalViews() : 0;
            totalViews += Math.max(itemTotal, itemPeak);
            totalHearts += item.getTotalHearts() != null ? item.getTotalHearts() : 0;
        }

        long totalMessages = messageRepo.countByArtistUserId(targetArtistId);
        PageResponse<LivestreamResponse> page = browseLivestreams(
                null,
                null,
                targetArtistId,
                rawStatus,
                rawVisibility,
                true,
                actorUserId,
                isAdmin,
                rawKeyword,
                pageable
        );

        return new ArtistLivestreamDashboardResponse(
                all.size(),
                liveCount,
                scheduledCount,
                replayCount,
                hiddenCount,
                totalViews,
                totalHearts,
                totalMessages,
                page
        );
    }

    @Transactional
    public LivestreamResponse moderateLivestreamByAdmin(
            Integer liveId,
            AdminLivestreamModerationRequest req
    ) {
        Livestream live = findLivestreamOrThrow(liveId);
        String previousVisibility = live.getVisibility();
        Map<String, Object> before = livestreamSnapshot(live);
        boolean endedNow = false;
        LocalDateTime now = LocalDateTime.now();

        if (Boolean.TRUE.equals(req.forceEnd())
                && LivestreamStatus.LIVE.name().equalsIgnoreCase(live.getStatus())) {
            live.setStatus(LivestreamStatus.ENDED.name());
            live.setEndedAt(now);
            if (live.getStartedAt() != null && now.isAfter(live.getStartedAt())) {
                live.setDurationSeconds((int) Math.max(1L, Duration.between(live.getStartedAt(), now).getSeconds()));
            } else if (live.getDurationSeconds() == null || live.getDurationSeconds() <= 0) {
                live.setDurationSeconds(1);
            }
            endedNow = true;
        }

        if (req.visibility() != null && !req.visibility().isBlank()) {
            live.setVisibility("HIDDEN".equalsIgnoreCase(req.visibility().trim()) ? "HIDDEN" : "PUBLIC");
        }

        if (req.chatEnabled() != null) {
            live.setChatEnabled(req.chatEnabled());
        }

        live.setUpdatedAt(now);
        Livestream saved = livestreamRepo.save(live);
        if (auditLogService != null) {
            auditLogService.record(AuditAction.MODERATE_LIVESTREAM, "livestream", liveId, before, livestreamSnapshot(saved));
        }
        if (notificationService != null
                && "HIDDEN".equalsIgnoreCase(saved.getVisibility())
                && !"HIDDEN".equalsIgnoreCase(previousVisibility)
                && saved.getArtist() != null) {
            notificationService.notifyUser(
                    saved.getArtist().getUserId(),
                    null,
                    saved.getFandom() != null ? saved.getFandom().getId() : null,
                    NotificationType.SYSTEM,
                    liveId,
                    "LIVESTREAM",
                    "Livestream hidden by moderation",
                    "Your livestream \"" + saved.getTitle() + "\" was hidden by an administrator."
            );
        }
        LivestreamResponse dto = toDetailResponse(saved);
        if (endedNow) {
            realtimeHub.broadcast(liveId, "STATUS_CHANGED", dto);
        }
        realtimeHub.broadcast(liveId, "BROADCAST_UPDATED", dto);
        return dto;
    }

    @Transactional
    public void deleteLivestream(Integer liveId, Integer actorUserId, boolean isAdmin) {
        Livestream live = findLivestreamOrThrow(liveId);
        boolean isHost = live.getArtist() != null && live.getArtist().getUserId().equals(actorUserId);
        if (!isHost && !isAdmin) {
            throw new ForbiddenException("You do not have permission to delete this livestream");
        }
        Map<String, Object> before = livestreamSnapshot(live);
        String oldPlaybackUrl = live.getPlaybackUrl();
        String oldCoverUrl = live.getCoverImageUrl();

        realtimeHub.broadcast(liveId, "BROADCAST_DELETED", Map.of(
                "livestreamId", liveId
        ));
        realtimeHub.closeRoom(liveId);

        messageRepo.deleteAllByLivestreamId(liveId);
        livestreamRepo.delete(live);

        if (isAdmin && auditLogService != null) {
            auditLogService.recordForAdmin(actorUserId, AuditAction.DELETE_LIVESTREAM, "livestream", liveId, before, null);
        }
        if (isAdmin && !isHost && notificationService != null && live.getArtist() != null) {
            notificationService.notifyUser(
                    live.getArtist().getUserId(),
                    null,
                    live.getFandom() != null ? live.getFandom().getId() : null,
                    NotificationType.SYSTEM,
                    liveId,
                    "LIVESTREAM",
                    "Livestream removed by administrator",
                    "Your livestream \"" + live.getTitle() + "\" was removed by moderation."
            );
        }

        mediaStorageService.deleteByPublicUrl(oldPlaybackUrl);
        mediaStorageService.deleteByPublicUrl(oldCoverUrl);
    }

    private Map<String, Object> livestreamSnapshot(Livestream live) {
        Map<String, Object> snap = new java.util.LinkedHashMap<>();
        snap.put("id", live.getId());
        snap.put("title", live.getTitle());
        snap.put("artistId", live.getArtist() != null ? live.getArtist().getUserId() : null);
        snap.put("fandomId", live.getFandom() != null ? live.getFandom().getId() : null);
        snap.put("status", live.getStatus());
        snap.put("visibility", live.getVisibility());
        snap.put("chatEnabled", live.getChatEnabled());
        return snap;
    }

    private ArtistProfile resolveHostArtist(
            Integer actorUserId,
            boolean isAdmin,
            Integer requestedArtistId,
            Integer requestedFandomId
    ) {
        if (!isAdmin && requestedArtistId != null && !requestedArtistId.equals(actorUserId)) {
            throw new ForbiddenException("An artist can only start a livestream under their own artist account");
        }

        if (requestedArtistId != null) {
            return artistProfileRepo.findWithDetailsByUserId(requestedArtistId)
                    .orElseThrow(() -> new ResourceNotFoundException("Artist profile not found for userId: " + requestedArtistId));
        }

        var directProfile = artistProfileRepo.findWithDetailsByUserId(actorUserId);
        if (directProfile.isPresent()) {
            return directProfile.get();
        }

        if (isAdmin) {
            if (requestedFandomId != null) {
                List<Integer> artistIds = fandomMemberRepo.findArtistUserIdsByFandomId(requestedFandomId);
                if (!artistIds.isEmpty()) {
                    var found = artistProfileRepo.findWithDetailsByUserId(artistIds.get(0));
                    if (found.isPresent()) {
                        return found.get();
                    }
                }
            }
            return artistProfileRepo.findAll(PageRequest.of(0, 1))
                    .stream()
                    .findFirst()
                    .orElseThrow(() -> new BadRequestException("No artist profile exists in the system yet"));
        }

        throw new ForbiddenException("Only official artist accounts or admins can start a livestream");
    }

    private OfficialFandom resolveTargetFandom(Integer requestedFandomId, Integer artistUserId) {
        if (requestedFandomId != null) {
            OfficialFandom fandom = fandomRepo.findById(requestedFandomId)
                    .orElseThrow(() -> new ResourceNotFoundException("Fandom not found with id: " + requestedFandomId));
            boolean isAssignedArtistInFandom = fandomMemberRepo
                    .findByFandom_IdAndUser_Id(fandom.getId(), artistUserId)
                    .map(m -> FandomMemberRole.ARTIST.name().equalsIgnoreCase(m.getRole()))
                    .orElse(false);
            if (!isAssignedArtistInFandom) {
                throw new ForbiddenException(
                        "Artist does not belong to community " + fandom.getName() + " and cannot livestream here"
                );
            }
            return fandom;
        }
        Page<FandomMember> memberships = fandomMemberRepo.findByUser_IdAndFandom_StatusIgnoreCaseOrderByJoinedAtDesc(
                artistUserId, "ACTIVE", PageRequest.of(0, 10)
        );
        return memberships.stream()
                .filter(m -> FandomMemberRole.ARTIST.name().equalsIgnoreCase(m.getRole()))
                .map(FandomMember::getFandom)
                .findFirst()
                .orElseThrow(() -> new ForbiddenException("Artist is not assigned to any active official community"));
    }

    private Livestream findLivestreamOrThrow(Integer liveId) {
        return livestreamRepo.findWithDetailsById(liveId)
                .orElseThrow(() -> new ResourceNotFoundException("Livestream not found with id: " + liveId));
    }

    private LivestreamResponse toDetailResponse(Livestream live) {
        return toDetailResponse(live, realtimeHub.getActiveViewers(live.getId()));
    }

    private LivestreamResponse toDetailResponse(Livestream live, int active) {
        Integer liveId = live.getId();
        long msgCount = messageRepo.countByLivestream_Id(liveId);
        LivestreamMessageResponse pinned = messageRepo
                .findFirstByLivestream_IdAndIsPinnedTrueOrderByCreatedAtDescIdDesc(liveId)
                .map(LivestreamMessageResponse::from)
                .orElse(null);
        return LivestreamResponse.of(live, active, msgCount, pinned);
    }
}
