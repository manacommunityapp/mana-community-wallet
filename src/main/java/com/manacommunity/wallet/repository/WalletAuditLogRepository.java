package com.manacommunity.wallet.repository;

import com.manacommunity.wallet.model.WalletAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletAuditLogRepository extends JpaRepository<WalletAuditLog, Long> {

    Page<WalletAuditLog> findByCommunityIdOrderByOccurredAtDesc(Long communityId, Pageable pageable);

    Page<WalletAuditLog> findByCommunityIdAndEntityTypeAndEntityIdOrderByOccurredAtDesc(
            Long communityId, String entityType, Long entityId, Pageable pageable);
}
