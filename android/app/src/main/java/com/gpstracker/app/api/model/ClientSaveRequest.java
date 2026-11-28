package com.gpstracker.app.api.model;

/**
 * Corps de POST /users (création) et PATCH /users/{id} (modification).
 * Les champs null ne sont pas envoyés (password null = mot de passe inchangé).
 */
public class ClientSaveRequest {
    public final String name;
    public final String email;
    public final String phone;
    public final String password;
    public final String role;

    public ClientSaveRequest(String name, String email, String phone, String password, boolean creating) {
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.password = password;
        this.role = creating ? "client" : null;
    }
}
