package com.manacommunity.wallet.dto;

import com.manacommunity.wallet.enums.GatewayProvider;
import com.manacommunity.wallet.enums.SourceModule;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class InitiatePaymentRequest {

    @NotNull
    private SourceModule sourceModule;

    private Long sourceEntityId;

    @NotNull
    @DecimalMin(value = "1.00", message = "Amount must be at least ₹1")
    private BigDecimal amount;

    private BigDecimal platformFee;
    private BigDecimal taxAmount;

    private String description;

    @NotNull
    private GatewayProvider gatewayProvider;

    private String notes;
}
