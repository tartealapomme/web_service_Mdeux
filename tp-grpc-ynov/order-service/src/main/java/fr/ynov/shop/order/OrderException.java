package fr.ynov.shop.order;

import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;

/**
 * Echec d'une commande, avec le code gRPC d'origine et le service en cause
 * (order-service lui-meme, ou catalog-service / inventory-service pour une erreur distante).
 */
public class OrderException extends RuntimeException {

    public static final String SERVICE_LOCAL = "order-service";
    public static final Metadata.Key<String> SOURCE_SERVICE =
            Metadata.Key.of("x-source-service", Metadata.ASCII_STRING_MARSHALLER);

    private final Status.Code code;
    private final String sourceService;

    public OrderException(Status.Code code, String message, String sourceService) {
        super(message);
        this.code = code;
        this.sourceService = sourceService;
    }

    public static OrderException local(Status.Code code, String message) {
        return new OrderException(code, message, SERVICE_LOCAL);
    }

    /** Traduit une erreur renvoyee par un autre service en conservant son code d'origine. */
    public static OrderException fromRemote(String service, StatusRuntimeException e) {
        String detail = e.getStatus().getDescription();
        String message = detail != null ? detail : e.getStatus().getCode().name();
        return new OrderException(e.getStatus().getCode(), message, service);
    }

    public Status.Code code() {
        return code;
    }

    public String sourceService() {
        return sourceService;
    }

    /** Erreur a renvoyer au client : meme code, description prefixee par le service, et trailer x-source-service. */
    public StatusRuntimeException toStatusException() {
        Metadata trailers = new Metadata();
        trailers.put(SOURCE_SERVICE, sourceService);
        return Status.fromCode(code)
                .withDescription("[" + sourceService + "] " + getMessage())
                .asRuntimeException(trailers);
    }
}
