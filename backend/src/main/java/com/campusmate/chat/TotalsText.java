package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.domain.TotalsUpdate;
import com.campusmate.chat.ChatDtos.Turn;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Attendance totals as students type them: "dst is 43/49 and oops 13 out of 15", "49 me se 43", "ma'am gave me 3 classes in os",
 * "dst is 87%". Used by basic mode, and to check that a number the AI passes on was really typed by the student.
 */
final class TotalsText {

    /** update = null: there are no class counts, but maybe a percent to work them out from. until = the day the figures are from. */
    record Ask(String subjectCode, TotalsUpdate update, BigDecimal percent, LocalDate until) {
        Ask(String subjectCode, TotalsUpdate update) {
            this(subjectCode, update, null, null);
        }
    }

    private static final String N = "(?<![\\d./])(\\d{1,4})(?![\\d.]*\\d)";
    private static final Pattern RATIO = Pattern.compile(N + "\\s*(/|out of|of|(?:me|mein|mai|main|mei) se)\\s*" + N.replace("./", "."));
    private static final Pattern PERCENT = Pattern.compile("(\\d{1,3}(?:\\.\\d+)?)\\s*(?:%|percent\\b|per cent\\b)");
    private static final String COUNT = "(\\d{1,3}|one|ek|a|two|do|three|teen|four|char|chaar|five|paanch|panch|six|seven|saat|eight|nine|ten|das)";
    private static final Pattern CLASSES = Pattern.compile("\\b" + COUNT + "\\s+(?:more\\s+|extra\\s+|aur\\s+)?(?:class(?:es)?|lectures?|attendances?)\\b");
    private static final Pattern GRANT = Pattern.compile("\\b(?:gave|given|granted|condoned|de di|de diya|de diye|di hai|diya hai|diye|badha di|badha diya|badha diye)\\b");
    private static final Pattern UPDATE = Pattern.compile("\\b(?:update|updated|set|change|correct|edit|badal|badlo|badal de)\\b");
    /** Then the numbers are about something else, or it is a question and not an update. */
    private static final Pattern OTHER = Pattern.compile("\\b(?:marks?|cie|see|internals?|quiz|tests?|exams?|midsem|endsem|paper|assignments?|deadlines?|due|cgpa|sgpa|gpa|grade|credits?"
            + "|if|agar|can i|should i|will i|bunk(?:s|ed|ing)?|skip|miss|need|chahiye|kitn[aei]|how many|how much|kal|tomorrow|next)\\b");

    private TotalsText() {
    }

    /** What the student wants to store, or empty when the message is not about new totals. */
    static Optional<List<Ask>> read(String message, List<SubjectAttendance> subjects, Optional<SubjectAttendance> talkedAbout, LocalDate today) {
        String m = message.toLowerCase(Locale.ROOT).replace('\u2019', '\'').replaceAll("\\s+", " ").trim();
        if (OTHER.matcher(m).find()) {
            return Optional.empty();
        }
        LocalDate until = SpokenDate.all(m, today).stream().reduce((a, b) -> b).orElse(null);
        m = SpokenDate.withoutSlashDates(m).trim();
        boolean wantsUpdate = UPDATE.matcher(m).find() || until != null;
        List<Ask> ratios = perSubject(m, RATIO, subjects, wantsUpdate ? talkedAbout : Optional.empty(), until, x -> {
            int first = Integer.parseInt(x.group(1)), second = Integer.parseInt(x.group(3));
            return x.group(2).endsWith(" se") ? TotalsUpdate.set(second, first) : TotalsUpdate.set(first, second); // "49 me se 43"
        });
        if (!ratios.isEmpty()) {
            return Optional.of(ratios);
        }
        Matcher classes = CLASSES.matcher(m);
        if (GRANT.matcher(m).find() && classes.find()) {
            Optional<SubjectAttendance> s = SubjectMatcher.match(m, subjects).or(() -> talkedAbout);
            if (s.isPresent()) {
                return Optional.of(List.of(new Ask(s.get().subjectCode(), TotalsUpdate.add(count(classes.group(1)), 0))));
            }
        }
        if (wantsUpdate) {
            List<Ask> percents = perSubject(m, PERCENT, subjects, talkedAbout, until, x -> null);
            if (!percents.isEmpty()) {
                return Optional.of(percents);
            }
            if (UPDATE.matcher(m).find() && Pattern.compile("\\b(?:attendance|attendace|attendence|board|totals?)\\b").matcher(m).find()) {
                return Optional.of(List.of()); // "update my attendance": nothing to save yet
            }
        }
        return Optional.empty();
    }

    /** One subject per figure, named before it ("dst 43/49, oops 13/15") or, when nothing stands before the first, after it. */
    private static List<Ask> perSubject(String m, Pattern figure, List<SubjectAttendance> subjects, Optional<SubjectAttendance> fallback, LocalDate until,
                                        java.util.function.Function<Matcher, TotalsUpdate> update) {
        List<int[]> at = new ArrayList<>();
        List<TotalsUpdate> found = new ArrayList<>();
        List<BigDecimal> percents = new ArrayList<>();
        Matcher x = figure.matcher(m);
        while (x.find()) {
            at.add(new int[]{x.start(), x.end()});
            found.add(update.apply(x));
            percents.add(figure == PERCENT ? new BigDecimal(x.group(1)) : null);
        }
        List<Ask> out = new ArrayList<>();
        if (at.isEmpty()) {
            return out;
        }
        boolean before = SubjectMatcher.match(m.substring(0, at.get(0)[0]), subjects).isPresent();
        for (int i = 0; i < at.size(); i++) {
            String near = before ? m.substring(i == 0 ? 0 : at.get(i - 1)[1], at.get(i)[0])
                    : m.substring(at.get(i)[1], i + 1 < at.size() ? at.get(i + 1)[0] : m.length());
            Optional<SubjectAttendance> s = SubjectMatcher.match(near, subjects);
            if (s.isEmpty() && at.size() == 1) {
                s = fallback;
            }
            BigDecimal percent = percents.get(i);
            TotalsUpdate u = found.get(i);
            s.ifPresent(k -> out.add(new Ask(k.subjectCode(), u, percent, until)));
        }
        return out;
    }

    /** Every percentage the student wrote in this chat. */
    static Set<BigDecimal> percents(String message, List<Turn> history) {
        Set<BigDecimal> out = new HashSet<>();
        Stream.concat(history.stream().filter(Turn::fromStudent).map(Turn::text), Stream.of(message)).forEach(t -> {
            Matcher n = Pattern.compile("(?<![\\d.])\\d{1,3}(?:\\.\\d{1,2})?(?![\\d/])").matcher(t);
            while (n.find()) {
                out.add(new BigDecimal(n.group()).stripTrailingZeros());
            }
        });
        return out;
    }

    /** Every whole number the student wrote in this chat, as digits or as a word. Mate's own messages do not count. */
    static Set<Integer> typed(String message, List<Turn> history) {
        StringBuilder all = new StringBuilder(message);
        history.stream().filter(Turn::fromStudent).forEach(t -> all.append(" ; ").append(t.text()));
        Set<Integer> out = new HashSet<>();
        Matcher n = Pattern.compile("(?<![\\d.])\\d{1,5}(?!\\d|\\.\\d|\\s*%)").matcher(all);
        while (n.find()) {
            out.add(Integer.parseInt(n.group()));
        }
        Matcher w = CLASSES.matcher(all.toString().toLowerCase(Locale.ROOT));
        while (w.find()) {
            out.add(count(w.group(1)));
        }
        return out;
    }

    private static int count(String w) {
        return switch (w) {
            case "one", "ek", "a" -> 1;
            case "two", "do" -> 2;
            case "three", "teen" -> 3;
            case "four", "char", "chaar" -> 4;
            case "five", "paanch", "panch" -> 5;
            case "six" -> 6;
            case "seven", "saat" -> 7;
            case "eight" -> 8;
            case "nine" -> 9;
            case "ten", "das" -> 10;
            default -> Integer.parseInt(w);
        };
    }
}
