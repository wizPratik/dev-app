package com.example.payment.grpc;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class GrpcServerRunner implements CommandLineRunner {
    
    private final PaymentServiceImpl paymentService;
    
    @Value("${grpc.server.port:9090}")
    private int grpcPort;
    
    @Override
    public void run(String... args) throws Exception {
        Server server = ServerBuilder.forPort(grpcPort)
                .addService(paymentService)
                .build()
                .start();
        
        log.info("[PAYMENT] gRPC server started on port: {}", grpcPort);
        
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("[PAYMENT] Shutting down gRPC server");
            server.shutdown();
        }));
    }
}
