package project.illit.smedia.shop.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.shop.entity.ProductSku;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductSkuRepository extends JpaRepository<ProductSku, Integer> {

    List<ProductSku> findByProduct_IdOrderByIdAsc(Integer productId);

    List<ProductSku> findByProduct_IdAndIsActiveTrueOrderByIdAsc(Integer productId);

    List<ProductSku> findByProduct_IdInAndIsActiveTrueOrderByIdAsc(Collection<Integer> productIds);

    Optional<ProductSku> findByCodeIgnoreCase(String code);

    @EntityGraph(attributePaths = {"product", "product.fandom"})
    Optional<ProductSku> findWithProductById(Integer id);

    @Modifying
    @Query("""
            UPDATE ProductSku s
            SET s.stock = s.stock - :qty,
                s.updatedAt = :now
            WHERE s.id = :skuId
              AND s.isActive = true
              AND s.stock >= :qty
            """)
    int decrementStockAtomic(
            @Param("skuId") Integer skuId,
            @Param("qty") int qty,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            UPDATE ProductSku s
            SET s.stock = COALESCE(s.stock, 0) + :qty,
                s.updatedAt = :now
            WHERE s.id = :skuId
            """)
    int incrementStockAtomic(
            @Param("skuId") Integer skuId,
            @Param("qty") int qty,
            @Param("now") LocalDateTime now
    );

    @EntityGraph(attributePaths = {"product"})
    @Query("""
            SELECT s FROM ProductSku s
            WHERE s.isActive = true
              AND s.product.deletedAt IS NULL
              AND COALESCE(s.stock, 0) <= :threshold
            ORDER BY s.stock ASC, s.id ASC
            """)
    List<ProductSku> findLowStockSkus(@Param("threshold") int threshold);
}
