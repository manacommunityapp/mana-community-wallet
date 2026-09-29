package com.manacommunity.wallet.controller;

import com.manacommunity.wallet.service.ReceiptGeneratorService;
import com.manacommunity.wallet.model.WalletTransaction;
import com.manacommunity.wallet.repository.WalletTransactionRepository;
import com.manacommunity.common.user.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/wallet/receipts")
@RequiredArgsConstructor
public class WalletReceiptController {

    private final WalletTransactionRepository transactionRepository;
    private final ReceiptGeneratorService receiptGenerator;

    /**
     * GET /api/wallet/receipts/{receiptNumber}
     * Download a text receipt by receipt number.
     */
    @GetMapping(value = "/{receiptNumber}", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> getReceipt(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String receiptNumber) {
        WalletTransaction tx = transactionRepository.findByReceiptNumber(receiptNumber)
                .orElseThrow(() -> new RuntimeException("Receipt not found: " + receiptNumber));

        // Allow the transaction owner OR admin to download the receipt
        boolean isOwner = tx.getUserId().equals(principal.getId());
        boolean isAdmin = principal.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")
                        || a.getAuthority().equals("ROLE_SUPER_ADMIN"));

        if (!isOwner && !isAdmin) {
            return ResponseEntity.status(403).body("Access denied");
        }
        if (!tx.getCommunityId().equals(principal.getAppUser().getCommunity().getId())) {
            return ResponseEntity.status(403).body("Access denied");
        }

        String receipt = receiptGenerator.buildReceiptSummary(tx);
        return ResponseEntity.ok()
                .header("Content-Disposition", "inline; filename=\"receipt-" + receiptNumber + ".txt\"")
                .body(receipt);
    }
}
