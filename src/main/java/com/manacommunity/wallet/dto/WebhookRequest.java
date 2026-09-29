package com.manacommunity.wallet.dto;

import lombok.Data;

@Data
public class WebhookRequest {
    private String event;
    private Object payload; // raw Razorpay webhook payload
}
