package project.illit.smedia.wallet.dto;

public record TopupResponse(
        WalletResponse wallet,
        TransactionResponse transaction
) {
}
