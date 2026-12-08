package fr.ynov.catalogue.controller;

import fr.ynov.catalogue.dto.ProduitRequest;
import fr.ynov.catalogue.dto.ProduitResponse;
import fr.ynov.catalogue.dto.SortieStockRequest;
import fr.ynov.catalogue.dto.StatistiquesResponse;
import fr.ynov.catalogue.service.ProduitService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/produits")
public class ProduitController {

    private final ProduitService service;

    public ProduitController(ProduitService service) {
        this.service = service;
    }

    @GetMapping
    public Page<ProduitResponse> lister(@RequestParam(required = false) String categorie,
                                        @RequestParam(required = false) String q,
                                        @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return service.rechercher(categorie, q, pageable).map(ProduitResponse::from);
    }

    @GetMapping("/statistiques")
    public StatistiquesResponse statistiques() {
        return service.statistiques();
    }

    @GetMapping("/{id}")
    public ProduitResponse obtenir(@PathVariable Long id) {
        return ProduitResponse.from(service.trouver(id));
    }

    @PostMapping
    public ResponseEntity<ProduitResponse> creer(@Valid @RequestBody ProduitRequest requete) {
        ProduitResponse cree = ProduitResponse.from(service.creer(requete));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").build(cree.id());
        return ResponseEntity.created(location).body(cree);
    }

    @PutMapping("/{id}")
    public ProduitResponse modifier(@PathVariable Long id, @Valid @RequestBody ProduitRequest requete) {
        return ProduitResponse.from(service.modifier(id, requete));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/sorties-stock")
    public ProduitResponse sortirStock(@PathVariable Long id, @Valid @RequestBody SortieStockRequest requete) {
        return ProduitResponse.from(service.sortirStock(id, requete.quantite()));
    }
}
