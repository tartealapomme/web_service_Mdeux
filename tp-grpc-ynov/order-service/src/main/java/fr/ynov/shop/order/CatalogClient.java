package fr.ynov.shop.order;

import fr.ynov.shop.proto.catalog.v1.CatalogServiceGrpc.CatalogServiceBlockingStub;
import fr.ynov.shop.proto.catalog.v1.GetProductRequest;
import fr.ynov.shop.proto.catalog.v1.Product;
import io.grpc.StatusRuntimeException;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** Appels vers catalog-service, chacun limite par un delai maximal. */
public class CatalogClient {

    public static final String SERVICE = "catalog-service";

    private final CatalogServiceBlockingStub stub;
    private final Duration timeout;

    public CatalogClient(CatalogServiceBlockingStub stub, Duration timeout) {
        this.stub = stub;
        this.timeout = timeout;
    }

    public Product getProduct(String sku) {
        try {
            return stub.withDeadlineAfter(timeout.toMillis(), TimeUnit.MILLISECONDS)
                    .getProduct(GetProductRequest.newBuilder().setSku(sku).build());
        } catch (StatusRuntimeException e) {
            throw OrderException.fromRemote(SERVICE, e);
        }
    }
}
