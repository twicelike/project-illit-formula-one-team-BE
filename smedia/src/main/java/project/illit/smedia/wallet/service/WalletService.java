package project.illit.smedia.wallet.service;

import org.springframework.data.domain.Pageable;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.wallet.dto.JellyPackResponse;
import project.illit.smedia.wallet.dto.TopupRequest;
import project.illit.smedia.wallet.dto.TopupResponse;
import project.illit.smedia.wallet.dto.TransactionResponse;
import project.illit.smedia.wallet.dto.WalletResponse;
import project.illit.smedia.wallet.entity.WalletTransaction;

import java.util.List;

public interface WalletService {

    WalletResponse getMyWallet(Integer userId);

    List<JellyPackResponse> getOfficialPacks();

    TopupResponse topup(Integer userId, TopupRequest request, String headerIdempotencyKey);

    TopupResponse creditFromStripeTopup(
            Integer userId,
            String packId,
            String sessionId,
            String paymentIntentId
    );

    PageResponse<TransactionResponse> getMyTransactions(Integer userId, String type, Pageable pageable);

    WalletTransaction debitForOrder(Integer userId, int jellyAmount, Long orderId, String orderCode, String description);

    WalletTransaction creditRefund(Integer userId, int jellyAmount, Long orderId, String orderCode, String description);

    WalletTransaction debitForFeature(
            Integer userId,
            int jellyAmount,
            String referenceType,
            Long referenceId,
            String description
    );

    void creditDevSeedBalance(Integer userId, int jellyAmount, String externalTxnId, String description);

    int calculateRequiredJelly(int amountCents);
}
