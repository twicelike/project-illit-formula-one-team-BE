package project.illit.smedia.dm.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.user.entity.ArtistProfile;
import project.illit.smedia.user.entity.User;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "dm_subscription",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_dm_sub_user_artist",
                columnNames = {"user_id", "artist_id"}
        ),
        indexes = @Index(name = "idx_dm_sub_artist_status", columnList = "artist_id, status")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DmSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "artist_id", referencedColumnName = "user_id", nullable = false)
    private ArtistProfile artist;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fandom_id")
    private OfficialFandom fandom;

    @Builder.Default
    @Column(nullable = false, length = 30)
    private String status = DmSubscriptionStatus.ACTIVE.name();

    @Builder.Default
    @Column(name = "is_muted", nullable = false)
    private Boolean isMuted = false;

    @Column(name = "subscribed_at", nullable = false, updatable = false)
    private LocalDateTime subscribedAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.status == null || this.status.isBlank()) {
            this.status = DmSubscriptionStatus.ACTIVE.name();
        }
        if (this.isMuted == null) {
            this.isMuted = false;
        }
        if (this.subscribedAt == null) {
            this.subscribedAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
