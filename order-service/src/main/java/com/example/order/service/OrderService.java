package com.example.order.service;

import com.example.order.dto.OrderRequest;
import com.example.order.dto.OrderResponse;
import com.example.order.entity.Order;
import com.example.order.grpc.PaymentGrpcClient;
import com.example.order.repository.OrderRepository;
import com.example.payment.grpc.BalanceResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {
    
    private final OrderRepository orderRepository;
    private final PaymentGrpcClient paymentGrpcClient;
    private final KafkaTemplate<String, Map<String, Object>> kafkaTemplate;
    
    @Transactional
    @CircuitBreaker(name = "paymentService", fallbackMethod = "placeOrderFallback")
    public OrderResponse placeOrder(OrderRequest request) {
        String orderId = UUID.randomUUID().toString();
        String correlationId = UUID.randomUUID().toString();
        
        log.info("[ORDER] [{}] Received order request from user: {}", correlationId, request.getUserId());
        
        // Create order in PENDING status
        Order order = new Order();
        order.setOrderId(orderId);
        order.setUserId(request.getUserId());
        order.setProductId(request.getProductId());
        order.setQuantity(request.getQuantity());
        order.setAmount(request.getAmount());
        order.setStatus(Order.OrderStatus.PENDING);
        order.setCreatedAt(LocalDateTime.now());
        order.setCorrelationId(correlationId);
        orderRepository.save(order);
        
        // Check balance via gRPC with circuit breaker
        log.info("[ORDER] [{}] Checking balance with payment service", correlationId);
        BalanceResponse balanceResponse = paymentGrpcClient.checkBalance(
                request.getUserId(), 
                request.getAmount(), 
                correlationId
        );
        
        if (!balanceResponse.getSufficient()) {
            log.warn("[ORDER] [{}] Insufficient balance for user: {}. Required: {}, Available: {}", 
                    correlationId, request.getUserId(), request.getAmount(), balanceResponse.getCurrentBalance());
            order.setStatus(Order.OrderStatus.FAILED);
            order.setUpdatedAt(LocalDateTime.now());
            orderRepository.save(order);
            
            // Publish payment failed event
            Map<String, Object> paymentFailedEvent = Map.of(
                    "orderId", orderId,
                    "userId", request.getUserId(),
                    "reason", "INSUFFICIENT_BALANCE",
                    "correlationId", correlationId,
                    "timestamp", LocalDateTime.now().toString()
            );
            kafkaTemplate.send("payment-failed", paymentFailedEvent);
            
            String errorMessage = String.format(
                "Insufficient balance for user '%s'. Required: $%.2f, Available: $%.2f",
                request.getUserId(), request.getAmount(), balanceResponse.getCurrentBalance()
            );
            return new OrderResponse(orderId, "FAILED", errorMessage);
        }
        
        // Payment successful, update order and publish to inventory
        log.info("[ORDER] [{}] Balance check successful, publishing order-created event", correlationId);
        order.setStatus(Order.OrderStatus.PAYMENT_CHECKED);
        order.setUpdatedAt(LocalDateTime.now());
        orderRepository.save(order);
        
        Map<String, Object> orderCreatedEvent = Map.of(
                "orderId", orderId,
                "userId", request.getUserId(),
                "productId", request.getProductId(),
                "quantity", request.getQuantity(),
                "amount", request.getAmount().doubleValue(),
                "correlationId", correlationId,
                "timestamp", LocalDateTime.now().toString()
        );
        kafkaTemplate.send("order-created", orderCreatedEvent);
        
        return new OrderResponse(orderId, "PAYMENT_CHECKED", "Order placed successfully, awaiting inventory confirmation");
    }
    
    public OrderResponse placeOrderFallback(OrderRequest request, Exception ex) {
        String correlationId = UUID.randomUUID().toString();
        log.error("[ORDER] [{}] Circuit breaker triggered for payment service: {}", 
                correlationId, ex.getMessage());
        
        return new OrderResponse(
                null, 
                "FAILED", 
                "Payment service is currently unavailable. Please try again later."
        );
    }
}
