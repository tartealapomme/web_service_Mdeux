package fr.ynov.catalogue.repository;

import fr.ynov.catalogue.model.Produit;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;

public interface ProduitRepository extends JpaRepository<Produit, Long> {

    boolean existsByReference(String reference);

    @Query("""
            select p from Produit p
            where (:categorie is null or p.categorie = :categorie)
              and (:motif is null or lower(p.nomProduit) like :motif)
            """)
    Page<Produit> rechercher(@Param("categorie") String categorie, @Param("motif") String motif, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Produit p where p.id = :id")
    Optional<Produit> findByIdForUpdate(@Param("id") Long id);

    @Query("select coalesce(sum(p.prixUnitaire * p.stock), 0) from Produit p")
    BigDecimal valeurStockPrixVente();
}
