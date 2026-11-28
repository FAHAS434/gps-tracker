package com.gpstracker.app.util;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.Locale;

/** Libellés des rapports (Java pur : testable avec JUnit). */
public final class ReportFormat {

    private ReportFormat() {
    }

    /** 205 -> "3 h 25". */
    public static String duration(int minutes) {
        int m = Math.max(0, minutes);
        return (m / 60) + " h " + String.format(Locale.ROOT, "%02d", m % 60);
    }

    /** "2026-11" -> "novembre 2026" (fr) / "نوفمبر 2026" (ar). */
    public static String month(String yearMonth, Locale locale) {
        try {
            YearMonth ym = YearMonth.parse(yearMonth);
            return ym.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, locale) + " " + ym.getYear();
        } catch (DateTimeParseException | NullPointerException e) {
            return yearMonth == null ? "" : yearMonth;
        }
    }

    /** "2026-11-03" -> "mar. 03/11" (jour abrégé dans la langue + date). */
    public static String day(String isoDate, Locale locale) {
        try {
            LocalDate d = LocalDate.parse(isoDate);
            String weekday = d.getDayOfWeek().getDisplayName(TextStyle.SHORT, locale);
            return weekday + " " + String.format(Locale.ROOT, "%02d/%02d", d.getDayOfMonth(), d.getMonthValue());
        } catch (DateTimeParseException | NullPointerException e) {
            return isoDate == null ? "" : isoDate;
        }
    }
}
