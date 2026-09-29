package com.manacommunity.wallet.dto;

import com.manacommunity.wallet.enums.*;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class WalletTransactionResponse {
    private Long id;
    private String transactionRef;
    private TransactionType type;
    private SourceModule sourceModule;
    private Long sourceEntityId;
    private String description;
    private BigDecimal amount;
    private BigDecimal platformFee;
    private BigDecimal gatewayFee;
    private BigDecimal taxAmount;
    private BigDecimal netAmount;
    private String currency;
    private TransactionStatus status;
    private GatewayProvider gatewayProvider;
    private String gatewayOrderId;
    private String gatewayPaymentId;
    private String paymentMode;
    private String receiptNumber;
    private BigDecimal refundedAmount;
    private String failureReason;
    private LocalDateTime createdAt;
    private LocalDateTime completedAt;
}
