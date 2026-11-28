package com.gpstracker.app.api;

import android.content.Context;

import com.gpstracker.app.BuildConfig;
import com.gpstracker.app.auth.TokenManager;
import com.gpstracker.app.config.ApiConfig;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Crée (une seule fois) le client Retrofit qui parle à l'API. */
public final class ApiClient {

    private static volatile AuthApi authApi;

    private ApiClient() {
    }

    public static AuthApi auth(Context context) {
        if (authApi == null) {
            synchronized (ApiClient.class) {
                if (authApi == null) {
                    authApi = build(context.getApplicationContext()).create(AuthApi.class);
                }
            }
        }
        return authApi;
    }

    private static Retrofit build(Context appContext) {
        TokenManager tokenManager = new TokenManager(appContext);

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

        if (BuildConfig.DEBUG) {
            // Logs dans Logcat (debug uniquement). Niveau BASIC = sans les headers,
            // donc le token n'apparaît jamais dans les logs.
            HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
            logging.setLevel(HttpLoggingInterceptor.Level.BASIC);
            http.addInterceptor(logging);
        }

        return new Retrofit.Builder()
                .baseUrl(ApiConfig.BASE_URL)
                .client(http.build())
                .addConverterFactory(GsonConverterFactory.create())
                .build();
    }
}
