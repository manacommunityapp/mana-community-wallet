package com.manacommunity.wallet.repository;

import com.manacommunity.wallet.enums.AccountType;
import com.manacommunity.wallet.model.WalletAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WalletAccountRepository extends JpaRepository<WalletAccount, Long> {

    Optional<WalletAccount> findByCommunityIdAndAccountType(Long communityId, AccountType accountType);

    List<WalletAccount> findByCommunityIdAndIsActiveTrue(Long communityId);
}
