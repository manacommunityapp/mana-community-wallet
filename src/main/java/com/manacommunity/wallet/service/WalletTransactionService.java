package com.manacommunity.wallet.service;

import com.manacommunity.wallet.dto.InitiatePaymentRequest;
import com.manacommunity.wallet.dto.InitiatePaymentResponse;
import com.manacommunity.wallet.dto.VerifyPaymentRequest;
import com.manacommunity.wallet.dto.WalletTransactionResponse;
import com.manacommunity.wallet.enums.GatewayProvider;
import com.manacommunity.wallet.enums.TransactionStatus;
import com.manacommunity.wallet.enums.TransactionType;
import com.manacommunity.wallet.gateway.PaymentGatewayProvider;
import com.manacommunity.wallet.model.WalletTransaction;
import com.manacommunity.wallet.repository.WalletTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class WalletTransactionService {

    private final WalletTransactionRepository transactionRepository;
    private final LedgerService ledgerService;
    private final ReceiptGeneratorService receiptGenerator;
    private final AuditLogService auditLogService;
    private final ApplicationContext applicationContext;

    /**
     * Step 1: Initiate a payment — create a gateway order and return checkout details.
     */
    @Transactional
    public InitiatePaymentResponse initiatePayment(Long communityId, Long userId,
                                                    InitiatePaymentRequest request) {
        // Calculate fees and net amount
        BigDecimal platformFee = orZero(request.getPlatformFee());
        BigDecimal taxAmount   = orZero(request.getTaxAmount());
        BigDecimal netAmount   = request.getAmount().subtract(platformFee).subtract(taxAmount);

        // Build the pending transaction record
        WalletTransaction transaction = WalletTransaction.builder()
                .transactionRef(receiptGenerator.generateTransactionRef())
                .communityId(communityId)
                .userId(userId)
                .type(TransactionType.PAYMENT)
                .sourceModule(request.getSourceModule())
                .sourceEntityId(request.getSourceEntityId())
                .description(request.getDescription())
                .amount(request.getAmount())
                .platformFee(platformFee)
                .taxAmount(taxAmount)
                .netAmount(netAmount)
                .status(TransactionStatus.PENDING)
                .gatewayProvider(request.getGatewayProvider())
                .notes(request.getNotes())
                .build();

        transaction = transactionRepository.save(transaction);

        // Create gateway order
        try {
            PaymentGatewayProvider gateway = resolveGateway(request.getGatewayProvider());
            Map<String, String> gatewayData = gateway.createOrder(transaction);

            transaction.setGatewayOrderId(gatewayData.get("gatewayOrderId"));
            transaction.setStatus(TransactionStatus.PROCESSING);
            transactionRepository.save(transaction);

            auditLogService.log(communityId, userId, "PAYMENT_INITIATED",
                    "TRANSACTION", transaction.getId(),
                    "ref=" + transaction.getTransactionRef() + " amount=" + request.getAmount());

            return InitiatePaymentResponse.builder()
                    .transactionRef(transaction.getTransactionRef())
                    .gatewayOrderId(gatewayData.get("gatewayOrderId"))
                    .amount(transaction.getAmount())
                    .currency(transaction.getCurrency())
                    .gatewayProvider(request.getGatewayProvider())
                    .razorpayKeyId(gatewayData.get("razorpayKeyId"))
                    .upiQrCodeBase64(gatewayData.get("upiQrCodeBase64"))
                    .upiDeepLink(gatewayData.get("upiDeepLink"))
                    .merchantVpa(gatewayData.get("merchantVpa"))
                    .message("Payment order created. Proceed to checkout.")
                    .build();

        } catch (Exception e) {
            log.error("Gateway order creation failed for txn {}: {}", transaction.getTransactionRef(), e.getMessage());
            transaction.setStatus(TransactionStatus.FAILED);
            transaction.setFailureReason("Gateway order creation failed: " + e.getMessage());
            transactionRepository.save(transaction);
            throw new RuntimeException("Payment initiation failed: " + e.getMessage(), e);
        }
    }

    /**
     * Step 2: Verify gateway callback and mark transaction COMPLETED.
     */
    @Transactional
    public WalletTransactionResponse verifyAndComplete(Long communityId, Long userId,
                                                        VerifyPaymentRequest request) {
        WalletTransaction transaction = transactionRepository
                .findByTransactionRef(request.getTransactionRef())
                .orElseThrow(() -> new RuntimeException("Transaction not found: " + request.getTransactionRef()));

        if (!transaction.getCommunityId().equals(communityId)) {
            throw new RuntimeException("Transaction does not belong to this community");
        }
        if (transaction.getStatus() == TransactionStatus.COMPLETED) {
            return toResponse(transaction); // idempotent
        }

        PaymentGatewayProvider gateway = resolveGateway(transaction.getGatewayProvider());
        String signature = request.getGatewaySignature() != null
                ? request.getGatewaySignature() : request.getUtrNumber();

        boolean verified = gateway.verifyPayment(
                request.getGatewayOrderId() != null ? request.getGatewayOrderId() : transaction.getGatewayOrderId(),
                request.getGatewayPaymentId(),
                signature
        );

        if (!verified) {
            transaction.setStatus(TransactionStatus.FAILED);
            transaction.setFailureReason("Gateway signature/UTR verification failed");
            transactionRepository.save(transaction);
            throw new RuntimeException("Payment verification failed — signature mismatch");
        }

        // Fetch actual gateway fee after successful payment
        BigDecimal gatewayFee = BigDecimal.ZERO;
        if (request.getGatewayPaymentId() != null) {
            gatewayFee = gateway.fetchGatewayFee(request.getGatewayPaymentId());
        }

        // Complete the transaction
        transaction.setGatewayPaymentId(request.getGatewayPaymentId());
        transaction.setGatewaySignature(signature);
        transaction.setUtrNumber(request.getUtrNumber());
        transaction.setGatewayFee(gatewayFee);
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(LocalDateTime.now());
        transaction.setReceiptNumber(receiptGenerator.generateReceiptNumber());
        transactionRepository.save(transaction);

        // Post double-entry ledger journal
        ledgerService.postPaymentJournal(transaction);

        auditLogService.log(communityId, userId, "PAYMENT_COMPLETED",
                "TRANSACTION", transaction.getId(),
                "receipt=" + transaction.getReceiptNumber());

        return toResponse(transaction);
    }

    public Page<WalletTransactionResponse> getMyTransactions(Long communityId, Long userId, Pageable pageable) {
        return transactionRepository
                .findByCommunityIdAndUserIdOrderByCreatedAtDesc(communityId, userId, pageable)
                .map(this::toResponse);
    }

    public Page<WalletTransactionResponse> getCommunityTransactions(Long communityId, Pageable pageable) {
        return transactionRepository
                .findByCommunityIdOrderByCreatedAtDesc(communityId, pageable)
                .map(this::toResponse);
    }

    public WalletTransactionResponse getTransaction(Long communityId, Long transactionId) {
        WalletTransaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new RuntimeException("Transaction not found: " + transactionId));
        if (!tx.getCommunityId().equals(communityId)) {
            throw new RuntimeException("Transaction does not belong to this community");
        }
        return toResponse(tx);
    }

    public WalletTransactionResponse getTransaction(Long communityId, Long callerUserId, boolean isAdmin, Long transactionId) {
        WalletTransaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new RuntimeException("Transaction not found: " + transactionId));
        if (!tx.getCommunityId().equals(communityId)) {
            throw new com.manacommunity.common.exception.UnauthorizedActionException("Transaction does not belong to this community");
        }
        if (!isAdmin && (tx.getUserId() == null || !tx.getUserId().equals(callerUserId))) {
            throw new com.manacommunity.common.exception.UnauthorizedActionException("Access denied: not the transaction owner");
        }
        return toResponse(tx);
    }

    private WalletTransactionResponse toResponse(WalletTransaction tx) {
        return WalletTransactionResponse.builder()
                .id(tx.getId())
                .transactionRef(tx.getTransactionRef())
                .type(tx.getType())
                .sourceModule(tx.getSourceModule())
                .sourceEntityId(tx.getSourceEntityId())
                .description(tx.getDescription())
                .amount(tx.getAmount())
                .platformFee(tx.getPlatformFee())
                .gatewayFee(tx.getGatewayFee())
                .taxAmount(tx.getTaxAmount())
                .netAmount(tx.getNetAmount())
                .currency(tx.getCurrency())
                .status(tx.getStatus())
                .gatewayProvider(tx.getGatewayProvider())
                .gatewayOrderId(tx.getGatewayOrderId())
                .gatewayPaymentId(tx.getGatewayPaymentId())
                .paymentMode(tx.getPaymentMode())
                .receiptNumber(tx.getReceiptNumber())
                .refundedAmount(tx.getRefundedAmount())
                .failureReason(tx.getFailureReason())
                .createdAt(tx.getCreatedAt())
                .completedAt(tx.getCompletedAt())
                .build();
    }

    private PaymentGatewayProvider resolveGateway(GatewayProvider provider) {
        return (PaymentGatewayProvider) applicationContext.getBean(provider.name());
    }

    private BigDecimal orZero(BigDecimal val) {
        return val != null ? val : BigDecimal.ZERO;
    }
}
