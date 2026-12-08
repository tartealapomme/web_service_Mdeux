package fr.ynov.shop.inventory;

import fr.ynov.shop.proto.inventory.v1.GetStockRequest;
import fr.ynov.shop.proto.inventory.v1.InventoryServiceGrpc.InventoryServiceBlockingStub;
import fr.ynov.shop.proto.inventory.v1.InventoryServiceGrpc.InventoryServiceStub;
import fr.ynov.shop.proto.inventory.v1.ReleaseRequest;
import fr.ynov.shop.proto.inventory.v1.Reservation;
import fr.ynov.shop.proto.inventory.v1.ReserveRequest;
import fr.ynov.shop.proto.inventory.v1.RestockLine;
import fr.ynov.shop.proto.inventory.v1.RestockSummary;
import fr.ynov.shop.proto.inventory.v1.StockLevel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.client.ImportGrpcClients;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Transport de test en memoire. Le contexte Spring est partage : chaque test utilise
 * une reference qui lui est propre pour ne pas dependre des autres.
 */
@SpringBootTest
@AutoConfigureTestGrpcTransport
@ImportGrpcClients(types = {InventoryServiceBlockingStub.class, InventoryServiceStub.class})
class InventoryServiceTest {

    @Autowired
    InventoryServiceBlockingStub blocking;

    @Autowired
    InventoryServiceStub async;

    private static void assertCode(Throwable e, Status.Code attendu) {
        assertThat(e).isInstanceOfSatisfying(StatusRuntimeException.class,
                s -> assertThat(s.getStatus().getCode()).isEqualTo(attendu));
    }

    @Test
    void getStockConnuEtInconnu() {
        assertThat(blocking.getStock(GetStockRequest.newBuilder().setSku("BOOK-002").build()).getQuantity()).isEqualTo(3);
        assertThat(blocking.getStock(GetStockRequest.newBuilder().setSku("INCONNU-9").build()).getQuantity()).isZero();
    }

    @Test
    void reserverDecrementeEtRenvoieIdentifiantEtReste() {
        Reservation r = blocking.reserve(ReserveRequest.newBuilder().setSku("CLOT-001").setQuantity(2).build());
        assertThat(r.getReservationId()).isNotBlank();
        assertThat(r.getRemaining()).isEqualTo(18);
        assertThat(blocking.getStock(GetStockRequest.newBuilder().setSku("CLOT-001").build()).getQuantity()).isEqualTo(18);
    }

    @Test
    void reserverStockInsuffisantRenvoieFailedPrecondition() {
        assertThatThrownBy(() -> blocking.reserve(ReserveRequest.newBuilder().setSku("ELEC-001").setQuantity(6).build()))
                .satisfies(e -> assertCode(e, Status.Code.FAILED_PRECONDITION));
        assertThat(blocking.getStock(GetStockRequest.newBuilder().setSku("ELEC-001").build()).getQuantity()).isEqualTo(5);
    }

    @Test
    void reserverDemandeIncoherenteRenvoieInvalidArgument() {
        assertThatThrownBy(() -> blocking.reserve(ReserveRequest.newBuilder().setSku("BOOK-001").setQuantity(0).build()))
                .satisfies(e -> assertCode(e, Status.Code.INVALID_ARGUMENT));
        assertThatThrownBy(() -> blocking.reserve(ReserveRequest.newBuilder().setQuantity(1).build()))
                .satisfies(e -> assertCode(e, Status.Code.INVALID_ARGUMENT));
    }

    @Test
    void libererRemetLesUnitesEnStock() {
        Reservation r = blocking.reserve(ReserveRequest.newBuilder().setSku("BOOK-001").setQuantity(1).build());
        int apres = blocking.getStock(GetStockRequest.newBuilder().setSku("BOOK-001").build()).getQuantity();
        StockLevel niveau = blocking.release(ReleaseRequest.newBuilder().setReservationId(r.getReservationId()).build())
                .getStock();
        assertThat(niveau.getQuantity()).isEqualTo(apres + 1);
        assertThatThrownBy(() -> blocking.release(ReleaseRequest.newBuilder().setReservationId(r.getReservationId()).build()))
                .satisfies(e -> assertCode(e, Status.Code.NOT_FOUND));
    }

    @Test
    void reservationsSimultaneesNeFontJamaisDescendreSousZero() throws Exception {
        // Reference dediee a ce test : 4 unites, 12 clients simultanes qui en demandent 1 chacun.
        CompletableFuture<RestockSummary> reappro = new CompletableFuture<>();
        StreamObserver<RestockLine> envoi = async.restock(new StreamObserver<>() {
            @Override public void onNext(RestockSummary v) { reappro.complete(v); }
            @Override public void onError(Throwable t) { reappro.completeExceptionally(t); }
            @Override public void onCompleted() { }
        });
        envoi.onNext(RestockLine.newBuilder().setSku("CONC-001").setQuantity(4).build());
        envoi.onCompleted();
        reappro.get(5, TimeUnit.SECONDS);

        ExecutorService pool = Executors.newFixedThreadPool(12);
        AtomicInteger reussies = new AtomicInteger();
        AtomicInteger refusees = new AtomicInteger();
        List<Future<?>> taches = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            taches.add(pool.submit(() -> {
                try {
                    blocking.reserve(ReserveRequest.newBuilder().setSku("CONC-001").setQuantity(1).build());
                    reussies.incrementAndGet();
                } catch (StatusRuntimeException e) {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.FAILED_PRECONDITION);
                    refusees.incrementAndGet();
                }
            }));
        }
        for (Future<?> t : taches) {
            t.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(reussies.get()).isEqualTo(4);
        assertThat(refusees.get()).isEqualTo(8);
        assertThat(blocking.getStock(GetStockRequest.newBuilder().setSku("CONC-001").build()).getQuantity()).isZero();
    }

    @Test
    void reapprovisionnerRenvoieLeRecapitulatif() throws Exception {
        CompletableFuture<RestockSummary> resultat = new CompletableFuture<>();
        StreamObserver<RestockLine> envoi = async.restock(new StreamObserver<>() {
            @Override public void onNext(RestockSummary v) { resultat.complete(v); }
            @Override public void onError(Throwable t) { resultat.completeExceptionally(t); }
            @Override public void onCompleted() { }
        });
        envoi.onNext(RestockLine.newBuilder().setSku("ELEC-002").setQuantity(5).build());
        envoi.onNext(RestockLine.newBuilder().setSku("ELEC-002").setQuantity(3).build());
        envoi.onNext(RestockLine.newBuilder().setSku("NEW-001").setQuantity(7).build());
        envoi.onCompleted();

        RestockSummary resume = resultat.get(5, TimeUnit.SECONDS);
        assertThat(resume.getLines()).isEqualTo(3);
        assertThat(resume.getTotalUnits()).isEqualTo(15);
        assertThat(resume.getLevelsList()).extracting(StockLevel::getSku, StockLevel::getQuantity)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("ELEC-002", 8),
                        org.assertj.core.groups.Tuple.tuple("NEW-001", 7));
    }

    @Test
    void reapprovisionnerLigneInvalideEstRefuseSansRienAppliquer() throws Exception {
        CompletableFuture<RestockSummary> resultat = new CompletableFuture<>();
        StreamObserver<RestockLine> envoi = async.restock(new StreamObserver<>() {
            @Override public void onNext(RestockSummary v) { resultat.complete(v); }
            @Override public void onError(Throwable t) { resultat.completeExceptionally(t); }
            @Override public void onCompleted() { }
        });
        envoi.onNext(RestockLine.newBuilder().setSku("INVALIDE-1").setQuantity(4).build());
        envoi.onNext(RestockLine.newBuilder().setSku("INVALIDE-2").setQuantity(-1).build());
        try {
            envoi.onCompleted();
        } catch (RuntimeException ignore) {
            // l'appel peut deja etre ferme cote serveur
        }
        assertThatThrownBy(() -> resultat.get(5, TimeUnit.SECONDS))
                .hasCauseInstanceOf(StatusRuntimeException.class)
                .satisfies(e -> assertCode(e.getCause(), Status.Code.INVALID_ARGUMENT));
        assertThat(blocking.getStock(GetStockRequest.newBuilder().setSku("INVALIDE-1").build()).getQuantity()).isZero();
    }
}
