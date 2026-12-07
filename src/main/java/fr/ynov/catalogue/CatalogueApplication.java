package fr.ynov.catalogue;

import fr.ynov.catalogue.model.Produit;
import fr.ynov.catalogue.model.Statut;
import fr.ynov.catalogue.repository.ProduitRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;

import java.math.BigDecimal;

@SpringBootApplication
public class CatalogueApplication {

    public static void main(String[] args) {
        SpringApplication.run(CatalogueApplication.class, args);
    }

    /** Quelques produits au demarrage (desactive pour le profil "test"). */
    @Bean
    @Profile("!test")
    CommandLineRunner donneesDeDepart(ProduitRepository repository) {
        return args -> {
            repository.save(new Produit("Clavier mecanique", "CLAVIER-01", bd("49.90"), bd("21.50"), 50, "peripheriques", Statut.EN_VENTE));
            repository.save(new Produit("Souris sans fil", "SOURIS-02", bd("19.90"), bd("7.80"), 200, "peripheriques", Statut.EN_VENTE));
            repository.save(new Produit("Ecran 27 pouces", "ECRAN-03", bd("189.00"), bd("120.00"), 12, "ecrans", Statut.EN_VENTE));
            repository.save(new Produit("Ecran 34 pouces incurve", "ECRAN-04", bd("399.00"), bd("260.00"), 4, "ecrans", Statut.EN_VENTE));
            repository.save(new Produit("Casque audio", "CASQUE-05", bd("59.00"), bd("24.00"), 30, "audio", Statut.RETIRE));
        };
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }
}
