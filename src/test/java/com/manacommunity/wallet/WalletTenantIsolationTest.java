package com.manacommunity.wallet;

import com.manacommunity.common.exception.UnauthorizedActionException;
import com.manacommunity.common.model.Community;
import com.manacommunity.common.user.model.AppUser;
import com.manacommunity.common.user.security.UserPrincipal;
import com.manacommunity.wallet.controller.WalletTransactionController;
import com.manacommunity.wallet.model.WalletTransaction;
import com.manacommunity.wallet.repository.WalletTransactionRepository;
import com.manacommunity.wallet.service.AuditLogService;
import com.manacommunity.wallet.service.LedgerService;
import com.manacommunity.wallet.service.ReceiptGeneratorService;
import com.manacommunity.wallet.service.WalletTransactionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WalletTenantIsolationTest {

    @Mock WalletTransactionRepository txRepo;
    @Mock LedgerService ledgerService;
    @Mock ReceiptGeneratorService receiptGenerator;
    @Mock AuditLogService auditLogService;
    @Mock ApplicationContext applicationContext;

    private UserPrincipal principal(long userId, long communityId, String role) {
        Community c = Community.builder().id(communityId).name("C" + communityId).type("APARTMENT").active(true).build();
        AppUser u = AppUser.builder().id(userId).email("w" + userId + "@mana.test").role(role).community(c).build();
        return new UserPrincipal(userId, u.getEmail(), "pw",
                List.of(new SimpleGrantedAuthority("ROLE_" + role)), u);
    }

    @Test
    void transactionByIdRejectsNeighborAndCrossCommunityWhileAllowingOwnerAndAdmin() {
        WalletTransactionService svc = new WalletTransactionService(
                txRepo, ledgerService, receiptGenerator, auditLogService, applicationContext);
        WalletTransactionController ctrl = new WalletTransactionController(svc);

        WalletTransaction tx = WalletTransaction.builder()
                .id(50L)
                .communityId(1L)
                .userId(10L)
                .amount(BigDecimal.valueOf(500))
                .netAmount(BigDecimal.valueOf(500))
                .build();
        when(txRepo.findById(50L)).thenReturn(Optional.of(tx));

        UserPrincipal owner = principal(10L, 1L, "MEMBER");
        UserPrincipal neighbor = principal(11L, 1L, "MEMBER");
        UserPrincipal otherCommAdmin = principal(2L, 2L, "ADMIN");
        UserPrincipal sameCommAdmin = principal(1L, 1L, "ADMIN");

        assertThat(ctrl.getTransaction(owner, 50L).getBody().getId()).isEqualTo(50L);
        assertThat(ctrl.getTransaction(sameCommAdmin, 50L).getBody().getId()).isEqualTo(50L);

        assertThatThrownBy(() -> ctrl.getTransaction(neighbor, 50L))
                .isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> ctrl.getTransaction(otherCommAdmin, 50L))
                .isInstanceOf(UnauthorizedActionException.class);
    }
}
