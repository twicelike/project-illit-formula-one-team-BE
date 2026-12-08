package project.illit.smedia.shop.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import project.illit.smedia.shop.entity.VoucherUsage;

import java.util.Optional;

public interface VoucherUsageRepository extends JpaRepository<VoucherUsage, Long> {

    long countByVoucher_IdAndUser_Id(Integer voucherId, Integer userId);

    Optional<VoucherUsage> findByOrder_Id(Long orderId);
}
