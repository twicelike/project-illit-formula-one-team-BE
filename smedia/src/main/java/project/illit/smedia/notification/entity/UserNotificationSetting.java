package project.illit.smedia.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "user_notification_setting")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserNotificationSetting {

    @Id
    @Column(name = "user_id")
    private Integer userId;

    @Builder.Default
    @Column(name = "notify_social", nullable = false)
    private Boolean notifySocial = true;

    @Builder.Default
    @Column(name = "notify_artist_updates", nullable = false)
    private Boolean notifyArtistUpdates = true;

    @Builder.Default
    @Column(name = "notify_dm", nullable = false)
    private Boolean notifyDm = true;

    @Builder.Default
    @Column(name = "notify_shop_orders", nullable = false)
    private Boolean notifyShopOrders = true;

    @Builder.Default
    @Column(name = "notify_events", nullable = false)
    private Boolean notifyEvents = true;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        if (this.notifySocial == null) {
            this.notifySocial = true;
        }
        if (this.notifyArtistUpdates == null) {
            this.notifyArtistUpdates = true;
        }
        if (this.notifyDm == null) {
            this.notifyDm = true;
        }
        if (this.notifyShopOrders == null) {
            this.notifyShopOrders = true;
        }
        if (this.notifyEvents == null) {
            this.notifyEvents = true;
        }
        this.updatedAt = LocalDateTime.now();
    }
}
