package com.manacommunity.wallet.gateway;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.manacommunity.wallet.model.WalletTransaction;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Manual UPI gateway provider.
 * Generates a UPI deep link and QR code. Admin reconciles via 12-digit UTR.
 */
@Slf4j
@Component("MANUAL_UPI")
public class ManualUpiGatewayProvider implements PaymentGatewayProvider {

    @Value("${payment.upi.merchant-vpa}")
    private String merchantVpa;

    @Value("${payment.upi.merchant-name}")
    private String merchantName;

    @Override
    public Map<String, String> createOrder(WalletTransaction transaction) throws Exception {
        String desc = transaction.getDescription() != null
                ? transaction.getDescription() : "Community Payment";
        String tn = URLEncoder.encode(desc, StandardCharsets.UTF_8);
        String upiDeepLink = String.format(
                "upi://pay?pa=%s&pn=%s&am=%.2f&cu=INR&tn=%s&tr=%s",
                merchantVpa,
                URLEncoder.encode(merchantName, StandardCharsets.UTF_8),
                transaction.getAmount(),
                tn,
                transaction.getTransactionRef()
        );

        String qrBase64 = generateQrCode(upiDeepLink);

        Map<String, String> result = new HashMap<>();
        result.put("gatewayOrderId", "UPI-" + transaction.getTransactionRef());
        result.put("upiDeepLink", upiDeepLink);
        result.put("upiQrCodeBase64", qrBase64);
        result.put("merchantVpa", merchantVpa);
        return result;
    }

    @Override
    public boolean verifyPayment(String orderId, String paymentId, String utrNumber) {
        // Manual UPI: valid if UTR is exactly 12 digits
        return utrNumber != null && utrNumber.matches("\\d{12}");
    }

    @Override
    public BigDecimal fetchGatewayFee(String gatewayPaymentId) {
        return BigDecimal.ZERO; // Manual UPI has no platform gateway fee
    }

    @Override
    public String initiateRefund(String gatewayPaymentId, BigDecimal amount, String reason) {
        // Manual refund — admin initiates via bank transfer or UPI
        log.info("Manual UPI refund requested for payment {}, amount: {}, reason: {}",
                gatewayPaymentId, amount, reason);
        return "MANUAL-REFUND-" + System.currentTimeMillis();
    }

    private String generateQrCode(String content) throws Exception {
        QRCodeWriter qrCodeWriter = new QRCodeWriter();
        BitMatrix bitMatrix = qrCodeWriter.encode(content, BarcodeFormat.QR_CODE, 300, 300);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream);
        return Base64.getEncoder().encodeToString(outputStream.toByteArray());
    }
}
