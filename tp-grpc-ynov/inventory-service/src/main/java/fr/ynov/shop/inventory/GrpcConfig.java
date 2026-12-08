package fr.ynov.shop.inventory;

import io.grpc.ServerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.grpc.server.GlobalServerInterceptor;

@Configuration(proxyBeanMethods = false)
public class GrpcConfig {

    @Bean
    @Order(100)
    @GlobalServerInterceptor
    ServerInterceptor loggingServerInterceptor() {
        return new LoggingServerInterceptor();
    }
}
