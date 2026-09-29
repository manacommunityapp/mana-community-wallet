package com.manacommunity.wallet.controller;

import com.manacommunity.wallet.dto.LedgerResponse;
import com.manacommunity.wallet.model.LedgerJournal;
import com.manacommunity.wallet.repository.LedgerJournalRepository;
import com.manacommunity.common.user.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/wallet/ledger")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
public class WalletLedgerController {

    private final LedgerJournalRepository journalRepository;

    /**
     * GET /api/wallet/ledger
     * Paginated ledger journal entries for the community.
     */
    @GetMapping
    public ResponseEntity<Page<LedgerResponse>> getLedger(
            @AuthenticationPrincipal UserPrincipal principal,
            @PageableDefault(size = 20) Pageable pageable) {
        Long communityId = principal.getAppUser().getCommunity().getId();
        return ResponseEntity.ok(
                journalRepository.findByCommunityIdOrderByPostedAtDesc(communityId, pageable)
                        .map(this::toResponse)
        );
    }

    /**
     * GET /api/wallet/ledger/{journalId}
     * Get a single journal entry with all its debit/credit lines.
     */
    @GetMapping("/{journalId}")
    public ResponseEntity<LedgerResponse> getJournal(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long journalId) {
        LedgerJournal journal = journalRepository.findById(journalId)
                .orElseThrow(() -> new RuntimeException("Journal not found: " + journalId));
        if (!journal.getCommunityId().equals(principal.getAppUser().getCommunity().getId())) {
            throw new RuntimeException("Journal does not belong to this community");
        }
        return ResponseEntity.ok(toResponse(journal));
    }

    private LedgerResponse toResponse(LedgerJournal j) {
        return LedgerResponse.builder()
                .journalId(j.getId())
                .journalRef(j.getJournalRef())
                .transactionId(j.getTransactionId())
                .description(j.getDescription())
                .totalDebit(j.getTotalDebit())
                .totalCredit(j.getTotalCredit())
                .isBalanced(j.getIsBalanced())
                .postedAt(j.getPostedAt())
                .entries(j.getEntries() == null ? null : j.getEntries().stream()
                        .map(e -> LedgerResponse.EntryDto.builder()
                                .accountType(e.getAccountType())
                                .entryType(e.getEntryType())
                                .amount(e.getAmount())
                                .description(e.getDescription())
                                .build())
                        .collect(Collectors.toList()))
                .build();
    }
}
