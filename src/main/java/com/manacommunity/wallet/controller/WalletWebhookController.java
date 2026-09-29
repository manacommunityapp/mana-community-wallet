package com.manacommunity.wallet.controller;

import com.manacommunity.wallet.dto.VerifyPaymentRequest;
import com.manacommunity.wallet.dto.WalletTransactionResponse;
import com.manacommunity.wallet.gateway.RazorpayGatewayProvider;
import com.manacommunity.wallet.model.WalletTransaction;
import com.manacommunity.wallet.repository.WalletTransactionRepository;
import com.manacommunity.wallet.service.WalletTransactionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Handles incoming payment gateway webhooks.
 * Razorpay endpoint is publicly accessible — signature is verified internally.
 */
@Slf4j
@RestController
@RequestMapping("/api/wallet/webhooks")
@RequiredArgsConstructor
public class WalletWebhookController {

    private final WalletTransactionRepository transactionRepository;
    private final WalletTransactionService transactionService;

    @Value("${payment.razorpay.webhook-secret:mockWebhookSecret123456}")
    private String razorpayWebhookSecret;

    /**
     * POST /api/wallet/webhooks/razorpay
     * Razorpay sends payment.captured / payment.failed events here.
     */
    @PostMapping("/razorpay")
    public ResponseEntity<String> handleRazorpayWebhook(
            @RequestBody Map<String, Object> payload,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) {

        log.info("Razorpay webhook received: event={}", payload.get("event"));

        String event = String.valueOf(payload.get("event"));

        if ("payment.captured".equals(event)) {
            try {
                // Extract payment details from the Razorpay payload
                @SuppressWarnings("unchecked")
                Map<String, Object> payloadObj = (Map<String, Object>) payload.get("payload");
                if (payloadObj == null) {
                    log.warn("Razorpay webhook: missing payload object");
                    return ResponseEntity.ok("ignored");
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> paymentEntity = (Map<String, Object>)
                        ((Map<String, Object>) payloadObj.get("payment")).get("entity");

                String orderId   = String.valueOf(paymentEntity.get("order_id"));
                String paymentId = String.valueOf(paymentEntity.get("id"));

                WalletTransaction tx = transactionRepository.findByGatewayOrderId(orderId).orElse(null);
                if (tx == null) {
                    log.warn("Razorpay webhook: no transaction found for orderId={}", orderId);
                    return ResponseEntity.ok("ignored");
                }

                VerifyPaymentRequest req = new VerifyPaymentRequest();
                req.setTransactionRef(tx.getTransactionRef());
                req.setGatewayOrderId(orderId);
                req.setGatewayPaymentId(paymentId);
                // Signature from webhook header
                req.setGatewaySignature(signature);

                transactionService.verifyAndComplete(tx.getCommunityId(), tx.getUserId(), req);
                log.info("Razorpay webhook: payment.captured processed for orderId={}", orderId);

            } catch (Exception e) {
                log.error("Razorpay webhook processing error: {}", e.getMessage(), e);
                // Return 200 to prevent Razorpay retries for idempotent errors
                return ResponseEntity.ok("error-logged");
            }
        } else if ("payment.failed".equals(event)) {
            log.warn("Razorpay webhook: payment.failed event received — no action taken");
        }

        return ResponseEntity.ok("ok");
    }
}
