package com.gpstracker.app.api;

import com.gpstracker.app.api.model.AppVersion;
import com.gpstracker.app.api.model.ChangePasswordRequest;
import com.gpstracker.app.api.model.LoginRequest;
import com.gpstracker.app.api.model.TokenResponse;
import com.gpstracker.app.api.model.UserResponse;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;

/** Routes d'authentification de l'API FastAPI. */
public interface AuthApi {

    @POST("auth/login")
    Call<TokenResponse> login(@Body LoginRequest request);

    /** Le token est ajouté automatiquement par ApiClient. */
    @GET("auth/me")
    Call<UserResponse> me();

    /** 204 si OK ; 400 si le mot de passe actuel est faux. */
    @POST("auth/change-password")
    Call<Void> changePassword(@Body ChangePasswordRequest request);

    /** Dernière version de l'app (public). */
    @GET("app/version")
    Call<AppVersion> appVersion();
}
