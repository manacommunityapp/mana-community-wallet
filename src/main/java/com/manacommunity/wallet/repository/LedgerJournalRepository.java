package com.manacommunity.wallet.repository;

import com.manacommunity.wallet.model.LedgerJournal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LedgerJournalRepository extends JpaRepository<LedgerJournal, Long> {

    Optional<LedgerJournal> findByJournalRef(String journalRef);

    Optional<LedgerJournal> findByTransactionId(Long transactionId);

    Page<LedgerJournal> findByCommunityIdOrderByPostedAtDesc(Long communityId, Pageable pageable);
}
