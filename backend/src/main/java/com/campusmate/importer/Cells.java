package com.campusmate.importer;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/** Lenient parsing of one cell; each method throws IllegalArgumentException with a message a student understands. */
final class Cells {

    private static final List<DateTimeFormatter> DATES = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("d-M-uuuu"),
            DateTimeFormatter.ofPattern("d/M/uuuu"),
            DateTimeFormatter.ofPattern("d.M.uuuu"));

    private static final List<DateTimeFormatter> TIMES = List.of(
            DateTimeFormatter.ofPattern("H:mm"),
            DateTimeFormatter.ofPattern("H:mm:ss"),
            DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("h:mma", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("H.mm"));

    private Cells() {
    }

    static String required(String v, String what) {
        if (v == null || v.isBlank()) {
            throw new IllegalArgumentException(what + " is missing");
        }
        return v.trim();
    }

    static String maxLen(String v, int max, String what) {
        if (v != null && v.length() > max) {
            throw new IllegalArgumentException(what + " is longer than " + max + " characters");
        }
        return v;
    }

    static String code(String v) {
        String c = required(v, "subject code").toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
        if (!c.matches("[A-Z0-9_-]{1,20}")) {
            throw new IllegalArgumentException("subject code '" + v + "' should be up to 20 letters/digits");
        }
        return c;
    }

    static LocalDate date(String v) {
        String s = required(v, "date");
        for (DateTimeFormatter f : DATES) {
            try {
                return LocalDate.parse(s, f);
            } catch (DateTimeParseException ignored) {
                // try the next format
            }
        }
        throw new IllegalArgumentException("'" + s + "' is not a date (use YYYY-MM-DD)");
    }

    static LocalTime time(String v) {
        String s = required(v, "time").toUpperCase(Locale.ROOT);
        for (DateTimeFormatter f : TIMES) {
            try {
                return LocalTime.parse(s, f);
            } catch (DateTimeParseException ignored) {
                // try the next format
            }
        }
        throw new IllegalArgumentException("'" + v + "' is not a time (use HH:mm, 24 h)");
    }

    static int integer(String v, String what, int min, int max) {
        String s = required(v, what);
        int n;
        try {
            double d = Double.parseDouble(s);
            if (d != Math.rint(d)) {
                throw new IllegalArgumentException(what + " must be a whole number");
            }
            n = (int) d;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(what + " '" + s + "' is not a number");
        }
        if (n < min || n > max) {
            throw new IllegalArgumentException(what + " must be between " + min + " and " + max);
        }
        return n;
    }

    static DayOfWeek weekday(String v) {
        String s = required(v, "weekday").toUpperCase(Locale.ROOT);
        for (DayOfWeek d : DayOfWeek.values()) {
            if (d.name().equals(s) || (s.length() >= 3 && d.name().startsWith(s))) {
                return d;
            }
        }
        throw new IllegalArgumentException("'" + v + "' is not a weekday (MONDAY..SATURDAY)");
    }
}
