package project.illit.smedia.livestream.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.livestream.entity.LivestreamMessage;

import java.util.List;
import java.util.Optional;

public interface LivestreamMessageRepository extends JpaRepository<LivestreamMessage, Integer> {

    @EntityGraph(attributePaths = {"user", "user.role"})
    @Query("""
            SELECT m FROM LivestreamMessage m
            WHERE m.livestream.id = :liveId
            ORDER BY m.createdAt DESC, m.id DESC
            """)
    List<LivestreamMessage> findRecentByLivestreamId(
            @Param("liveId") Integer liveId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "user.role"})
    Optional<LivestreamMessage> findFirstByLivestream_IdAndIsPinnedTrueOrderByCreatedAtDescIdDesc(Integer liveId);

    @EntityGraph(attributePaths = {"user", "user.role"})
    Optional<LivestreamMessage> findFirstByLivestream_IdAndIsArtistTrueOrderByCreatedAtDescIdDesc(Integer liveId);

    long countByLivestream_Id(Integer liveId);

    @Modifying
    @Query("""
            UPDATE LivestreamMessage m
            SET m.isPinned = false
            WHERE m.livestream.id = :liveId AND m.isPinned = true
            """)
    int unpinAllInLivestream(@Param("liveId") Integer liveId);

    @Modifying
    @Query("DELETE FROM LivestreamMessage m WHERE m.livestream.id = :liveId")
    int deleteAllByLivestreamId(@Param("liveId") Integer liveId);

    @Query("SELECT COUNT(m) FROM LivestreamMessage m WHERE m.livestream.artist.userId = :artistUserId")
    long countByArtistUserId(@Param("artistUserId") Integer artistUserId);
}
