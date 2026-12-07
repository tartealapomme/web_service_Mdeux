# catalogue-api — TP : trouver et corriger les problèmes de l'API

Lancer : `mvn spring-boot:run` (port 8088) — tests : `mvn test`.

## Problèmes identifiés → corrections

| # | Problème | Correction |
|---|----------|-----------|
| 1 | URLs avec verbes (`/api/getAllProduits`, `/api/createProduit`…), casse incohérente (`/api/Produit/...`) | Ressource `/api/v1/produits` (nom au pluriel, versionnée), verbe porté par la méthode HTTP |
| 2 | `GET /api/deleteProduit` et `GET .../decrementerStock` modifient des données (non sûr, déclenchable par un prefetch/lien) | `DELETE /{id}` (204) et `POST /{id}/sorties-stock` |
| 3 | `POST /updateProduit` : `save()` sans vérifier l'id → crée un doublon ou écrase `dateCreation`/`id` | `PUT /{id}` sur un produit existant (404 sinon), id et date non modifiables |
| 4 | `POST /searchProduits` pour une lecture ; filtrage en mémoire sur `findAll()` | `GET /produits?categorie=&q=` avec requête JPQL + pagination/tri |
| 5 | `/api/tout` expose URL de la base, utilisateur technique, version Java, et tout le catalogue | Supprimé ; `/produits/statistiques` ne renvoie que des agrégats métier |
| 6 | Erreurs renvoyées en 200 avec `e.toString()` ; `Optional.get()` → 500 ; stacktrace activée dans `application.properties` | `@RestControllerAdvice` (RFC 9457 `ProblemDetail`) : 400/404/409/500 propres, `include-stacktrace=never` |
| 7 | Entité JPA exposée directement ; `prixAchat` (donnée interne) publié | DTO `ProduitRequest` / `ProduitResponse` ; `prixAchat` jamais renvoyé |
| 8 | Aucune validation (prix négatif, stock négatif, nom vide…) | Bean Validation (`@Valid`) → 400 avec détail par champ |
| 9 | Champ `prix_unitaire` (snake_case) mélangé à du camelCase ; `double` pour l'argent | `prixUnitaire`, `BigDecimal` |
| 10 | `statutCode` entier magique ; `dateCreation` en `String` « 01/09/2026 09h00 » | `enum Statut` (`EN_VENTE`, `EPUISE`, `RETIRE`) ; `Instant` ISO-8601 |
| 11 | Création renvoie 200 + enveloppe `{status,message,data}` ; formats de réponse hétérogènes | 201 + en-tête `Location` + ressource ; erreurs en `ProblemDetail` |
| 12 | Stock pouvant devenir négatif, lecture-modification-écriture non atomique | Verrou pessimiste + 409 si stock insuffisant ; passage auto à `EPUISE` ; `@Version` |
| 13 | Référence non unique | Contrainte d'unicité + 409 |
| 14 | `@Autowired` sur champs ; contrôleur qui appelle directement le repository | Injection par constructeur ; couches contrôleur → service (`@Transactional`) → repository |
| 15 | Aucun test | `ProduitApiTest` (MockMvc) |

## Hors périmètre
Pas d'authentification : à ajouter (Spring Security) avant toute mise en production, surtout pour les écritures.
