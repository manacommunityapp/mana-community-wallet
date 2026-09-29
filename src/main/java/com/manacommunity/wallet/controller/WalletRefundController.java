package com.manacommunity.wallet.controller;

import com.manacommunity.wallet.dto.RefundRequest;
import com.manacommunity.wallet.dto.RefundResponse;
import com.manacommunity.wallet.enums.RefundStatus;
import com.manacommunity.wallet.service.RefundService;
import com.manacommunity.common.user.security.UserPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/wallet/refunds")
@RequiredArgsConstructor
public class WalletRefundController {

    private final RefundService refundService;

    /**
     * POST /api/wallet/refunds/request
     * Resident requests a refund for a completed transaction.
     */
    @PostMapping("/request")
    public ResponseEntity<RefundResponse> requestRefund(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody RefundRequest request) {
        return ResponseEntity.ok(refundService.requestRefund(
                principal.getAppUser().getCommunity().getId(),
                principal.getId(),
                request
        ));
    }

    /**
     * POST /api/wallet/refunds/{refundId}/approve
     * Admin approves and processes a refund.
     */
    @PostMapping("/{refundId}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<RefundResponse> approveRefund(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long refundId) {
        return ResponseEntity.ok(refundService.approveAndProcessRefund(
                principal.getAppUser().getCommunity().getId(),
                principal.getId(),
                refundId
        ));
    }

    /**
     * POST /api/wallet/refunds/{refundId}/reject
     * Admin rejects a refund request.
     */
    @PostMapping("/{refundId}/reject")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<RefundResponse> rejectRefund(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long refundId,
            @RequestParam String reason) {
        return ResponseEntity.ok(refundService.rejectRefund(
                principal.getAppUser().getCommunity().getId(),
                principal.getId(),
                refundId,
                reason
        ));
    }

    /**
     * GET /api/wallet/refunds
     * Admin: list all community refunds.
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<Page<RefundResponse>> getCommunityRefunds(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) RefundStatus status,
            @PageableDefault(size = 20) Pageable pageable) {
        if (status != null) {
            return ResponseEntity.ok(refundService.getRefundsByStatus(
                    principal.getAppUser().getCommunity().getId(), status, pageable));
        }
        return ResponseEntity.ok(refundService.getCommunityRefunds(
                principal.getAppUser().getCommunity().getId(), pageable));
    }
}
