package fr.ynov.shop.catalog;

import fr.ynov.shop.proto.catalog.v1.Product;
import fr.ynov.shop.proto.common.v1.Category;
import fr.ynov.shop.proto.common.v1.Money;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Referentiel des produits, en memoire. */
@Component
public class ProductRepository {

    private final Map<String, Product> products = new LinkedHashMap<>();

    public ProductRepository() {
        add("BOOK-001", "Clean Architecture", Category.CATEGORY_BOOK, 3290);
        add("BOOK-002", "Designing Data-Intensive Applications", Category.CATEGORY_BOOK, 4590);
        add("ELEC-001", "Clavier mecanique", Category.CATEGORY_ELECTRONICS, 8990);
        add("ELEC-002", "Souris sans fil", Category.CATEGORY_ELECTRONICS, 2990);
        add("CLOT-001", "Sweat gRPC", Category.CATEGORY_CLOTHING, 3900);
    }

    private void add(String sku, String name, Category category, long priceCents) {
        products.put(sku, Product.newBuilder()
                .setSku(sku)
                .setName(name)
                .setDescription(name)
                .setCategory(category)
                .setPrice(Money.newBuilder().setCurrencyCode("EUR").setAmountMinor(priceCents))
                .build());
    }

    public Optional<Product> findBySku(String sku) {
        return Optional.ofNullable(products.get(sku));
    }

    public Collection<Product> findAll() {
        return products.values();
    }
}
