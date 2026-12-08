package fr.ynov.shop.order;

import fr.ynov.shop.proto.catalog.v1.Product;
import fr.ynov.shop.proto.common.v1.Money;
import fr.ynov.shop.proto.inventory.v1.Reservation;
import fr.ynov.shop.proto.order.v1.CreateOrderRequest;
import fr.ynov.shop.proto.order.v1.GetOrderRequest;
import fr.ynov.shop.proto.order.v1.Order;
import fr.ynov.shop.proto.order.v1.OrderLineRequest;
import fr.ynov.shop.proto.order.v1.OrderServiceGrpc.OrderServiceBlockingStub;
import fr.ynov.shop.proto.order.v1.OrderServiceGrpc.OrderServiceStub;
import fr.ynov.shop.proto.order.v1.PlaceOrderResult;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.client.ImportGrpcClients;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Les deux autres services sont remplaces par des doublures (@MockitoBean) et le transport est en memoire :
 * aucun autre service n'est demarre et aucun port reseau n'est ouvert.
 */
@SpringBootTest
@AutoConfigureTestGrpcTransport
@ImportGrpcClients(types = {OrderServiceBlockingStub.class, OrderServiceStub.class})
class OrderServiceTest {

    @Autowired
    OrderServiceBlockingStub orders;

    @Autowired
    OrderServiceStub ordersAsync;

    @MockitoBean
    CatalogClient catalog;

    @MockitoBean
    InventoryClient inventory;

    private static Product produit(String sku, String nom, long centimes) {
        return Product.newBuilder().setSku(sku).setName(nom)
                .setPrice(Money.newBuilder().setCurrencyCode("EUR").setAmountMinor(centimes)).build();
    }

    private static Reservation reservation(String id, String sku, int quantite) {
        return Reservation.newBuilder().setReservationId(id).setSku(sku).setQuantity(quantite).build();
    }

    private static CreateOrderRequest commande(String client, Object... skuQuantite) {
        CreateOrderRequest.Builder b = CreateOrderRequest.newBuilder().setCustomer(client);
        for (int i = 0; i < skuQuantite.length; i += 2) {
            b.addLines(OrderLineRequest.newBuilder().setSku((String) skuQuantite[i]).setQuantity((Integer) skuQuantite[i + 1]));
        }
        return b.build();
    }

    private void catalogueEtStockNominaux() {
        when(catalog.getProduct("BOOK-001")).thenReturn(produit("BOOK-001", "Clean Architecture", 3290));
        when(catalog.getProduct("ELEC-001")).thenReturn(produit("ELEC-001", "Clavier mecanique", 8990));
        when(inventory.reserve("BOOK-001", 2)).thenReturn(reservation("R1", "BOOK-001", 2));
        when(inventory.reserve("ELEC-001", 1)).thenReturn(reservation("R2", "ELEC-001", 1));
    }

    private static void assertCode(Throwable e, Status.Code attendu) {
        assertThat(e).isInstanceOfSatisfying(StatusRuntimeException.class,
                s -> assertThat(s.getStatus().getCode()).isEqualTo(attendu));
    }

    @Test
    void creerUneCommandeCalculeLesMontants() {
        catalogueEtStockNominaux();

        Order order = orders.createOrder(commande("alice", "BOOK-001", 2, "ELEC-001", 1));

        assertThat(order.getOrderId()).isNotBlank();
        assertThat(order.getTotal().getAmountMinor()).isEqualTo(15570);   // 2 x 32,90 + 89,90
        assertThat(order.getLinesList()).hasSize(2);
        assertThat(order.getLines(0).getProductName()).isEqualTo("Clean Architecture");
        assertThat(order.getLines(0).getLineTotal().getAmountMinor()).isEqualTo(6580);
        assertThat(order.getLines(0).getReservationId()).isEqualTo("R1");
        assertThat(order.getCreatedAt().getSeconds()).isPositive();
    }

    @Test
    void consulterUneCommandeLaRenvoieIdentique() {
        catalogueEtStockNominaux();
        Order creee = orders.createOrder(commande("alice", "BOOK-001", 2, "ELEC-001", 1));

        Order relue = orders.getOrder(GetOrderRequest.newBuilder().setOrderId(creee.getOrderId()).build());

        assertThat(relue).isEqualTo(creee);
    }

    @Test
    void commandeInconnueRenvoieNotFound() {
        assertThatThrownBy(() -> orders.getOrder(GetOrderRequest.newBuilder().setOrderId("ORD-9999").build()))
                .satisfies(e -> assertCode(e, Status.Code.NOT_FOUND));
    }

    @Test
    void referenceInconnueRenvoieNotFoundEtIdentifieLeCatalogue() {
        when(catalog.getProduct("NOPE")).thenThrow(
                new OrderException(Status.Code.NOT_FOUND, "produit inconnu : NOPE", CatalogClient.SERVICE));

        assertThatThrownBy(() -> orders.createOrder(commande("alice", "NOPE", 1)))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.NOT_FOUND);
                    assertThat(e.getStatus().getDescription()).contains("catalog-service");
                    assertThat(e.getTrailers().get(OrderException.SOURCE_SERVICE)).isEqualTo("catalog-service");
                });
        verify(inventory, never()).reserve(anyString(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void uneLigneNonServieAnnuleLesReservationsDejaFaites() {
        when(catalog.getProduct("BOOK-001")).thenReturn(produit("BOOK-001", "Clean Architecture", 3290));
        when(catalog.getProduct("BOOK-002")).thenReturn(produit("BOOK-002", "DDIA", 4590));
        when(inventory.reserve("BOOK-001", 1)).thenReturn(reservation("R1", "BOOK-001", 1));
        when(inventory.reserve("BOOK-002", 5)).thenThrow(new OrderException(
                Status.Code.FAILED_PRECONDITION, "stock insuffisant pour BOOK-002", InventoryClient.SERVICE));

        assertThatThrownBy(() -> orders.createOrder(commande("alice", "BOOK-001", 1, "BOOK-002", 5)))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.FAILED_PRECONDITION);
                    assertThat(e.getStatus().getDescription()).contains("inventory-service");
                });
        verify(inventory).release("R1");   // BOOK-001 rendu : aucune ligne n'est restee reservee
    }

    @Test
    void commandeSansLigneRenvoieInvalidArgument() {
        assertThatThrownBy(() -> orders.createOrder(CreateOrderRequest.newBuilder().setCustomer("alice").build()))
                .satisfies(e -> assertCode(e, Status.Code.INVALID_ARGUMENT));
    }

    @Test
    void commandeSansClientOuQuantiteInvalideRenvoieInvalidArgument() {
        assertThatThrownBy(() -> orders.createOrder(commande("", "BOOK-001", 1)))
                .satisfies(e -> assertCode(e, Status.Code.INVALID_ARGUMENT));
        assertThatThrownBy(() -> orders.createOrder(commande("alice", "BOOK-001", 0)))
                .satisfies(e -> assertCode(e, Status.Code.INVALID_ARGUMENT));
    }

    @Test
    void erreurDuCatalogueIndisponibleRestePropagee() {
        when(catalog.getProduct("BOOK-001")).thenThrow(
                new OrderException(Status.Code.UNAVAILABLE, "no connection", CatalogClient.SERVICE));
        assertThatThrownBy(() -> orders.createOrder(commande("alice", "BOOK-001", 1)))
                .satisfies(e -> assertCode(e, Status.Code.UNAVAILABLE));
    }

    @Test
    void lotDeCommandesUnEchecNInterrompPasLeFlux() throws Exception {
        when(catalog.getProduct("BOOK-001")).thenReturn(produit("BOOK-001", "Clean Architecture", 3290));
        when(catalog.getProduct("NOPE")).thenThrow(
                new OrderException(Status.Code.NOT_FOUND, "produit inconnu : NOPE", CatalogClient.SERVICE));
        when(inventory.reserve("BOOK-001", 1)).thenReturn(reservation("R1", "BOOK-001", 1));

        List<PlaceOrderResult> resultats = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch fin = new CountDownLatch(1);
        StreamObserver<CreateOrderRequest> envoi = ordersAsync.placeOrders(new StreamObserver<>() {
            @Override public void onNext(PlaceOrderResult r) { resultats.add(r); }
            @Override public void onError(Throwable t) { fin.countDown(); }
            @Override public void onCompleted() { fin.countDown(); }
        });
        envoi.onNext(commande("alice", "BOOK-001", 1));
        envoi.onNext(commande("bob", "NOPE", 1));
        envoi.onNext(commande("carol", "BOOK-001", 1));
        envoi.onCompleted();

        assertThat(fin.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(resultats).hasSize(3);
        assertThat(resultats.get(0).hasOrder()).isTrue();
        assertThat(resultats.get(1).hasError()).isTrue();
        assertThat(resultats.get(1).getError().getCodeName()).isEqualTo("NOT_FOUND");
        assertThat(resultats.get(1).getError().getSourceService()).isEqualTo("catalog-service");
        assertThat(resultats.get(2).hasOrder()).isTrue();
    }
}
