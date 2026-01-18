package com.example.notification.kafka;

import com.example.notification.entity.Notification;
import com.example.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationConsumer {
    
    private final NotificationRepository notificationRepository;
    
    @KafkaListener(topics = "order-created", groupId = "notification-service")
    @Transactional
    public void handleOrderCreated(Map<String, Object> message) {
        String orderId = (String) message.get("orderId");
        String userId = (String) message.get("userId");
        String productId = (String) message.get("productId");
        Integer quantity = ((Number) message.get("quantity")).intValue();
        String correlationId = (String) message.get("correlationId");
        
        String msg = String.format("Order %s created for product %s (qty: %d). Awaiting inventory confirmation.", 
                orderId, productId, quantity);
        
        log.info("[NOTIFY] [{}] 📧 Sending notification to user {}: {}", correlationId, userId, msg);
        
        saveNotification(orderId, userId, Notification.NotificationType.ORDER_CREATED, msg, correlationId);
    }
    
    @KafkaListener(topics = "order-confirmed", groupId = "notification-service")
    @Transactional
    public void handleOrderConfirmed(Map<String, Object> message) {
        String orderId = (String) message.get("orderId");
        String userId = (String) message.get("userId");
        String productId = (String) message.get("productId");
        String correlationId = (String) message.get("correlationId");
        
        String msg = String.format("✅ Great news! Your order %s for product %s has been confirmed and will be shipped soon!", 
                orderId, productId);
        
        log.info("[NOTIFY] [{}] 📧 Sending notification to user {}: {}", correlationId, userId, msg);
        
        saveNotification(orderId, userId, Notification.NotificationType.ORDER_CONFIRMED, msg, correlationId);
    }
    
    @KafkaListener(topics = "payment-failed", groupId = "notification-service")
    @Transactional
    public void handlePaymentFailed(Map<String, Object> message) {
        String orderId = (String) message.get("orderId");
        String userId = (String) message.get("userId");
        String reason = (String) message.get("reason");
        String correlationId = (String) message.get("correlationId");
        
        String msg = String.format("❌ Order %s failed due to payment issue: %s. Please try again or contact support.", 
                orderId, reason);
        
        log.warn("[NOTIFY] [{}] 📧 Sending notification to user {}: {}", correlationId, userId, msg);
        
        saveNotification(orderId, userId, Notification.NotificationType.PAYMENT_FAILED, msg, correlationId);
    }
    
    @KafkaListener(topics = "inventory-failed", groupId = "notification-service")
    @Transactional
    public void handleInventoryFailed(Map<String, Object> message) {
        String orderId = (String) message.get("orderId");
        String userId = (String) message.get("userId");
        String reason = (String) message.get("reason");
        String correlationId = (String) message.get("correlationId");
        
        String msg = String.format("❌ Order %s could not be fulfilled: %s. Your payment has been refunded.", 
                orderId, reason);
        
        log.warn("[NOTIFY] [{}] 📧 Sending notification to user {}: {}", correlationId, userId, msg);
        
        saveNotification(orderId, userId, Notification.NotificationType.INVENTORY_FAILED, msg, correlationId);
    }
    
    @KafkaListener(topics = "refund-completed", groupId = "notification-service")
    @Transactional
    public void handleRefundCompleted(Map<String, Object> message) {
        String orderId = (String) message.get("orderId");
        String userId = (String) message.get("userId");
        Double amount = ((Number) message.get("amount")).doubleValue();
        String correlationId = (String) message.get("correlationId");
        
        String msg = String.format("💰 Refund of $%.2f for order %s has been processed successfully to your wallet.", 
                amount, orderId);
        
        log.info("[NOTIFY] [{}] 📧 Sending notification to user {}: {}", correlationId, userId, msg);
        
        saveNotification(orderId, userId, Notification.NotificationType.REFUND_COMPLETED, msg, correlationId);
    }
    
    private void saveNotification(String orderId, String userId, Notification.NotificationType type, 
                                  String message, String correlationId) {
        Notification notification = new Notification();
        notification.setOrderId(orderId);
        notification.setUserId(userId);
        notification.setType(type);
        notification.setMessage(message);
        notification.setTimestamp(LocalDateTime.now());
        notification.setCorrelationId(correlationId);
        notificationRepository.save(notification);
        
        log.debug("[NOTIFY] [{}] Notification saved to database", correlationId);
    }
}
