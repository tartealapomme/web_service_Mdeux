package fr.ynov.shop.order;

import fr.ynov.shop.proto.inventory.v1.InventoryServiceGrpc.InventoryServiceBlockingStub;
import fr.ynov.shop.proto.inventory.v1.ReleaseRequest;
import fr.ynov.shop.proto.inventory.v1.Reservation;
import fr.ynov.shop.proto.inventory.v1.ReserveRequest;
import io.grpc.StatusRuntimeException;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** Appels vers inventory-service, chacun limite par un delai maximal. */
public class InventoryClient {

    public static final String SERVICE = "inventory-service";

    private final InventoryServiceBlockingStub stub;
    private final Duration timeout;

    public InventoryClient(InventoryServiceBlockingStub stub, Duration timeout) {
        this.stub = stub;
        this.timeout = timeout;
    }

    public Reservation reserve(String sku, int quantity) {
        try {
            return stub.withDeadlineAfter(timeout.toMillis(), TimeUnit.MILLISECONDS)
                    .reserve(ReserveRequest.newBuilder().setSku(sku).setQuantity(quantity).build());
        } catch (StatusRuntimeException e) {
            throw OrderException.fromRemote(SERVICE, e);
        }
    }

    public void release(String reservationId) {
        try {
            stub.withDeadlineAfter(timeout.toMillis(), TimeUnit.MILLISECONDS)
                    .release(ReleaseRequest.newBuilder().setReservationId(reservationId).build());
        } catch (StatusRuntimeException e) {
            throw OrderException.fromRemote(SERVICE, e);
        }
    }
}
