package com.campusmate.chat;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Dates as students type them: "30th december", "dec 30", "till 30/12", "today", "aaj". Without a year: the nearest one. */
final class SpokenDate {

    private static final List<String> MONTHS = List.of("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec");
    /** Any spelling of a month, but not "10 marks" or "2 juniors". */
    private static final String MONTH = "(jan|feb|mar(?!k)|apr|may(?!b)|jun(?!i)|jul|aug|sep(?!a)|oct|nov|dec(?!i|r|l))[a-z]*";
    private static final Pattern DAY_MONTH = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s*(?:of\\s+)?" + MONTH + "\\b(?:,?\\s*(20\\d{2}))?");
    private static final Pattern MONTH_DAY = Pattern.compile("\\b" + MONTH + "\\s*(\\d{1,2})(?:st|nd|rd|th)?\\b(?:,?\\s*(20\\d{2}))?");
    /** "30/12" could also be 30 classes out of 12, so it needs a date word next to it. */
    private static final Pattern SLASH = Pattern.compile("\\b(?:till|til|until|upto|up to|on|by|from|since|to|day|day was|day is)\\s+(\\d{1,2})[/.-](\\d{1,2})(?:[/.-](\\d{2,4}))?\\b"
            + "|\\b(\\d{1,2})[/.-](\\d{1,2})(?:[/.-](\\d{2,4}))?\\s+(?:tak|ko|se)\\b");
    private static final Pattern WORD = Pattern.compile("\\b(today|aaj|yesterday|tomorrow)\\b");

    private SpokenDate() {
    }

    /** All dates in the order they were written. */
    static List<LocalDate> all(String message, LocalDate today) {
        String m = message.toLowerCase(Locale.ROOT);
        record Hit(int at, LocalDate date) { }
        List<Hit> hits = new ArrayList<>();
        Matcher a = DAY_MONTH.matcher(m);
        while (a.find()) {
            int at = a.start();
            date(a.group(1), MONTHS.indexOf(a.group(2)) + 1, a.group(3), today).ifPresent(d -> hits.add(new Hit(at, d)));
        }
        if (hits.isEmpty()) {
            Matcher b = MONTH_DAY.matcher(m);
            while (b.find()) {
                int at = b.start();
                date(b.group(2), MONTHS.indexOf(b.group(1)) + 1, b.group(3), today).ifPresent(d -> hits.add(new Hit(at, d)));
            }
        }
        Matcher s = SLASH.matcher(m);
        while (s.find()) {
            int g = s.group(1) != null ? 1 : 4, at = s.start();
            date(s.group(g), Integer.parseInt(s.group(g + 1)), s.group(g + 2), today).ifPresent(d -> hits.add(new Hit(at, d)));
        }
        Matcher w = WORD.matcher(m);
        while (w.find()) {
            hits.add(new Hit(w.start(), switch (w.group()) { case "yesterday" -> today.minusDays(1); case "tomorrow" -> today.plusDays(1); default -> today; }));
        }
        return hits.stream().sorted(Comparator.comparingInt(Hit::at)).map(Hit::date).toList();
    }

    /** The message without dates like "till 30/12", which would otherwise read as 30 classes out of 12. */
    static String withoutSlashDates(String m) {
        return SLASH.matcher(m).replaceAll(" ");
    }

    /** The same day and month in the year that is closest to today: on 29 Dec, "5 jan" is next week and not last January. */
    static LocalDate nearest(LocalDate d, LocalDate today) {
        return Stream.of(-1, 0, 1).map(i -> d.withYear(today.getYear() + i)).min(Comparator.comparingLong(x -> Math.abs(ChronoUnit.DAYS.between(today, x)))).orElse(d);
    }

    private static Optional<LocalDate> date(String day, int month, String year, LocalDate today) {
        try {
            int d = Integer.parseInt(day);
            if (year != null) {
                int y = Integer.parseInt(year);
                return Optional.of(LocalDate.of(y < 100 ? 2000 + y : y, month, d));
            }
            return Optional.of(nearest(LocalDate.of(today.getYear(), month, d), today));
        } catch (DateTimeException e) { // 31 Feb
            return Optional.empty();
        }
    }
}
