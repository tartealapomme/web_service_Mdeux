# Recette — scénarios 1 à 11

Les trois services sont démarrés dans leur état initial. Exécuter dans l'ordre. Commandes pour **PowerShell** (`grpcurl` dans le PATH) ; les JSON passent par `@` (stdin) pour éviter les problèmes de guillemets.

## 1. Découverte (réflexion gRPC, sans `.proto`)
```powershell
grpcurl -plaintext localhost:9091 list     # shop.catalog.v1.CatalogService
grpcurl -plaintext localhost:9092 list     # shop.inventory.v1.InventoryService
grpcurl -plaintext localhost:9093 list     # shop.order.v1.OrderService
```

## 2. Lister les livres → 2 produits
```powershell
'{"category":"CATEGORY_BOOK"}' | grpcurl -plaintext -d '@' localhost:9091 shop.catalog.v1.CatalogService/ListProducts
```

## 3. Réapprovisionner → 3 lignes, 15 unités, ELEC-002 = 8, NEW-001 = 7
```powershell
@'
{"sku":"ELEC-002","quantity":5}
{"sku":"ELEC-002","quantity":3}
{"sku":"NEW-001","quantity":7}
'@ | grpcurl -plaintext -d '@' localhost:9092 shop.inventory.v1.InventoryService/Restock
```

## 4. Commander 2 × BOOK-001 + 1 × ELEC-001 → total 15570 centimes (155,70 €) ; stock BOOK-001 = 8
```powershell
'{"customer":"alice","lines":[{"sku":"BOOK-001","quantity":2},{"sku":"ELEC-001","quantity":1}]}' | grpcurl -plaintext -d '@' localhost:9093 shop.order.v1.OrderService/CreateOrder
'{"sku":"BOOK-001"}' | grpcurl -plaintext -d '@' localhost:9092 shop.inventory.v1.InventoryService/GetStock
```

## 5. Relire la commande (remplacer l'identifiant par celui reçu, ex. ORD-0001)
```powershell
'{"order_id":"ORD-0001"}' | grpcurl -plaintext -d '@' localhost:9093 shop.order.v1.OrderService/GetOrder
```

## 6. Référence inconnue → NOT_FOUND, `[catalog-service]`
```powershell
'{"customer":"alice","lines":[{"sku":"NOPE","quantity":1}]}' | grpcurl -plaintext -d '@' localhost:9093 shop.order.v1.OrderService/CreateOrder
```

## 7. 1 × BOOK-001 + 5 × BOOK-002 → FAILED_PRECONDITION `[inventory-service]` ; stock BOOK-001 toujours 8
```powershell
'{"customer":"alice","lines":[{"sku":"BOOK-001","quantity":1},{"sku":"BOOK-002","quantity":5}]}' | grpcurl -plaintext -d '@' localhost:9093 shop.order.v1.OrderService/CreateOrder
'{"sku":"BOOK-001"}' | grpcurl -plaintext -d '@' localhost:9092 shop.inventory.v1.InventoryService/GetStock
```

## 8. Commande sans ligne → INVALID_ARGUMENT
```powershell
'{"customer":"alice"}' | grpcurl -plaintext -d '@' localhost:9093 shop.order.v1.OrderService/CreateOrder
```

## 9. Lot : valide, invalide, valide → succès, erreur, succès
```powershell
@'
{"customer":"alice","lines":[{"sku":"CLOT-001","quantity":1}]}
{"customer":"bob","lines":[{"sku":"NOPE","quantity":1}]}
{"customer":"carol","lines":[{"sku":"CLOT-001","quantity":1}]}
'@ | grpcurl -plaintext -d '@' localhost:9093 shop.order.v1.OrderService/PlaceOrders
```

## 10. Arrêter le catalogue (Ctrl+C), puis commander → UNAVAILABLE
```powershell
'{"customer":"alice","lines":[{"sku":"BOOK-001","quantity":1}]}' | grpcurl -plaintext -d '@' localhost:9093 shop.order.v1.OrderService/CreateOrder
```

## 11. Catalogue lent (> 2 s) → DEADLINE_EXCEEDED après ~2 s
Relancer le catalogue avec un délai artificiel :
```powershell
cd catalog-service
$env:CATALOG_ARTIFICIAL_DELAY="3s"; mvn spring-boot:run
```
Puis, dans un autre terminal :
```powershell
'{"customer":"alice","lines":[{"sku":"BOOK-001","quantity":1}]}' | grpcurl -plaintext -d '@' localhost:9093 shop.order.v1.OrderService/CreateOrder
```
