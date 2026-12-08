package fr.ynov.catalogue.exception;

public class StockInsuffisantException extends RuntimeException {
    public StockInsuffisantException(int disponible, int demande) {
        super("Stock insuffisant : " + disponible + " disponible(s), " + demande + " demande(s)");
    }
}
