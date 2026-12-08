package project.illit.smedia.wallet.dto;

import project.illit.smedia.wallet.entity.TransactionType;
import project.illit.smedia.wallet.entity.WalletTransaction;

import java.time.LocalDateTime;

public record TransactionResponse(
        Integer id,
        String type,
        String status,
        Integer amount,
        int signedAmount,
        Integer balanceAfter,
        String gatewayName,
        String externalTransactionId,
        String referenceType,
        Long referenceId,
        String paymentContent,
        LocalDateTime createdAt
) {
    public static TransactionResponse from(WalletTransaction txn) {
        int rawAmount = txn.getAmount() != null ? txn.getAmount() : 0;
        boolean credit = false;
        if (txn.getType() != null) {
            try {
                credit = TransactionType.valueOf(txn.getType().toUpperCase()).isCredit();
            } catch (IllegalArgumentException ignored) {
                credit = false;
            }
        }
        return new TransactionResponse(
                txn.getId(),
                txn.getType(),
                txn.getStatus(),
                rawAmount,
                credit ? rawAmount : -rawAmount,
                txn.getBalanceAfter(),
                txn.getGatewayName(),
                txn.getExternalTransactionId(),
                txn.getReferenceType(),
                txn.getReferenceId(),
                txn.getPaymentContent(),
                txn.getCreatedAt()
        );
    }
}
