package fr.ynov.shop.inventory;

import io.grpc.ForwardingServerCall.SimpleForwardingServerCall;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Trace chaque appel (methode, code de retour, duree) sans toucher au code metier. */
public class LoggingServerInterceptor implements ServerInterceptor {

    private static final Logger log = LoggerFactory.getLogger("grpc.calls");

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(ServerCall<ReqT, RespT> call, Metadata headers,
                                                                  ServerCallHandler<ReqT, RespT> next) {
        long debut = System.nanoTime();
        String methode = call.getMethodDescriptor().getFullMethodName();
        ServerCall<ReqT, RespT> suivi = new SimpleForwardingServerCall<>(call) {
            @Override
            public void close(Status status, Metadata trailers) {
                long ms = (System.nanoTime() - debut) / 1_000_000;
                log.info("{} -> {} ({} ms)", methode, status.getCode(), ms);
                super.close(status, trailers);
            }
        };
        return next.startCall(suivi, headers);
    }
}
