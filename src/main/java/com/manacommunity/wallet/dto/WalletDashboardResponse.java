package com.manacommunity.wallet.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

@Data
@Builder
public class WalletDashboardResponse {
    private BigDecimal totalCollected;
    private BigDecimal totalRefunded;
    private BigDecimal totalPendingAmount;
    private Long totalTransactions;
    private Long completedTransactions;
    private Long pendingTransactions;
    private Long failedTransactions;
    private Map<String, BigDecimal> collectionByModule; // module name -> total amount
    private Map<String, BigDecimal> accountBalances;    // account name -> balance
}
