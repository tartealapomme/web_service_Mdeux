package fr.ynov.catalogue.dto;

import fr.ynov.catalogue.model.Statut;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Corps des requetes de creation / modification. L'id et la date de creation ne sont pas modifiables par le client. */
public record ProduitRequest(
        @NotBlank @Size(max = 150) String nomProduit,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9-]{3,30}", message = "3 a 30 caracteres alphanumeriques ou '-'") String reference,
        @NotNull @DecimalMin("0.01") BigDecimal prixUnitaire,
        @NotNull @DecimalMin("0.00") BigDecimal prixAchat,
        @NotNull @PositiveOrZero Integer stock,
        @NotBlank @Size(max = 50) String categorie,
        Statut statut) {
}
