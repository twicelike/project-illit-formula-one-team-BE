package project.illit.smedia.dm.service;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.dm.dto.DmArtistFanThreadResponse;
import project.illit.smedia.dm.dto.DmArtistItemResponse;
import project.illit.smedia.dm.dto.DmMessageResponse;
import project.illit.smedia.dm.dto.DmMessagesResponse;
import project.illit.smedia.dm.dto.DmRoomSummaryResponse;
import project.illit.smedia.dm.dto.SendDmMessageRequest;
import project.illit.smedia.dm.dto.UpdateArtistDmSettingsRequest;
import project.illit.smedia.dm.entity.DmMessage;
import project.illit.smedia.dm.entity.DmMessageType;
import project.illit.smedia.dm.entity.DmReadState;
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
import project.illit.smedia.user.entity.RoleName;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.ArtistProfileRepository;
import project.illit.smedia.user.repository.FollowRepository;
import project.illit.smedia.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class DmService {

    public static final int MAX_CONSECUTIVE_FAN_MESSAGES = 3;
    private static final Pattern NAME_TEMPLATE_PATTERN = Pattern.compile("\\{\\{\\s*name\\s*}}", Pattern.CASE_INSENSITIVE);
    private static final String DEFAULT_ARTIST_STATUS = "Say hi on Weverse DM";

    private final DmSubscriptionRepository subscriptionRepo;
    private final DmRoomRepository roomRepo;
    private final DmMessageRepository messageRepo;
    private final DmReadStateRepository readStateRepo;
    private final ArtistProfileRepository artistProfileRepo;
    private final UserRepository userRepo;
    private final FandomMemberRepository fandomMemberRepo;
    private final FollowRepository followRepo;
    private final DmRealtimeHub realtimeHub;
    private final JdbcTemplate jdbcTemplate;

    private NotificationService notificationService;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostConstruct
    public void ensureIndexes() {
        try {
            jdbcTemplate.execute(
                    "CREATE UNIQUE INDEX IF NOT EXISTS uk_fandom_member_fandom_nickname " +
                    "ON public.fandom_member (fandom_id, LOWER(nickname)) WHERE nickname IS NOT NULL"
            );
        } catch (Exception ignored) {
            // Ignore when running without Postgres or insufficient DDL privilege
        }
    }

    // ==================== 1. ARTIST DIRECTORY & SUBSCRIPTIONS ====================

    @Transactional(readOnly = true)
    public List<DmArtistItemResponse> listDmArtists(Integer viewerId, Integer fandomIdFilter, String keyword) {
        List<ArtistProfile> allArtists = artistProfileRepo.findAll();
        if (allArtists.isEmpty()) {
            return List.of();
        }

        Map<Integer, OfficialFandom> primaryFandomByArtist = new HashMap<>();
        for (FandomMember fm : fandomMemberRepo.findAllArtistMemberships()) {
            if (fm.getUser() != null && fm.getFandom() != null
                    && FandomStatus.ACTIVE.name().equalsIgnoreCase(fm.getFandom().getStatus())) {
                primaryFandomByArtist.putIfAbsent(fm.getUser().getId(), fm.getFandom());
            }
        }

        List<Integer> artistIds = allArtists.stream()
                .map(ArtistProfile::getUserId)
                .filter(Objects::nonNull)
                .toList();

        Map<Integer, DmRoom> roomsByArtist = new HashMap<>();
        if (!artistIds.isEmpty()) {
            for (DmRoom room : roomRepo.findByTypeAndArtist_UserIdIn(DmRoomType.ARTIST_CHANNEL.name(), artistIds)) {
                if (room.getArtist() != null) {
                    roomsByArtist.put(room.getArtist().getUserId(), room);
                }
            }
        }

        Map<Integer, DmSubscription> subsByArtist = new HashMap<>();
        Map<Integer, FandomMember> viewerMembershipsByFandom = new HashMap<>();
        Map<Long, Long> lastReadByRoom = new HashMap<>();

        if (viewerId != null) {
            for (DmSubscription sub : subscriptionRepo.findByUser_Id(viewerId)) {
                if (sub.getArtist() != null) {
                    subsByArtist.put(sub.getArtist().getUserId(), sub);
                }
            }
            Set<Integer> allFandomIds = new HashSet<>();
            primaryFandomByArtist.values().forEach(f -> allFandomIds.add(f.getId()));
            if (!allFandomIds.isEmpty()) {
                for (FandomMember fm : fandomMemberRepo.findByUserIdAndFandomIdIn(viewerId, allFandomIds)) {
                    if (fm.getFandom() != null) {
                        viewerMembershipsByFandom.put(fm.getFandom().getId(), fm);
                    }
                }
            }
            List<Long> roomIds = roomsByArtist.values().stream().map(DmRoom::getId).toList();
            if (!roomIds.isEmpty()) {
                for (DmReadState rs : readStateRepo.findByUser_IdAndRoom_IdIn(viewerId, roomIds)) {
                    if (rs.getRoom() != null && rs.getLastReadMessageId() != null) {
                        lastReadByRoom.put(rs.getRoom().getId(), rs.getLastReadMessageId());
                    }
                }
            }
        }

        String trimmedKw = keyword != null ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        List<DmArtistItemResponse> items = new ArrayList<>();

        for (ArtistProfile ap : allArtists) {
            User artistUser = ap.getUser();
            if (artistUser == null || !Boolean.TRUE.equals(artistUser.getIsActive())) {
                continue;
            }
            OfficialFandom fandom = primaryFandomByArtist.get(ap.getUserId());
            if (fandom == null) {
                continue;
            }
            if (fandomIdFilter != null && !fandomIdFilter.equals(fandom.getId())) {
                continue;
            }
            if (!trimmedKw.isEmpty()) {
                boolean matchArtist = ap.getStageName() != null
                        && ap.getStageName().toLowerCase(Locale.ROOT).contains(trimmedKw);
                boolean matchFandom = fandom.getName() != null
                        && fandom.getName().toLowerCase(Locale.ROOT).contains(trimmedKw);
                if (!matchArtist && !matchFandom) {
                    continue;
                }
            }

            DmRoom room = roomsByArtist.get(ap.getUserId());
            DmSubscription sub = subsByArtist.get(ap.getUserId());
            boolean isSubscribed = sub != null && DmSubscriptionStatus.ACTIVE.name().equalsIgnoreCase(sub.getStatus());
            boolean isBlocked = sub != null && DmSubscriptionStatus.BLOCKED.name().equalsIgnoreCase(sub.getStatus());
            boolean isMuted = sub != null && Boolean.TRUE.equals(sub.getIsMuted());

            FandomMember viewerMember = viewerMembershipsByFandom.get(fandom.getId());
            boolean joinedFandom = viewerMember != null;
            String communityNickname = viewerMember != null ? viewerMember.getNickname() : null;

            long unread = 0L;
            if (viewerId != null && isSubscribed && room != null) {
                long lastReadId = lastReadByRoom.getOrDefault(room.getId(), 0L);
                unread = messageRepo.countUnreadArtistChannelMessages(room.getId(), viewerId, lastReadId);
            }

            items.add(new DmArtistItemResponse(
                    ap.getUserId(),
                    ap.getStageName(),
                    resolveArtistAvatar(ap, artistUser),
                    true,
                    fandom.getId(),
                    fandom.getName(),
                    room != null && room.getStatusText() != null && !room.getStatusText().isBlank()
                            ? room.getStatusText()
                            : DEFAULT_ARTIST_STATUS,
                    room == null || Boolean.TRUE.equals(room.getAllowFanReplies()),
                    isSubscribed,
                    isMuted,
                    isBlocked,
                    joinedFandom,
                    communityNickname,
                    room != null ? room.getId() : null,
                    unread,
                    0L
            ));
        }

        items.sort(Comparator
                .comparing(DmArtistItemResponse::subscribed).reversed()
                .thenComparing(DmArtistItemResponse::stageName, String.CASE_INSENSITIVE_ORDER));
        return items;
    }

    @Transactional
    public DmRoomSummaryResponse subscribeToArtist(Integer userId, Integer artistUserId) {
        if (userId.equals(artistUserId)) {
            throw new BadRequestException("Use Artist DM Studio to manage your own channel");
        }
        User fan = requireActiveUser(userId);
        ArtistProfile artist = requireActiveArtist(artistUserId);
        OfficialFandom fandom = resolvePrimaryFandomForArtist(artistUserId);

        Optional<FandomMember> membershipOpt = fandomMemberRepo.findByFandom_IdAndUser_Id(fandom.getId(), userId);
        if (membershipOpt.isEmpty()) {
            throw new BadRequestException(
                    "Please join " + fandom.getName() + " community and set your nickname before subscribing to DM"
            );
        }

        Optional<DmSubscription> existingOpt = subscriptionRepo.findByUser_IdAndArtist_UserId(userId, artistUserId);
        DmSubscription sub;
        if (existingOpt.isPresent()) {
            sub = existingOpt.get();
            if (DmSubscriptionStatus.BLOCKED.name().equalsIgnoreCase(sub.getStatus())) {
                throw new ForbiddenException("You are blocked from subscribing to this artist's DM channel");
            }
            sub.setStatus(DmSubscriptionStatus.ACTIVE.name());
            sub.setFandom(fandom);
            sub = subscriptionRepo.save(sub);
        } else {
            sub = subscriptionRepo.save(DmSubscription.builder()
                    .user(fan)
                    .artist(artist)
                    .fandom(fandom)
                    .status(DmSubscriptionStatus.ACTIVE.name())
                    .isMuted(false)
                    .build());
        }

        DmRoom room = getOrCreateArtistChannelRoom(artist, fandom);
        String nickname = resolveMemberDisplayName(fan, membershipOpt.get());
        return buildArtistRoomSummaryForViewer(room, fan, sub, nickname, 0L);
    }

    @Transactional
    public void unsubscribeFromArtist(Integer userId, Integer artistUserId) {
        DmSubscription sub = subscriptionRepo.findByUser_IdAndArtist_UserId(userId, artistUserId)
                .orElseThrow(() -> new ResourceNotFoundException("DM subscription not found"));
        if (DmSubscriptionStatus.BLOCKED.name().equalsIgnoreCase(sub.getStatus())) {
            return;
        }
        sub.setStatus(DmSubscriptionStatus.CANCELLED.name());
        subscriptionRepo.save(sub);
    }

    @Transactional
    public DmArtistItemResponse setMute(Integer userId, Integer artistUserId, boolean muted) {
        DmSubscription sub = subscriptionRepo.findByUser_IdAndArtist_UserId(userId, artistUserId)
                .orElseThrow(() -> new ResourceNotFoundException("DM subscription not found"));
        sub.setIsMuted(muted);
        subscriptionRepo.save(sub);

        ArtistProfile ap = sub.getArtist();
        OfficialFandom fandom = sub.getFandom() != null ? sub.getFandom() : resolvePrimaryFandomForArtist(artistUserId);
        DmRoom room = roomRepo.findByTypeAndArtist_UserId(DmRoomType.ARTIST_CHANNEL.name(), artistUserId).orElse(null);
        String nickname = fandomMemberRepo.findByFandom_IdAndUser_Id(fandom.getId(), userId)
                .map(FandomMember::getNickname)
                .orElse(null);

        return new DmArtistItemResponse(
                ap.getUserId(),
                ap.getStageName(),
                resolveArtistAvatar(ap, ap.getUser()),
                true,
                fandom.getId(),
                fandom.getName(),
                room != null && room.getStatusText() != null ? room.getStatusText() : DEFAULT_ARTIST_STATUS,
                room == null || Boolean.TRUE.equals(room.getAllowFanReplies()),
                DmSubscriptionStatus.ACTIVE.name().equalsIgnoreCase(sub.getStatus()),
                Boolean.TRUE.equals(sub.getIsMuted()),
                DmSubscriptionStatus.BLOCKED.name().equalsIgnoreCase(sub.getStatus()),
                true,
                nickname,
                room != null ? room.getId() : null,
                0L,
                0L
        );
    }

    // ==================== 2. DIRECT 1:1 (MUTUAL FOLLOW) ====================

    @Transactional
    public DmRoomSummaryResponse openOrCreateDirectRoom(Integer currentUserId, Integer targetUserId) {
        if (currentUserId.equals(targetUserId)) {
            throw new BadRequestException("You cannot open a direct chat with yourself");
        }
        User currentUser = requireActiveUser(currentUserId);
        User targetUser = requireActiveUser(targetUserId);

        boolean iFollowTarget = followRepo.existsById(new FollowId(currentUserId, targetUserId));
        boolean targetFollowsMe = followRepo.existsById(new FollowId(targetUserId, currentUserId));
        if (!iFollowTarget || !targetFollowsMe) {
            throw new ForbiddenException("Direct 1:1 chat is available for mutual followers only");
        }

        User userA = currentUserId < targetUserId ? currentUser : targetUser;
        User userB = currentUserId < targetUserId ? targetUser : currentUser;

        DmRoom room = roomRepo.findDirectRoomBetween(currentUserId, targetUserId)
                .orElseGet(() -> roomRepo.save(DmRoom.builder()
                        .type(DmRoomType.DIRECT.name())
                        .userA(userA)
                        .userB(userB)
                        .allowFanReplies(true)
                        .build()));

        long lastReadId = readStateRepo.findByRoom_IdAndUser_Id(room.getId(), currentUserId)
                .map(DmReadState::getLastReadMessageId)
                .orElse(0L);
        long unread = messageRepo.countUnreadDirectOrHostMessages(room.getId(), currentUserId, lastReadId);
        return buildDirectRoomSummary(room, currentUserId, unread);
    }

    // ==================== 3. ROOMS, MESSAGES & READ STATE ====================

    @Transactional(readOnly = true)
    public List<DmRoomSummaryResponse> listMyRooms(Integer userId) {
        User currentUser = requireActiveUser(userId);
        List<DmRoomSummaryResponse> summaries = new ArrayList<>();

        // A. Active ARTIST_CHANNEL subscriptions
        List<DmSubscription> activeSubs = subscriptionRepo
                .findByUser_IdAndStatusIgnoreCaseOrderBySubscribedAtDesc(userId, DmSubscriptionStatus.ACTIVE.name());

        if (!activeSubs.isEmpty()) {
            List<Integer> artistIds = activeSubs.stream()
                    .map(s -> s.getArtist().getUserId())
                    .toList();
            Map<Integer, DmRoom> roomsByArtist = new HashMap<>();
            for (DmRoom room : roomRepo.findByTypeAndArtist_UserIdIn(DmRoomType.ARTIST_CHANNEL.name(), artistIds)) {
                if (room.getArtist() != null) {
                    roomsByArtist.put(room.getArtist().getUserId(), room);
                }
            }

            Set<Integer> fandomIds = new HashSet<>();
            activeSubs.forEach(s -> {
                if (s.getFandom() != null) {
                    fandomIds.add(s.getFandom().getId());
                }
            });
            Map<Integer, String> nicknamesByFandom = new HashMap<>();
            if (!fandomIds.isEmpty()) {
                for (FandomMember fm : fandomMemberRepo.findByUserIdAndFandomIdIn(userId, fandomIds)) {
                    if (fm.getFandom() != null && fm.getNickname() != null) {
                        nicknamesByFandom.put(fm.getFandom().getId(), fm.getNickname());
                    }
                }
            }

            List<Long> subRoomIds = roomsByArtist.values().stream().map(DmRoom::getId).toList();
            Map<Long, Long> readStateMap = loadReadStateMap(userId, subRoomIds);

            for (DmSubscription sub : activeSubs) {
                DmRoom room = roomsByArtist.get(sub.getArtist().getUserId());
                if (room == null) {
                    continue;
                }
                long lastReadId = readStateMap.getOrDefault(room.getId(), 0L);
                long unread = messageRepo.countUnreadArtistChannelMessages(room.getId(), userId, lastReadId);
                Integer fid = sub.getFandom() != null ? sub.getFandom().getId() : null;
                String displayNickname = (fid != null && nicknamesByFandom.containsKey(fid))
                        ? nicknamesByFandom.get(fid)
                        : currentUser.getName();
                summaries.add(buildArtistRoomSummaryForViewer(room, currentUser, sub, displayNickname, unread));
            }
        }

        // B. DIRECT 1:1 rooms
        List<DmRoom> directRooms = roomRepo.findDirectRoomsForUser(userId);
        if (!directRooms.isEmpty()) {
            List<Long> directRoomIds = directRooms.stream().map(DmRoom::getId).toList();
            Map<Long, Long> directReadMap = loadReadStateMap(userId, directRoomIds);
            for (DmRoom dr : directRooms) {
                long lastReadId = directReadMap.getOrDefault(dr.getId(), 0L);
                long unread = messageRepo.countUnreadDirectOrHostMessages(dr.getId(), userId, lastReadId);
                summaries.add(buildDirectRoomSummary(dr, userId, unread));
            }
        }

        summaries.sort((a, b) -> {
            LocalDateTime tA = a.lastMessageAt();
            LocalDateTime tB = b.lastMessageAt();
            if (tA == null && tB == null) return Long.compare(b.roomId(), a.roomId());
            if (tA == null) return 1;
            if (tB == null) return -1;
            return tB.compareTo(tA);
        });
        return summaries;
    }

    @Transactional(readOnly = true)
    public DmMessagesResponse getRoomMessages(Integer viewerId, Long roomId, Pageable pageable) {
        User viewer = requireActiveUser(viewerId);
        DmRoom room = requireRoom(roomId);
        Pageable bounded = PageRequest.of(
                Math.max(0, pageable.getPageNumber()),
                Math.min(Math.max(1, pageable.getPageSize()), 50)
        );

        if (DmRoomType.ARTIST_CHANNEL.name().equalsIgnoreCase(room.getType())) {
            Integer artistUserId = room.getArtist() != null ? room.getArtist().getUserId() : null;
            boolean isHostArtist = artistUserId != null && artistUserId.equals(viewerId);
            DmSubscription sub = null;
            if (!isHostArtist) {
                sub = requireActiveSubscription(viewerId, artistUserId);
            }

            Page<DmMessage> page = isHostArtist
                    ? messageRepo.findArtistSentMessages(roomId, artistUserId, bounded)
                    : messageRepo.findVisibleArtistChannelMessages(roomId, viewerId, bounded);

            String fanNickname = isHostArtist ? viewer.getName() : resolveCommunityDisplayName(room.getFandom(), viewer);
            int remaining = isHostArtist ? 0 : computeRemainingFanMessages(roomId, viewerId);

            Page<DmMessageResponse> dtoPage = page.map(m -> toMessageResponse(m, viewerId, room, fanNickname));
            List<DmMessageResponse> chronological = new ArrayList<>(dtoPage.getContent());
            Collections.reverse(chronological);

            PageResponse<DmMessageResponse> responsePage = PageResponse.<DmMessageResponse>builder()
                    .items(chronological)
                    .page(dtoPage.getNumber())
                    .size(dtoPage.getSize())
                    .totalElements(dtoPage.getTotalElements())
                    .totalPages(dtoPage.getTotalPages())
                    .last(dtoPage.isLast())
                    .build();

            long lastReadId = readStateRepo.findByRoom_IdAndUser_Id(roomId, viewerId)
                    .map(DmReadState::getLastReadMessageId)
                    .orElse(0L);
            long unread = isHostArtist
                    ? messageRepo.countUnreadDirectOrHostMessages(roomId, viewerId, lastReadId)
                    : messageRepo.countUnreadArtistChannelMessages(roomId, viewerId, lastReadId);

            DmRoomSummaryResponse summary = buildArtistRoomSummaryForViewer(room, viewer, sub, fanNickname, unread);
            return new DmMessagesResponse(summary, responsePage, remaining);
        }

        // DIRECT 1:1 room
        if (!isDirectParticipant(room, viewerId)) {
            throw new ForbiddenException("You do not have access to this direct conversation");
        }
        Page<DmMessage> page = messageRepo.findByRoom_IdAndDeletedAtIsNullOrderByIdDesc(roomId, bounded);
        List<DmMessageResponse> chronological = page.getContent().stream()
                .map(m -> toMessageResponse(m, viewerId, room, null))
                .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);
        Collections.reverse(chronological);

        PageResponse<DmMessageResponse> responsePage = PageResponse.<DmMessageResponse>builder()
                .items(chronological)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();

        long lastReadId = readStateRepo.findByRoom_IdAndUser_Id(roomId, viewerId)
                .map(DmReadState::getLastReadMessageId)
                .orElse(0L);
        long unread = messageRepo.countUnreadDirectOrHostMessages(roomId, viewerId, lastReadId);
        return new DmMessagesResponse(buildDirectRoomSummary(room, viewerId, unread), responsePage, 0);
    }

    @Transactional
    public DmMessageResponse sendMessage(Integer senderId, Long roomId, SendDmMessageRequest req) {
        User sender = requireActiveUser(senderId);
        DmRoom room = requireRoom(roomId);
        ValidatedPayload payload = validateMessagePayload(req);

        if (DmRoomType.ARTIST_CHANNEL.name().equalsIgnoreCase(room.getType())) {
            Integer artistUserId = room.getArtist() != null ? room.getArtist().getUserId() : null;
            if (artistUserId == null) {
                throw new ResourceNotFoundException("Artist DM channel is unavailable");
            }
            if (artistUserId.equals(senderId)) {
                return sendArtistBroadcast(senderId, req);
            }

            requireActiveSubscription(senderId, artistUserId);
            if (!Boolean.TRUE.equals(room.getAllowFanReplies())) {
                throw new BadRequestException("This artist has temporarily paused fan replies");
            }
            int remaining = computeRemainingFanMessages(roomId, senderId);
            if (remaining <= 0) {
                throw new BadRequestException(
                        "You can send up to 3 consecutive messages before the artist replies or likes your message"
                );
            }

            User artistUser = room.getArtist().getUser();
            LocalDateTime now = LocalDateTime.now();
            DmMessage saved = messageRepo.save(DmMessage.builder()
                    .room(room)
                    .sender(sender)
                    .recipient(artistUser)
                    .messageType(payload.type().name())
                    .content(payload.content())
                    .mediaUrl(payload.mediaUrl())
                    .artistLiked(false)
                    .createdAt(now)
                    .build());

            room.setLastMessageAt(now);
            roomRepo.save(room);

            String fanNickname = resolveCommunityDisplayName(room.getFandom(), sender);
            DmMessageResponse artistViewDto = toMessageResponse(saved, artistUserId, room, fanNickname);
            pushDmEventSafely(artistUserId, "DM_MESSAGE", Map.of(
                    "roomId", roomId,
                    "message", artistViewDto,
                    "totalUnreadCount", getTotalUnreadCount(artistUserId)
            ));
            return toMessageResponse(saved, senderId, room, fanNickname);
        }

        // DIRECT 1:1
        if (!isDirectParticipant(room, senderId)) {
            throw new ForbiddenException("You do not have access to this direct conversation");
        }
        User recipient = room.getUserA().getId().equals(senderId) ? room.getUserB() : room.getUserA();
        LocalDateTime now = LocalDateTime.now();
        DmMessage saved = messageRepo.save(DmMessage.builder()
                .room(room)
                .sender(sender)
                .recipient(recipient)
                .messageType(payload.type().name())
                .content(payload.content())
                .mediaUrl(payload.mediaUrl())
                .artistLiked(false)
                .createdAt(now)
                .build());

        room.setLastMessageAt(now);
        roomRepo.save(room);

        DmMessageResponse recipientDto = toMessageResponse(saved, recipient.getId(), room, null);
        pushDmEventSafely(recipient.getId(), "DM_MESSAGE", Map.of(
                "roomId", roomId,
                "message", recipientDto,
                "totalUnreadCount", getTotalUnreadCount(recipient.getId())
        ));
        if (notificationService != null) {
            String preview = saved.getContent() != null && !saved.getContent().isBlank()
                    ? saved.getContent()
                    : "Sent an image";
            notificationService.notifyUser(
                    recipient.getId(),
                    senderId,
                    null,
                    NotificationType.DM_MESSAGE,
                    room.getId().intValue(),
                    "DM_ROOM",
                    "New message from " + sender.getName(),
                    preview.length() > 100 ? preview.substring(0, 100) + "..." : preview
            );
        }
        return toMessageResponse(saved, senderId, room, null);
    }

    @Transactional
    public long markRoomRead(Integer userId, Long roomId) {
        User user = requireActiveUser(userId);
        DmRoom room = requireRoom(roomId);
        long latestId = 0L;

        if (DmRoomType.ARTIST_CHANNEL.name().equalsIgnoreCase(room.getType())) {
            Integer artistId = room.getArtist() != null ? room.getArtist().getUserId() : null;
            boolean isHost = artistId != null && artistId.equals(userId);
            if (!isHost) {
                requireActiveSubscription(userId, artistId);
            }
            Page<DmMessage> latest = isHost
                    ? messageRepo.findByRoom_IdAndDeletedAtIsNullOrderByIdDesc(roomId, PageRequest.of(0, 1))
                    : messageRepo.findVisibleArtistChannelMessages(roomId, userId, PageRequest.of(0, 1));
            if (!latest.isEmpty()) {
                latestId = latest.getContent().get(0).getId();
            }
        } else {
            if (!isDirectParticipant(room, userId)) {
                throw new ForbiddenException("You do not have access to this direct conversation");
            }
            Page<DmMessage> latest = messageRepo.findByRoom_IdAndDeletedAtIsNullOrderByIdDesc(roomId, PageRequest.of(0, 1));
            if (!latest.isEmpty()) {
                latestId = latest.getContent().get(0).getId();
            }
        }

        if (latestId > 0) {
            DmReadState state = readStateRepo.findByRoom_IdAndUser_Id(roomId, userId)
                    .orElseGet(() -> DmReadState.builder().room(room).user(user).build());
            if (state.getLastReadMessageId() == null || latestId > state.getLastReadMessageId()) {
                state.setLastReadMessageId(latestId);
                readStateRepo.save(state);
            }
        }

        long totalUnread = getTotalUnreadCount(userId);
        pushDmEventSafely(userId, "DM_READ", Map.of(
                "roomId", roomId,
                "totalUnreadCount", totalUnread
        ));
        return totalUnread;
    }

    // ==================== 4. ARTIST DM STUDIO ====================

    @Transactional
    public DmArtistItemResponse getOrCreateArtistStudio(Integer artistUserId) {
        ArtistProfile artist = requireActiveArtist(artistUserId);
        OfficialFandom fandom = resolvePrimaryFandomForArtist(artistUserId);
        DmRoom room = getOrCreateArtistChannelRoom(artist, fandom);
        long subscriberCount = subscriptionRepo.countByArtist_UserIdAndStatusIgnoreCase(
                artistUserId, DmSubscriptionStatus.ACTIVE.name()
        );
        long lastReadId = readStateRepo.findByRoom_IdAndUser_Id(room.getId(), artistUserId)
                .map(DmReadState::getLastReadMessageId)
                .orElse(0L);
        long unreadReplies = messageRepo.countUnreadDirectOrHostMessages(room.getId(), artistUserId, lastReadId);

        return new DmArtistItemResponse(
                artist.getUserId(),
                artist.getStageName(),
                resolveArtistAvatar(artist, artist.getUser()),
                true,
                fandom.getId(),
                fandom.getName(),
                room.getStatusText() != null && !room.getStatusText().isBlank() ? room.getStatusText() : DEFAULT_ARTIST_STATUS,
                Boolean.TRUE.equals(room.getAllowFanReplies()),
                true,
                false,
                false,
                true,
                artist.getStageName(),
                room.getId(),
                unreadReplies,
                subscriberCount
        );
    }

    @Transactional
    public DmMessageResponse sendArtistBroadcast(Integer artistUserId, SendDmMessageRequest req) {
        ArtistProfile artist = requireActiveArtist(artistUserId);
        OfficialFandom fandom = resolvePrimaryFandomForArtist(artistUserId);
        DmRoom room = getOrCreateArtistChannelRoom(artist, fandom);
        ValidatedPayload payload = validateMessagePayload(req);
        LocalDateTime now = LocalDateTime.now();

        DmMessage saved = messageRepo.save(DmMessage.builder()
                .room(room)
                .sender(artist.getUser())
                .recipient(null) // Broadcast to all active subscribers
                .messageType(payload.type().name())
                .content(payload.content())
                .mediaUrl(payload.mediaUrl())
                .artistLiked(false)
                .createdAt(now)
                .build());

        room.setLastMessageAt(now);
        roomRepo.save(room);

        List<DmSubscription> activeSubs = subscriptionRepo.findByArtist_UserIdAndStatusIgnoreCase(
                artistUserId, DmSubscriptionStatus.ACTIVE.name()
        );

        if (!activeSubs.isEmpty()) {
            Set<Integer> fanUserIds = new HashSet<>();
            for (DmSubscription s : activeSubs) {
                if (s.getUser() != null) {
                    fanUserIds.add(s.getUser().getId());
                }
            }
            Map<Integer, String> fanNicknames = new HashMap<>();
            if (!fanUserIds.isEmpty()) {
                for (FandomMember fm : fandomMemberRepo.findByFandomIdInAndUserIdIn(List.of(fandom.getId()), fanUserIds)) {
                    if (fm.getUser() != null && fm.getNickname() != null && !fm.getNickname().isBlank()) {
                        fanNicknames.put(fm.getUser().getId(), fm.getNickname());
                    }
                }
            }

            for (DmSubscription sub : activeSubs) {
                User fan = sub.getUser();
                if (fan == null || fan.getId().equals(artistUserId)) {
                    continue;
                }
                String fanNickname = fanNicknames.getOrDefault(fan.getId(), fan.getName());
                DmMessageResponse personalizedDto = toMessageResponse(saved, fan.getId(), room, fanNickname);
                if (realtimeHub.hasActiveSubscribers(fan.getId())) {
                    pushDmEventSafely(fan.getId(), "DM_MESSAGE", Map.of(
                            "roomId", room.getId(),
                            "message", personalizedDto,
                            "totalUnreadCount", getTotalUnreadCount(fan.getId())
                    ));
                }
                if (!Boolean.TRUE.equals(sub.getIsMuted()) && notificationService != null) {
                    String preview = personalizedDto.content() != null && !personalizedDto.content().isBlank()
                            ? personalizedDto.content()
                            : "Sent a photo in Weverse DM";
                    notificationService.notifyUser(
                            fan.getId(),
                            artistUserId,
                            fandom.getId(),
                            NotificationType.DM_MESSAGE,
                            room.getId().intValue(),
                            "DM_ROOM",
                            "New DM from " + artist.getStageName(),
                            preview.length() > 100 ? preview.substring(0, 100) + "..." : preview
                    );
                }
            }
        }

        return toMessageResponse(saved, artistUserId, room, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<DmMessageResponse> listArtistBroadcasts(Integer artistUserId, Pageable pageable) {
        requireActiveArtist(artistUserId);
        Optional<DmRoom> roomOpt = roomRepo.findByTypeAndArtist_UserId(DmRoomType.ARTIST_CHANNEL.name(), artistUserId);
        if (roomOpt.isEmpty()) {
            return PageResponse.<DmMessageResponse>builder()
                    .items(List.of())
                    .page(pageable.getPageNumber())
                    .size(pageable.getPageSize())
                    .totalElements(0)
                    .totalPages(0)
                    .last(true)
                    .build();
        }
        DmRoom room = roomOpt.get();
        Pageable bounded = PageRequest.of(
                Math.max(0, pageable.getPageNumber()),
                Math.min(Math.max(1, pageable.getPageSize()), 50)
        );
        Page<DmMessage> page = messageRepo.findArtistBroadcasts(room.getId(), artistUserId, bounded);
        return PageResponse.from(page.map(m -> toMessageResponse(m, artistUserId, room, null)));
    }

    @Transactional(readOnly = true)
    public List<DmArtistFanThreadResponse> listArtistFanThreads(Integer artistUserId) {
        requireActiveArtist(artistUserId);
        OfficialFandom fandom = resolvePrimaryFandomForArtist(artistUserId);
        Optional<DmRoom> roomOpt = roomRepo.findByTypeAndArtist_UserId(DmRoomType.ARTIST_CHANNEL.name(), artistUserId);
        if (roomOpt.isEmpty()) {
            return List.of();
        }
        DmRoom room = roomOpt.get();
        List<DmMessage> nonBroadcasts = messageRepo.findNonBroadcastMessagesInRoom(
                room.getId(), PageRequest.of(0, 500)
        ).getContent();

        if (nonBroadcasts.isEmpty()) {
            return List.of();
        }

        final class ThreadAcc {
            final User fan;
            final DmMessage latest;
            final boolean latestFromFan;
            long count = 0L;

            ThreadAcc(User fan, DmMessage latest, boolean latestFromFan) {
                this.fan = fan;
                this.latest = latest;
                this.latestFromFan = latestFromFan;
            }
        }

        Map<Integer, ThreadAcc> grouped = new LinkedHashMap<>();
        for (DmMessage m : nonBroadcasts) {
            boolean senderIsArtist = m.getSender() != null && m.getSender().getId().equals(artistUserId);
            User fan = senderIsArtist ? m.getRecipient() : m.getSender();
            if (fan == null || fan.getId().equals(artistUserId)) {
                continue;
            }
            ThreadAcc acc = grouped.get(fan.getId());
            if (acc == null) {
                acc = new ThreadAcc(fan, m, !senderIsArtist);
                grouped.put(fan.getId(), acc);
            }
            acc.count += 1;
        }

        if (grouped.isEmpty()) {
            return List.of();
        }

        Map<Integer, String> fanNicknames = new HashMap<>();
        for (FandomMember fm : fandomMemberRepo.findByFandomIdInAndUserIdIn(List.of(fandom.getId()), grouped.keySet())) {
            if (fm.getUser() != null && fm.getNickname() != null && !fm.getNickname().isBlank()) {
                fanNicknames.put(fm.getUser().getId(), fm.getNickname());
            }
        }

        Set<Integer> blockedFanIds = new HashSet<>();
        for (DmSubscription sub : subscriptionRepo.findByArtist_UserId(artistUserId)) {
            if (sub.getUser() != null && DmSubscriptionStatus.BLOCKED.name().equalsIgnoreCase(sub.getStatus())) {
                blockedFanIds.add(sub.getUser().getId());
            }
        }

        List<DmArtistFanThreadResponse> result = new ArrayList<>(grouped.size());
        for (Map.Entry<Integer, ThreadAcc> entry : grouped.entrySet()) {
            Integer fanId = entry.getKey();
            ThreadAcc acc = entry.getValue();
            String nick = fanNicknames.getOrDefault(fanId, acc.fan.getName());
            DmMessage latest = acc.latest;
            String preview = latest.getContent();
            if ((preview == null || preview.isBlank()) && latest.getMediaUrl() != null) {
                preview = "[Photo]";
            }
            result.add(new DmArtistFanThreadResponse(
                    fanId,
                    nick,
                    acc.fan.getAvatar(),
                    blockedFanIds.contains(fanId),
                    acc.count,
                    preview,
                    latest.getCreatedAt(),
                    acc.latestFromFan
            ));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public PageResponse<DmMessageResponse> getArtistFanThreadMessages(
            Integer artistUserId,
            Integer fanUserId,
            Pageable pageable
    ) {
        ArtistProfile artist = requireActiveArtist(artistUserId);
        OfficialFandom fandom = resolvePrimaryFandomForArtist(artistUserId);
        User fan = requireActiveUser(fanUserId);
        Optional<DmRoom> roomOpt = roomRepo.findByTypeAndArtist_UserId(DmRoomType.ARTIST_CHANNEL.name(), artistUserId);
        if (roomOpt.isEmpty()) {
            return PageResponse.<DmMessageResponse>builder()
                    .items(List.of())
                    .page(pageable.getPageNumber())
                    .size(pageable.getPageSize())
                    .totalElements(0)
                    .totalPages(0)
                    .last(true)
                    .build();
        }
        DmRoom room = roomOpt.get();
        Pageable bounded = PageRequest.of(
                Math.max(0, pageable.getPageNumber()),
                Math.min(Math.max(1, pageable.getPageSize()), 50)
        );
        Page<DmMessage> page = messageRepo.findVisibleArtistChannelMessages(room.getId(), fanUserId, bounded);
        String fanNickname = resolveCommunityDisplayName(
                room.getFandom() != null ? room.getFandom() : fandom,
                fan
        );
        List<DmMessageResponse> chronological = new ArrayList<>(
                page.map(m -> toMessageResponse(m, artistUserId, room, fanNickname)).getContent()
        );
        Collections.reverse(chronological);

        return PageResponse.<DmMessageResponse>builder()
                .items(chronological)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    @Transactional(readOnly = true)
    public PageResponse<DmMessageResponse> listArtistFanReplies(Integer artistUserId, Pageable pageable) {
        ArtistProfile artist = requireActiveArtist(artistUserId);
        OfficialFandom fandom = resolvePrimaryFandomForArtist(artistUserId);
        Optional<DmRoom> roomOpt = roomRepo.findByTypeAndArtist_UserId(DmRoomType.ARTIST_CHANNEL.name(), artistUserId);
        if (roomOpt.isEmpty()) {
            return PageResponse.<DmMessageResponse>builder()
                    .items(List.of())
                    .page(pageable.getPageNumber())
                    .size(pageable.getPageSize())
                    .totalElements(0)
                    .totalPages(0)
                    .last(true)
                    .build();
        }
        DmRoom room = roomOpt.get();
        Pageable bounded = PageRequest.of(
                Math.max(0, pageable.getPageNumber()),
                Math.min(Math.max(1, pageable.getPageSize()), 50)
        );
        Page<DmMessage> page = messageRepo.findFanRepliesForArtist(room.getId(), artistUserId, bounded);

        Set<Integer> fanIds = new HashSet<>();
        for (DmMessage m : page.getContent()) {
            if (m.getSender() != null) {
                fanIds.add(m.getSender().getId());
            }
        }
        Map<Integer, String> fanNicknames = new HashMap<>();
        if (!fanIds.isEmpty()) {
            for (FandomMember fm : fandomMemberRepo.findByFandomIdInAndUserIdIn(List.of(fandom.getId()), fanIds)) {
                if (fm.getUser() != null && fm.getNickname() != null && !fm.getNickname().isBlank()) {
                    fanNicknames.put(fm.getUser().getId(), fm.getNickname());
                }
            }
        }

        Page<DmMessageResponse> mapped = page.map(m -> {
            String nick = m.getSender() != null ? fanNicknames.get(m.getSender().getId()) : null;
            return toMessageResponse(m, artistUserId, room, nick);
        });
        return PageResponse.from(mapped);
    }

    @Transactional
    public DmMessageResponse replyToFan(Integer artistUserId, Integer fanUserId, SendDmMessageRequest req) {
        ArtistProfile artist = requireActiveArtist(artistUserId);
        OfficialFandom fandom = resolvePrimaryFandomForArtist(artistUserId);
        DmRoom room = getOrCreateArtistChannelRoom(artist, fandom);
        DmSubscription sub = requireActiveSubscription(fanUserId, artistUserId);
        ValidatedPayload payload = validateMessagePayload(req);
        User fan = sub.getUser();

        LocalDateTime now = LocalDateTime.now();
        DmMessage saved = messageRepo.save(DmMessage.builder()
                .room(room)
                .sender(artist.getUser())
                .recipient(fan)
                .messageType(payload.type().name())
                .content(payload.content())
                .mediaUrl(payload.mediaUrl())
                .artistLiked(false)
                .createdAt(now)
                .build());

        room.setLastMessageAt(now);
        roomRepo.save(room);

        String fanNickname = resolveCommunityDisplayName(fandom, fan);
        DmMessageResponse fanDto = toMessageResponse(saved, fanUserId, room, fanNickname);

        pushDmEventSafely(fanUserId, "DM_MESSAGE", Map.of(
                "roomId", room.getId(),
                "message", fanDto,
                "totalUnreadCount", getTotalUnreadCount(fanUserId)
        ));
        if (!Boolean.TRUE.equals(sub.getIsMuted()) && notificationService != null) {
            String preview = fanDto.content() != null && !fanDto.content().isBlank() ? fanDto.content() : "Sent a photo";
            notificationService.notifyUser(
                    fanUserId,
                    artistUserId,
                    fandom.getId(),
                    NotificationType.DM_MESSAGE,
                    room.getId().intValue(),
                    "DM_ROOM",
                    artist.getStageName() + " replied to you in DM",
                    preview.length() > 100 ? preview.substring(0, 100) + "..." : preview
            );
        }

        return toMessageResponse(saved, artistUserId, room, fanNickname);
    }

    @Transactional
    public DmMessageResponse toggleLikeFanMessage(Integer artistUserId, Long messageId) {
        DmMessage msg = messageRepo.findWithDetailsById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("Message not found: " + messageId));
        DmRoom room = msg.getRoom();
        if (room == null || !DmRoomType.ARTIST_CHANNEL.name().equalsIgnoreCase(room.getType())
                || room.getArtist() == null || !room.getArtist().getUserId().equals(artistUserId)) {
            throw new ForbiddenException("Only the channel artist can like fan messages here");
        }
        if (msg.getSender() == null || msg.getSender().getId().equals(artistUserId)) {
            throw new BadRequestException("Cannot like your own broadcast message");
        }

        boolean nextLiked = !Boolean.TRUE.equals(msg.getArtistLiked());
        msg.setArtistLiked(nextLiked);
        DmMessage saved = messageRepo.save(msg);

        Integer fanId = saved.getSender().getId();
        String fanNickname = resolveCommunityDisplayName(room.getFandom(), saved.getSender());
        DmMessageResponse fanDto = toMessageResponse(saved, fanId, room, fanNickname);

        if (nextLiked) {
            pushDmEventSafely(fanId, "DM_LIKED", Map.of(
                    "roomId", room.getId(),
                    "messageId", saved.getId(),
                    "artistLiked", true,
                    "remainingFanMessages", computeRemainingFanMessages(room.getId(), fanId)
            ));
            if (notificationService != null) {
                notificationService.notifyUser(
                        fanId,
                        artistUserId,
                        room.getFandom() != null ? room.getFandom().getId() : null,
                        NotificationType.DM_LIKED,
                        room.getId().intValue(),
                        "DM_ROOM",
                        room.getArtist().getStageName() + " liked your DM",
                        "Your DM reply received a heart from " + room.getArtist().getStageName() + "."
                );
            }
        }
        return toMessageResponse(saved, artistUserId, room, fanNickname);
    }

    @Transactional
    public DmArtistItemResponse updateArtistSettings(Integer artistUserId, UpdateArtistDmSettingsRequest req) {
        ArtistProfile artist = requireActiveArtist(artistUserId);
        OfficialFandom fandom = resolvePrimaryFandomForArtist(artistUserId);
        DmRoom room = getOrCreateArtistChannelRoom(artist, fandom);

        if (req.statusText() != null) {
            String trimmed = req.statusText().trim();
            room.setStatusText(trimmed.isEmpty() ? null : trimmed);
        }
        if (req.allowFanReplies() != null) {
            room.setAllowFanReplies(req.allowFanReplies());
        }
        roomRepo.save(room);
        return getOrCreateArtistStudio(artistUserId);
    }

    @Transactional
    public void setSubscriberBlocked(Integer artistUserId, Integer fanUserId, boolean blocked) {
        requireActiveArtist(artistUserId);
        if (artistUserId.equals(fanUserId)) {
            throw new BadRequestException("Cannot block yourself");
        }
        DmSubscription sub = subscriptionRepo.findByUser_IdAndArtist_UserId(fanUserId, artistUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscriber not found for this channel"));
        sub.setStatus(blocked ? DmSubscriptionStatus.BLOCKED.name() : DmSubscriptionStatus.ACTIVE.name());
        subscriptionRepo.save(sub);
    }

    @Transactional(readOnly = true)
    public long getTotalUnreadCount(Integer userId) {
        if (userId == null) {
            return 0L;
        }
        long total = 0L;

        List<DmSubscription> subs = subscriptionRepo
                .findByUser_IdAndStatusIgnoreCaseOrderBySubscribedAtDesc(userId, DmSubscriptionStatus.ACTIVE.name());
        if (!subs.isEmpty()) {
            List<Integer> artistIds = subs.stream().map(s -> s.getArtist().getUserId()).toList();
            List<DmRoom> rooms = roomRepo.findByTypeAndArtist_UserIdIn(DmRoomType.ARTIST_CHANNEL.name(), artistIds);
            Map<Long, Long> readMap = loadReadStateMap(userId, rooms.stream().map(DmRoom::getId).toList());
            for (DmRoom r : rooms) {
                total += messageRepo.countUnreadArtistChannelMessages(r.getId(), userId, readMap.getOrDefault(r.getId(), 0L));
            }
        }

        List<DmRoom> directRooms = roomRepo.findDirectRoomsForUser(userId);
        if (!directRooms.isEmpty()) {
            Map<Long, Long> readMap = loadReadStateMap(userId, directRooms.stream().map(DmRoom::getId).toList());
            for (DmRoom dr : directRooms) {
                total += messageRepo.countUnreadDirectOrHostMessages(dr.getId(), userId, readMap.getOrDefault(dr.getId(), 0L));
            }
        }
        return total;
    }

    // ==================== HELPERS ====================

    private DmRoom getOrCreateArtistChannelRoom(ArtistProfile artist, OfficialFandom fandom) {
        return roomRepo.findByTypeAndArtist_UserId(DmRoomType.ARTIST_CHANNEL.name(), artist.getUserId())
                .orElseGet(() -> roomRepo.save(DmRoom.builder()
                        .type(DmRoomType.ARTIST_CHANNEL.name())
                        .artist(artist)
                        .fandom(fandom)
                        .allowFanReplies(true)
                        .statusText(DEFAULT_ARTIST_STATUS)
                        .build()));
    }

    private OfficialFandom resolvePrimaryFandomForArtist(Integer artistUserId) {
        return fandomMemberRepo.findArtistMembershipsByUserId(artistUserId).stream()
                .map(FandomMember::getFandom)
                .filter(f -> f != null && FandomStatus.ACTIVE.name().equalsIgnoreCase(f.getStatus()))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Artist is not currently assigned to an active community"));
    }

    private DmSubscription requireActiveSubscription(Integer userId, Integer artistUserId) {
        DmSubscription sub = subscriptionRepo.findByUser_IdAndArtist_UserId(userId, artistUserId)
                .orElseThrow(() -> new ForbiddenException("Please subscribe to this artist's DM channel first"));
        if (DmSubscriptionStatus.BLOCKED.name().equalsIgnoreCase(sub.getStatus())) {
            throw new ForbiddenException("Your access to this DM channel has been restricted");
        }
        if (!DmSubscriptionStatus.ACTIVE.name().equalsIgnoreCase(sub.getStatus())) {
            throw new ForbiddenException("Please subscribe to this artist's DM channel first");
        }
        return sub;
    }

    private DmRoom requireRoom(Long roomId) {
        return roomRepo.findWithDetailsById(roomId)
                .orElseThrow(() -> new ResourceNotFoundException("DM room not found: " + roomId));
    }

    private User requireActiveUser(Integer userId) {
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new ForbiddenException("Account is inactive");
        }
        return user;
    }

    private ArtistProfile requireActiveArtist(Integer artistUserId) {
        ArtistProfile ap = artistProfileRepo.findWithDetailsByUserId(artistUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Artist profile not found: " + artistUserId));
        if (ap.getUser() == null || !Boolean.TRUE.equals(ap.getUser().getIsActive())) {
            throw new ResourceNotFoundException("Artist is not active");
        }
        return ap;
    }

    private boolean isDirectParticipant(DmRoom room, Integer userId) {
        return DmRoomType.DIRECT.name().equalsIgnoreCase(room.getType())
                && ((room.getUserA() != null && room.getUserA().getId().equals(userId))
                || (room.getUserB() != null && room.getUserB().getId().equals(userId)));
    }

    private int computeRemainingFanMessages(Long roomId, Integer fanUserId) {
        List<DmMessage> recent = messageRepo.findVisibleArtistChannelMessages(
                roomId, fanUserId, PageRequest.of(0, 10)
        ).getContent();
        int consecutive = 0;
        for (DmMessage m : recent) {
            if (m.getSender() != null && m.getSender().getId().equals(fanUserId)
                    && !Boolean.TRUE.equals(m.getArtistLiked())) {
                consecutive++;
            } else {
                break;
            }
        }
        return Math.max(0, MAX_CONSECUTIVE_FAN_MESSAGES - consecutive);
    }

    private Map<Long, Long> loadReadStateMap(Integer userId, List<Long> roomIds) {
        if (userId == null || roomIds == null || roomIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> map = new HashMap<>();
        for (DmReadState rs : readStateRepo.findByUser_IdAndRoom_IdIn(userId, roomIds)) {
            if (rs.getRoom() != null && rs.getLastReadMessageId() != null) {
                map.put(rs.getRoom().getId(), rs.getLastReadMessageId());
            }
        }
        return map;
    }

    private DmRoomSummaryResponse buildArtistRoomSummaryForViewer(
            DmRoom room,
            User viewer,
            DmSubscription sub,
            String communityNickname,
            long unreadCount
    ) {
        ArtistProfile ap = room.getArtist();
        OfficialFandom fandom = room.getFandom();
        List<DmMessage> latestList = messageRepo.findVisibleArtistChannelMessages(
                room.getId(), viewer.getId(), PageRequest.of(0, 1)
        ).getContent();
        String lastPreview = null;
        if (!latestList.isEmpty()) {
            DmMessage latest = latestList.get(0);
            lastPreview = renderTemplate(latest.getContent(), communityNickname);
            if ((lastPreview == null || lastPreview.isBlank()) && latest.getMediaUrl() != null) {
                lastPreview = "[Photo]";
            }
        }

        int remaining = (ap != null && ap.getUserId().equals(viewer.getId()))
                ? 0
                : computeRemainingFanMessages(room.getId(), viewer.getId());

        return new DmRoomSummaryResponse(
                room.getId(),
                room.getType(),
                fandom != null ? fandom.getId() : null,
                fandom != null ? fandom.getName() : null,
                ap != null ? ap.getUserId() : null,
                ap != null ? ap.getStageName() : "Artist",
                ap != null ? resolveArtistAvatar(ap, ap.getUser()) : null,
                RoleName.ARTIST.name(),
                true,
                room.getStatusText() != null && !room.getStatusText().isBlank() ? room.getStatusText() : DEFAULT_ARTIST_STATUS,
                Boolean.TRUE.equals(room.getAllowFanReplies()),
                sub != null && Boolean.TRUE.equals(sub.getIsMuted()),
                communityNickname,
                lastPreview,
                room.getLastMessageAt(),
                unreadCount,
                remaining
        );
    }

    private DmRoomSummaryResponse buildDirectRoomSummary(DmRoom room, Integer viewerId, long unreadCount) {
        User partner = (room.getUserA() != null && room.getUserA().getId().equals(viewerId))
                ? room.getUserB()
                : room.getUserA();
        String partnerRole = (partner != null && partner.getRole() != null)
                ? partner.getRole().getName().toUpperCase(Locale.ROOT)
                : RoleName.FAN.name();
        boolean partnerVerified = RoleName.ARTIST.name().equals(partnerRole);

        List<DmMessage> latestList = messageRepo.findByRoom_IdAndDeletedAtIsNullOrderByIdDesc(
                room.getId(), PageRequest.of(0, 1)
        ).getContent();
        String lastPreview = null;
        if (!latestList.isEmpty()) {
            DmMessage latest = latestList.get(0);
            lastPreview = latest.getContent();
            if ((lastPreview == null || lastPreview.isBlank()) && latest.getMediaUrl() != null) {
                lastPreview = "[Photo]";
            }
        }

        return new DmRoomSummaryResponse(
                room.getId(),
                room.getType(),
                null,
                null,
                partner != null ? partner.getId() : null,
                partner != null ? partner.getName() : "Weverse User",
                partner != null ? partner.getAvatar() : null,
                partnerRole,
                partnerVerified,
                null,
                true,
                false,
                null,
                lastPreview,
                room.getLastMessageAt(),
                unreadCount,
                0
        );
    }

    private DmMessageResponse toMessageResponse(DmMessage m, Integer viewerId, DmRoom room, String fanNickname) {
        User sender = m.getSender();
        boolean isBroadcast = DmRoomType.ARTIST_CHANNEL.name().equalsIgnoreCase(room.getType()) && m.getRecipient() == null;
        String senderRole = (sender != null && sender.getRole() != null)
                ? sender.getRole().getName().toUpperCase(Locale.ROOT)
                : RoleName.FAN.name();
        boolean senderIsArtist = RoleName.ARTIST.name().equals(senderRole);

        String displayName;
        String displayAvatar;
        if (senderIsArtist && room.getArtist() != null && sender != null && sender.getId().equals(room.getArtist().getUserId())) {
            displayName = room.getArtist().getStageName();
            displayAvatar = resolveArtistAvatar(room.getArtist(), sender);
        } else {
            displayName = (!senderIsArtist && fanNickname != null && !fanNickname.isBlank())
                    ? fanNickname
                    : (sender != null ? sender.getName() : "Weverse User");
            displayAvatar = sender != null ? sender.getAvatar() : null;
        }

        boolean preserveTemplateForHost = isBroadcast
                && fanNickname == null
                && room.getArtist() != null
                && viewerId != null
                && viewerId.equals(room.getArtist().getUserId());
        String renderedContent = (isBroadcast && !preserveTemplateForHost)
                ? renderTemplate(m.getContent(), fanNickname)
                : m.getContent();

        return new DmMessageResponse(
                m.getId(),
                room.getId(),
                sender != null ? sender.getId() : null,
                displayName,
                displayAvatar,
                senderRole,
                senderIsArtist,
                m.getRecipient() != null ? m.getRecipient().getId() : null,
                isBroadcast,
                m.getMessageType(),
                renderedContent,
                m.getMediaUrl(),
                Boolean.TRUE.equals(m.getArtistLiked()),
                m.getCreatedAt(),
                sender != null && sender.getId().equals(viewerId)
        );
    }

    private String resolveCommunityDisplayName(OfficialFandom fandom, User user) {
        if (fandom == null || user == null) {
            return user != null ? user.getName() : "Friend";
        }
        return fandomMemberRepo.findByFandom_IdAndUser_Id(fandom.getId(), user.getId())
                .map(FandomMember::getNickname)
                .filter(n -> n != null && !n.isBlank())
                .orElse(user.getName());
    }

    private String resolveMemberDisplayName(User user, FandomMember member) {
        if (member != null && member.getNickname() != null && !member.getNickname().isBlank()) {
            return member.getNickname();
        }
        return user != null ? user.getName() : "Friend";
    }

    public static String renderTemplate(String raw, String nickname) {
        if (raw == null || raw.isEmpty()) {
            return raw;
        }
        String safeName = (nickname != null && !nickname.isBlank()) ? nickname.trim() : "friend";
        return NAME_TEMPLATE_PATTERN.matcher(raw).replaceAll(Matcher.quoteReplacement(safeName));
    }

    private String resolveArtistAvatar(ArtistProfile ap, User artistUser) {
        if (ap.getAvatar() != null && !ap.getAvatar().isBlank()) {
            return ap.getAvatar();
        }
        return artistUser != null ? artistUser.getAvatar() : null;
    }

    private record ValidatedPayload(DmMessageType type, String content, String mediaUrl) {
    }

    private ValidatedPayload validateMessagePayload(SendDmMessageRequest req) {
        String content = req != null && req.content() != null ? req.content().trim() : null;
        String mediaUrl = req != null && req.mediaUrl() != null ? req.mediaUrl().trim() : null;
        if (content != null && content.isEmpty()) {
            content = null;
        }
        if (mediaUrl != null && mediaUrl.isEmpty()) {
            mediaUrl = null;
        }
        if (content == null && mediaUrl == null) {
            throw new BadRequestException("Message must contain text or an image");
        }
        DmMessageType type = (mediaUrl != null && content == null) ? DmMessageType.IMAGE : DmMessageType.TEXT;
        return new ValidatedPayload(type, content, mediaUrl);
    }

    private void pushDmEventSafely(Integer userId, String eventName, Object payload) {
        if (!realtimeHub.hasActiveSubscribers(userId)) {
            return;
        }
        try {
            realtimeHub.pushEvent(userId, eventName, payload);
        } catch (Exception ignored) {
        }
    }
}
