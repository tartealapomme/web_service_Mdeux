package fr.ynov.shop.order;

import fr.ynov.shop.proto.catalog.v1.CatalogServiceGrpc;
import fr.ynov.shop.proto.catalog.v1.GetProductRequest;
import fr.ynov.shop.proto.catalog.v1.Product;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Delais et indisponibilite, avec de vrais appels gRPC mais un transport en memoire (aucun port reseau). */
class RemoteClientsTest {

    private static CatalogClient client(ManagedChannel channel, Duration timeout) {
        return new CatalogClient(CatalogServiceGrpc.newBlockingStub(channel), timeout);
    }

    @Test
    void catalogueLentRenvoieDeadlineExceededApresLeDelai() throws Exception {
        String nom = "catalogue-lent-" + UUID.randomUUID();
        Server serveur = InProcessServerBuilder.forName(nom).addService(new CatalogServiceGrpc.CatalogServiceImplBase() {
            @Override
            public void getProduct(GetProductRequest request, StreamObserver<Product> out) {
                try {
                    Thread.sleep(1500);   // plus lent que le delai de 300 ms du client
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                out.onNext(Product.getDefaultInstance());
                out.onCompleted();
            }
        }).build().start();
        ManagedChannel canal = InProcessChannelBuilder.forName(nom).build();
        try {
            long debut = System.nanoTime();
            assertThatThrownBy(() -> client(canal, Duration.ofMillis(300)).getProduct("BOOK-001"))
                    .isInstanceOfSatisfying(OrderException.class, e -> {
                        assertThat(e.code()).isEqualTo(Status.Code.DEADLINE_EXCEEDED);
                        assertThat(e.sourceService()).isEqualTo("catalog-service");
                    });
            long ms = (System.nanoTime() - debut) / 1_000_000;
            assertThat(ms).isBetween(250L, 1200L);   // coupe au delai, sans attendre la reponse
        } finally {
            canal.shutdownNow();
            serveur.shutdownNow();
        }
    }

    @Test
    void catalogueArreteRenvoieUnavailable() {
        // Aucun serveur n'ecoute sous ce nom
        ManagedChannel canal = InProcessChannelBuilder.forName("absent-" + UUID.randomUUID()).build();
        try {
            assertThatThrownBy(() -> client(canal, Duration.ofSeconds(2)).getProduct("BOOK-001"))
                    .isInstanceOfSatisfying(OrderException.class,
                            e -> assertThat(e.code()).isEqualTo(Status.Code.UNAVAILABLE));
        } finally {
            canal.shutdownNow();
        }
    }
}
