package project.illit.smedia.shop.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.shop.entity.Product;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Integer>, JpaSpecificationExecutor<Product> {

    @EntityGraph(attributePaths = {"fandom", "categories"})
    Optional<Product> findWithDetailsByIdAndDeletedAtIsNull(Integer id);

    @EntityGraph(attributePaths = {"fandom", "categories"})
    Optional<Product> findWithDetailsBySlugIgnoreCaseAndDeletedAtIsNull(String slug);

    Optional<Product> findBySlugIgnoreCase(String slug);

    boolean existsBySlugIgnoreCase(String slug);

    @Modifying
    @Query("""
            UPDATE Product p
            SET p.soldCount = COALESCE(p.soldCount, 0) + :qty,
                p.updatedAt = :now
            WHERE p.id = :productId
            """)
    int incrementSoldCountAtomic(
            @Param("productId") Integer productId,
            @Param("qty") int qty,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            UPDATE Product p
            SET p.soldCount = CASE WHEN COALESCE(p.soldCount, 0) >= :qty THEN p.soldCount - :qty ELSE 0 END,
                p.updatedAt = :now
            WHERE p.id = :productId
            """)
    int decrementSoldCountAtomic(
            @Param("productId") Integer productId,
            @Param("qty") int qty,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            UPDATE Product p
            SET p.avgRating = :avgRating,
                p.reviewCount = :reviewCount,
                p.updatedAt = :now
            WHERE p.id = :productId
            """)
    int updateRatingStats(
            @Param("productId") Integer productId,
            @Param("avgRating") BigDecimal avgRating,
            @Param("reviewCount") int reviewCount,
            @Param("now") LocalDateTime now
    );
}
