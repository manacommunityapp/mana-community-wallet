package com.manacommunity.wallet.dto;

import com.manacommunity.wallet.enums.AccountType;
import com.manacommunity.wallet.enums.EntryType;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class LedgerResponse {
    private Long journalId;
    private String journalRef;
    private Long transactionId;
    private String description;
    private BigDecimal totalDebit;
    private BigDecimal totalCredit;
    private Boolean isBalanced;
    private LocalDateTime postedAt;
    private List<EntryDto> entries;

    @Data
    @Builder
    public static class EntryDto {
        private AccountType accountType;
        private EntryType entryType;
        private BigDecimal amount;
        private String description;
    }
}
