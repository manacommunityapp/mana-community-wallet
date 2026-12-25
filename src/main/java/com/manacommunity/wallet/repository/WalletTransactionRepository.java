package com.manacommunity.wallet.repository;

import com.manacommunity.wallet.enums.SourceModule;
import com.manacommunity.wallet.enums.TransactionStatus;
import com.manacommunity.wallet.model.WalletTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, Long> {

    Optional<WalletTransaction> findByTransactionRef(String transactionRef);

    Optional<WalletTransaction> findByReceiptNumber(String receiptNumber);

    Optional<WalletTransaction> findByGatewayOrderId(String gatewayOrderId);

    Page<WalletTransaction> findByCommunityIdOrderByCreatedAtDesc(Long communityId, Pageable pageable);

    Page<WalletTransaction> findByCommunityIdAndUserIdOrderByCreatedAtDesc(Long communityId, Long userId, Pageable pageable);

    Page<WalletTransaction> findByCommunityIdAndStatusOrderByCreatedAtDesc(Long communityId, TransactionStatus status, Pageable pageable);

    Page<WalletTransaction> findByCommunityIdAndSourceModuleOrderByCreatedAtDesc(Long communityId, SourceModule sourceModule, Pageable pageable);

    @Query("SELECT COALESCE(SUM(t.netAmount), 0) FROM WalletTransaction t WHERE t.communityId = :cid AND t.status = 'COMPLETED' AND t.sourceModule = :module")
    BigDecimal sumCompletedByModule(@Param("cid") Long communityId, @Param("module") SourceModule module);

    @Query("SELECT COALESCE(SUM(t.netAmount), 0) FROM WalletTransaction t WHERE t.communityId = :cid AND t.status IN :statuses")
    BigDecimal sumByCommunityAndStatuses(@Param("cid") Long communityId, @Param("statuses") List<TransactionStatus> statuses);

    @Query("SELECT COUNT(t) FROM WalletTransaction t WHERE t.communityId = :cid AND t.status = :status AND t.createdAt >= :from")
    Long countByCommunityAndStatusSince(@Param("cid") Long communityId, @Param("status") TransactionStatus status, @Param("from") LocalDateTime from);
}
