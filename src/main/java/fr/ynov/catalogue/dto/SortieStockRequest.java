package fr.ynov.catalogue.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record SortieStockRequest(@NotNull @Positive Integer quantite) {
}
