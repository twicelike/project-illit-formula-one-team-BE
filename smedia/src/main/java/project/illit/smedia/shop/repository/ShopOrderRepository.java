package project.illit.smedia.shop.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.shop.entity.ShopOrder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ShopOrderRepository extends JpaRepository<ShopOrder, Long>, JpaSpecificationExecutor<ShopOrder> {

    Optional<ShopOrder> findByIdempotencyKey(String idempotencyKey);

    @EntityGraph(attributePaths = {"user"})
    Optional<ShopOrder> findWithUserById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM ShopOrder o WHERE o.id = :id")
    Optional<ShopOrder> findByIdForUpdate(@Param("id") Long id);

    Page<ShopOrder> findByUser_IdOrderByCreatedAtDescIdDesc(Integer userId, Pageable pageable);

    Page<ShopOrder> findByUser_IdAndStatusIgnoreCaseOrderByCreatedAtDescIdDesc(
            Integer userId,
            String status,
            Pageable pageable
    );

    List<ShopOrder> findByStatusAndExpiresAtBefore(String status, LocalDateTime cutoff);

    List<ShopOrder> findByStatusAndDeliveredAtBefore(String status, LocalDateTime cutoff);

    @Query("SELECT o.status, COUNT(o) FROM ShopOrder o GROUP BY o.status")
    List<Object[]> countGroupedByStatus();

    @Query("""
            SELECT COALESCE(SUM(o.totalAmount), 0)
            FROM ShopOrder o
            WHERE o.status IN ('PAID', 'PACKING', 'SHIPPING', 'DELIVERED', 'COMPLETED')
               OR o.paymentStatus = 'PAID'
            """)
    Long sumPaidRevenueCents();
}
