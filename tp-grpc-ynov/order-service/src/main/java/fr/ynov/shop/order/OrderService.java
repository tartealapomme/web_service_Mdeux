package fr.ynov.shop.order;

import fr.ynov.shop.proto.catalog.v1.Product;
import fr.ynov.shop.proto.common.v1.Money;
import fr.ynov.shop.proto.inventory.v1.Reservation;
import fr.ynov.shop.proto.order.v1.CreateOrderRequest;
import fr.ynov.shop.proto.order.v1.Order;
import fr.ynov.shop.proto.order.v1.OrderLine;
import fr.ynov.shop.proto.order.v1.OrderLineRequest;
import fr.ynov.shop.proto.order.v1.OrderStatus;
import io.grpc.Status;
import com.google.protobuf.Timestamp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final String DEVISE = "EUR";

    private final CatalogClient catalog;
    private final InventoryClient inventory;
    private final Map<String, Order> orders = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public OrderService(CatalogClient catalog, InventoryClient inventory) {
        this.catalog = catalog;
        this.inventory = inventory;
    }

    public Order create(CreateOrderRequest request) {
        validate(request);

        // 1. Toutes les lignes sont verifiees aupres du catalogue AVANT toute reservation.
        List<Product> produits = new ArrayList<>();
        for (OrderLineRequest ligne : request.getLinesList()) {
            produits.add(catalog.getProduct(ligne.getSku()));
        }

        // 2. Reservation ligne par ligne ; au premier echec, on annule celles deja faites (tout ou rien).
        List<Reservation> reservations = new ArrayList<>();
        try {
            for (OrderLineRequest ligne : request.getLinesList()) {
                reservations.add(inventory.reserve(ligne.getSku(), ligne.getQuantity()));
            }
        } catch (OrderException e) {
            annuler(reservations);
            throw e;
        }

        // 3. Montants et enregistrement.
        Order.Builder commande = Order.newBuilder()
                .setOrderId("ORD-%04d".formatted(sequence.incrementAndGet()))
                .setCustomer(request.getCustomer())
                .setStatus(OrderStatus.ORDER_STATUS_CONFIRMED)
                .setCreatedAt(maintenant());
        long total = 0;
        for (int i = 0; i < produits.size(); i++) {
            Product produit = produits.get(i);
            int quantite = request.getLines(i).getQuantity();
            long totalLigne = Math.multiplyExact(produit.getPrice().getAmountMinor(), (long) quantite);
            total = Math.addExact(total, totalLigne);
            commande.addLines(OrderLine.newBuilder()
                    .setSku(produit.getSku())
                    .setProductName(produit.getName())
                    .setUnitPrice(produit.getPrice())
                    .setQuantity(quantite)
                    .setLineTotal(argent(totalLigne))
                    .setReservationId(reservations.get(i).getReservationId()));
        }
        Order order = commande.setTotal(argent(total)).build();
        orders.put(order.getOrderId(), order);
        return order;
    }

    public Order get(String orderId) {
        Order order = orders.get(orderId);
        if (order == null) {
            throw OrderException.local(Status.Code.NOT_FOUND, "commande inconnue : " + orderId);
        }
        return order;
    }

    private void validate(CreateOrderRequest request) {
        if (request.getCustomer().isBlank()) {
            throw OrderException.local(Status.Code.INVALID_ARGUMENT, "le client est obligatoire");
        }
        if (request.getLinesCount() == 0) {
            throw OrderException.local(Status.Code.INVALID_ARGUMENT, "une commande doit contenir au moins une ligne");
        }
        for (OrderLineRequest ligne : request.getLinesList()) {
            if (ligne.getSku().isBlank() || ligne.getQuantity() <= 0) {
                throw OrderException.local(Status.Code.INVALID_ARGUMENT,
                        "chaque ligne doit avoir une reference et une quantite > 0");
            }
        }
    }

    private void annuler(List<Reservation> reservations) {
        for (Reservation r : reservations) {
            try {
                inventory.release(r.getReservationId());
            } catch (RuntimeException e) {
                log.error("Impossible d'annuler la reservation {} ({}) : {}", r.getReservationId(), r.getSku(), e.getMessage());
            }
        }
    }

    private static Money argent(long centimes) {
        return Money.newBuilder().setCurrencyCode(DEVISE).setAmountMinor(centimes).build();
    }

    private static Timestamp maintenant() {
        Instant now = Instant.now();
        return Timestamp.newBuilder().setSeconds(now.getEpochSecond()).setNanos(now.getNano()).build();
    }
}
