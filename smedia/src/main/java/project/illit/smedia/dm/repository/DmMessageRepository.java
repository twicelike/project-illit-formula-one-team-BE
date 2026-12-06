package project.illit.smedia.dm.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.dm.entity.DmMessage;

import java.util.Optional;

public interface DmMessageRepository extends JpaRepository<DmMessage, Long> {

    @EntityGraph(attributePaths = {"sender", "sender.role", "recipient"})
    Optional<DmMessage> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"sender", "sender.role", "recipient"})
    @Query("""
            SELECT m FROM DmMessage m
            WHERE m.room.id = :roomId
              AND m.deletedAt IS NULL
              AND (m.recipient IS NULL OR m.sender.id = :viewerId OR m.recipient.id = :viewerId)
            ORDER BY m.id DESC
            """)
    Page<DmMessage> findVisibleArtistChannelMessages(
            @Param("roomId") Long roomId,
            @Param("viewerId") Integer viewerId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"sender", "sender.role", "recipient"})
    Page<DmMessage> findByRoom_IdAndDeletedAtIsNullOrderByIdDesc(Long roomId, Pageable pageable);

    @EntityGraph(attributePaths = {"sender", "sender.role", "recipient"})
    @Query("""
            SELECT m FROM DmMessage m
            WHERE m.room.id = :roomId
              AND m.deletedAt IS NULL
              AND m.sender.id <> :artistUserId
            ORDER BY m.id DESC
            """)
    Page<DmMessage> findFanRepliesForArtist(
            @Param("roomId") Long roomId,
            @Param("artistUserId") Integer artistUserId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"sender", "sender.role", "recipient"})
    @Query("""
            SELECT m FROM DmMessage m
            WHERE m.room.id = :roomId
              AND m.deletedAt IS NULL
              AND m.sender.id = :artistUserId
            ORDER BY m.id DESC
            """)
    Page<DmMessage> findArtistSentMessages(
            @Param("roomId") Long roomId,
            @Param("artistUserId") Integer artistUserId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"sender", "sender.role", "recipient"})
    @Query("""
            SELECT m FROM DmMessage m
            WHERE m.room.id = :roomId
              AND m.deletedAt IS NULL
              AND m.sender.id = :artistUserId
              AND m.recipient IS NULL
            ORDER BY m.id DESC
            """)
    Page<DmMessage> findArtistBroadcasts(
            @Param("roomId") Long roomId,
            @Param("artistUserId") Integer artistUserId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"sender", "sender.role", "recipient"})
    @Query("""
            SELECT m FROM DmMessage m
            WHERE m.room.id = :roomId
              AND m.deletedAt IS NULL
              AND m.recipient IS NOT NULL
            ORDER BY m.id DESC
            """)
    Page<DmMessage> findNonBroadcastMessagesInRoom(
            @Param("roomId") Long roomId,
            Pageable pageable
    );

    @Query("""
            SELECT COUNT(m) FROM DmMessage m
            WHERE m.room.id = :roomId
              AND m.deletedAt IS NULL
              AND m.id > :lastReadId
              AND m.sender.id <> :viewerId
              AND (m.recipient IS NULL OR m.recipient.id = :viewerId)
            """)
    long countUnreadArtistChannelMessages(
            @Param("roomId") Long roomId,
            @Param("viewerId") Integer viewerId,
            @Param("lastReadId") Long lastReadId
    );

    @Query("""
            SELECT COUNT(m) FROM DmMessage m
            WHERE m.room.id = :roomId
              AND m.deletedAt IS NULL
              AND m.id > :lastReadId
              AND m.sender.id <> :viewerId
            """)
    long countUnreadDirectOrHostMessages(
            @Param("roomId") Long roomId,
            @Param("viewerId") Integer viewerId,
            @Param("lastReadId") Long lastReadId
    );
}
