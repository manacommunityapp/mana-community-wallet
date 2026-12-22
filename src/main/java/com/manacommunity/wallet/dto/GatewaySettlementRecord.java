package com.manacommunity.wallet.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GatewaySettlementRecord {
    private String gatewayOrderId;
    private String gatewayPaymentId;
    private BigDecimal amount;
    private String status; // "captured", "failed", "refunded"
    private String currency;
    private LocalDateTime settledAt;
    private String utr;
}
