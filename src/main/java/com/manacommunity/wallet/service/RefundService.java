package com.manacommunity.wallet.service;

import com.manacommunity.wallet.dto.RefundRequest;
import com.manacommunity.wallet.dto.RefundResponse;
import com.manacommunity.wallet.enums.RefundStatus;
import com.manacommunity.wallet.enums.TransactionStatus;
import com.manacommunity.wallet.gateway.PaymentGatewayProvider;
import com.manacommunity.wallet.model.WalletRefund;
import com.manacommunity.wallet.model.WalletTransaction;
import com.manacommunity.wallet.repository.WalletRefundRepository;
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
import java.time.format.DateTimeFormatter;

@Slf4j
@Service
@RequiredArgsConstructor
public class RefundService {

    private final WalletRefundRepository refundRepository;
    private final WalletTransactionRepository transactionRepository;
    private final LedgerService ledgerService;
    private final AuditLogService auditLogService;
    private final ApplicationContext applicationContext;

    @Transactional
    public RefundResponse requestRefund(Long communityId, Long userId, RefundRequest request) {
        WalletTransaction original = transactionRepository.findById(request.getTransactionId())
                .orElseThrow(() -> new RuntimeException("Transaction not found: " + request.getTransactionId()));

        if (!original.getCommunityId().equals(communityId)) {
            throw new RuntimeException("Transaction does not belong to this community");
        }
        if (original.getStatus() != TransactionStatus.COMPLETED) {
            throw new RuntimeException("Only COMPLETED transactions can be refunded");
        }

        BigDecimal alreadyRefunded = original.getRefundedAmount() != null
                ? original.getRefundedAmount() : BigDecimal.ZERO;
        BigDecimal remaining = original.getNetAmount().subtract(alreadyRefunded);

        if (request.getAmount().compareTo(remaining) > 0) {
            throw new RuntimeException(
                    "Refund amount ₹" + request.getAmount() + " exceeds remaining refundable ₹" + remaining);
        }

        String refundRef = "MCWR-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + "-" + original.getId();

        WalletRefund refund = WalletRefund.builder()
                .refundRef(refundRef)
                .communityId(communityId)
                .originalTransactionId(original.getId())
                .requestedByUserId(userId)
                .amount(request.getAmount())
                .reason(request.getReason())
                .status(RefundStatus.REQUESTED)
                .build();

        refund = refundRepository.save(refund);
        auditLogService.log(communityId, userId, "REFUND_REQUESTED",
                "REFUND", refund.getId(),
                "txnId=" + original.getId() + " amount=" + request.getAmount());

        return toResponse(refund);
    }

    @Transactional
    public RefundResponse approveAndProcessRefund(Long communityId, Long adminUserId, Long refundId) {
        WalletRefund refund = refundRepository.findById(refundId)
                .orElseThrow(() -> new RuntimeException("Refund not found: " + refundId));

        if (!refund.getCommunityId().equals(communityId)) {
            throw new RuntimeException("Refund does not belong to this community");
        }
        if (refund.getStatus() != RefundStatus.REQUESTED) {
            throw new RuntimeException("Refund is not in REQUESTED state");
        }

        WalletTransaction original = transactionRepository.findById(refund.getOriginalTransactionId())
                .orElseThrow(() -> new RuntimeException("Original transaction not found"));

        refund.setStatus(RefundStatus.PROCESSING);
        refund.setApprovedByUserId(adminUserId);
        refundRepository.save(refund);

        try {
            PaymentGatewayProvider gateway =
                    (PaymentGatewayProvider) applicationContext.getBean(original.getGatewayProvider().name());
            String gatewayRefundId = gateway.initiateRefund(
                    original.getGatewayPaymentId(),
                    refund.getAmount(),
                    refund.getReason()
            );

            refund.setGatewayRefundId(gatewayRefundId);
            refund.setStatus(RefundStatus.COMPLETED);
            refund.setProcessedAt(LocalDateTime.now());
            refundRepository.save(refund);

            // Update original transaction refunded amount and status
            BigDecimal newRefunded = original.getRefundedAmount().add(refund.getAmount());
            original.setRefundedAmount(newRefunded);
            if (newRefunded.compareTo(original.getNetAmount()) >= 0) {
                original.setStatus(TransactionStatus.REFUNDED);
            } else {
                original.setStatus(TransactionStatus.PARTIALLY_REFUNDED);
            }
            transactionRepository.save(original);

            // Post reversal ledger journal
            ledgerService.postRefundJournal(original, refund.getAmount());

            auditLogService.log(communityId, adminUserId, "REFUND_COMPLETED",
                    "REFUND", refund.getId(), "gatewayRefundId=" + gatewayRefundId);

        } catch (Exception e) {
            log.error("Refund processing failed for refundId {}: {}", refundId, e.getMessage());
            refund.setStatus(RefundStatus.FAILED);
            refund.setFailureReason(e.getMessage());
            refundRepository.save(refund);
        }

        return toResponse(refund);
    }

    @Transactional
    public RefundResponse rejectRefund(Long communityId, Long adminUserId, Long refundId, String reason) {
        WalletRefund refund = refundRepository.findById(refundId)
                .orElseThrow(() -> new RuntimeException("Refund not found: " + refundId));

        if (!refund.getCommunityId().equals(communityId)) {
            throw new RuntimeException("Refund does not belong to this community");
        }

        refund.setStatus(RefundStatus.REJECTED);
        refund.setFailureReason(reason);
        refund.setApprovedByUserId(adminUserId);
        refundRepository.save(refund);

        auditLogService.log(communityId, adminUserId, "REFUND_REJECTED",
                "REFUND", refund.getId(), "reason=" + reason);

        return toResponse(refund);
    }

    public Page<RefundResponse> getCommunityRefunds(Long communityId, Pageable pageable) {
        return refundRepository.findByCommunityIdOrderByRequestedAtDesc(communityId, pageable)
                .map(this::toResponse);
    }

    public Page<RefundResponse> getRefundsByStatus(Long communityId, RefundStatus status, Pageable pageable) {
        return refundRepository.findByCommunityIdAndStatusOrderByRequestedAtDesc(communityId, status, pageable)
                .map(this::toResponse);
    }

    private RefundResponse toResponse(WalletRefund r) {
        return RefundResponse.builder()
                .id(r.getId())
                .refundRef(r.getRefundRef())
                .originalTransactionId(r.getOriginalTransactionId())
                .amount(r.getAmount())
                .reason(r.getReason())
                .status(r.getStatus())
                .gatewayRefundId(r.getGatewayRefundId())
                .failureReason(r.getFailureReason())
                .requestedAt(r.getRequestedAt())
                .processedAt(r.getProcessedAt())
                .build();
    }
}
