package fr.ynov.catalogue.service;

import fr.ynov.catalogue.dto.ProduitRequest;
import fr.ynov.catalogue.dto.StatistiquesResponse;
import fr.ynov.catalogue.exception.ProduitIntrouvableException;
import fr.ynov.catalogue.exception.ReferenceDejaUtiliseeException;
import fr.ynov.catalogue.exception.StockInsuffisantException;
import fr.ynov.catalogue.model.Produit;
import fr.ynov.catalogue.model.Statut;
import fr.ynov.catalogue.repository.ProduitRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProduitService {

    private final ProduitRepository repo;

    public ProduitService(ProduitRepository repo) {
        this.repo = repo;
    }

    public Page<Produit> rechercher(String categorie, String q, Pageable pageable) {
        String cat = (categorie == null || categorie.isBlank()) ? null : categorie;
        String motif = (q == null || q.isBlank()) ? null : "%" + q.trim().toLowerCase() + "%";
        return repo.rechercher(cat, motif, pageable);
    }

    public Produit trouver(Long id) {
        return repo.findById(id).orElseThrow(() -> new ProduitIntrouvableException(id));
    }

    @Transactional
    public Produit creer(ProduitRequest r) {
        if (repo.existsByReference(r.reference())) {
            throw new ReferenceDejaUtiliseeException(r.reference());
        }
        Produit p = new Produit(r.nomProduit(), r.reference(), r.prixUnitaire(), r.prixAchat(),
                r.stock(), r.categorie(), r.statut() != null ? r.statut() : Statut.EN_VENTE);
        return repo.save(p);
    }

    @Transactional
    public Produit modifier(Long id, ProduitRequest r) {
        Produit p = trouver(id);
        if (!p.getReference().equals(r.reference()) && repo.existsByReference(r.reference())) {
            throw new ReferenceDejaUtiliseeException(r.reference());
        }
        p.setNomProduit(r.nomProduit());
        p.setReference(r.reference());
        p.setPrixUnitaire(r.prixUnitaire());
        p.setPrixAchat(r.prixAchat());
        p.setStock(r.stock());
        p.setCategorie(r.categorie());
        if (r.statut() != null) {
            p.setStatut(r.statut());
        }
        return p;
    }

    @Transactional
    public void supprimer(Long id) {
        repo.delete(trouver(id));
    }

    @Transactional
    public Produit sortirStock(Long id, int quantite) {
        Produit p = repo.findByIdForUpdate(id).orElseThrow(() -> new ProduitIntrouvableException(id));
        if (p.getStock() < quantite) {
            throw new StockInsuffisantException(p.getStock(), quantite);
        }
        p.setStock(p.getStock() - quantite);
        if (p.getStock() == 0 && p.getStatut() == Statut.EN_VENTE) {
            p.setStatut(Statut.EPUISE);
        }
        return p;
    }

    public StatistiquesResponse statistiques() {
        return new StatistiquesResponse(repo.count(), repo.valeurStockPrixVente());
    }
}
