package com.manacommunity.wallet.service;

import com.manacommunity.wallet.model.WalletTransaction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Generates unique, human-readable transaction refs and receipt numbers.
 * Format:
 *   Transaction ref : MCWT-YYYYMMDD-XXXXXX  (e.g. MCWT-20260925-000001)
 *   Receipt number  : MCW-YYYYMMDD-XXXXXX   (e.g. MCW-20260925-000001)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReceiptGeneratorService {

    private static final AtomicLong sequence = new AtomicLong(0);
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    public String generateTransactionRef() {
        String dateStr = LocalDate.now().format(DATE_FORMAT);
        long seq = sequence.incrementAndGet();
        return String.format("MCWT-%s-%06d", dateStr, seq);
    }

    public String generateReceiptNumber() {
        String dateStr = LocalDate.now().format(DATE_FORMAT);
        long seq = sequence.incrementAndGet();
        return String.format("MCW-%s-%06d", dateStr, seq);
    }

    public String buildReceiptSummary(WalletTransaction transaction) {
        return String.format("""
                ========================================
                        MANA COMMUNITY WALLET
                             PAYMENT RECEIPT
                ========================================
                Receipt No  : %s
                Txn Ref     : %s
                Date        : %s
                ----------------------------------------
                Description : %s
                Module      : %s
                ----------------------------------------
                Amount      : \u20b9%.2f
                Platform Fee: \u20b9%.2f
                Gateway Fee : \u20b9%.2f
                Tax         : \u20b9%.2f
                Net Paid    : \u20b9%.2f
                ----------------------------------------
                Payment Mode: %s
                Gateway     : %s
                Gateway Ref : %s
                ========================================
                         Thank you!
                ========================================
                """,
                transaction.getReceiptNumber(),
                transaction.getTransactionRef(),
                transaction.getCompletedAt() != null
                        ? transaction.getCompletedAt().toLocalDate() : "-",
                transaction.getDescription(),
                transaction.getSourceModule(),
                transaction.getAmount(),
                orZero(transaction.getPlatformFee()),
                orZero(transaction.getGatewayFee()),
                orZero(transaction.getTaxAmount()),
                transaction.getNetAmount(),
                transaction.getPaymentMode() != null ? transaction.getPaymentMode() : "-",
                transaction.getGatewayProvider(),
                transaction.getGatewayPaymentId() != null ? transaction.getGatewayPaymentId() : "-"
        );
    }

    private BigDecimal orZero(BigDecimal val) {
        return val != null ? val : BigDecimal.ZERO;
    }
}
