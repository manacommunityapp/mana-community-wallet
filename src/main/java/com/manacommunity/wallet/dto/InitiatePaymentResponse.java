package com.manacommunity.wallet.dto;

import com.manacommunity.wallet.enums.GatewayProvider;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class InitiatePaymentResponse {
    private String transactionRef;
    private String gatewayOrderId;
    private BigDecimal amount;
    private String currency;
    private GatewayProvider gatewayProvider;
    private String razorpayKeyId;      // for Razorpay checkout
    private String upiQrCodeBase64;    // for Manual UPI QR
    private String upiDeepLink;        // for UPI deep link
    private String merchantVpa;
    private String message;
}
