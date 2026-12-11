package project.illit.smedia.notification.service;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.notification.dto.NotificationResponse;
import project.illit.smedia.notification.dto.UnreadCountResponse;
import project.illit.smedia.notification.entity.Notification;
import project.illit.smedia.notification.entity.NotificationType;
import project.illit.smedia.notification.repository.NotificationRepository;
import project.illit.smedia.user.entity.ArtistProfile;
import project.illit.smedia.user.entity.RoleName;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.ArtistProfileRepository;
import project.illit.smedia.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Set<NotificationType> DEDUP_TYPES = Set.of(
            NotificationType.POST_REACTION,
            NotificationType.COMMENT_REACTION,
            NotificationType.NEW_FOLLOWER
    );
    private static final int DEDUP_WINDOW_MINUTES = 5;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final OfficialFandomRepository fandomRepository;
    private final FandomMemberRepository fandomMemberRepository;
    private final ArtistProfileRepository artistProfileRepository;
    private final NotificationRealtimeHub realtimeHub;
    private NotificationSettingsService notificationSettingsService;

    @Autowired(required = false)
    public void setNotificationSettingsService(NotificationSettingsService notificationSettingsService) {
        this.notificationSettingsService = notificationSettingsService;
    }

    @Transactional
    public void notifyUser(
            Integer recipientId,
            Integer actorId,
            Integer fandomId,
            NotificationType type,
            Integer targetId,
            String targetType,
            String title,
            String message
    ) {
        if (recipientId == null || type == null || message == null || message.isBlank()) {
            return;
        }
        if (actorId != null && recipientId.equals(actorId)) {
            return;
        }
        if (notificationSettingsService != null && !notificationSettingsService.isTypeEnabled(recipientId, type)) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        if (actorId != null && DEDUP_TYPES.contains(type)) {
            Optional<Notification> recent = notificationRepository
                    .findFirstByRecipient_IdAndActor_IdAndTypeAndTargetIdAndTargetTypeAndCreatedAtAfterOrderByCreatedAtDesc(
                            recipientId,
                            actorId,
                            type.name(),
                            targetId,
                            targetType,
                            now.minusMinutes(DEDUP_WINDOW_MINUTES)
                    );
            if (recent.isPresent()) {
                Notification existing = recent.get();
                existing.setTitle(truncateTitle(title));
                existing.setMessage(message);
                existing.setIsRead(false);
                existing.setReadAt(null);
                existing.setCreatedAt(now);
                Notification updated = notificationRepository.save(existing);
                pushSingleSafely(recipientId, updated);
                return;
            }
        }

        User recipient = userRepository.findById(recipientId).orElse(null);
        if (recipient == null) {
            return;
        }
        User actor = actorId != null ? userRepository.findById(actorId).orElse(null) : null;
        OfficialFandom fandom = fandomId != null ? fandomRepository.findById(fandomId).orElse(null) : null;

        Notification saved = notificationRepository.save(Notification.builder()
                .recipient(recipient)
                .actor(actor)
                .fandom(fandom)
                .type(type.name())
                .targetId(targetId)
                .targetType(targetType)
                .title(truncateTitle(title))
                .message(message)
                .isRead(false)
                .createdAt(now)
                .build());

        pushSingleSafely(recipientId, saved);
    }

    @Transactional
    public void notifyFandomMembers(
            Integer fandomId,
            Integer actorId,
            NotificationType type,
            Integer targetId,
            String targetType,
            String title,
            String message
    ) {
        if (fandomId == null || type == null || message == null || message.isBlank()) {
            return;
        }
        int excludeId = actorId != null ? actorId : -1;
        List<Integer> memberIds = fandomMemberRepository.findMemberUserIdsByFandomIdExcluding(fandomId, excludeId);
        if (memberIds == null || memberIds.isEmpty()) {
            return;
        }

        List<User> recipients = userRepository.findAllById(memberIds);
        if (recipients.isEmpty()) {
            return;
        }
        Set<Integer> allowedRecipientIds = notificationSettingsService != null
                ? notificationSettingsService.filterEnabledRecipients(memberIds, type)
                : null;

        User actor = actorId != null ? userRepository.findById(actorId).orElse(null) : null;
        OfficialFandom fandom = fandomRepository.findById(fandomId).orElse(null);
        LocalDateTime now = LocalDateTime.now();
        String safeTitle = truncateTitle(title);

        List<Notification> batch = new ArrayList<>(recipients.size());
        for (User recipient : recipients) {
            if (recipient.getId() == null || (actorId != null && recipient.getId().equals(actorId))) {
                continue;
            }
            if (!Boolean.TRUE.equals(recipient.getIsActive())) {
                continue;
            }
            if (allowedRecipientIds != null && !allowedRecipientIds.contains(recipient.getId())) {
                continue;
            }
            batch.add(Notification.builder()
                    .recipient(recipient)
                    .actor(actor)
                    .fandom(fandom)
                    .type(type.name())
                    .targetId(targetId)
                    .targetType(targetType)
                    .title(safeTitle)
                    .message(message)
                    .isRead(false)
                    .createdAt(now)
                    .build());
        }

        if (batch.isEmpty()) {
            return;
        }

        List<Notification> savedList = notificationRepository.saveAll(batch);
        ArtistProfile actorArtist = (actor != null && isArtist(actor))
                ? artistProfileRepository.findWithDetailsByUserId(actor.getId()).orElse(null)
                : null;

        for (Notification saved : savedList) {
            Integer recipientId = saved.getRecipient().getId();
            if (realtimeHub.hasActiveSubscribers(recipientId)) {
                try {
                    long unread = notificationRepository.countByRecipient_IdAndIsReadFalse(recipientId);
                    realtimeHub.pushNotification(recipientId, toResponse(saved, actorArtist), unread);
                } catch (Exception ignored) {
                }
            }
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getMyNotifications(
            Integer userId,
            Boolean unreadOnly,
            String typesParam,
            Pageable pageable
    ) {
        List<String> normalizedTypes = parseTypes(typesParam);

        Specification<Notification> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("recipient").get("id"), userId));
            if (Boolean.TRUE.equals(unreadOnly)) {
                predicates.add(cb.isFalse(root.get("isRead")));
            }
            if (!normalizedTypes.isEmpty()) {
                predicates.add(root.get("type").in(normalizedTypes));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Pageable sortedPageable = PageRequest.of(
                Math.max(0, pageable.getPageNumber()),
                Math.min(Math.max(1, pageable.getPageSize()), 50),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))
        );

        Page<Notification> page = notificationRepository.findAll(spec, sortedPageable);
        Map<Integer, ArtistProfile> artistProfiles = loadArtistProfiles(page.getContent());

        Page<NotificationResponse> mapped = page.map(n -> {
            ArtistProfile actorArtist = n.getActor() != null ? artistProfiles.get(n.getActor().getId()) : null;
            return toResponse(n, actorArtist);
        });
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(Integer userId) {
        return new UnreadCountResponse(notificationRepository.countByRecipient_IdAndIsReadFalse(userId));
    }

    @Transactional
    public NotificationResponse markAsRead(Integer userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndRecipient_Id(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        if (!Boolean.TRUE.equals(notification.getIsRead())) {
            notification.setIsRead(true);
            notification.setReadAt(LocalDateTime.now());
            notification = notificationRepository.save(notification);
        }
        long unread = notificationRepository.countByRecipient_IdAndIsReadFalse(userId);
        pushUnreadCountSafely(userId, unread);

        ArtistProfile actorArtist = (notification.getActor() != null && isArtist(notification.getActor()))
                ? artistProfileRepository.findWithDetailsByUserId(notification.getActor().getId()).orElse(null)
                : null;
        return toResponse(notification, actorArtist);
    }

    @Transactional
    public UnreadCountResponse markAllAsRead(Integer userId) {
        notificationRepository.markAllAsReadByRecipientId(userId, LocalDateTime.now());
        pushUnreadCountSafely(userId, 0L);
        return new UnreadCountResponse(0L);
    }

    @Transactional
    public void deleteNotification(Integer userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndRecipient_Id(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        notificationRepository.delete(notification);
        long unread = notificationRepository.countByRecipient_IdAndIsReadFalse(userId);
        pushUnreadCountSafely(userId, unread);
    }

    @Transactional
    public int clearReadNotifications(Integer userId) {
        return notificationRepository.deleteAllReadByRecipientId(userId);
    }

    private void pushSingleSafely(Integer recipientId, Notification saved) {
        if (!realtimeHub.hasActiveSubscribers(recipientId)) {
            return;
        }
        try {
            long unread = notificationRepository.countByRecipient_IdAndIsReadFalse(recipientId);
            ArtistProfile actorArtist = (saved.getActor() != null && isArtist(saved.getActor()))
                    ? artistProfileRepository.findWithDetailsByUserId(saved.getActor().getId()).orElse(null)
                    : null;
            realtimeHub.pushNotification(recipientId, toResponse(saved, actorArtist), unread);
        } catch (Exception ignored) {
        }
    }

    private void pushUnreadCountSafely(Integer userId, long unreadCount) {
        try {
            realtimeHub.pushUnreadCount(userId, unreadCount);
        } catch (Exception ignored) {
        }
    }

    private Map<Integer, ArtistProfile> loadArtistProfiles(List<Notification> notifications) {
        Set<Integer> artistIds = new HashSet<>();
        for (Notification n : notifications) {
            if (n.getActor() != null && isArtist(n.getActor())) {
                artistIds.add(n.getActor().getId());
            }
        }
        if (artistIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Integer, ArtistProfile> map = new HashMap<>();
        for (ArtistProfile profile : artistProfileRepository.findWithDetailsByUserIdInOrderByStageNameAsc(artistIds)) {
            map.put(profile.getUserId(), profile);
        }
        return map;
    }

    private NotificationResponse toResponse(Notification n, ArtistProfile actorArtist) {
        User actor = n.getActor();
        OfficialFandom fandom = n.getFandom();
        boolean actorIsArtist = actor != null && isArtist(actor);
        String actorName = actor == null
                ? "Weverse System"
                : (actorArtist != null && actorArtist.getStageName() != null && !actorArtist.getStageName().isBlank()
                ? actorArtist.getStageName()
                : actor.getName());
        String actorAvatar = actor == null
                ? null
                : (actorArtist != null && actorArtist.getAvatar() != null && !actorArtist.getAvatar().isBlank()
                ? actorArtist.getAvatar()
                : actor.getAvatar());

        return NotificationResponse.builder()
                .id(n.getId())
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getMessage())
                .targetId(n.getTargetId())
                .targetType(n.getTargetType())
                .isRead(Boolean.TRUE.equals(n.getIsRead()))
                .readAt(n.getReadAt())
                .createdAt(n.getCreatedAt())
                .actorId(actor != null ? actor.getId() : null)
                .actorName(actorName)
                .actorAvatar(actorAvatar)
                .actorRole(actor != null && actor.getRole() != null ? actor.getRole().getName() : null)
                .actorVerified(actorIsArtist)
                .fandomId(fandom != null ? fandom.getId() : null)
                .fandomName(fandom != null ? fandom.getName() : null)
                .build();
    }

    private boolean isArtist(User user) {
        return user.getRole() != null && RoleName.ARTIST.name().equalsIgnoreCase(user.getRole().getName());
    }

    private List<String> parseTypes(String typesParam) {
        if (typesParam == null || typesParam.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(typesParam.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> s.toUpperCase(Locale.ROOT))
                .toList();
    }

    private String truncateTitle(String title) {
        if (title == null) {
            return null;
        }
        String trimmed = title.trim();
        return trimmed.length() > 255 ? trimmed.substring(0, 255) : trimmed;
    }
}
