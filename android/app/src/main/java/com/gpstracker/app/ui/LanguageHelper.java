package com.gpstracker.app.ui;

import android.app.Activity;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.gpstracker.app.R;

/**
 * Choix de la langue de l'app (français / arabe / langue du téléphone).
 *
 * Utilise l'API officielle "per-app language" d'AppCompat :
 * - le choix est enregistré automatiquement (voir AppLocalesMetadataHolderService
 *   dans AndroidManifest.xml) et gardé au redémarrage ;
 * - les écrans ouverts sont recréés dans la nouvelle langue ;
 * - en arabe, Android inverse la mise en page (droite à gauche) grâce à
 *   android:supportsRtl="true".
 */
public final class LanguageHelper {

    /** Codes de langue, dans le même ordre que la liste affichée. "" = langue du téléphone. */
    private static final String[] TAGS = {"", "fr", "ar-MA"};

    private LanguageHelper() {
    }

    public static void showPicker(Activity activity) {
        String[] labels = {
                activity.getString(R.string.language_system),
                activity.getString(R.string.language_french),
                activity.getString(R.string.language_arabic),
        };

        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.language)
                .setSingleChoiceItems(labels, currentIndex(), (dialog, which) -> {
                    dialog.dismiss();
                    if (which != currentIndex()) {
                        AppCompatDelegate.setApplicationLocales(
                                LocaleListCompat.forLanguageTags(TAGS[which]));
                    }
                })
                .show();
    }

    /** Index de la langue choisie dans TAGS (0 = langue du téléphone). */
    private static int currentIndex() {
        LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
        if (locales.isEmpty() || locales.get(0) == null) {
            return 0;
        }
        String language = locales.get(0).getLanguage();
        if ("fr".equals(language)) {
            return 1;
        }
        if ("ar".equals(language)) {
            return 2;
        }
        return 0;
    }
}
