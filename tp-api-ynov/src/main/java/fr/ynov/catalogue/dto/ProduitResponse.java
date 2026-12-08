package fr.ynov.catalogue.dto;

import fr.ynov.catalogue.model.Produit;
import fr.ynov.catalogue.model.Statut;

import java.math.BigDecimal;
import java.time.Instant;

/** Representation publique : le prix d'achat (donnee interne) n'est pas expose. */
public record ProduitResponse(
        Long id,
        String nomProduit,
        String reference,
        BigDecimal prixUnitaire,
        int stock,
        String categorie,
        Statut statut,
        Instant dateCreation) {

    public static ProduitResponse from(Produit p) {
        return new ProduitResponse(p.getId(), p.getNomProduit(), p.getReference(), p.getPrixUnitaire(),
                p.getStock(), p.getCategorie(), p.getStatut(), p.getDateCreation());
    }
}
