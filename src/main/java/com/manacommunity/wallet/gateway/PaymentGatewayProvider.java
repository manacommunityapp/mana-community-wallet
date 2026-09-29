package com.manacommunity.wallet.gateway;

import com.manacommunity.wallet.model.WalletTransaction;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Abstraction over payment gateway providers (Razorpay, Cashfree, Manual UPI, Mock).
 * Implementations are selected at runtime by bean name matching the GatewayProvider enum.
 */
public interface PaymentGatewayProvider {

    /**
     * Create a payment order/intent at the gateway.
     * @param transaction the wallet transaction (ref, amount, currency)
     * @return map with gateway-specific keys (orderId, keyId, upiQrCodeBase64, etc.)
     */
    Map<String, String> createOrder(WalletTransaction transaction) throws Exception;

    /**
     * Verify the payment after gateway callback.
     * @param orderId   gateway order id
     * @param paymentId gateway payment id
     * @param signature gateway signature (HMAC for Razorpay) or UTR (Manual UPI)
     * @return true if verification passes
     */
    boolean verifyPayment(String orderId, String paymentId, String signature);

    /**
     * Fetch the gateway transaction fee charged for a completed payment.
     */
    BigDecimal fetchGatewayFee(String gatewayPaymentId);

    /**
     * Initiate a full or partial refund at the gateway.
     * @return gateway refund id
     */
    String initiateRefund(String gatewayPaymentId, BigDecimal amount, String reason) throws Exception;
}
