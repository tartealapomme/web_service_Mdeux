package fr.ynov.catalogue.exception;

public class ProduitIntrouvableException extends RuntimeException {
    public ProduitIntrouvableException(Long id) {
        super("Produit " + id + " introuvable");
    }
}
