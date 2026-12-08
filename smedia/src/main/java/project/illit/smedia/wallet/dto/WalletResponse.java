package project.illit.smedia.wallet.dto;

import project.illit.smedia.wallet.entity.Wallet;

import java.time.LocalDateTime;

public record WalletResponse(
        Integer id,
        Integer userId,
        Integer balance,
        int jellyRateCents,
        LocalDateTime updatedAt
) {
    public static WalletResponse from(Wallet wallet, int jellyRateCents) {
        return new WalletResponse(
                wallet.getId(),
                wallet.getUser() != null ? wallet.getUser().getId() : null,
                wallet.getBalance() != null ? wallet.getBalance() : 0,
                jellyRateCents,
                wallet.getUpdatedAt()
        );
    }
}
