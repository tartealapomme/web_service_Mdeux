package fr.ynov.shop.catalog;

import fr.ynov.shop.proto.catalog.v1.CatalogServiceGrpc.CatalogServiceBlockingStub;
import fr.ynov.shop.proto.catalog.v1.GetProductRequest;
import fr.ynov.shop.proto.catalog.v1.ListProductsRequest;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.grpc.client.ImportGrpcClients;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Exigence transverse : chaque appel recu est trace (methode, code de retour, duree) par l'intercepteur global. */
@SpringBootTest
@AutoConfigureTestGrpcTransport
@ImportGrpcClients(types = CatalogServiceBlockingStub.class)
@ExtendWith(OutputCaptureExtension.class)
class LoggingInterceptorTest {

    @Autowired
    CatalogServiceBlockingStub catalog;

    @Test
    void chaqueAppelEstTraceAvecMethodeCodeEtDuree(CapturedOutput sortie) {
        catalog.getProduct(GetProductRequest.newBuilder().setSku("BOOK-001").build());
        assertThatThrownBy(() -> catalog.getProduct(GetProductRequest.newBuilder().setSku("NOPE").build()))
                .isInstanceOf(StatusRuntimeException.class);
        catalog.listProducts(ListProductsRequest.getDefaultInstance()).forEachRemaining(p -> { });

        assertThat(sortie.getOut())
                .containsPattern("shop\\.catalog\\.v1\\.CatalogService/GetProduct -> OK \\(\\d+ ms\\)")
                .containsPattern("shop\\.catalog\\.v1\\.CatalogService/GetProduct -> NOT_FOUND \\(\\d+ ms\\)")
                .containsPattern("shop\\.catalog\\.v1\\.CatalogService/ListProducts -> OK \\(\\d+ ms\\)");
    }
}
