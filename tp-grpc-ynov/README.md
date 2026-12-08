# TP gRPC — boutique en microservices (réalisation)

Énoncé : [`TP-gRPC-Spring-enonce-v1.1.md`](TP-gRPC-Spring-enonce-v1.1.md).

## Structure

| Projet | Rôle | Port |
|---|---|---|
| `shop-proto` | Contrats `.proto` versionnés (`v1`), publiés en jar | — |
| `catalog-service` | Produits : `GetProduct` (unary), `ListProducts` (server streaming) | 9091 |
| `inventory-service` | Stock : `GetStock`, `Reserve`, `Release` (unary), `Restock` (client streaming) | 9092 |
| `order-service` | Commandes : `CreateOrder`, `GetOrder` (unary), `PlaceOrders` (bidirectionnel) ; client des deux autres | 9093 |

## Prérequis
JDK 21, Maven 3.9+, accès à Maven Central, `grpcurl` pour la recette. Spring Boot **4.2.0** (support gRPC natif, `spring-boot-starter-grpc-*`).

## Build et tests
```
mvn verify          # depuis ce dossier : shop-proto, puis les 3 services (tests inclus)
```
`shop-proto` doit être installé pour être utilisé seul par un service : `cd shop-proto && mvn install`.
Les tests utilisent le transport en mémoire (`@AutoConfigureTestGrpcTransport` / `grpc-inprocess`) : aucun port ouvert, aucun autre service démarré.

## Lancer les services (3 terminaux)
```
cd catalog-service   && mvn spring-boot:run
cd inventory-service && mvn spring-boot:run
cd order-service     && mvn spring-boot:run
```
Configuration d'`order-service` (variables d'environnement) : `CATALOG_ADDRESS` (défaut `static://localhost:9091`), `INVENTORY_ADDRESS` (défaut `static://localhost:9092`), `ORDER_REMOTE_CALL_TIMEOUT` (défaut `2s`).
Configuration de `catalog-service` : `CATALOG_ARTIFICIAL_DELAY` (défaut `0s`) pour simuler un catalogue lent.

## Choix de conception
- **Contrats** : un `.proto` par domaine + `common` (types partagés) ; packages `shop.<domaine>.v1`. Les montants sont des `Money` en centimes (`int64`), jamais de flottant. Modifier un contrat = republier `shop-proto` (nouvelle version), sans toucher au code des services.
- **Logs d'appels** : un `ServerInterceptor` global (`@GlobalServerInterceptor`) trace méthode, code de retour et durée — le code métier n'est pas modifié.
- **Concurrence (inventory)** : toutes les opérations de stock sont synchronisées → jamais de stock négatif (test à 12 clients simultanés).
- **Réapprovisionnement** : les lignes sont validées au fil du flux mais appliquées seulement à la fin ; un flux invalide ou interrompu n'applique rien.
- **Tout ou rien (order)** : (1) toutes les lignes sont vérifiées auprès du catalogue ; (2) réservation ligne par ligne ; au premier échec, les réservations déjà faites sont annulées via `Release` (compensation) ; (3) montants calculés puis commande enregistrée.
- **Erreurs entre services** : le code d'origine est conservé (`NOT_FOUND`, `FAILED_PRECONDITION`, `UNAVAILABLE`, `DEADLINE_EXCEEDED`…). Le service en cause figure dans la description (`[catalog-service] …`) et dans le trailer `x-source-service`. Dans le flux `PlaceOrders`, l'erreur est un message `OrderError` (code, nom du code, message, service source).
- **Délais** : chaque appel sortant d'`order-service` utilise `withDeadlineAfter` avec `order.remote-call-timeout` (2 s par défaut).

## Recette (`grpcurl`)
Voir [`RECETTE.md`](RECETTE.md).
