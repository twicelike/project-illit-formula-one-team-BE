package project.illit.smedia.notification.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.notification.entity.Notification;

import java.time.LocalDateTime;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long>, JpaSpecificationExecutor<Notification> {

    @Override
    @EntityGraph(attributePaths = {"actor", "actor.role", "fandom"})
    Page<Notification> findAll(Specification<Notification> spec, Pageable pageable);

    Optional<Notification> findByIdAndRecipient_Id(Long id, Integer recipientId);

    long countByRecipient_IdAndIsReadFalse(Integer recipientId);

    Optional<Notification> findFirstByRecipient_IdAndActor_IdAndTypeAndTargetIdAndTargetTypeAndCreatedAtAfterOrderByCreatedAtDesc(
            Integer recipientId,
            Integer actorId,
            String type,
            Integer targetId,
            String targetType,
            LocalDateTime after
    );

    @Modifying
    @Query("""
            UPDATE Notification n
            SET n.isRead = true, n.readAt = :readAt
            WHERE n.recipient.id = :recipientId AND n.isRead = false
            """)
    int markAllAsReadByRecipientId(@Param("recipientId") Integer recipientId, @Param("readAt") LocalDateTime readAt);

    @Modifying
    @Query("""
            DELETE FROM Notification n
            WHERE n.recipient.id = :recipientId AND n.isRead = true
            """)
    int deleteAllReadByRecipientId(@Param("recipientId") Integer recipientId);
}
