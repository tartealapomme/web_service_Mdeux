package fr.ynov.catalogue.service;

import fr.ynov.catalogue.model.Produit;
import fr.ynov.catalogue.repository.ProduitRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ProduitService {

    @Autowired
    ProduitRepository repo;

    public List<Produit> tous() {
        return repo.findAll();
    }

    public Produit trouver(Long id) {
        return repo.findById(id).get();
    }

    public Map<String, Object> creer(Produit p) {
        p.setDateCreation(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH'h'mm")));
        repo.save(p);
        Map<String, Object> resultat = new HashMap<>();
        resultat.put("status", "ok");
        resultat.put("message", "Produit cree");
        resultat.put("data", p);
        return resultat;
    }

    public ResponseEntity<Object> modifier(Produit p) {
        Produit sauve = repo.save(p);
        return ResponseEntity.ok(sauve);
    }

    public List<Produit> chercher(String categorie, String motCle) {
        List<Produit> resultat = new ArrayList<>();
        for (Produit p : repo.findAll()) {
            boolean ok = true;
            if (categorie != null && !categorie.equals(p.getCategorie())) {
                ok = false;
            }
            if (motCle != null && !p.getNomProduit().toLowerCase().contains(motCle.toLowerCase())) {
                ok = false;
            }
            if (ok) {
                resultat.add(p);
            }
        }
        return resultat;
    }
}
