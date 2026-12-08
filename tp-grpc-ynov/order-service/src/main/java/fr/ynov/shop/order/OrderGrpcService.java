package fr.ynov.shop.order;

import fr.ynov.shop.proto.order.v1.CreateOrderRequest;
import fr.ynov.shop.proto.order.v1.GetOrderRequest;
import fr.ynov.shop.proto.order.v1.Order;
import fr.ynov.shop.proto.order.v1.OrderError;
import fr.ynov.shop.proto.order.v1.OrderServiceGrpc;
import fr.ynov.shop.proto.order.v1.PlaceOrderResult;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.grpc.server.service.GrpcService;

@GrpcService
public class OrderGrpcService extends OrderServiceGrpc.OrderServiceImplBase {

    private static final Logger log = LoggerFactory.getLogger(OrderGrpcService.class);

    private final OrderService orders;

    public OrderGrpcService(OrderService orders) {
        this.orders = orders;
    }

    @Override
    public void createOrder(CreateOrderRequest request, StreamObserver<Order> responseObserver) {
        try {
            responseObserver.onNext(orders.create(request));
            responseObserver.onCompleted();
        } catch (OrderException e) {
            responseObserver.onError(e.toStatusException());
        }
    }

    @Override
    public void getOrder(GetOrderRequest request, StreamObserver<Order> responseObserver) {
        try {
            responseObserver.onNext(orders.get(request.getOrderId()));
            responseObserver.onCompleted();
        } catch (OrderException e) {
            responseObserver.onError(e.toStatusException());
        }
    }

    /** Chaque commande recue produit tout de suite un resultat ; un echec n'interrompt pas le flux. */
    @Override
    public StreamObserver<CreateOrderRequest> placeOrders(StreamObserver<PlaceOrderResult> responseObserver) {
        return new StreamObserver<>() {
            @Override
            public void onNext(CreateOrderRequest request) {
                PlaceOrderResult.Builder resultat = PlaceOrderResult.newBuilder();
                try {
                    resultat.setOrder(orders.create(request));
                } catch (OrderException e) {
                    resultat.setError(erreur(e.code(), e.getMessage(), e.sourceService()));
                } catch (RuntimeException e) {
                    log.error("Erreur inattendue sur une commande du lot", e);
                    resultat.setError(erreur(Status.Code.INTERNAL, "erreur interne", OrderException.SERVICE_LOCAL));
                }
                responseObserver.onNext(resultat.build());
            }

            @Override
            public void onError(Throwable t) {
                log.warn("PlaceOrders : flux interrompu par le client");
            }

            @Override
            public void onCompleted() {
                responseObserver.onCompleted();
            }
        };
    }

    private static OrderError erreur(Status.Code code, String message, String service) {
        return OrderError.newBuilder()
                .setCode(code.value())
                .setCodeName(code.name())
                .setMessage(message)
                .setSourceService(service)
                .build();
    }
}
