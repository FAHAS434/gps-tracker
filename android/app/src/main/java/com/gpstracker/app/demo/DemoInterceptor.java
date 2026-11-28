package com.gpstracker.app.demo;

import java.io.IOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.Map;

import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

/**
 * Intercepteur OkHttp du MODE DÉMO : aucune requête ne part sur le réseau,
 * c'est DemoBackend qui répond. Les écrans de l'app ne voient aucune différence.
 */
public class DemoInterceptor implements Interceptor {

    /** Adresse fictive utilisée en mode démo (jamais contactée). */
    public static final String BASE_URL = "https://demo.gps-tracker.local/";

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final ZoneId TZ = ZoneId.of("Africa/Casablanca");
    // Un seul faux serveur pour toute l'app (garde les zones créées, alertes lues...)
    private static DemoBackend backend;

    static synchronized DemoBackend backend() {
        if (backend == null) {
            backend = new DemoBackend(ZonedDateTime.now(TZ));
        }
        return backend;
    }

    private final boolean admin;

    /** admin = true : démo en tant qu'"Admin démo". */
    public DemoInterceptor(boolean admin) {
        this.admin = admin;
    }

    public DemoInterceptor() {
        this(false);
    }

    /** Remet la démo à zéro (à la sortie du mode démo). */
    public static synchronized void reset() {
        backend = null;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request request = chain.request();
        HttpUrl url = request.url();
        Map<String, String> query = new HashMap<>();
        for (String name : url.queryParameterNames()) {
            query.put(name, url.queryParameter(name));
        }
        String body = "";
        if (request.body() != null) {
            Buffer buffer = new Buffer();
            request.body().writeTo(buffer);
            body = buffer.readUtf8();
        }

        DemoBackend.Reply reply;
        DemoBackend demo = backend();
        synchronized (demo) {
            demo.setAdmin(admin);
            reply = demo.handle(request.method(), url.encodedPath(), query, body, ZonedDateTime.now(TZ));
        }
        return new Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(reply.code)
                .message(reply.code < 400 ? "OK" : "Erreur")
                .body(ResponseBody.create(reply.json, JSON))
                .build();
    }
}
