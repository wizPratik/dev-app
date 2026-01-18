package com.example.order.kafka;

import com.example.order.entity.Order;
import com.example.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderEventConsumer {
    
    private final OrderRepository orderRepository;
    private final KafkaTemplate<String, Map<String, Object>> kafkaTemplate;
    
    @KafkaListener(topics = "order-confirmed", groupId = "order-service")
    @Transactional
    public void handleOrderConfirmed(Map<String, Object> message) {
        String orderId = (String) message.get("orderId");
        String correlationId = (String) message.get("correlationId");
        
        log.info("[ORDER] [{}] Order confirmed by inventory service: {}", correlationId, orderId);
        
        orderRepository.findByOrderId(orderId).ifPresent(order -> {
            order.setStatus(Order.OrderStatus.CONFIRMED);
            order.setUpdatedAt(LocalDateTime.now());
            orderRepository.save(order);
            log.info("[ORDER] [{}] Order status updated to CONFIRMED", correlationId);
        });
    }
    
    @KafkaListener(topics = "inventory-failed", groupId = "order-service")
    @Transactional
    public void handleInventoryFailed(Map<String, Object> message) {
        String orderId = (String) message.get("orderId");
        String correlationId = (String) message.get("correlationId");
        String userId = (String) message.get("userId");
        Double amount = ((Number) message.get("amount")).doubleValue();
        
        log.warn("[ORDER] [{}] Inventory failed for order: {}, initiating refund", correlationId, orderId);
        
        orderRepository.findByOrderId(orderId).ifPresent(order -> {
            order.setStatus(Order.OrderStatus.REFUNDED);
            order.setUpdatedAt(LocalDateTime.now());
            orderRepository.save(order);
            
            // Request refund from payment service
            Map<String, Object> refundEvent = Map.of(
                    "orderId", orderId,
                    "userId", userId,
                    "amount", amount,
                    "correlationId", correlationId,
                    "timestamp", LocalDateTime.now().toString()
            );
            kafkaTemplate.send("refund-requested", refundEvent);
            log.info("[ORDER] [{}] Refund requested for order: {}", correlationId, orderId);
        });
    }
}
