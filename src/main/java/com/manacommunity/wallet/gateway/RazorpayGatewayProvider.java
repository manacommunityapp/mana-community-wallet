package com.manacommunity.wallet.gateway;

import com.manacommunity.wallet.model.WalletTransaction;
import com.razorpay.Order;
import com.razorpay.Payment;
import com.razorpay.Refund;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component("RAZORPAY")
public class RazorpayGatewayProvider implements PaymentGatewayProvider {

    @Value("${payment.razorpay.key-id}")
    private String keyId;

    @Value("${payment.razorpay.key-secret}")
    private String keySecret;

    private RazorpayClient getClient() throws RazorpayException {
        return new RazorpayClient(keyId, keySecret);
    }

    @Override
    public Map<String, String> createOrder(WalletTransaction transaction) throws Exception {
        RazorpayClient client = getClient();
        JSONObject orderRequest = new JSONObject();
        // Razorpay expects amount in paise (smallest currency unit)
        long amountInPaise = transaction.getAmount()
                .multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
        orderRequest.put("amount", amountInPaise);
        orderRequest.put("currency", transaction.getCurrency());
        orderRequest.put("receipt", transaction.getTransactionRef());
        orderRequest.put("notes", new JSONObject().put("ref", transaction.getTransactionRef()));

        Order order = client.orders.create(orderRequest);
        log.info("Razorpay order created: {} for txn {}", order.get("id"), transaction.getTransactionRef());

        Map<String, String> result = new HashMap<>();
        result.put("gatewayOrderId", order.get("id").toString());
        result.put("razorpayKeyId", keyId);
        return result;
    }

    @Override
    public boolean verifyPayment(String orderId, String paymentId, String signature) {
        try {
            String payload = orderId + "|" + paymentId;
            return Utils.verifySignature(payload, signature, keySecret);
        } catch (Exception e) {
            log.error("Razorpay signature verification failed: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public BigDecimal fetchGatewayFee(String gatewayPaymentId) {
        try {
            RazorpayClient client = getClient();
            Payment payment = client.payments.fetch(gatewayPaymentId);
            Object feeObj = payment.get("fee");
            int feeInPaise = feeObj != null ? Integer.parseInt(feeObj.toString()) : 0;
            return BigDecimal.valueOf(feeInPaise).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        } catch (Exception e) {
            log.warn("Could not fetch gateway fee for payment {}: {}", gatewayPaymentId, e.getMessage());
            return BigDecimal.ZERO;
        }
    }

    @Override
    public String initiateRefund(String gatewayPaymentId, BigDecimal amount, String reason) throws Exception {
        RazorpayClient client = getClient();
        JSONObject refundRequest = new JSONObject();
        long amountInPaise = amount.multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP).longValue();
        refundRequest.put("amount", amountInPaise);
        refundRequest.put("notes", new JSONObject().put("reason", reason));

        Refund refund = client.payments.refund(gatewayPaymentId, refundRequest);
        log.info("Razorpay refund created: {}", refund.get("id").toString());
        return refund.get("id").toString();
    }
}
