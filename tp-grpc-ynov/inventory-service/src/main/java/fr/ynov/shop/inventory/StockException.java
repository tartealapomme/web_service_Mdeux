package fr.ynov.shop.inventory;

import io.grpc.Status;

/** Erreur metier portant le code de statut gRPC a renvoyer. */
public class StockException extends RuntimeException {

    private final Status.Code code;

    public StockException(Status.Code code, String message) {
        super(message);
        this.code = code;
    }

    public Status.Code code() {
        return code;
    }
}
