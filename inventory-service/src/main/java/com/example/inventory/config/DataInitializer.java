package com.example.inventory.config;

import com.example.inventory.entity.Product;
import com.example.inventory.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
@RequiredArgsConstructor
@Slf4j
public class DataInitializer {
    
    @Bean
    public CommandLineRunner initInventoryData(ProductRepository productRepository) {
        return args -> {
            if (productRepository.count() == 0) {
                log.info("[INVENTORY] Initializing mock product data");
                
                List<Product> products = List.of(
                        new Product(null, "PROD-001", "Laptop", 10, null),
                        new Product(null, "PROD-002", "Mouse", 50, null),
                        new Product(null, "PROD-003", "Keyboard", 30, null),
                        new Product(null, "PROD-004", "Monitor", 5, null),
                        new Product(null, "PROD-005", "Headphones", 2, null)
                );
                
                productRepository.saveAll(products);
                log.info("[INVENTORY] Created {} mock products", products.size());
            }
        };
    }
}
