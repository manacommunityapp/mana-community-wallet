package com.manacommunity.wallet.dto;

import com.manacommunity.wallet.enums.RefundStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class RefundResponse {
    private Long id;
    private String refundRef;
    private Long originalTransactionId;
    private BigDecimal amount;
    private String reason;
    private RefundStatus status;
    private String gatewayRefundId;
    private String failureReason;
    private LocalDateTime requestedAt;
    private LocalDateTime processedAt;
}
