package com.gpstracker.app.util;

/**
 * Faut-il proposer la mise à jour ? Classe Java pure : testable avec JUnit.
 */
public final class UpdatePolicy {

    private UpdatePolicy() {
    }

    /**
     * Oui si la version distante est plus récente que l'app installée, que le lien
     * est en HTTPS, et que l'utilisateur n'a pas choisi d'ignorer CETTE version.
     */
    public static boolean shouldPropose(int installedCode, int remoteCode, String downloadUrl, int ignoredCode) {
        if (downloadUrl == null || !downloadUrl.trim().startsWith("https://")) {
            return false;
        }
        return remoteCode > installedCode && remoteCode != ignoredCode;
    }
}
