package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.SubjectInfo;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The guard between the AI and the student: every number in a reply must come from what Java returned in this answer.
 * It knows different ways to write a time ("9 am", "09:00") and a date ("28 Dec"), and that a number belonging to one subject
 * may not be said about another.
 */
final class NumberCheck {

    private static final Pattern NUMBER = Pattern.compile("(?<![\\d.])\\d+(?:\\.\\d+)?");
    private static final Pattern ISO_DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern ISO_TIME = Pattern.compile("(\\d{2}):(\\d{2})(?::\\d{2})?");
    private static final String MONTH = "(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*";
    private static final Pattern DAY_LIST = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s*(?:,\\s*(?:aur|and)?|aur|and|&|-|\\u2013|to|se)\\s*(?=\\d{1,2}(?:st|nd|rd|th)?\\s+" + MONTH + ")");
    private static final Pattern DAY_MONTH = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?" + MONTH + "\\b(?:,?\\s+(\\d{4}))?");
    private static final Pattern MONTH_DAY = Pattern.compile("\\b" + MONTH + "\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b(?:,?\\s+(\\d{4}))?");
    private static final String HALF = "\\s*(?:am|pm|a\\.m\\.|p\\.m\\.|baje|bje|o'?clock)";
    private static final Pattern TIME_RANGE = Pattern.compile("\\b(\\d{1,2})(?:[:.](\\d{2}))?\\s*(?:-|\\u2013|to|se)\\s*(?=\\d{1,2}(?:[:.]\\d{2})?" + HALF + ")");
    private static final Pattern TIME_WORD = Pattern.compile("\\b(\\d{1,2})(?:[:.](\\d{2}))?" + HALF);
    private static final Pattern TIME_COLON = Pattern.compile("\\b(\\d{1,2}):(\\d{2})\\b");
    private static final Map<String, Integer> WORDS = Map.ofEntries(Map.entry("two", 2), Map.entry("do", 2), Map.entry("three", 3), Map.entry("teen", 3),
            Map.entry("four", 4), Map.entry("char", 4), Map.entry("chaar", 4), Map.entry("five", 5), Map.entry("paanch", 5), Map.entry("panch", 5), Map.entry("six", 6),
            Map.entry("chhe", 6), Map.entry("seven", 7), Map.entry("saat", 7), Map.entry("eight", 8), Map.entry("aath", 8), Map.entry("nine", 9),
            Map.entry("ten", 10), Map.entry("das", 10), Map.entry("twelve", 12), Map.entry("barah", 12));
    private static final Pattern WORD_COUNT = Pattern.compile("\\b(" + String.join("|", WORDS.keySet())
            + ")\\s+(?:aur\\s+|more\\s+|full\\s+)?(?:bunks?|class(?:es)?|lectures?|days?|din|exams?|deadlines?|percent)\\b");
    private static final Pattern ONE_LEFT = Pattern.compile("\\b(?:ek|one)\\s+(?:hi\\s+)?bunk\\s+(?:bach|left|baki|remaining)");
    private static final Pattern ATTENDANCE = Pattern.compile("bunk|skip|attend|miss|%|percent|safe|chhod|chod");
    /** Text fields a student typed. A digit in them ("OS assignment 3") is part of a name, not a figure. */
    private static final Set<String> NAMES = Set.of("title", "name", "subjectName", "room", "subjectCode", "code", "courseCode", "courseName", "holiday");

    private final Map<String, Set<String>> numbers = new HashMap<>(); // subject code, "" for general, "#" for the overall figures
    /** Lengths of lists: they prove "3 deadlines hain", but never a number of bunks or a percentage. */
    private final Set<String> counts = new HashSet<>();
    private final Set<LocalDate> dates = new HashSet<>();
    private final Set<LocalTime> times = new HashSet<>();
    private final Set<String> names = new HashSet<>();
    private final List<SubjectInfo> subjects;

    NumberCheck(List<SubjectInfo> subjects, LocalDate today) {
        this.subjects = subjects;
        for (SubjectInfo s : subjects) {
            name(s.name());
            name(s.code());
        }
        for (int i = -1; i <= 14; i++) { // the same calendar the AI is given
            dates.add(today.plusDays(i));
        }
    }

    /** Adds a tool result (or the arguments of a call) as proof. */
    void proof(JsonNode n) {
        walk(n, "", "");
    }

    private void walk(JsonNode n, String key, String owner) {
        if (n.isObject()) {
            String code = n.path("subjectCode").asText(n.path("code").asText(""));
            String mine = "overall".equals(key) ? "#" : code.isEmpty() ? owner : code.toUpperCase(Locale.ROOT);
            n.fields().forEachRemaining(f -> walk(f.getValue(), f.getKey(), mine));
        } else if (n.isArray()) {
            if (!n.isEmpty() && !"history".equals(key)) {
                counts.add(String.valueOf(n.size()));
            }
            n.forEach(x -> walk(x, key, owner));
        } else if (n.isNumber()) {
            if (!"id".equals(key)) {
                add(owner, n.decimalValue().abs().toPlainString());
            }
        } else if (n.isTextual()) {
            String t = n.asText();
            if (ISO_DATE.matcher(t).matches()) {
                dates.add(LocalDate.parse(t));
            } else if (ISO_TIME.matcher(t).matches()) {
                times.add(LocalTime.parse(t.substring(0, 5)));
            } else if (NAMES.contains(key)) {
                name(t);
            } else {
                Matcher m = NUMBER.matcher(t);
                while (m.find()) {
                    add(owner, m.group());
                }
            }
        }
    }

    private void name(String s) {
        if (s != null && s.chars().anyMatch(Character::isDigit)) {
            names.add(s.toLowerCase(Locale.ROOT));
        }
    }

    private void add(String owner, String number) {
        numbers.computeIfAbsent(owner, k -> new HashSet<>()).add(plain(number));
    }

    private static String plain(String n) {
        return new BigDecimal(n).stripTrailingZeros().toPlainString();
    }

    /** The numbers in the reply that nothing in the proof supports. Empty = safe to show. */
    Set<String> unsupported(String reply) {
        Set<String> bad = new LinkedHashSet<>();
        for (String sentence : reply.toLowerCase(Locale.ROOT).split("(?<=[.!?;])\\s+|\\n")) {
            for (String part : sentence.split("(?<!\\d)\\s*,\\s+|(?<=%),\\s+|\\s+(?:but|lekin|par|while|jabki)\\s+")) {
                check(part, bad);
            }
        }
        return bad;
    }

    private void check(String part, Set<String> bad) {
        Set<String> about = subjectsIn(part);
        String t = part;
        for (String n : names.stream().sorted(Comparator.comparingInt(String::length).reversed()).toList()) {
            t = t.replace(n, " ");
        }
        for (String before = ""; !before.equals(t); ) {
            before = t;
            t = strip(DAY_LIST, t, bad, m -> dateKnown(m.group(1), m.group(2), null));
        }
        t = strip(ISO_DATE, t, bad, m -> dates.stream().anyMatch(d -> d.toString().equals(m.group())));
        t = strip(DAY_MONTH, t, bad, m -> dateKnown(m.group(1), m.group(2), m.group(3)));
        t = strip(MONTH_DAY, t, bad, m -> dateKnown(m.group(2), m.group(1), m.group(3)));
        t = strip(TIME_RANGE, t, bad, m -> timeKnown(m.group(1), m.group(2)));
        t = strip(TIME_WORD, t, bad, m -> timeKnown(m.group(1), m.group(2)));
        t = strip(TIME_COLON, t, bad, m -> timeKnown(m.group(1), m.group(2)));

        Set<String> ok = new HashSet<>(numbers.getOrDefault("", Set.of()));
        if (about.size() == 1) {
            ok.addAll(numbers.getOrDefault(about.iterator().next(), Set.of()));
        } else {
            numbers.values().forEach(ok::addAll);
        }
        if (!ATTENDANCE.matcher(t).find()) {
            ok.addAll(counts);
        }
        Matcher m = NUMBER.matcher(t);
        while (m.find()) {
            if (!ok.contains(plain(m.group()))) {
                bad.add(m.group());
            }
        }
        Matcher w = WORD_COUNT.matcher(t);
        while (w.find()) {
            if (!ok.contains(String.valueOf(WORDS.get(w.group(1))))) {
                bad.add(w.group());
            }
        }
        if (ONE_LEFT.matcher(t).find() && !ok.contains("1")) {
            bad.add("ek bunk");
        }
    }

    private static String strip(Pattern p, String t, Set<String> bad, Function<MatchResult, Boolean> known) {
        return p.matcher(t).replaceAll(r -> {
            if (!known.apply(r)) {
                bad.add(r.group().trim());
            }
            return " ";
        });
    }

    private boolean dateKnown(String day, String month, String year) {
        int d = Integer.parseInt(day);
        return dates.stream().anyMatch(x -> x.getDayOfMonth() == d && x.getMonth().name().toLowerCase(Locale.ROOT).startsWith(month)
                && (year == null || x.getYear() == Integer.parseInt(year)));
    }

    private boolean timeKnown(String hour, String minute) {
        int h = Integer.parseInt(hour), m = minute == null ? 0 : Integer.parseInt(minute);
        return times.stream().anyMatch(x -> x.getMinute() == m && (x.getHour() == h || (h <= 12 && x.getHour() % 12 == h % 12)));
    }

    /** Which subjects a part of the reply is about: by code, full name or initials ("os"). */
    private Set<String> subjectsIn(String part) {
        Set<String> found = new HashSet<>();
        List<String> words = new ArrayList<>(List.of(part.split("[^a-z0-9]+")));
        for (SubjectInfo s : subjects) {
            String name = s.name() == null ? "" : s.name().toLowerCase(Locale.ROOT);
            if (words.contains(s.code().toLowerCase(Locale.ROOT)) || (!name.isEmpty() && part.contains(name))
                    || words.contains(SubjectMatcher.initials(name))) {
                found.add(s.code().toUpperCase(Locale.ROOT));
            }
        }
        return found;
    }
}
