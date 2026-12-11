package project.illit.smedia.notification.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import project.illit.smedia.notification.entity.UserNotificationSetting;

import java.util.Collection;
import java.util.List;

public interface UserNotificationSettingRepository extends JpaRepository<UserNotificationSetting, Integer> {

    List<UserNotificationSetting> findByUserIdIn(Collection<Integer> userIds);
}
