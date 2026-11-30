package project.illit.smedia.event.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.event.entity.EventApplication;

import java.util.Optional;

public interface EventApplicationRepository extends JpaRepository<EventApplication, Integer> {

    @EntityGraph(attributePaths = {"event", "event.fandom", "user"})
    Optional<EventApplication> findByEvent_IdAndUser_Id(Integer eventId, Integer userId);

    boolean existsByEvent_IdAndUser_Id(Integer eventId, Integer userId);

    boolean existsByTicketCode(String ticketCode);

    @Query("""
            SELECT COUNT(a) FROM EventApplication a
            WHERE a.event.id = :eventId
              AND (a.status IS NULL OR UPPER(a.status) <> 'REJECTED')
            """)
    long countActiveByEventId(@Param("eventId") Integer eventId);

    @EntityGraph(attributePaths = {"event", "event.fandom", "user"})
    Page<EventApplication> findByUser_Id(Integer userId, Pageable pageable);

    @EntityGraph(attributePaths = {"event", "event.fandom", "user"})
    @Query("""
            SELECT a FROM EventApplication a
            WHERE (:filterByEvent = false OR a.event.id = :eventId)
              AND (:filterByStatus = false OR UPPER(a.status) = :status)
            """)
    Page<EventApplication> filterApplications(
            @Param("filterByEvent") boolean filterByEvent,
            @Param("eventId") int eventId,
            @Param("filterByStatus") boolean filterByStatus,
            @Param("status") String status,
            Pageable pageable
    );
}
