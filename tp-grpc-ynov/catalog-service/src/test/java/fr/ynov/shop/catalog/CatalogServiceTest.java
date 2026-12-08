package fr.ynov.shop.catalog;

import fr.ynov.shop.proto.catalog.v1.CatalogServiceGrpc.CatalogServiceBlockingStub;
import fr.ynov.shop.proto.catalog.v1.GetProductRequest;
import fr.ynov.shop.proto.catalog.v1.ListProductsRequest;
import fr.ynov.shop.proto.catalog.v1.Product;
import fr.ynov.shop.proto.common.v1.Category;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.client.ImportGrpcClients;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Transport de test en memoire : aucun port reseau n'est ouvert. */
@SpringBootTest
@AutoConfigureTestGrpcTransport
@ImportGrpcClients(types = CatalogServiceBlockingStub.class)
class CatalogServiceTest {

    @Autowired
    CatalogServiceBlockingStub catalog;

    @Test
    void getProductRenvoieLeProduit() {
        Product p = catalog.getProduct(GetProductRequest.newBuilder().setSku("BOOK-001").build());
        assertThat(p.getName()).isEqualTo("Clean Architecture");
        assertThat(p.getCategory()).isEqualTo(Category.CATEGORY_BOOK);
        assertThat(p.getPrice().getAmountMinor()).isEqualTo(3290);
        assertThat(p.getPrice().getCurrencyCode()).isEqualTo("EUR");
    }

    @Test
    void getProductInconnuRenvoieNotFound() {
        assertThatThrownBy(() -> catalog.getProduct(GetProductRequest.newBuilder().setSku("NOPE").build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class,
                        e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.NOT_FOUND));
    }

    @Test
    void getProductSansReferenceRenvoieInvalidArgument() {
        assertThatThrownBy(() -> catalog.getProduct(GetProductRequest.getDefaultInstance()))
                .isInstanceOfSatisfying(StatusRuntimeException.class,
                        e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT));
    }

    @Test
    void listProductsSansFiltreRenvoieTout() {
        assertThat(lister(Category.CATEGORY_UNSPECIFIED)).hasSize(5);
    }

    @Test
    void listProductsFiltreParCategorie() {
        assertThat(lister(Category.CATEGORY_BOOK)).extracting(Product::getSku)
                .containsExactly("BOOK-001", "BOOK-002");
        assertThat(lister(Category.CATEGORY_ELECTRONICS)).hasSize(2);
        assertThat(lister(Category.CATEGORY_CLOTHING)).hasSize(1);
    }

    private List<Product> lister(Category categorie) {
        Iterator<Product> flux = catalog.listProducts(ListProductsRequest.newBuilder().setCategory(categorie).build());
        List<Product> produits = new ArrayList<>();
        flux.forEachRemaining(produits::add);
        return produits;
    }
}
