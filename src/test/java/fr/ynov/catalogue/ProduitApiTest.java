package fr.ynov.catalogue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ProduitApiTest {

    @Autowired
    MockMvc mvc;

    private static final String BASE = "/api/v1/produits";

    private static String json(String ref, String prix, int stock) {
        return """
                {"nomProduit":"Test","reference":"%s","prixUnitaire":%s,"prixAchat":1.00,
                 "stock":%d,"categorie":"tests"}""".formatted(ref, prix, stock);
    }

    private String creer(String ref, int stock) throws Exception {
        MvcResult r = mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(json(ref, "10.00", stock)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
        String loc = r.getResponse().getHeader("Location");
        return loc.substring(loc.lastIndexOf('/') + 1);
    }

    @Test
    void creationRenvoie201SansPrixAchat() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(json("REF-001", "10.00", 5)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("EN_VENTE"))
                .andExpect(jsonPath("$.prixAchat").doesNotExist())
                .andExpect(jsonPath("$.dateCreation").exists());
    }

    @Test
    void validationRenvoie400() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(json("a", "-3", -1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erreurs.reference").exists())
                .andExpect(jsonPath("$.erreurs.prixUnitaire").exists())
                .andExpect(jsonPath("$.erreurs.stock").exists());
    }

    @Test
    void referenceEnDoubleRenvoie409() throws Exception {
        creer("DOUBLON-1", 1);
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(json("DOUBLON-1", "5.00", 1)))
                .andExpect(status().isConflict());
    }

    @Test
    void produitInconnuRenvoie404SansTraceTechnique() throws Exception {
        mvc.perform(get(BASE + "/999999"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString("NoSuchElementException"))))
                .andExpect(content().string(not(containsString("at fr.ynov"))));
    }

    @Test
    void idInvalideRenvoie400() throws Exception {
        mvc.perform(get(BASE + "/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void modificationPutPuisSuppressionDelete() throws Exception {
        String id = creer("PUT-001", 3);
        mvc.perform(put(BASE + "/" + id).contentType(MediaType.APPLICATION_JSON).content(json("PUT-001", "99.00", 7)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(7));
        mvc.perform(delete(BASE + "/" + id)).andExpect(status().isNoContent());
        mvc.perform(get(BASE + "/" + id)).andExpect(status().isNotFound());
        mvc.perform(delete(BASE + "/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void putSurIdInconnuRenvoie404() throws Exception {
        mvc.perform(put(BASE + "/999999").contentType(MediaType.APPLICATION_JSON).content(json("X-0001", "1.00", 1)))
                .andExpect(status().isNotFound());
    }

    @Test
    void getNePeutPlusSupprimer() throws Exception {
        String id = creer("GET-DEL", 1);
        mvc.perform(get("/api/deleteProduit").param("id", id)).andExpect(status().isNotFound());
        mvc.perform(get(BASE + "/" + id)).andExpect(status().isOk());
    }

    @Test
    void sortieDeStockEtStockInsuffisant() throws Exception {
        String id = creer("STOCK-1", 5);
        mvc.perform(post(BASE + "/" + id + "/sorties-stock").contentType(MediaType.APPLICATION_JSON).content("{\"quantite\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(3));
        mvc.perform(post(BASE + "/" + id + "/sorties-stock").contentType(MediaType.APPLICATION_JSON).content("{\"quantite\":10}"))
                .andExpect(status().isConflict());
        mvc.perform(post(BASE + "/" + id + "/sorties-stock").contentType(MediaType.APPLICATION_JSON).content("{\"quantite\":3}"))
                .andExpect(jsonPath("$.stock").value(0))
                .andExpect(jsonPath("$.statut").value("EPUISE"));
        mvc.perform(post(BASE + "/" + id + "/sorties-stock").contentType(MediaType.APPLICATION_JSON).content("{\"quantite\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rechercheParCategorieEtMotCle() throws Exception {
        creer("SEARCH-1", 1);
        mvc.perform(get(BASE).param("categorie", "tests").param("q", "TES"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].reference").value("SEARCH-1"));
        mvc.perform(get(BASE).param("categorie", "inexistante"))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(BASE).param("sort", "champInconnu,asc")).andExpect(status().isBadRequest());
    }

    @Test
    void endpointFuiteSupprimeEtStatistiquesSansConfig() throws Exception {
        mvc.perform(get("/api/tout")).andExpect(status().isNotFound());
        mvc.perform(get(BASE + "/statistiques"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("jdbc"))))
                .andExpect(content().string(not(containsString("versionJava"))));
    }
}
