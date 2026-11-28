package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Lien de partage créé (page web publique). */
public class ShareLinkResponse {
    public int id;
    public String url;

    @SerializedName("expires_at")
    public String expiresAt;
}
