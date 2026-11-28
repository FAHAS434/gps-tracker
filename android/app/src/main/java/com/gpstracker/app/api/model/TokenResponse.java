package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Réponse de POST /auth/login. */
public class TokenResponse {
    @SerializedName("access_token")
    public String accessToken;

    @SerializedName("token_type")
    public String tokenType;

    /** Durée de validité du token en secondes. */
    @SerializedName("expires_in")
    public long expiresIn;
}
