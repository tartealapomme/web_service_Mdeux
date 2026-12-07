package fr.ynov.catalogue;

import fr.ynov.catalogue.model.Produit;
import fr.ynov.catalogue.repository.ProduitRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class CatalogueApplication {

    public static void main(String[] args) {
        SpringApplication.run(CatalogueApplication.class, args);
    }

    /** Quelques produits au demarrage. */
    @Bean
    CommandLineRunner donneesDeDepart(ProduitRepository repository) {
        return args -> {
            repository.save(new Produit("Clavier mecanique", "CLAVIER-01", 49.90, 21.50, 50, "peripheriques", "01/09/2026 09h00", 1));
            repository.save(new Produit("Souris sans fil", "SOURIS-02", 19.90, 7.80, 200, "peripheriques", "01/09/2026 09h05", 1));
            repository.save(new Produit("Ecran 27 pouces", "ECRAN-03", 189.00, 120.00, 12, "ecrans", "02/09/2026 14h30", 1));
            repository.save(new Produit("Ecran 34 pouces incurve", "ECRAN-04", 399.00, 260.00, 4, "ecrans", "02/09/2026 14h45", 1));
            repository.save(new Produit("Casque audio", "CASQUE-05", 59.00, 24.00, 30, "audio", "03/09/2026 11h10", 3));
        };
    }
}
