package project.illit.smedia.dm.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import project.illit.smedia.dm.entity.DmSubscription;

import java.util.List;
import java.util.Optional;

public interface DmSubscriptionRepository extends JpaRepository<DmSubscription, Long> {

    Optional<DmSubscription> findByUser_IdAndArtist_UserId(Integer userId, Integer artistUserId);

    @EntityGraph(attributePaths = {"artist", "artist.user", "fandom"})
    List<DmSubscription> findByUser_IdAndStatusIgnoreCaseOrderBySubscribedAtDesc(Integer userId, String status);

    @EntityGraph(attributePaths = {"artist", "artist.user", "fandom"})
    List<DmSubscription> findByUser_Id(Integer userId);

    @EntityGraph(attributePaths = {"user", "fandom"})
    List<DmSubscription> findByArtist_UserIdAndStatusIgnoreCase(Integer artistUserId, String status);

    @EntityGraph(attributePaths = {"user"})
    List<DmSubscription> findByArtist_UserId(Integer artistUserId);

    long countByArtist_UserIdAndStatusIgnoreCase(Integer artistUserId, String status);
}
