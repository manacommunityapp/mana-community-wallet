package com.manacommunity.wallet.gateway;

import com.manacommunity.wallet.model.WalletTransaction;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Mock payment gateway for local development and integration testing.
 * All operations succeed by default. Never use in production.
 */
@Slf4j
@Component("MOCK")
public class MockGatewayProvider implements PaymentGatewayProvider {

    @Override
    public Map<String, String> createOrder(WalletTransaction transaction) {
        String mockOrderId = "mock_order_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        log.info("[MOCK] Created order {} for txn {}", mockOrderId, transaction.getTransactionRef());
        Map<String, String> result = new HashMap<>();
        result.put("gatewayOrderId", mockOrderId);
        result.put("razorpayKeyId", "rzp_test_mock");
        return result;
    }

    @Override
    public boolean verifyPayment(String orderId, String paymentId, String signature) {
        log.info("[MOCK] Verifying payment {} for order {}", paymentId, orderId);
        return true; // Always succeed in mock mode
    }

    @Override
    public BigDecimal fetchGatewayFee(String gatewayPaymentId) {
        return BigDecimal.ZERO;
    }

    @Override
    public String initiateRefund(String gatewayPaymentId, BigDecimal amount, String reason) {
        String mockRefundId = "mock_refund_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        log.info("[MOCK] Refund {} initiated for payment {} amount {}", mockRefundId, gatewayPaymentId, amount);
        return mockRefundId;
    }
}
