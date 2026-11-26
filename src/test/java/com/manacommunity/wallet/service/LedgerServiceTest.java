package com.manacommunity.wallet.service;

import com.manacommunity.wallet.enums.AccountType;
import com.manacommunity.wallet.enums.EntryType;
import com.manacommunity.wallet.enums.SourceModule;
import com.manacommunity.wallet.model.LedgerEntry;
import com.manacommunity.wallet.model.LedgerJournal;
import com.manacommunity.wallet.model.WalletAccount;
import com.manacommunity.wallet.model.WalletTransaction;
import com.manacommunity.wallet.repository.LedgerJournalRepository;
import com.manacommunity.wallet.repository.WalletAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LedgerServiceTest {

    @Mock
    private LedgerJournalRepository journalRepository;

    @Mock
    private WalletAccountRepository accountRepository;

    @InjectMocks
    private LedgerService ledgerService;

    private WalletTransaction testTransaction;

    @BeforeEach
    void setUp() {
        testTransaction = WalletTransaction.builder()
                .id(1L)
                .transactionRef("TXN-TEST-12345")
                .communityId(100L)
                .userId(50L)
                .netAmount(new BigDecimal("250.00"))
                .sourceModule(SourceModule.MARKETPLACE)
                .description("Marketplace order payment")
                .build();
    }

    @Test
    @DisplayName("Balanced journal posting succeeds and persists matching debit/credit")
    void postPaymentJournal_balanced_succeeds() {
        when(journalRepository.save(any(LedgerJournal.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(accountRepository.findByCommunityIdAndAccountType(100L, AccountType.MARKETPLACE_FUND))
                .thenReturn(Optional.of(WalletAccount.builder()
                        .communityId(100L)
                        .accountType(AccountType.MARKETPLACE_FUND)
                        .balance(BigDecimal.ZERO)
                        .build()));

        LedgerJournal journal = ledgerService.postPaymentJournal(testTransaction);

        assertThat(journal).isNotNull();
        assertThat(journal.getTotalDebit()).isEqualByComparingTo("250.00");
        assertThat(journal.getTotalCredit()).isEqualByComparingTo("250.00");
        assertThat(journal.getIsBalanced()).isTrue();
        assertThat(journal.getEntries()).hasSize(2);

        verify(journalRepository).save(any(LedgerJournal.class));
        verify(accountRepository).save(any(WalletAccount.class));
    }

    @Test
    @DisplayName("Unbalanced entries throw IllegalStateException and reject posting")
    void validateBalance_unbalancedEntries_throwsException() {
        List<LedgerEntry> unbalancedEntries = List.of(
                LedgerEntry.builder()
                        .entryType(EntryType.DEBIT)
                        .amount(new BigDecimal("100.00"))
                        .build(),
                LedgerEntry.builder()
                        .entryType(EntryType.CREDIT)
                        .amount(new BigDecimal("80.00"))
                        .build()
        );

        assertThatThrownBy(() -> ledgerService.validateBalance(unbalancedEntries))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Double-entry ledger imbalance detected");
    }

    @Test
    @DisplayName("Balanced refund journal posting maintains zero-sum constraint")
    void postRefundJournal_balanced_succeeds() {
        when(journalRepository.save(any(LedgerJournal.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(accountRepository.findByCommunityIdAndAccountType(100L, AccountType.MARKETPLACE_FUND))
                .thenReturn(Optional.of(WalletAccount.builder()
                        .communityId(100L)
                        .accountType(AccountType.MARKETPLACE_FUND)
                        .balance(new BigDecimal("500.00"))
                        .build()));

        LedgerJournal journal = ledgerService.postRefundJournal(testTransaction, new BigDecimal("100.00"));

        assertThat(journal).isNotNull();
        assertThat(journal.getTotalDebit()).isEqualByComparingTo("100.00");
        assertThat(journal.getTotalCredit()).isEqualByComparingTo("100.00");
        assertThat(journal.getIsBalanced()).isTrue();

        verify(journalRepository).save(any(LedgerJournal.class));
    }
}
