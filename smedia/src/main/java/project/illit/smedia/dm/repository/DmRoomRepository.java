package project.illit.smedia.dm.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.dm.entity.DmRoom;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DmRoomRepository extends JpaRepository<DmRoom, Long> {

    @EntityGraph(attributePaths = {"artist", "artist.user", "fandom"})
    Optional<DmRoom> findByTypeAndArtist_UserId(String type, Integer artistUserId);

    @EntityGraph(attributePaths = {"artist", "artist.user", "fandom"})
    List<DmRoom> findByTypeAndArtist_UserIdIn(String type, Collection<Integer> artistUserIds);

    @EntityGraph(attributePaths = {"artist", "artist.user", "fandom", "userA", "userB"})
    Optional<DmRoom> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"userA", "userB"})
    @Query("""
            SELECT r FROM DmRoom r
            WHERE r.type = 'DIRECT'
              AND ((r.userA.id = :u1 AND r.userB.id = :u2)
                OR (r.userA.id = :u2 AND r.userB.id = :u1))
            """)
    Optional<DmRoom> findDirectRoomBetween(@Param("u1") Integer u1, @Param("u2") Integer u2);

    @EntityGraph(attributePaths = {"userA", "userB", "userA.role", "userB.role"})
    @Query("""
            SELECT r FROM DmRoom r
            WHERE r.type = 'DIRECT'
              AND (r.userA.id = :userId OR r.userB.id = :userId)
            ORDER BY COALESCE(r.lastMessageAt, r.createdAt) DESC
            """)
    List<DmRoom> findDirectRoomsForUser(@Param("userId") Integer userId);
}
