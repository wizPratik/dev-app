package com.example.inventory.kafka;

import com.example.inventory.entity.Product;
import com.example.inventory.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryConsumer {
    
    private final ProductRepository productRepository;
    private final KafkaTemplate<String, Map<String, Object>> kafkaTemplate;
    
    @Value("${inventory.simulate-failure:false}")
    private boolean simulateFailure;
    
    @KafkaListener(topics = "order-created", groupId = "inventory-service")
    @Transactional
    public void handleOrderCreated(Map<String, Object> message) {
        String orderId = (String) message.get("orderId");
        String correlationId = (String) message.get("correlationId");
        String productId = (String) message.get("productId");
        Integer quantity = ((Number) message.get("quantity")).intValue();
        String userId = (String) message.get("userId");
        Double amount = ((Number) message.get("amount")).doubleValue();
        
        log.info("[INVENTORY] [{}] Processing order: {} for product: {}, quantity: {}", 
                correlationId, orderId, productId, quantity);
        
        // Simulate service failure if configured
        if (simulateFailure) {
            log.error("[INVENTORY] [{}] Simulated failure for order: {}", correlationId, orderId);
            publishInventoryFailed(orderId, userId, amount, correlationId, "Service temporarily unavailable");
            return;
        }
        
        try {
            Product product = productRepository.findByProductId(productId)
                    .orElseThrow(() -> new RuntimeException("Product not found: " + productId));
            
            if (!product.hasStock(quantity)) {
                log.warn("[INVENTORY] [{}] Insufficient stock for product: {}. Available: {}, Required: {}", 
                        correlationId, productId, product.getStock(), quantity);
                String errorMessage = String.format(
                    "Insufficient stock for product '%s' (%s). Available: %d, Required: %d",
                    productId, product.getName(), product.getStock(), quantity
                );
                publishInventoryFailed(orderId, userId, amount, correlationId, errorMessage);
                return;
            }
            
            product.reduceStock(quantity);
            productRepository.save(product);
            
            log.info("[INVENTORY] [{}] Stock reduced for product: {}. Remaining stock: {}", 
                    correlationId, productId, product.getStock());
            
            // Publish success event
            Map<String, Object> orderConfirmedEvent = Map.of(
                    "orderId", orderId,
                    "userId", userId,
                    "productId", productId,
                    "quantity", quantity,
                    "correlationId", correlationId,
                    "timestamp", LocalDateTime.now().toString()
            );
            kafkaTemplate.send("order-confirmed", orderConfirmedEvent);
            log.info("[INVENTORY] [{}] Order confirmed successfully", correlationId);
            
        } catch (Exception e) {
            log.error("[INVENTORY] [{}] Error processing order: {}", correlationId, e.getMessage(), e);
            publishInventoryFailed(orderId, userId, amount, correlationId, e.getMessage());
        }
    }
    
    private void publishInventoryFailed(String orderId, String userId, Double amount, 
                                       String correlationId, String reason) {
        Map<String, Object> inventoryFailedEvent = Map.of(
                "orderId", orderId,
                "userId", userId,
                "amount", amount,
                "reason", reason,
                "correlationId", correlationId,
                "timestamp", LocalDateTime.now().toString()
        );
        kafkaTemplate.send("inventory-failed", inventoryFailedEvent);
        log.info("[INVENTORY] [{}] Published inventory-failed event", correlationId);
    }
}
