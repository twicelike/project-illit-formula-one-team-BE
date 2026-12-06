package project.illit.smedia.dm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import project.illit.smedia.dm.entity.DmReadState;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DmReadStateRepository extends JpaRepository<DmReadState, Long> {

    Optional<DmReadState> findByRoom_IdAndUser_Id(Long roomId, Integer userId);

    List<DmReadState> findByUser_IdAndRoom_IdIn(Integer userId, Collection<Long> roomIds);
}
