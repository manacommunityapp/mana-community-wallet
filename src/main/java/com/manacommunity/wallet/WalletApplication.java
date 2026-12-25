package com.manacommunity.wallet;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import com.manacommunity.common.util.SecurityErrorWriter;

@SpringBootApplication
@ComponentScan(basePackages = {
    "com.manacommunity.wallet",
    "com.manacommunity.common.security",
    "com.manacommunity.common.outbox",
    "com.manacommunity.common.notification"
})
@EntityScan(basePackages = {
    "com.manacommunity.wallet.model",
    "com.manacommunity.common.model",
    "com.manacommunity.common.user.model",
    "com.manacommunity.common.outbox"
})
@EnableJpaRepositories(basePackages = {
    "com.manacommunity.wallet.repository",
    "com.manacommunity.common.repository",
    "com.manacommunity.common.user.repository",
    "com.manacommunity.common.outbox"
})
public class WalletApplication {

    @Bean
    public SecurityErrorWriter securityErrorWriter() {
        return new SecurityErrorWriter();
    }

    public static void main(String[] args) {
        SpringApplication.run(WalletApplication.class, args);
    }
}
