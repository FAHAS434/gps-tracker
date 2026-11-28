package com.gpstracker.app.auth;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Garde le token JWT sur le téléphone.
 *
 * Le token est CHIFFRÉ (AES-GCM) avec une clé stockée dans l'Android Keystore :
 * la clé ne quitte jamais le téléphone et ne peut pas être lue par une autre app.
 * On garde aussi la date d'expiration pour ne pas réutiliser un token périmé.
 */
public class TokenManager {

    private static final String PREFS = "auth";
    private static final String KEY_TOKEN = "token";
    private static final String KEY_IV = "iv";
    private static final String KEY_EXPIRES_AT = "expires_at";

    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "gps_tracker_token_key";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;

    /** Marge de sécurité : on considère le token expiré 30 s avant la fin. */
    private static final long EXPIRY_MARGIN_MS = 30_000;

    private final SharedPreferences prefs;

    public TokenManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Enregistre le token. expiresInSeconds vient de la réponse de /auth/login. */
    public void saveToken(String token, long expiresInSeconds) {
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
            byte[] encrypted = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));

            prefs.edit()
                    .putString(KEY_TOKEN, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                    .putString(KEY_IV, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                    .putLong(KEY_EXPIRES_AT, System.currentTimeMillis() + expiresInSeconds * 1000)
                    .apply();
        } catch (Exception e) {
            // Impossible de chiffrer : on ne garde rien plutôt que stocker en clair
            clear();
        }
    }

    /** Renvoie le token, ou null s'il n'existe pas, est expiré ou illisible. */
    public String getToken() {
        String encrypted = prefs.getString(KEY_TOKEN, null);
        String iv = prefs.getString(KEY_IV, null);
        if (encrypted == null || iv == null) {
            return null;
        }
        if (System.currentTimeMillis() >= prefs.getLong(KEY_EXPIRES_AT, 0) - EXPIRY_MARGIN_MS) {
            clear();
            return null;
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(),
                    new GCMParameterSpec(GCM_TAG_BITS, Base64.decode(iv, Base64.NO_WRAP)));
            byte[] plain = cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP));
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            // Clé supprimée (ex. réinstallation, restauration de sauvegarde) : token perdu
            clear();
            return null;
        }
    }

    public boolean isLoggedIn() {
        return getToken() != null;
    }

    /** Déconnexion : supprime le token. */
    public void clear() {
        prefs.edit().remove(KEY_TOKEN).remove(KEY_IV).remove(KEY_EXPIRES_AT).apply();
    }

    private SecretKey getOrCreateKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance(KEYSTORE);
        keyStore.load(null);
        if (keyStore.containsAlias(KEY_ALIAS)) {
            return ((KeyStore.SecretKeyEntry) keyStore.getEntry(KEY_ALIAS, null)).getSecretKey();
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }
}
