package com.manacommunity.wallet.controller;

import com.manacommunity.wallet.dto.InitiatePaymentRequest;
import com.manacommunity.wallet.dto.InitiatePaymentResponse;
import com.manacommunity.wallet.dto.VerifyPaymentRequest;
import com.manacommunity.wallet.dto.WalletTransactionResponse;
import com.manacommunity.wallet.service.WalletTransactionService;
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
@RequestMapping("/api/wallet/transactions")
@RequiredArgsConstructor
public class WalletTransactionController {

    private final WalletTransactionService transactionService;

    /**
     * POST /api/wallet/transactions/initiate
     * Step 1: Create a payment order and get gateway checkout details.
     */
    @PostMapping("/initiate")
    public ResponseEntity<InitiatePaymentResponse> initiatePayment(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody InitiatePaymentRequest request) {
        InitiatePaymentResponse response = transactionService.initiatePayment(
                principal.getAppUser().getCommunity().getId(),
                principal.getId(),
                request
        );
        return ResponseEntity.ok(response);
    }

    /**
     * POST /api/wallet/transactions/verify
     * Step 2: Verify gateway callback and complete the transaction.
     */
    @PostMapping("/verify")
    public ResponseEntity<WalletTransactionResponse> verifyPayment(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody VerifyPaymentRequest request) {
        WalletTransactionResponse response = transactionService.verifyAndComplete(
                principal.getAppUser().getCommunity().getId(),
                principal.getId(),
                request
        );
        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/wallet/transactions/my
     * Get current user's transaction history.
     */
    @GetMapping("/my")
    public ResponseEntity<Page<WalletTransactionResponse>> getMyTransactions(
            @AuthenticationPrincipal UserPrincipal principal,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(transactionService.getMyTransactions(
                principal.getAppUser().getCommunity().getId(),
                principal.getId(),
                pageable
        ));
    }

    /**
     * GET /api/wallet/transactions/{id}
     * Get a specific transaction by ID.
     */
    @GetMapping("/{id}")
    public ResponseEntity<WalletTransactionResponse> getTransaction(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        boolean isAdmin = principal.getAuthorities() != null && principal.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equalsIgnoreCase(a.getAuthority())
                        || "ROLE_SUPER_ADMIN".equalsIgnoreCase(a.getAuthority()));
        return ResponseEntity.ok(transactionService.getTransaction(
                principal.getAppUser().getCommunity().getId(), principal.getId(), isAdmin, id));
    }

    /**
     * GET /api/wallet/transactions/community
     * Get all community transactions — Admin only.
     */
    @GetMapping("/community")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<Page<WalletTransactionResponse>> getCommunityTransactions(
            @AuthenticationPrincipal UserPrincipal principal,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(transactionService.getCommunityTransactions(
                principal.getAppUser().getCommunity().getId(), pageable));
    }
}
