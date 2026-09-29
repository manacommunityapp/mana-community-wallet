package com.manacommunity.wallet.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "ledger_journals", schema = "manacommunity")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LedgerJournal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "journal_ref", nullable = false, unique = true, length = 64)
    private String journalRef;

    @Column(name = "community_id", nullable = false)
    private Long communityId;

    @Column(name = "transaction_id", nullable = false)
    private Long transactionId;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "total_debit", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalDebit;

    @Column(name = "total_credit", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalCredit;

    @Column(name = "is_balanced", nullable = false)
    @Builder.Default
    private Boolean isBalanced = false;

    @CreationTimestamp
    @Column(name = "posted_at", updatable = false)
    private LocalDateTime postedAt;

    @OneToMany(mappedBy = "journal", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private List<LedgerEntry> entries;
}
