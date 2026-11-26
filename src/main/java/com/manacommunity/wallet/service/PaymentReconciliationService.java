package com.manacommunity.wallet.service;

import com.manacommunity.wallet.dto.GatewaySettlementRecord;
import com.manacommunity.wallet.dto.ReconciliationReport;
import com.manacommunity.wallet.dto.ReconciliationReport.ReconciliationItem;
import com.manacommunity.wallet.dto.ReconciliationReport.ReconciliationStatus;
import com.manacommunity.wallet.enums.TransactionStatus;
import com.manacommunity.wallet.model.WalletTransaction;
import com.manacommunity.wallet.repository.WalletTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentReconciliationService {

    private final WalletTransactionRepository transactionRepository;

    /**
     * Performs reconciliation between external gateway settlement records and internal transactions.
     */
    @Transactional(readOnly = true)
    public ReconciliationReport reconcileSettlements(List<GatewaySettlementRecord> gatewayRecords) {
        String reportId = "REC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        log.info("[RECONCILIATION] Starting reconciliation batch {} with {} gateway records", reportId, gatewayRecords.size());

        List<ReconciliationItem> items = new ArrayList<>();
        int matched = 0;
        int amountMismatch = 0;
        int statusMismatch = 0;
        int missingInternal = 0;
        BigDecimal totalGatewayAmount = BigDecimal.ZERO;
        BigDecimal totalInternalAmount = BigDecimal.ZERO;

        for (GatewaySettlementRecord gw : gatewayRecords) {
            BigDecimal gwAmount = gw.getAmount() != null ? gw.getAmount() : BigDecimal.ZERO;
            totalGatewayAmount = totalGatewayAmount.add(gwAmount);

            Optional<WalletTransaction> txOpt = Optional.empty();
            if (gw.getGatewayOrderId() != null) {
                txOpt = transactionRepository.findByGatewayOrderId(gw.getGatewayOrderId());
            }

            if (txOpt.isEmpty()) {
                // Gateway has record, but internal system has none
                missingInternal++;
                items.add(ReconciliationItem.builder()
                        .gatewayOrderId(gw.getGatewayOrderId())
                        .gatewayPaymentId(gw.getGatewayPaymentId())
                        .gatewayAmount(gwAmount)
                        .internalAmount(BigDecimal.ZERO)
                        .gatewayStatus(gw.getStatus())
                        .internalStatus("NOT_FOUND")
                        .status(ReconciliationStatus.MISSING_INTERNAL)
                        .discrepancyReason("Captured on gateway but missing in internal database")
                        .build());
                continue;
            }

            WalletTransaction tx = txOpt.get();
            BigDecimal intAmount = tx.getAmount() != null ? tx.getAmount() : BigDecimal.ZERO;
            totalInternalAmount = totalInternalAmount.add(intAmount);

            boolean amountsMatch = gwAmount.compareTo(intAmount) == 0;
            boolean isGatewayCaptured = "captured".equalsIgnoreCase(gw.getStatus()) || "success".equalsIgnoreCase(gw.getStatus());
            boolean isInternalCompleted = tx.getStatus() == TransactionStatus.COMPLETED;

            if (amountsMatch && (isGatewayCaptured == isInternalCompleted)) {
                matched++;
                items.add(ReconciliationItem.builder()
                        .gatewayOrderId(gw.getGatewayOrderId())
                        .gatewayPaymentId(gw.getGatewayPaymentId())
                        .transactionRef(tx.getTransactionRef())
                        .gatewayAmount(gwAmount)
                        .internalAmount(intAmount)
                        .gatewayStatus(gw.getStatus())
                        .internalStatus(tx.getStatus().name())
                        .status(ReconciliationStatus.MATCHED)
                        .discrepancyReason(null)
                        .build());
            } else if (!amountsMatch) {
                amountMismatch++;
                items.add(ReconciliationItem.builder()
                        .gatewayOrderId(gw.getGatewayOrderId())
                        .gatewayPaymentId(gw.getGatewayPaymentId())
                        .transactionRef(tx.getTransactionRef())
                        .gatewayAmount(gwAmount)
                        .internalAmount(intAmount)
                        .gatewayStatus(gw.getStatus())
                        .internalStatus(tx.getStatus().name())
                        .status(ReconciliationStatus.AMOUNT_MISMATCH)
                        .discrepancyReason(String.format("Amount mismatch: Gateway %s != Internal %s", gwAmount, intAmount))
                        .build());
            } else {
                statusMismatch++;
                items.add(ReconciliationItem.builder()
                        .gatewayOrderId(gw.getGatewayOrderId())
                        .gatewayPaymentId(gw.getGatewayPaymentId())
                        .transactionRef(tx.getTransactionRef())
                        .gatewayAmount(gwAmount)
                        .internalAmount(intAmount)
                        .gatewayStatus(gw.getStatus())
                        .internalStatus(tx.getStatus().name())
                        .status(ReconciliationStatus.STATUS_MISMATCH)
                        .discrepancyReason(String.format("Status mismatch: Gateway %s vs Internal %s", gw.getStatus(), tx.getStatus()))
                        .build());
            }
        }

        BigDecimal discrepancy = totalGatewayAmount.subtract(totalInternalAmount).abs();

        return ReconciliationReport.builder()
                .reportId(reportId)
                .generatedAt(LocalDateTime.now())
                .totalRecords(gatewayRecords.size())
                .matchedCount(matched)
                .amountMismatchCount(amountMismatch)
                .statusMismatchCount(statusMismatch)
                .missingInternalCount(missingInternal)
                .unmatchedGatewayCount(0)
                .totalGatewayAmount(totalGatewayAmount)
                .totalInternalAmount(totalInternalAmount)
                .totalDiscrepancy(discrepancy)
                .items(items)
                .build();
    }
}
