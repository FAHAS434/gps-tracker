package com.gpstracker.app.util;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Calculs et formats du bilan kilométrage, de la consommation et du graphique de vitesse.
 * Java pur : testable avec JUnit (et utilisé par le mode démo, mêmes règles que le serveur).
 */
public final class StatsMath {

    private StatsMath() {
    }

    /**
     * Périodes du bilan : {début, fin, début précédent, fin précédente} pour
     * [0] jour (aujourd'hui vs hier), [1] semaine (lundi → aujourd'hui vs mêmes jours de la
     * semaine dernière), [2] mois (1er → aujourd'hui vs 1er → même jour du mois dernier).
     */
    public static LocalDate[][] periods(LocalDate today) {
        LocalDate monday = today.minusDays(today.getDayOfWeek().getValue() - 1);
        LocalDate first = today.withDayOfMonth(1);
        LocalDate prevFirst = first.minusMonths(1);
        LocalDate prevSameDay = prevFirst.withDayOfMonth(Math.min(today.getDayOfMonth(), prevFirst.lengthOfMonth()));
        return new LocalDate[][]{
                {today, today, today.minusDays(1), today.minusDays(1)},
                {monday, today, monday.minusDays(7), today.minusDays(7)},
                {first, today, prevFirst, prevSameDay},
        };
    }

    /** Litres estimés (1 décimale), null si la consommation n'est pas réglée. */
    public static Double liters(double km, Double l100) {
        if (l100 == null || l100 <= 0) {
            return null;
        }
        return Math.round(km * l100 / 100 * 10) / 10.0;
    }

    /** Coût estimé en DH (2 décimales), null si consommation ou prix non réglés. */
    public static Double cost(double km, Double l100, Double priceDh) {
        if (l100 == null || l100 <= 0 || priceDh == null || priceDh <= 0) {
            return null;
        }
        return Math.round(km * l100 / 100 * priceDh * 100) / 100.0;
    }

    /** Variation : "▲ +12 %", "▼ −5 %", "= 0 %" ; sans pourcentage (0 km avant) : "▲ +3,2 km". */
    public static String change(Double percent, double changeKm, Locale locale) {
        if (percent == null) {
            if (changeKm == 0) {
                return "= 0 km";
            }
            return (changeKm > 0 ? "▲ +" : "▼ −") + PositionFormatter.oneDecimal(Math.abs(changeKm), locale) + " km";
        }
        long p = Math.round(percent);
        if (p == 0) {
            return "= 0 %";
        }
        return (p > 0 ? "▲ +" : "▼ −") + Math.abs(p) + " %";
    }

    /** "8,5" ou "8.5" -> 8.5 ; vide -> null ; invalide -> NaN. */
    public static Double parseDecimal(String text) {
        String t = text == null ? "" : text.trim().replace(',', '.');
        if (t.isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** 110.5 -> "110,50" (fr). */
    public static String money(double value, Locale locale) {
        return String.format(locale, "%.2f", value);
    }

    /** Haut de l'axe des vitesses : multiple de 20 au-dessus de la plus grande valeur (40 minimum). */
    public static int niceMax(double value) {
        int top = (int) Math.ceil(Math.max(value, 1) * 1.1 / 20.0) * 20;
        return Math.max(40, top);
    }
}
