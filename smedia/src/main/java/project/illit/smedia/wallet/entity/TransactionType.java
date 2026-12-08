package project.illit.smedia.wallet.entity;

public enum TransactionType {
    TOPUP,
    ORDER_PAYMENT,
    ORDER_REFUND,
    FEATURE_PURCHASE;

    public boolean isCredit() {
        return this == TOPUP || this == ORDER_REFUND;
    }
}
