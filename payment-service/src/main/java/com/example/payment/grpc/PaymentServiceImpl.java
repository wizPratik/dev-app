package com.example.payment.grpc;

import com.example.payment.entity.Transaction;
import com.example.payment.entity.Wallet;
import com.example.payment.repository.TransactionRepository;
import com.example.payment.repository.WalletRepository;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl extends PaymentServiceGrpc.PaymentServiceImplBase {
    
    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    
    @Override
    @Transactional
    public void checkBalance(BalanceRequest request, StreamObserver<BalanceResponse> responseObserver) {
        String correlationId = request.getCorrelationId();
        log.info("[PAYMENT] [{}] Received balance check request for user: {}, amount: {}", 
                correlationId, request.getUserId(), request.getAmount());
        
        try {
            Wallet wallet = walletRepository.findByUserId(request.getUserId())
                    .orElseThrow(() -> new RuntimeException("User not found: " + request.getUserId()));
            
            BigDecimal requestAmount = new BigDecimal(String.valueOf(request.getAmount()));
            boolean sufficient = wallet.hasSufficientBalance(requestAmount);
            
            BalanceResponse response = BalanceResponse.newBuilder()
                    .setSufficient(sufficient)
                    .setCurrentBalance(wallet.getBalance().doubleValue())
                    .setMessage(sufficient ? "Sufficient balance" : "Insufficient balance")
                    .build();
            
            if (sufficient) {
                wallet.deduct(requestAmount);
                walletRepository.save(wallet);
                
                Transaction transaction = new Transaction();
                transaction.setUserId(request.getUserId());
                transaction.setOrderId(correlationId);
                transaction.setAmount(requestAmount);
                transaction.setType(Transaction.TransactionType.DEBIT);
                transaction.setTimestamp(LocalDateTime.now());
                transaction.setCorrelationId(correlationId);
                transactionRepository.save(transaction);
                
                log.info("[PAYMENT] [{}] Balance deducted successfully. New balance: {}", 
                        correlationId, wallet.getBalance());
            } else {
                log.warn("[PAYMENT] [{}] Insufficient balance. Required: {}, Available: {}", 
                        correlationId, request.getAmount(), wallet.getBalance());
            }
            
            responseObserver.onNext(response);
            responseObserver.onCompleted();
            
        } catch (Exception e) {
            log.error("[PAYMENT] [{}] Error checking balance: {}", correlationId, e.getMessage(), e);
            responseObserver.onError(e);
        }
    }
}
