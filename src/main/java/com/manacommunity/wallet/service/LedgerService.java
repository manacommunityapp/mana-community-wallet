package com.manacommunity.wallet.service;

import com.manacommunity.wallet.enums.AccountType;
import com.manacommunity.wallet.enums.EntryType;
import com.manacommunity.wallet.enums.SourceModule;
import com.manacommunity.wallet.model.LedgerEntry;
import com.manacommunity.wallet.model.LedgerJournal;
import com.manacommunity.wallet.model.WalletTransaction;
import com.manacommunity.wallet.repository.LedgerJournalRepository;
import com.manacommunity.wallet.repository.WalletAccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Double-entry ledger posting engine.
 * Every completed payment creates a balanced journal with DEBIT + CREDIT pairs.
 *
 * Payment:  DEBIT CLEARING  ↔  CREDIT <vertical fund>
 * Refund:   DEBIT <vertical fund>  ↔  CREDIT CLEARING
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LedgerService {

    private final LedgerJournalRepository journalRepository;
    private final WalletAccountRepository accountRepository;

    @Transactional
    public LedgerJournal postPaymentJournal(WalletTransaction transaction) {
        AccountType creditAccount = resolveVerticalAccount(transaction.getSourceModule());
        BigDecimal amount = transaction.getNetAmount();

        LedgerEntry debitEntry = LedgerEntry.builder()
                .communityId(transaction.getCommunityId())
                .accountType(AccountType.CLEARING)
                .entryType(EntryType.DEBIT)
                .amount(amount)
                .description("Payment received from user " + transaction.getUserId())
                .build();

        LedgerEntry creditEntry = LedgerEntry.builder()
                .communityId(transaction.getCommunityId())
                .accountType(creditAccount)
                .entryType(EntryType.CREDIT)
                .amount(amount)
                .description("Credited to " + creditAccount.name() + " — " + transaction.getTransactionRef())
                .build();

        LedgerJournal journal = LedgerJournal.builder()
                .journalRef("JNL-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .communityId(transaction.getCommunityId())
                .transactionId(transaction.getId())
                .description("Payment: " + transaction.getDescription())
                .totalDebit(amount)
                .totalCredit(amount)
                .isBalanced(true)
                .entries(List.of(debitEntry, creditEntry))
                .build();

        debitEntry.setJournal(journal);
        creditEntry.setJournal(journal);

        // Enforce double-entry zero-sum mathematical validation
        validateBalance(journal.getEntries());

        // Update in-memory account balance
        updateAccountBalance(transaction.getCommunityId(), creditAccount, amount, true);

        LedgerJournal saved = journalRepository.save(journal);
        log.info("Posted balanced journal {} for transaction {}", saved.getJournalRef(), transaction.getTransactionRef());
        return saved;
    }

    @Transactional
    public LedgerJournal postRefundJournal(WalletTransaction original, BigDecimal refundAmount) {
        AccountType debitAccount = resolveVerticalAccount(original.getSourceModule());

        LedgerEntry debitEntry = LedgerEntry.builder()
                .communityId(original.getCommunityId())
                .accountType(debitAccount)
                .entryType(EntryType.DEBIT)
                .amount(refundAmount)
                .description("Refund from " + debitAccount.name() + " — " + original.getTransactionRef())
                .build();

        LedgerEntry creditEntry = LedgerEntry.builder()
                .communityId(original.getCommunityId())
                .accountType(AccountType.CLEARING)
                .entryType(EntryType.CREDIT)
                .amount(refundAmount)
                .description("Refund returned to clearing for user " + original.getUserId())
                .build();

        LedgerJournal journal = LedgerJournal.builder()
                .journalRef("JNL-REF-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase())
                .communityId(original.getCommunityId())
                .transactionId(original.getId())
                .description("Refund for: " + original.getDescription())
                .totalDebit(refundAmount)
                .totalCredit(refundAmount)
                .isBalanced(true)
                .entries(List.of(debitEntry, creditEntry))
                .build();

        debitEntry.setJournal(journal);
        creditEntry.setJournal(journal);

        // Enforce double-entry zero-sum mathematical validation
        validateBalance(journal.getEntries());

        updateAccountBalance(original.getCommunityId(), debitAccount, refundAmount, false);

        LedgerJournal saved = journalRepository.save(journal);
        log.info("Posted balanced refund journal {} for transaction {}", saved.getJournalRef(), original.getTransactionRef());
        return saved;
    }

    /**
     * Enforces mathematical double-entry zero-sum constraint: Sum(Debits) == Sum(Credits).
     *
     * @param entries The journal entries to validate
     * @throws IllegalStateException if debits and credits do not balance
     */
    public void validateBalance(List<LedgerEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            throw new IllegalStateException("Ledger journal entries cannot be empty");
        }

        BigDecimal totalDebits = entries.stream()
                .filter(e -> e.getEntryType() == EntryType.DEBIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalCredits = entries.stream()
                .filter(e -> e.getEntryType() == EntryType.CREDIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalDebits.compareTo(totalCredits) != 0) {
            log.error("[LEDGER IMBALANCE] Double-entry constraint violation: Total Debits ({}) != Total Credits ({})",
                    totalDebits, totalCredits);
            throw new IllegalStateException(String.format(
                    "Double-entry ledger imbalance detected: Debits [%s] must equal Credits [%s]",
                    totalDebits, totalCredits));
        }
    }

    private void updateAccountBalance(Long communityId, AccountType accountType,
                                      BigDecimal amount, boolean isCredit) {
        accountRepository.findByCommunityIdAndAccountType(communityId, accountType)
                .ifPresent(account -> {
                    if (isCredit) {
                        account.setBalance(account.getBalance().add(amount));
                    } else {
                        account.setBalance(account.getBalance().subtract(amount));
                    }
                    accountRepository.save(account);
                });
    }

    private AccountType resolveVerticalAccount(SourceModule module) {
        return switch (module) {
            case SPORTS         -> AccountType.SPORTS_FUND;
            case EVENTS         -> AccountType.EVENTS_FUND;
            case FACILITY_BOOKING -> AccountType.FACILITY_FUND;
            case MARKETPLACE    -> AccountType.MARKETPLACE_FUND;
            case FOOD           -> AccountType.FOOD_FUND;
            case MAINTENANCE    -> AccountType.MAINTENANCE_FUND;
            case DONATION       -> AccountType.DONATION_FUND;
            default             -> AccountType.COMMUNITY_ESCROW;
        };
    }
}
