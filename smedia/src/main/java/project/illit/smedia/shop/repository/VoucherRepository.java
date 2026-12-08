package project.illit.smedia.shop.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.illit.smedia.shop.entity.Voucher;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface VoucherRepository extends JpaRepository<Voucher, Integer> {

    @EntityGraph(attributePaths = {"fandom"})
    Optional<Voucher> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    @EntityGraph(attributePaths = {"fandom"})
    List<Voucher> findAllByOrderByIdDesc();

    @EntityGraph(attributePaths = {"fandom"})
    @Query("""
            SELECT v FROM Voucher v
            WHERE v.isActive = true
              AND (v.startAt IS NULL OR v.startAt <= :now)
              AND (v.endAt IS NULL OR v.endAt >= :now)
              AND (v.totalUsageLimit IS NULL OR COALESCE(v.usedCount, 0) < v.totalUsageLimit)
              AND (:fandomId IS NULL OR v.fandom IS NULL OR v.fandom.id = :fandomId)
            ORDER BY v.id DESC
            """)
    List<Voucher> findActivePublicVouchers(
            @Param("now") LocalDateTime now,
            @Param("fandomId") Integer fandomId
    );

    @Modifying
    @Query("""
            UPDATE Voucher v
            SET v.usedCount = COALESCE(v.usedCount, 0) + 1,
                v.updatedAt = :now
            WHERE v.id = :voucherId
              AND (v.totalUsageLimit IS NULL OR COALESCE(v.usedCount, 0) < v.totalUsageLimit)
            """)
    int incrementUsedCountAtomic(
            @Param("voucherId") Integer voucherId,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            UPDATE Voucher v
            SET v.usedCount = CASE WHEN COALESCE(v.usedCount, 0) > 0 THEN v.usedCount - 1 ELSE 0 END,
                v.updatedAt = :now
            WHERE v.id = :voucherId
            """)
    int decrementUsedCountAtomic(
            @Param("voucherId") Integer voucherId,
            @Param("now") LocalDateTime now
    );
}
