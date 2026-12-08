package project.illit.smedia.wallet.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import project.illit.smedia.wallet.entity.WalletTransaction;

import java.util.Optional;

public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, Integer> {

    Optional<WalletTransaction> findByGatewayNameAndExternalTransactionId(
            String gatewayName,
            String externalTransactionId
    );

    Page<WalletTransaction> findByUser_IdOrderByCreatedAtDescIdDesc(Integer userId, Pageable pageable);

    Page<WalletTransaction> findByUser_IdAndTypeIgnoreCaseOrderByCreatedAtDescIdDesc(
            Integer userId,
            String type,
            Pageable pageable
    );
}
