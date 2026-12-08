package project.illit.smedia.shop.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import project.illit.smedia.fandom.entity.OfficialFandom;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "product")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fandom_id")
    private OfficialFandom fandom;

    @Builder.Default
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "product_category",
            joinColumns = @JoinColumn(name = "product_id"),
            inverseJoinColumns = @JoinColumn(name = "category_id")
    )
    private Set<Category> categories = new LinkedHashSet<>();

    @Column(nullable = false, length = 255)
    private String name;

    @Column(nullable = false, unique = true, length = 255)
    private String slug;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "base_price", nullable = false)
    private Integer basePrice;

    @Column(name = "thumbnail_url", length = 500)
    private String thumbnailUrl;

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "gallery_urls", columnDefinition = "jsonb")
    private List<String> galleryUrls = new ArrayList<>();

    @Builder.Default
    @Column(name = "sale_type", length = 30)
    private String saleType = SaleType.STANDARD.name();

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "badges", columnDefinition = "jsonb")
    private List<String> badges = new ArrayList<>();

    @Builder.Default
    @Column(name = "max_per_order")
    private Integer maxPerOrder = 10;

    @Column(name = "preorder_release_at")
    private LocalDateTime preorderReleaseAt;

    @Builder.Default
    @Column(name = "is_published")
    private Boolean isPublished = false;

    @Builder.Default
    @Column(name = "avg_rating", precision = 3, scale = 2)
    private BigDecimal avgRating = BigDecimal.ZERO.setScale(2);

    @Builder.Default
    @Column(name = "review_count")
    private Integer reviewCount = 0;

    @Builder.Default
    @Column(name = "sold_count")
    private Integer soldCount = 0;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.categories == null) {
            this.categories = new LinkedHashSet<>();
        }
        if (this.galleryUrls == null) {
            this.galleryUrls = new ArrayList<>();
        }
        if (this.badges == null) {
            this.badges = new ArrayList<>();
        }
        if (this.saleType == null || this.saleType.isBlank()) {
            this.saleType = SaleType.STANDARD.name();
        }
        if (this.maxPerOrder == null || this.maxPerOrder <= 0) {
            this.maxPerOrder = 10;
        }
        if (this.isPublished == null) {
            this.isPublished = false;
        }
        if (this.avgRating == null) {
            this.avgRating = BigDecimal.ZERO.setScale(2);
        }
        if (this.reviewCount == null) {
            this.reviewCount = 0;
        }
        if (this.soldCount == null) {
            this.soldCount = 0;
        }
        if (this.createdAt == null) {
            this.createdAt = now;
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
