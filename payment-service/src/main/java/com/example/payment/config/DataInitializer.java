package com.example.payment.config;

import com.example.payment.entity.Wallet;
import com.example.payment.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.util.List;

@Configuration
@RequiredArgsConstructor
@Slf4j
public class DataInitializer {
    
    @Bean
    public CommandLineRunner initPaymentData(WalletRepository walletRepository) {
        return args -> {
            if (walletRepository.count() == 0) {
                log.info("[PAYMENT] Initializing mock wallet data");
                
                List<Wallet> wallets = List.of(
                        new Wallet(null, "user1", new BigDecimal("1000.00"), null),
                        new Wallet(null, "user2", new BigDecimal("500.00"), null),
                        new Wallet(null, "user3", new BigDecimal("2000.00"), null),
                        new Wallet(null, "user4", new BigDecimal("50.00"), null)
                );
                
                walletRepository.saveAll(wallets);
                log.info("[PAYMENT] Created {} mock wallets", wallets.size());
            }
        };
    }
}
