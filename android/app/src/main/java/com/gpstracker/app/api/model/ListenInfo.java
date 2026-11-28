package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** Réponse de GET /vehicles/{id}/listen : le bouton "Écouter" est affiché si allowed. */
public class ListenInfo {
    public boolean supported;
    public boolean allowed;

    @SerializedName("consent_given")
    public boolean consentGiven;

    @SerializedName("consent_text")
    public String consentText;

    /** Numéro que le boîtier appellera (null = à demander). */
    public String phone;

    public List<ListenCommand> commands;

    /** Une utilisation de l'écoute (journal). */
    public static class ListenCommand {
        public int id;
        public String phone;
        /** simulated | sent | failed */
        public String status;
        public String detail;

        @SerializedName("created_at")
        public String createdAt;
    }
}
