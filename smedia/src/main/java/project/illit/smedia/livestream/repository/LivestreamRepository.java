package project.illit.smedia.livestream.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.livestream.entity.Livestream;

import java.util.List;
import java.util.Optional;

public interface LivestreamRepository extends JpaRepository<Livestream, Integer> {

    @EntityGraph(attributePaths = {"artist", "artist.user", "artist.company", "fandom"})
    Optional<Livestream> findWithDetailsById(Integer id);

    @EntityGraph(attributePaths = {"artist", "artist.user", "artist.company", "fandom"})
    List<Livestream> findAllByArtist_UserIdOrderByCreatedAtDesc(Integer artistUserId);

    @EntityGraph(attributePaths = {"artist", "artist.user", "artist.company", "fandom"})
    @Query("""
            SELECT l FROM Livestream l
            LEFT JOIN l.fandom f
            LEFT JOIN l.artist a
            WHERE (:filterByFandom = false OR f.id = :fandomId)
              AND (:filterByArtist = false OR a.userId = :artistId)
              AND (:filterByStatus = false OR UPPER(l.status) = :status)
              AND (:includeHidden = true OR UPPER(COALESCE(l.visibility, 'PUBLIC')) = 'PUBLIC')
              AND (:filterByVisibility = false OR UPPER(COALESCE(l.visibility, 'PUBLIC')) = :visibility)
              AND (:filterByKeyword = false
                   OR LOWER(l.title) LIKE :keywordPattern
                   OR LOWER(COALESCE(l.description, '')) LIKE :keywordPattern
                   OR LOWER(COALESCE(a.stageName, '')) LIKE :keywordPattern)
            ORDER BY CASE
                WHEN UPPER(l.status) = 'LIVE' THEN 0
                WHEN UPPER(l.status) = 'SCHEDULED' THEN 1
                ELSE 2
            END ASC,
            CASE WHEN COALESCE(l.isFeatured, false) = true THEN 0 ELSE 1 END ASC,
            COALESCE(l.startedAt, l.scheduledAt, l.createdAt) DESC,
            l.id DESC
            """)
    Page<Livestream> searchLivestreams(
            @Param("filterByFandom") boolean filterByFandom,
            @Param("fandomId") int fandomId,
            @Param("filterByArtist") boolean filterByArtist,
            @Param("artistId") int artistId,
            @Param("filterByStatus") boolean filterByStatus,
            @Param("status") String status,
            @Param("includeHidden") boolean includeHidden,
            @Param("filterByVisibility") boolean filterByVisibility,
            @Param("visibility") String visibility,
            @Param("filterByKeyword") boolean filterByKeyword,
            @Param("keywordPattern") String keywordPattern,
            Pageable pageable
    );

    @Modifying
    @Query("""
            UPDATE Livestream l
            SET l.isFeatured = false
            WHERE l.fandom.id = :fandomId
              AND l.id <> :excludeId
              AND COALESCE(l.isFeatured, false) = true
            """)
    int clearFeaturedInFandom(@Param("fandomId") Integer fandomId, @Param("excludeId") Integer excludeId);

    long countByFandom_IdAndStatusIgnoreCase(Integer fandomId, String status);

    @Modifying
    @Query("""
            UPDATE Livestream l
            SET l.totalHearts = COALESCE(l.totalHearts, 0) + :delta
            WHERE l.id = :liveId
            """)
    int addHearts(@Param("liveId") Integer liveId, @Param("delta") int delta);

    @Modifying
    @Query("""
            UPDATE Livestream l
            SET l.peakViewers = :activeViewers
            WHERE l.id = :liveId
              AND COALESCE(l.peakViewers, 0) < :activeViewers
            """)
    int updatePeakViewersIfHigher(@Param("liveId") Integer liveId, @Param("activeViewers") int activeViewers);

    @Modifying
    @Query("""
            UPDATE Livestream l
            SET l.totalViews = COALESCE(l.totalViews, 0) + 1
            WHERE l.id = :liveId
            """)
    int incrementTotalViews(@Param("liveId") Integer liveId);
}
