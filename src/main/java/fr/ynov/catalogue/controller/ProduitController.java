package fr.ynov.catalogue.controller;

import fr.ynov.catalogue.model.Produit;
import fr.ynov.catalogue.repository.ProduitRepository;
import fr.ynov.catalogue.service.ProduitService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
public class ProduitController {

    @Autowired
    ProduitService service;

    @Autowired
    ProduitRepository repo;

    @Value("${spring.datasource.url}")
    String urlBase;

    @Value("${spring.datasource.username}")
    String utilisateurBase;

    @GetMapping("/api/getAllProduits")
    public List<Produit> getAllProduits() {
        return service.tous();
    }

    @GetMapping("/api/getProduitById")
    public Object getProduitById(@RequestParam Long id) {
        try {
            return service.trouver(id);
        } catch (Exception e) {
            Map<String, Object> erreur = new HashMap<>();
            erreur.put("status", "error");
            erreur.put("message", e.toString());
            return erreur;
        }
    }

    @PostMapping("/api/createProduit")
    public Map<String, Object> createProduit(@RequestBody Produit produit) {
        return service.creer(produit);
    }

    @PostMapping("/api/updateProduit")
    public ResponseEntity<Object> updateProduit(@RequestBody Produit produit) {
        return service.modifier(produit);
    }

    @GetMapping("/api/deleteProduit")
    public String deleteProduit(@RequestParam Long id) {
        repo.deleteById(id);
        return "Produit supprime";
    }

    @PostMapping("/api/searchProduits")
    public List<Produit> searchProduits(@RequestBody Map<String, String> criteres) {
        return service.chercher(criteres.get("categorie"), criteres.get("motCle"));
    }

    @GetMapping("/api/Produit/decrementerStock")
    public Object decrementerStock(@RequestParam Long id, @RequestParam int qte) {
        Produit p = repo.findById(id).get();
        p.setStock(p.getStock() - qte);
        repo.save(p);
        Map<String, Object> resultat = new HashMap<>();
        resultat.put("status", "ok");
        resultat.put("stock_restant", p.getStock());
        return resultat;
    }

    @GetMapping("/api/tout")
    public Map<String, Object> tout() {
        List<Produit> produits = repo.findAll();
        double valeurStock = 0;
        for (Produit p : produits) {
            valeurStock = valeurStock + p.getPrixAchat() * p.getStock();
        }
        Map<String, Object> statistiques = new HashMap<>();
        statistiques.put("nombreProduits", produits.size());
        statistiques.put("valeurStockAuPrixAchat", valeurStock);
        Map<String, Object> configuration = new HashMap<>();
        configuration.put("baseDeDonnees", urlBase);
        configuration.put("utilisateurTechnique", utilisateurBase);
        configuration.put("versionJava", System.getProperty("java.version"));
        Map<String, Object> resultat = new HashMap<>();
        resultat.put("produits", produits);
        resultat.put("statistiques", statistiques);
        resultat.put("configuration", configuration);
        return resultat;
    }
}
