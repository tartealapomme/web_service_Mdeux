package fr.ynov.shop.catalog;

import fr.ynov.shop.proto.catalog.v1.CatalogServiceGrpc;
import fr.ynov.shop.proto.catalog.v1.GetProductRequest;
import fr.ynov.shop.proto.catalog.v1.ListProductsRequest;
import fr.ynov.shop.proto.catalog.v1.Product;
import fr.ynov.shop.proto.common.v1.Category;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.grpc.server.service.GrpcService;

import java.time.Duration;

@GrpcService
public class CatalogGrpcService extends CatalogServiceGrpc.CatalogServiceImplBase {

    private final ProductRepository repository;
    private final Duration artificialDelay;

    public CatalogGrpcService(ProductRepository repository,
                              @Value("${catalog.artificial-delay:0s}") Duration artificialDelay) {
        this.repository = repository;
        this.artificialDelay = artificialDelay;
    }

    @Override
    public void getProduct(GetProductRequest request, StreamObserver<Product> responseObserver) {
        pause();
        if (request.getSku().isBlank()) {
            responseObserver.onError(Status.INVALID_ARGUMENT
                    .withDescription("la reference (sku) est obligatoire").asRuntimeException());
            return;
        }
        repository.findBySku(request.getSku()).ifPresentOrElse(
                product -> {
                    responseObserver.onNext(product);
                    responseObserver.onCompleted();
                },
                () -> responseObserver.onError(Status.NOT_FOUND
                        .withDescription("produit inconnu : " + request.getSku()).asRuntimeException()));
    }

    @Override
    public void listProducts(ListProductsRequest request, StreamObserver<Product> responseObserver) {
        Category filter = request.getCategory();
        for (Product product : repository.findAll()) {
            if (filter == Category.CATEGORY_UNSPECIFIED || product.getCategory() == filter) {
                responseObserver.onNext(product);   // un message par produit
            }
        }
        responseObserver.onCompleted();
    }

    private void pause() {
        if (artificialDelay.isZero() || artificialDelay.isNegative()) {
            return;
        }
        try {
            Thread.sleep(artificialDelay.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
