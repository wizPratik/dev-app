package com.example.payment.kafka;

import com.example.payment.entity.Transaction;
import com.example.payment.entity.Wallet;
import com.example.payment.repository.TransactionRepository;
import com.example.payment.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class RefundConsumer {
    
    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final KafkaTemplate<String, Map<String, Object>> kafkaTemplate;
    
    @KafkaListener(topics = "refund-requested", groupId = "payment-service")
    @Transactional
    public void handleRefund(Map<String, Object> message) {
        String correlationId = (String) message.get("correlationId");
        String userId = (String) message.get("userId");
        BigDecimal amount = new BigDecimal(String.valueOf(((Number) message.get("amount")).doubleValue()));
        String orderId = (String) message.get("orderId");
        
        log.info("[PAYMENT] [{}] Processing refund for user: {}, amount: {}", 
                correlationId, userId, amount);
        
        try {
            Wallet wallet = walletRepository.findByUserId(userId)
                    .orElseThrow(() -> new RuntimeException("User not found: " + userId));
            
            wallet.credit(amount);
            walletRepository.save(wallet);
            
            Transaction transaction = new Transaction();
            transaction.setUserId(userId);
            transaction.setOrderId(orderId);
            transaction.setAmount(amount);
            transaction.setType(Transaction.TransactionType.CREDIT);
            transaction.setTimestamp(LocalDateTime.now());
            transaction.setCorrelationId(correlationId);
            transactionRepository.save(transaction);
            
            log.info("[PAYMENT] [{}] Refund processed successfully. New balance: {}", 
                    correlationId, wallet.getBalance());
            
            // Publish refund completed event
            Map<String, Object> refundEvent = Map.of(
                    "orderId", orderId,
                    "userId", userId,
                    "amount", amount,
                    "correlationId", correlationId,
                    "status", "REFUND_COMPLETED",
                    "timestamp", LocalDateTime.now().toString()
            );
            kafkaTemplate.send("refund-completed", refundEvent);
            
        } catch (Exception e) {
            log.error("[PAYMENT] [{}] Error processing refund: {}", correlationId, e.getMessage(), e);
        }
    }
}
