package fr.ynov.shop.order;

import fr.ynov.shop.proto.catalog.v1.CatalogServiceGrpc;
import fr.ynov.shop.proto.catalog.v1.GetProductRequest;
import fr.ynov.shop.proto.catalog.v1.Product;
import fr.ynov.shop.proto.common.v1.Money;
import fr.ynov.shop.proto.inventory.v1.InventoryServiceGrpc;
import fr.ynov.shop.proto.inventory.v1.ReleaseRequest;
import fr.ynov.shop.proto.inventory.v1.ReleaseResponse;
import fr.ynov.shop.proto.inventory.v1.Reservation;
import fr.ynov.shop.proto.inventory.v1.ReserveRequest;
import fr.ynov.shop.proto.inventory.v1.StockLevel;
import fr.ynov.shop.proto.order.v1.CreateOrderRequest;
import fr.ynov.shop.proto.order.v1.GetOrderRequest;
import fr.ynov.shop.proto.order.v1.Order;
import fr.ynov.shop.proto.order.v1.OrderLineRequest;
import fr.ynov.shop.proto.order.v1.OrderServiceGrpc.OrderServiceBlockingStub;
import fr.ynov.shop.proto.order.v1.OrderServiceGrpc.OrderServiceStub;
import fr.ynov.shop.proto.order.v1.OrderStatus;
import fr.ynov.shop.proto.order.v1.PlaceOrderResult;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.grpc.client.ImportGrpcClients;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Recette (scenarios 4 a 11 de l'enonce) rejouee de bout en bout, sans demarrer les autres services
 * et sans ouvrir de port.
 * <p>
 * Contrairement a {@link OrderServiceTest}, les vrais {@link CatalogClient} / {@link InventoryClient}
 * (crees par {@link ClientsConfig}, avec le delai par defaut de 2 s) font de vrais appels gRPC.
 * Le transport de test redirige les canaux "catalog" et "inventory" vers le serveur en memoire,
 * sur lequel on publie un faux catalogue et un faux inventaire (memes donnees initiales que l'enonce).
 * Les scenarios s'enchainent dans l'ordre et partagent l'etat, comme la recette manuelle.
 */
@SpringBootTest
@AutoConfigureTestGrpcTransport
@ImportGrpcClients(types = {OrderServiceBlockingStub.class, OrderServiceStub.class})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OrderRecetteIntegrationTest {

    @Autowired
    OrderServiceBlockingStub orders;

    @Autowired
    OrderServiceStub ordersAsync;

    @Autowired
    FakeCatalog catalog;

    @Autowired
    FakeInventory inventory;

    @TestConfiguration(proxyBeanMethods = false)
    static class FauxServices {
        @Bean
        FakeCatalog fakeCatalog() {
            return new FakeCatalog();
        }

        @Bean
        FakeInventory fakeInventory() {
            return new FakeInventory();
        }
    }

    private static CreateOrderRequest commande(String client, Object... skuQuantite) {
        CreateOrderRequest.Builder b = CreateOrderRequest.newBuilder().setCustomer(client);
        for (int i = 0; i < skuQuantite.length; i += 2) {
            b.addLines(OrderLineRequest.newBuilder().setSku((String) skuQuantite[i]).setQuantity((Integer) skuQuantite[i + 1]));
        }
        return b.build();
    }

    @Test
    @org.junit.jupiter.api.Order(4)
    void scenario4et5_commandeCalculeLeTotalReserveLeStockEtSeRelitIdentique() {
        Order creee = orders.createOrder(commande("alice", "BOOK-001", 2, "ELEC-001", 1));

        assertThat(creee.getTotal().getAmountMinor()).isEqualTo(15570);   // 155,70 EUR
        assertThat(creee.getTotal().getCurrencyCode()).isEqualTo("EUR");
        assertThat(creee.getStatus()).isEqualTo(OrderStatus.ORDER_STATUS_CONFIRMED);
        assertThat(creee.getCreatedAt().getSeconds()).isPositive();
        assertThat(creee.getLinesList()).hasSize(2);
        assertThat(creee.getLines(0).getProductName()).isEqualTo("Clean Architecture");
        assertThat(creee.getLines(0).getUnitPrice().getAmountMinor()).isEqualTo(3290);
        assertThat(creee.getLines(0).getLineTotal().getAmountMinor()).isEqualTo(6580);
        assertThat(creee.getLines(1).getLineTotal().getAmountMinor()).isEqualTo(8990);
        assertThat(creee.getLinesList()).allSatisfy(l -> assertThat(l.getReservationId()).isNotBlank());
        assertThat(inventory.quantite("BOOK-001")).isEqualTo(8);
        assertThat(inventory.quantite("ELEC-001")).isEqualTo(4);

        // Scenario 5
        Order relue = orders.getOrder(GetOrderRequest.newBuilder().setOrderId(creee.getOrderId()).build());
        assertThat(relue).isEqualTo(creee);
    }

    @Test
    @org.junit.jupiter.api.Order(6)
    void scenario6_referenceInconnueNotFoundVenantDuCatalogue() {
        assertThatThrownBy(() -> orders.createOrder(commande("alice", "NOPE", 1)))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.NOT_FOUND);
                    assertThat(e.getStatus().getDescription()).startsWith("[catalog-service]");
                    assertThat(e.getTrailers().get(OrderException.SOURCE_SERVICE)).isEqualTo("catalog-service");
                });
    }

    @Test
    @org.junit.jupiter.api.Order(7)
    void scenario7_stockInsuffisantFailedPreconditionEtAucuneLigneReservee() {
        assertThatThrownBy(() -> orders.createOrder(commande("alice", "BOOK-001", 1, "BOOK-002", 5)))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.FAILED_PRECONDITION);
                    assertThat(e.getStatus().getDescription()).startsWith("[inventory-service]");
                    assertThat(e.getTrailers().get(OrderException.SOURCE_SERVICE)).isEqualTo("inventory-service");
                });
        assertThat(inventory.quantite("BOOK-001")).isEqualTo(8);   // la reservation de BOOK-001 a ete annulee
        assertThat(inventory.quantite("BOOK-002")).isEqualTo(3);
        assertThat(inventory.reservationsEnCours()).isEqualTo(2);  // seules les 2 lignes du scenario 4
    }

    @Test
    @org.junit.jupiter.api.Order(8)
    void scenario8_commandeSansLigneInvalidArgument() {
        assertThatThrownBy(() -> orders.createOrder(CreateOrderRequest.newBuilder().setCustomer("alice").build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
                    assertThat(e.getTrailers().get(OrderException.SOURCE_SERVICE)).isEqualTo("order-service");
                });
    }

    @Test
    @org.junit.jupiter.api.Order(9)
    void scenario9_lotValideInvalideValideDonneTroisResultatsDansLOrdre() throws Exception {
        List<PlaceOrderResult> resultats = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch fin = new CountDownLatch(1);
        StreamObserver<CreateOrderRequest> envoi = ordersAsync.placeOrders(new StreamObserver<>() {
            @Override public void onNext(PlaceOrderResult r) { resultats.add(r); }
            @Override public void onError(Throwable t) { fin.countDown(); }
            @Override public void onCompleted() { fin.countDown(); }
        });
        envoi.onNext(commande("alice", "CLOT-001", 1));
        envoi.onNext(commande("bob", "NOPE", 1));
        envoi.onNext(commande("carol", "CLOT-001", 1));
        envoi.onCompleted();

        assertThat(fin.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(resultats).hasSize(3);
        assertThat(resultats.get(0).getOrder().getCustomer()).isEqualTo("alice");
        assertThat(resultats.get(1).hasError()).isTrue();
        assertThat(resultats.get(1).getError().getCodeName()).isEqualTo("NOT_FOUND");
        assertThat(resultats.get(1).getError().getCode()).isEqualTo(Status.Code.NOT_FOUND.value());
        assertThat(resultats.get(1).getError().getSourceService()).isEqualTo("catalog-service");
        assertThat(resultats.get(2).getOrder().getCustomer()).isEqualTo("carol");
        assertThat(inventory.quantite("CLOT-001")).isEqualTo(18);
    }

    @Test
    @org.junit.jupiter.api.Order(10)
    void scenario10_catalogueIndisponibleUnavailable() {
        catalog.panne = true;
        try {
            assertThatThrownBy(() -> orders.createOrder(commande("alice", "BOOK-001", 1)))
                    .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                        assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.UNAVAILABLE);
                        assertThat(e.getTrailers().get(OrderException.SOURCE_SERVICE)).isEqualTo("catalog-service");
                    });
            assertThat(inventory.quantite("BOOK-001")).isEqualTo(8);
        } finally {
            catalog.panne = false;
        }
    }

    @Test
    @org.junit.jupiter.api.Order(11)
    void scenario11_catalogueLentDeadlineExceededApresEnviron2s() {
        catalog.delai = Duration.ofSeconds(3);
        try {
            long debut = System.nanoTime();
            assertThatThrownBy(() -> orders.createOrder(commande("alice", "BOOK-001", 1)))
                    .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                        assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.DEADLINE_EXCEEDED);
                        assertThat(e.getTrailers().get(OrderException.SOURCE_SERVICE)).isEqualTo("catalog-service");
                    });
            long ms = (System.nanoTime() - debut) / 1_000_000;
            assertThat(ms).isBetween(1900L, 2900L);   // delai par defaut de 2 s, sans attendre les 3 s du catalogue
            assertThat(inventory.quantite("BOOK-001")).isEqualTo(8);
        } finally {
            catalog.delai = Duration.ZERO;
        }
    }

    /** Faux catalog-service : memes produits que l'enonce, avec panne et lenteur pilotables. */
    static class FakeCatalog extends CatalogServiceGrpc.CatalogServiceImplBase {
        volatile boolean panne;
        volatile Duration delai = Duration.ZERO;
        private final Map<String, Product> produits = new HashMap<>();

        FakeCatalog() {
            ajouter("BOOK-001", "Clean Architecture", 3290);
            ajouter("BOOK-002", "Designing Data-Intensive Applications", 4590);
            ajouter("ELEC-001", "Clavier mecanique", 8990);
            ajouter("ELEC-002", "Souris sans fil", 2990);
            ajouter("CLOT-001", "Sweat gRPC", 3900);
        }

        private void ajouter(String sku, String nom, long centimes) {
            produits.put(sku, Product.newBuilder().setSku(sku).setName(nom)
                    .setPrice(Money.newBuilder().setCurrencyCode("EUR").setAmountMinor(centimes)).build());
        }

        @Override
        public void getProduct(GetProductRequest request, StreamObserver<Product> out) {
            if (panne) {
                out.onError(Status.UNAVAILABLE.withDescription("catalogue arrete").asRuntimeException());
                return;
            }
            if (!delai.isZero()) {
                try {
                    Thread.sleep(delai.toMillis());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            Product p = produits.get(request.getSku());
            if (p == null) {
                out.onError(Status.NOT_FOUND.withDescription("produit inconnu : " + request.getSku()).asRuntimeException());
                return;
            }
            out.onNext(p);
            out.onCompleted();
        }
    }

    /** Faux inventory-service : stock initial de l'enonce, Reserve et Release. */
    static class FakeInventory extends InventoryServiceGrpc.InventoryServiceImplBase {
        private final Map<String, Integer> stock = new HashMap<>(Map.of(
                "BOOK-001", 10, "BOOK-002", 3, "ELEC-001", 5, "ELEC-002", 0, "CLOT-001", 20));
        private final Map<String, Reservation> reservations = new HashMap<>();

        synchronized int quantite(String sku) {
            return stock.getOrDefault(sku, 0);
        }

        synchronized int reservationsEnCours() {
            return reservations.size();
        }

        @Override
        public synchronized void reserve(ReserveRequest request, StreamObserver<Reservation> out) {
            int dispo = quantite(request.getSku());
            if (dispo < request.getQuantity()) {
                out.onError(Status.FAILED_PRECONDITION
                        .withDescription("stock insuffisant pour " + request.getSku()).asRuntimeException());
                return;
            }
            stock.put(request.getSku(), dispo - request.getQuantity());
            Reservation r = Reservation.newBuilder().setReservationId(UUID.randomUUID().toString())
                    .setSku(request.getSku()).setQuantity(request.getQuantity())
                    .setRemaining(dispo - request.getQuantity()).build();
            reservations.put(r.getReservationId(), r);
            out.onNext(r);
            out.onCompleted();
        }

        @Override
        public synchronized void release(ReleaseRequest request, StreamObserver<ReleaseResponse> out) {
            Reservation r = reservations.remove(request.getReservationId());
            if (r == null) {
                out.onError(Status.NOT_FOUND.asRuntimeException());
                return;
            }
            stock.merge(r.getSku(), r.getQuantity(), Integer::sum);
            out.onNext(ReleaseResponse.newBuilder()
                    .setStock(StockLevel.newBuilder().setSku(r.getSku()).setQuantity(stock.get(r.getSku()))).build());
            out.onCompleted();
        }
    }
}
