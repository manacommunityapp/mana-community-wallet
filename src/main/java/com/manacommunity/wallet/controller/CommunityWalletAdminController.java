package com.manacommunity.wallet.controller;

import com.manacommunity.wallet.dto.WalletDashboardResponse;
import com.manacommunity.wallet.enums.AccountType;
import com.manacommunity.wallet.enums.SourceModule;
import com.manacommunity.wallet.enums.TransactionStatus;
import com.manacommunity.wallet.model.WalletAccount;
import com.manacommunity.wallet.repository.WalletAccountRepository;
import com.manacommunity.wallet.repository.WalletTransactionRepository;
import com.manacommunity.common.user.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/wallet/admin")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
public class CommunityWalletAdminController {

    private final WalletTransactionRepository transactionRepository;
    private final WalletAccountRepository accountRepository;

    /**
     * GET /api/wallet/admin/dashboard
     * Financial dashboard for community admins — totals, module breakdown, account balances.
     */
    @GetMapping("/dashboard")
    public ResponseEntity<WalletDashboardResponse> getDashboard(
            @AuthenticationPrincipal UserPrincipal principal) {
        Long communityId = principal.getAppUser().getCommunity().getId();
        LocalDateTime thirtyDaysAgo = LocalDateTime.now().minusDays(30);

        // Collection by module
        Map<String, BigDecimal> byModule = new LinkedHashMap<>();
        for (SourceModule module : SourceModule.values()) {
            BigDecimal total = transactionRepository.sumCompletedByModule(communityId, module);
            if (total.compareTo(BigDecimal.ZERO) > 0) {
                byModule.put(module.name(), total);
            }
        }

        // Account balances
        Map<String, BigDecimal> balances = new LinkedHashMap<>();
        for (WalletAccount account : accountRepository.findByCommunityIdAndIsActiveTrue(communityId)) {
            balances.put(account.getAccountName() + " (" + account.getAccountType().name() + ")",
                    account.getBalance());
        }

        // Transaction counts
        long completed = transactionRepository.countByCommunityAndStatusSince(
                communityId, TransactionStatus.COMPLETED, thirtyDaysAgo);
        long pending = transactionRepository.countByCommunityAndStatusSince(
                communityId, TransactionStatus.PENDING, thirtyDaysAgo);
        long failed = transactionRepository.countByCommunityAndStatusSince(
                communityId, TransactionStatus.FAILED, thirtyDaysAgo);

        BigDecimal totalCollected = byModule.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalRefunded = transactionRepository.sumByCommunityAndStatuses(
                communityId, List.of(TransactionStatus.REFUNDED, TransactionStatus.PARTIALLY_REFUNDED));
        BigDecimal totalPending = transactionRepository.sumByCommunityAndStatuses(
                communityId, List.of(TransactionStatus.PENDING, TransactionStatus.PROCESSING));

        return ResponseEntity.ok(WalletDashboardResponse.builder()
                .totalCollected(totalCollected)
                .totalRefunded(totalRefunded)
                .totalPendingAmount(totalPending)
                .totalTransactions(completed + pending + failed)
                .completedTransactions(completed)
                .pendingTransactions(pending)
                .failedTransactions(failed)
                .collectionByModule(byModule)
                .accountBalances(balances)
                .build());
    }

    /**
     * POST /api/wallet/admin/accounts/seed
     * Seed the default ledger accounts for a community (one-time setup).
     */
    @PostMapping("/accounts/seed")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<String> seedAccounts(
            @AuthenticationPrincipal UserPrincipal principal) {
        Long communityId = principal.getAppUser().getCommunity().getId();
        int created = 0;
        for (AccountType type : AccountType.values()) {
            if (accountRepository.findByCommunityIdAndAccountType(communityId, type).isEmpty()) {
                WalletAccount account = WalletAccount.builder()
                        .communityId(communityId)
                        .accountType(type)
                        .accountName(type.name().replace("_", " "))
                        .balance(BigDecimal.ZERO)
                        .isActive(true)
                        .build();
                accountRepository.save(account);
                created++;
            }
        }
        return ResponseEntity.ok("Seeded " + created + " new ledger accounts for community " + communityId);
    }
}
