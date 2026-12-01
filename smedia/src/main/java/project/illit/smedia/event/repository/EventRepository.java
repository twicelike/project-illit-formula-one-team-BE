package project.illit.smedia.event.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.event.entity.Event;

import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Integer> {

    boolean existsByTitleIgnoreCase(String title);

    @EntityGraph(attributePaths = {"admin", "fandom"})
    Optional<Event> findWithDetailsById(Integer id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Event e WHERE e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") Integer id);

    @EntityGraph(attributePaths = {"admin", "fandom"})
    @Query("""
            SELECT e FROM Event e
            LEFT JOIN e.fandom f
            WHERE (:filterByFandom = false OR f.id = :fandomId OR (:includeGlobal = true AND f IS NULL))
              AND (:filterByType = false OR UPPER(e.type) = :type)
              AND (:filterByKeyword = false
                   OR LOWER(e.title) LIKE :keywordPattern
                   OR LOWER(COALESCE(e.description, '')) LIKE :keywordPattern)
            """)
    Page<Event> searchEvents(
            @Param("filterByFandom") boolean filterByFandom,
            @Param("fandomId") int fandomId,
            @Param("includeGlobal") boolean includeGlobal,
            @Param("filterByType") boolean filterByType,
            @Param("type") String type,
            @Param("filterByKeyword") boolean filterByKeyword,
            @Param("keywordPattern") String keywordPattern,
            Pageable pageable
    );
}
