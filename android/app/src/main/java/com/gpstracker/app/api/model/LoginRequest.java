package com.gpstracker.app.api.model;

/** Corps envoyé à POST /auth/login. */
public class LoginRequest {
    public final String email;
    public final String password;

    public LoginRequest(String email, String password) {
        this.email = email;
        this.password = password;
    }
}
