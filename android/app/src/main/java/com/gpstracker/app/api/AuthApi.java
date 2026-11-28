package com.gpstracker.app.api;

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
}
