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
import jakarta.persistence.Table;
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
        name = "dm_room",
        indexes = {
                @Index(name = "idx_dm_room_artist", columnList = "artist_id"),
                @Index(name = "idx_dm_room_last_msg", columnList = "last_message_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DmRoom {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Builder.Default
    @Column(nullable = false, length = 30)
    private String type = DmRoomType.ARTIST_CHANNEL.name();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fandom_id")
    private OfficialFandom fandom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "artist_id", referencedColumnName = "user_id")
    private ArtistProfile artist;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_a_id")
    private User userA;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_b_id")
    private User userB;

    @Builder.Default
    @Column(name = "allow_fan_replies", nullable = false)
    private Boolean allowFanReplies = true;

    @Column(name = "status_text", length = 160)
    private String statusText;

    @Column(name = "last_message_at")
    private LocalDateTime lastMessageAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.type == null || this.type.isBlank()) {
            this.type = DmRoomType.ARTIST_CHANNEL.name();
        }
        if (this.allowFanReplies == null) {
            this.allowFanReplies = true;
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
    }
}
