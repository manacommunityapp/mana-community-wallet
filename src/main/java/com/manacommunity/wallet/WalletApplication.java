package com.manacommunity.wallet;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication
@ComponentScan(basePackages = {
    "com.manacommunity.wallet",
    "com.manacommunity.common"
})
@EntityScan(basePackages = {
    "com.manacommunity.wallet.model",
    "com.manacommunity.common.model",
    "com.manacommunity.common.user.model"
})
@EnableJpaRepositories(basePackages = {
    "com.manacommunity.wallet.repository",
    "com.manacommunity.common.repository",
    "com.manacommunity.common.user.repository"
})
public class WalletApplication {

    public static void main(String[] args) {
        SpringApplication.run(WalletApplication.class, args);
    }
}
