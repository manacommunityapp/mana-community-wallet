package com.manacommunity.wallet.enums;

public enum TransactionType {
    // Inflows
    PAYMENT,
    DONATION,
    // Outflows
    REFUND,
    VENDOR_PAYOUT,
    WITHDRAWAL,
    // Internal
    ADJUSTMENT,
    FEE
}
