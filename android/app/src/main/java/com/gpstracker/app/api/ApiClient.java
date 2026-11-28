package com.gpstracker.app.api;

import android.content.Context;

import com.gpstracker.app.BuildConfig;
import com.gpstracker.app.auth.TokenManager;
import com.gpstracker.app.config.ApiConfig;
import com.gpstracker.app.config.ServerConfig;
import com.gpstracker.app.demo.DemoInterceptor;
import com.gpstracker.app.demo.DemoMode;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Crée (une seule fois) le client Retrofit qui parle à l'API. */
public final class ApiClient {

    private static volatile Retrofit retrofit;
    private static volatile AuthApi authApi;
    private static volatile VehicleApi vehicleApi;
    private static volatile AdminApi adminApi;

    private ApiClient() {
    }

    /** À appeler après un changement d'adresse du serveur : le client sera recréé. */
    public static synchronized void reset() {
        retrofit = null;
        authApi = null;
        vehicleApi = null;
        adminApi = null;
    }

    public static AuthApi auth(Context context) {
        if (authApi == null) {
            authApi = retrofit(context).create(AuthApi.class);
        }
        return authApi;
    }

    public static VehicleApi vehicles(Context context) {
        if (vehicleApi == null) {
            vehicleApi = retrofit(context).create(VehicleApi.class);
        }
        return vehicleApi;
    }

    /** Routes de l'espace admin. */
    public static AdminApi admin(Context context) {
        if (adminApi == null) {
            adminApi = retrofit(context).create(AdminApi.class);
        }
        return adminApi;
    }

    private static Retrofit retrofit(Context context) {
        if (retrofit == null) {
            synchronized (ApiClient.class) {
                if (retrofit == null) {
                    retrofit = build(context.getApplicationContext());
                }
            }
        }
        return retrofit;
    }

    private static Retrofit build(Context appContext) {
        TokenManager tokenManager = new TokenManager(appContext);
        boolean demo = DemoMode.isEnabled(appContext);

        OkHttpClient.Builder http = new OkHttpClient.Builder()
                .connectTimeout(ApiConfig.TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(ApiConfig.TIMEOUT_SECONDS, TimeUnit.SECONDS)
                // Ajoute "Authorization: Bearer <token>" si on est connecté
                .addInterceptor(chain -> {
                    Request request = chain.request();
                    String token = tokenManager.getToken();
                    if (token != null && request.header("Authorization") == null) {
                        request = request.newBuilder()
                                .header("Authorization", "Bearer " + token)
                                .build();
                    }
                    return chain.proceed(request);
                });

        if (demo) {
            // Mode démo : un faux serveur intégré répond, rien ne part sur le réseau
            http.addInterceptor(new DemoInterceptor(DemoMode.isAdmin(appContext)));
        }

        if (BuildConfig.DEBUG) {
            // Logs dans Logcat (debug uniquement). Niveau BASIC = sans les headers,
            // donc le token n'apparaît jamais dans les logs.
            HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
            logging.setLevel(HttpLoggingInterceptor.Level.BASIC);
            http.addInterceptor(logging);
        }

        return new Retrofit.Builder()
                .baseUrl(demo ? DemoInterceptor.BASE_URL : ServerConfig.getBaseUrl(appContext))
                .client(http.build())
                .addConverterFactory(GsonConverterFactory.create())
                .build();
    }
}
