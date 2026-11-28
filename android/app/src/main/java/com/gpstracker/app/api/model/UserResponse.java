package com.gpstracker.app.api.model;

/** Réponse de GET /auth/me. */
public class UserResponse {
    public int id;
    public String name;
    public String email;
    /** "admin" ou "client". */
    public String role;
    /** Téléphone (facultatif). */
    public String phone;
}
