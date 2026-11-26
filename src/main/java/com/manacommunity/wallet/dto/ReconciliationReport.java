package com.manacommunity.wallet.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReconciliationReport {
    private String reportId;
    private LocalDateTime generatedAt;
    private int totalRecords;
    private int matchedCount;
    private int amountMismatchCount;
    private int statusMismatchCount;
    private int missingInternalCount;
    private int unmatchedGatewayCount;
    private BigDecimal totalGatewayAmount;
    private BigDecimal totalInternalAmount;
    private BigDecimal totalDiscrepancy;
    @Builder.Default
    private List<ReconciliationItem> items = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReconciliationItem {
        private String gatewayOrderId;
        private String gatewayPaymentId;
        private String transactionRef;
        private BigDecimal gatewayAmount;
        private BigDecimal internalAmount;
        private String gatewayStatus;
        private String internalStatus;
        private ReconciliationStatus status;
        private String discrepancyReason;
    }

    public enum ReconciliationStatus {
        MATCHED,
        AMOUNT_MISMATCH,
        STATUS_MISMATCH,
        MISSING_INTERNAL,
        UNMATCHED_GATEWAY
    }
}
