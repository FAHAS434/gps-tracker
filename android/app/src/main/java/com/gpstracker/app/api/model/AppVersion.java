package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Réponse de GET /app/version. */
public class AppVersion {
    @SerializedName("version_code")
    public int versionCode;

    @SerializedName("version_name")
    public String versionName;

    @SerializedName("download_url")
    public String downloadUrl;

    @SerializedName("release_notes")
    public String releaseNotes;
}
