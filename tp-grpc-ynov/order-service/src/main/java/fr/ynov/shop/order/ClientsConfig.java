package fr.ynov.shop.order;

import fr.ynov.shop.proto.catalog.v1.CatalogServiceGrpc;
import fr.ynov.shop.proto.inventory.v1.InventoryServiceGrpc;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.client.GrpcChannelFactory;

import java.time.Duration;

/** Cree les clients des deux autres services a partir des canaux nommes "catalog" et "inventory". */
@Configuration(proxyBeanMethods = false)
public class ClientsConfig {

    @Bean
    CatalogClient catalogClient(GrpcChannelFactory channels,
                                @Value("${order.remote-call-timeout:2s}") Duration timeout) {
        return new CatalogClient(CatalogServiceGrpc.newBlockingStub(channels.createChannel("catalog")), timeout);
    }

    @Bean
    InventoryClient inventoryClient(GrpcChannelFactory channels,
                                    @Value("${order.remote-call-timeout:2s}") Duration timeout) {
        return new InventoryClient(InventoryServiceGrpc.newBlockingStub(channels.createChannel("inventory")), timeout);
    }
}
