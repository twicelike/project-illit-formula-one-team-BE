package project.illit.smedia.livestream.entity;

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
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.user.entity.ArtistProfile;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "livestream",
        indexes = {
                @Index(name = "idx_livestream_fandom_status_created", columnList = "fandom_id, status, created_at"),
                @Index(name = "idx_livestream_artist_created", columnList = "artist_id, created_at"),
                @Index(name = "idx_livestream_status_started", columnList = "status, started_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Livestream {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "artist_id", referencedColumnName = "user_id")
    private ArtistProfile artist;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fandom_id")
    private OfficialFandom fandom;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "cover_image_id")
    private Integer coverImageId;

    @Column(name = "cover_image_url", length = 500)
    private String coverImageUrl;

    @Builder.Default
    @Column(length = 50)
    private String provider = LivestreamProvider.MP4.name();

    @Column(name = "provider_channel_id", length = 255)
    private String providerChannelId;

    @Column(name = "playback_url", length = 500)
    private String playbackUrl;

    @Builder.Default
    @Column(length = 50)
    private String status = LivestreamStatus.SCHEDULED.name();

    @Column(name = "scheduled_at")
    private LocalDateTime scheduledAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @Builder.Default
    @Column(name = "duration_seconds")
    private Integer durationSeconds = 0;

    @Builder.Default
    @Column(name = "peak_viewers")
    private Integer peakViewers = 0;

    @Builder.Default
    @Column(name = "total_views", nullable = false)
    private Integer totalViews = 0;

    @Builder.Default
    @Column(name = "total_hearts")
    private Integer totalHearts = 0;

    @Builder.Default
    @Column(length = 20)
    private String visibility = "PUBLIC";

    @Builder.Default
    @Column(name = "chat_enabled")
    private Boolean chatEnabled = true;

    @Builder.Default
    @Column(name = "is_featured")
    private Boolean isFeatured = false;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void initDefaults() {
        if (this.provider == null || this.provider.isBlank()) {
            this.provider = LivestreamProvider.MP4.name();
        }
        if (this.status == null || this.status.isBlank()) {
            this.status = LivestreamStatus.SCHEDULED.name();
        }
        if (this.durationSeconds == null) {
            this.durationSeconds = 0;
        }
        if (this.peakViewers == null) {
            this.peakViewers = 0;
        }
        if (this.totalViews == null) {
            this.totalViews = 0;
        }
        if (this.totalHearts == null) {
            this.totalHearts = 0;
        }
        if (this.visibility == null || this.visibility.isBlank()) {
            this.visibility = "PUBLIC";
        }
        if (this.chatEnabled == null) {
            this.chatEnabled = true;
        }
        if (this.isFeatured == null) {
            this.isFeatured = false;
        }
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.updatedAt == null) {
            this.updatedAt = LocalDateTime.now();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
