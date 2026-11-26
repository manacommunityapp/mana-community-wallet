package com.manacommunity.wallet.service;

import com.manacommunity.wallet.model.WalletAuditLog;
import com.manacommunity.wallet.repository.WalletAuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service("walletAuditLogService")
@RequiredArgsConstructor
public class AuditLogService {

    private final WalletAuditLogRepository auditLogRepository;

    @Async
    public void log(Long communityId, Long userId, String action,
                    String entityType, Long entityId, String details) {
        try {
            WalletAuditLog entry = WalletAuditLog.builder()
                    .communityId(communityId)
                    .userId(userId)
                    .action(action)
                    .entityType(entityType)
                    .entityId(entityId)
                    .details(details)
                    .build();
            auditLogRepository.save(entry);
        } catch (Exception e) {
            log.error("Failed to write audit log action={} entity={}/{}: {}",
                    action, entityType, entityId, e.getMessage());
        }
    }
}
