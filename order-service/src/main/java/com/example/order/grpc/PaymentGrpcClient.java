package com.example.order.grpc;

import com.example.payment.grpc.BalanceRequest;
import com.example.payment.grpc.BalanceResponse;
import com.example.payment.grpc.PaymentServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.StatusRuntimeException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.math.BigDecimal;

@Service
@Slf4j
public class PaymentGrpcClient {
    
    @Value("${grpc.client.payment.host:localhost}")
    private String host;
    
    @Value("${grpc.client.payment.port:9090}")
    private int port;
    
    private ManagedChannel channel;
    private PaymentServiceGrpc.PaymentServiceBlockingStub stub;
    
    @PostConstruct
    public void init() {
        channel = ManagedChannelBuilder.forAddress(host, port)
                .usePlaintext()
                .build();
        stub = PaymentServiceGrpc.newBlockingStub(channel);
        log.info("[ORDER] gRPC client initialized for {}:{}", host, port);
    }
    
    @PreDestroy
    public void destroy() {
        if (channel != null) {
            channel.shutdown();
        }
    }
    
    public BalanceResponse checkBalance(String userId, BigDecimal amount, String correlationId) {
        log.debug("[ORDER] [{}] Calling payment service via gRPC for user: {}", correlationId, userId);
        
        try {
            BalanceRequest request = BalanceRequest.newBuilder()
                    .setUserId(userId)
                    .setAmount(amount.doubleValue())
                    .setCorrelationId(correlationId)
                    .build();
            
            BalanceResponse response = stub.checkBalance(request);
            log.debug("[ORDER] [{}] gRPC response: {}", correlationId, response.getMessage());
            return response;
            
        } catch (StatusRuntimeException e) {
            log.error("[ORDER] [{}] gRPC call failed: {}", correlationId, e.getStatus());
            throw e;
        }
    }
}
