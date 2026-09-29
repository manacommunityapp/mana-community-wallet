package com.manacommunity.wallet.repository;

import com.manacommunity.wallet.enums.RefundStatus;
import com.manacommunity.wallet.model.WalletRefund;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface WalletRefundRepository extends JpaRepository<WalletRefund, Long> {

    Optional<WalletRefund> findByRefundRef(String refundRef);

    Page<WalletRefund> findByCommunityIdOrderByRequestedAtDesc(Long communityId, Pageable pageable);

    Page<WalletRefund> findByCommunityIdAndStatusOrderByRequestedAtDesc(Long communityId, RefundStatus status, Pageable pageable);

    Page<WalletRefund> findByOriginalTransactionId(Long transactionId, Pageable pageable);
}
