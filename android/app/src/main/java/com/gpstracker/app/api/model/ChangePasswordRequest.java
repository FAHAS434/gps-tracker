package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Corps de POST /auth/change-password. */
public class ChangePasswordRequest {
    @SerializedName("current_password")
    public final String currentPassword;

    @SerializedName("new_password")
    public final String newPassword;

    public ChangePasswordRequest(String currentPassword, String newPassword) {
        this.currentPassword = currentPassword;
        this.newPassword = newPassword;
    }
}
