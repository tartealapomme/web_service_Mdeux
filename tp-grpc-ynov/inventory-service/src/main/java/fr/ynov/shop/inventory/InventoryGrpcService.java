package fr.ynov.shop.inventory;

import fr.ynov.shop.proto.inventory.v1.GetStockRequest;
import fr.ynov.shop.proto.inventory.v1.InventoryServiceGrpc;
import fr.ynov.shop.proto.inventory.v1.ReleaseRequest;
import fr.ynov.shop.proto.inventory.v1.ReleaseResponse;
import fr.ynov.shop.proto.inventory.v1.Reservation;
import fr.ynov.shop.proto.inventory.v1.ReserveRequest;
import fr.ynov.shop.proto.inventory.v1.RestockLine;
import fr.ynov.shop.proto.inventory.v1.RestockSummary;
import fr.ynov.shop.proto.inventory.v1.StockLevel;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.springframework.grpc.server.service.GrpcService;

import java.util.LinkedHashMap;
import java.util.Map;

@GrpcService
public class InventoryGrpcService extends InventoryServiceGrpc.InventoryServiceImplBase {

    private final StockStore store;

    public InventoryGrpcService(StockStore store) {
        this.store = store;
    }

    @Override
    public void getStock(GetStockRequest request, StreamObserver<StockLevel> responseObserver) {
        if (request.getSku().isBlank()) {
            responseObserver.onError(Status.INVALID_ARGUMENT
                    .withDescription("la reference (sku) est obligatoire").asRuntimeException());
            return;
        }
        responseObserver.onNext(niveau(request.getSku()));
        responseObserver.onCompleted();
    }

    @Override
    public void reserve(ReserveRequest request, StreamObserver<Reservation> responseObserver) {
        try {
            StockStore.Reservation r = store.reserve(request.getSku(), request.getQuantity());
            responseObserver.onNext(Reservation.newBuilder()
                    .setReservationId(r.id())
                    .setSku(r.sku())
                    .setQuantity(r.quantity())
                    .setRemaining(store.quantity(r.sku()))
                    .build());
            responseObserver.onCompleted();
        } catch (StockException e) {
            responseObserver.onError(Status.fromCode(e.code()).withDescription(e.getMessage()).asRuntimeException());
        }
    }

    @Override
    public void release(ReleaseRequest request, StreamObserver<ReleaseResponse> responseObserver) {
        try {
            StockStore.Reservation r = store.release(request.getReservationId());
            responseObserver.onNext(ReleaseResponse.newBuilder().setStock(niveau(r.sku())).build());
            responseObserver.onCompleted();
        } catch (StockException e) {
            responseObserver.onError(Status.fromCode(e.code()).withDescription(e.getMessage()).asRuntimeException());
        }
    }

    /**
     * Client streaming : les lignes sont validees au fil de l'eau mais appliquees seulement a la fin,
     * pour qu'un flux interrompu ou invalide ne laisse aucun reapprovisionnement partiel.
     */
    @Override
    public StreamObserver<RestockLine> restock(StreamObserver<RestockSummary> responseObserver) {
        return new StreamObserver<>() {
            private int lignes = 0;
            private int unites = 0;
            private boolean invalide = false;
            private final Map<String, Integer> parReference = new LinkedHashMap<>();

            @Override
            public void onNext(RestockLine ligne) {
                if (invalide) {
                    return;
                }
                if (ligne.getSku().isBlank() || ligne.getQuantity() <= 0) {
                    invalide = true;
                    responseObserver.onError(Status.INVALID_ARGUMENT
                            .withDescription("ligne " + (lignes + 1) + " invalide : reference et quantite > 0 obligatoires")
                            .asRuntimeException());
                    return;
                }
                lignes++;
                unites += ligne.getQuantity();
                parReference.merge(ligne.getSku(), ligne.getQuantity(), Integer::sum);
            }

            @Override
            public void onError(Throwable t) {
                // flux interrompu par le client : rien n'a ete applique
            }

            @Override
            public void onCompleted() {
                if (invalide) {
                    return;
                }
                Map<String, Integer> niveaux = store.restock(parReference);
                RestockSummary.Builder resume = RestockSummary.newBuilder().setLines(lignes).setTotalUnits(unites);
                parReference.keySet().forEach(sku -> resume.addLevels(
                        StockLevel.newBuilder().setSku(sku).setQuantity(niveaux.get(sku))));
                responseObserver.onNext(resume.build());
                responseObserver.onCompleted();
            }
        };
    }

    private StockLevel niveau(String sku) {
        return StockLevel.newBuilder().setSku(sku).setQuantity(store.quantity(sku)).build();
    }
}
