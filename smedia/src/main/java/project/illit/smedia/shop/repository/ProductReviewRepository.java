package project.illit.smedia.shop.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.shop.entity.ProductReview;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Long> {

    @EntityGraph(attributePaths = {"user", "orderItem"})
    Page<ProductReview> findByProduct_IdAndIsHiddenFalseOrderByCreatedAtDescIdDesc(
            Integer productId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "orderItem"})
    Page<ProductReview> findByProduct_IdAndRatingAndIsHiddenFalseOrderByCreatedAtDescIdDesc(
            Integer productId,
            Integer rating,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "product", "orderItem"})
    Page<ProductReview> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"user", "product", "orderItem"})
    Page<ProductReview> findByIsHiddenOrderByCreatedAtDescIdDesc(Boolean isHidden, Pageable pageable);

    boolean existsByOrderItem_Id(Long orderItemId);

    List<ProductReview> findByOrderItem_IdIn(Collection<Long> orderItemIds);

    Optional<ProductReview> findWithProductById(Long id);

    @Query("""
            SELECT COALESCE(AVG(r.rating), 0), COUNT(r)
            FROM ProductReview r
            WHERE r.product.id = :productId AND r.isHidden = false
            """)
    List<Object[]> computeVisibleRatingStats(@Param("productId") Integer productId);
}
