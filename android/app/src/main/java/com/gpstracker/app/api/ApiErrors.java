package com.gpstracker.app.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;

import okhttp3.ResponseBody;
import retrofit2.Response;

/** Lit le message d'erreur renvoyé par l'API FastAPI : {"detail": "..."}. */
public final class ApiErrors {

    private ApiErrors() {
    }

    /** Message "detail" d'une réponse en erreur, ou null. */
    public static String detail(Response<?> response) {
        ResponseBody body = response.errorBody();
        if (body == null) {
            return null;
        }
        try {
            return detailFromJson(body.string());
        } catch (IOException e) {
            return null;
        }
    }

    /** {"detail": "texte"} -> "texte" ; autre format (ex. liste des erreurs 422) -> null. */
    public static String detailFromJson(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) {
                return null;
            }
            JsonObject object = root.getAsJsonObject();
            JsonElement detail = object.get("detail");
            return detail != null && detail.isJsonPrimitive() ? detail.getAsString() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
