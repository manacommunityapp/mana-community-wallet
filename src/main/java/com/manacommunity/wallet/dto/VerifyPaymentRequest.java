package com.manacommunity.wallet.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class VerifyPaymentRequest {

    @NotBlank
    private String transactionRef;

    // For Razorpay
    private String gatewayOrderId;
    private String gatewayPaymentId;
    private String gatewaySignature;

    // For Manual UPI reconciliation (12-digit UTR number)
    private String utrNumber;
}
