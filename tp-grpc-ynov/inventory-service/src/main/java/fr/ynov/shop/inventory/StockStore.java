package fr.ynov.shop.inventory;

import io.grpc.Status;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Stock en memoire. Toutes les operations sont synchronisees sur l'instance :
 * deux reservations simultanees ne peuvent jamais produire un stock negatif.
 */
@Component
public class StockStore {

    public record Reservation(String id, String sku, int quantity) {
    }

    private final Map<String, Integer> stock = new HashMap<>();
    private final Map<String, Reservation> reservations = new HashMap<>();

    public StockStore() {
        stock.put("BOOK-001", 10);
        stock.put("BOOK-002", 3);
        stock.put("ELEC-001", 5);
        stock.put("ELEC-002", 0);
        stock.put("CLOT-001", 20);
    }

    public synchronized int quantity(String sku) {
        return stock.getOrDefault(sku, 0);
    }

    public synchronized Reservation reserve(String sku, int quantity) {
        if (sku.isBlank()) {
            throw new StockException(Status.Code.INVALID_ARGUMENT, "la reference (sku) est obligatoire");
        }
        if (quantity <= 0) {
            throw new StockException(Status.Code.INVALID_ARGUMENT, "la quantite doit etre strictement positive");
        }
        int disponible = quantity(sku);
        if (disponible < quantity) {
            throw new StockException(Status.Code.FAILED_PRECONDITION,
                    "stock insuffisant pour " + sku + " : " + disponible + " disponible(s), " + quantity + " demande(s)");
        }
        stock.put(sku, disponible - quantity);
        Reservation reservation = new Reservation(UUID.randomUUID().toString(), sku, quantity);
        reservations.put(reservation.id(), reservation);
        return reservation;
    }

    /** Annule une reservation et remet les unites en stock. */
    public synchronized Reservation release(String reservationId) {
        Reservation reservation = reservations.remove(reservationId);
        if (reservation == null) {
            throw new StockException(Status.Code.NOT_FOUND, "reservation inconnue : " + reservationId);
        }
        stock.merge(reservation.sku(), reservation.quantity(), Integer::sum);
        return reservation;
    }

    /** Applique toutes les lignes d'un coup. Renvoie le niveau final de chaque reference concernee. */
    public synchronized Map<String, Integer> restock(Map<String, Integer> totalParReference) {
        Map<String, Integer> niveaux = new HashMap<>();
        totalParReference.forEach((sku, ajout) -> niveaux.put(sku, stock.merge(sku, ajout, Integer::sum)));
        return niveaux;
    }
}
