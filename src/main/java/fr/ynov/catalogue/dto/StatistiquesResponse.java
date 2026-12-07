package fr.ynov.catalogue.dto;

import java.math.BigDecimal;

public record StatistiquesResponse(long nombreProduits, BigDecimal valeurStockPrixVente) {
}
