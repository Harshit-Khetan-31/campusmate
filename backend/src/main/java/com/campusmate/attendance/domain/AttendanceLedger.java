package com.campusmate.attendance.domain;

import com.campusmate.attendance.RecordStatus;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Live attendance = imported baseline + classes recorded after the baseline date.
 * Also finds past classes that have no mark yet, so the app asks instead of guessing (integers only, no Spring).
 */
public final class AttendanceLedger {

    /** How far back the app asks about unmarked classes. */
    public static final int PENDING_LOOKBACK_DAYS = 14;

    private AttendanceLedger() {
    }

    public record Baseline(String subjectCode, int attended, int total, LocalDate asOf) {
    }

    /** weight = attendances this class counts as (a lab can count as more than one, see {@link ClassCalendar}). */
    public record Mark(String subjectCode, LocalDate date, LocalTime start, RecordStatus status, int weight) {
        public Mark(String subjectCode, LocalDate date, LocalTime start, RecordStatus status) {
            this(subjectCode, date, start, status, 1);
        }
    }

    public record Counts(int attended, int total) {
    }

    public record Slot(DayOfWeek weekday, LocalTime start, LocalTime end, String subjectCode) {
    }

    public record PendingClass(LocalDate date, LocalTime start, LocalTime end, String subjectCode) {
    }

    /**
     * Counts per subject. Records on or before a subject's baseline date are already inside the baseline and are ignored.
     * PRESENT: +1/+1. ABSENT and LEAVE: +0/+1 (default college rule: leave counts absent). CANCELLED: not counted.
     */
    public static Map<String, Counts> liveCounts(List<Baseline> baselines, List<Mark> marks) {
        Map<String, int[]> acc = new TreeMap<>();
        Map<String, LocalDate> asOf = new HashMap<>();
        for (Baseline b : baselines) {
            acc.put(b.subjectCode(), new int[]{b.attended(), b.total()});
            asOf.put(b.subjectCode(), b.asOf());
        }
        for (Mark m : marks) {
            LocalDate cut = asOf.get(m.subjectCode());
            if (cut != null && !m.date().isAfter(cut)) {
                continue;
            }
            int[] c = acc.computeIfAbsent(m.subjectCode(), k -> new int[2]);
            switch (m.status()) {
                case PRESENT -> { c[0] += m.weight(); c[1] += m.weight(); }
                case ABSENT, LEAVE -> c[1] += m.weight();
                case CANCELLED -> { }
            }
        }
        Map<String, Counts> out = new TreeMap<>();
        acc.forEach((k, v) -> out.put(k, new Counts(v[0], v[1])));
        return out;
    }

    /**
     * Past timetable classes (ended by {@code now}) after each subject's starting point with no record yet.
     * Starting point = baseline date, else the latest record for that subject; subjects with neither are skipped.
     * Never looks back more than {@link #PENDING_LOOKBACK_DAYS} days.
     */
    public static List<PendingClass> pending(List<Slot> timetable, Set<LocalDate> holidays, List<Baseline> baselines,
                                             List<Mark> marks, LocalDate today, LocalTime now) {
        Map<String, LocalDate> since = new HashMap<>();
        baselines.forEach(b -> since.put(b.subjectCode(), b.asOf()));
        for (Mark m : marks) {
            if (!since.containsKey(m.subjectCode()) || isLaterAndNotFromBaseline(m, since, baselines)) {
                since.merge(m.subjectCode(), m.date(), (a, b) -> a.isAfter(b) ? a : b);
            }
        }
        Set<String> marked = new HashSet<>();
        Set<String> markedWholeDay = new HashSet<>();
        for (Mark m : marks) {
            if (m.start() == null) {
                markedWholeDay.add(m.subjectCode() + "|" + m.date());
            } else {
                marked.add(m.subjectCode() + "|" + m.date() + "|" + m.start());
            }
        }
        LocalDate earliest = today.minusDays(PENDING_LOOKBACK_DAYS);
        List<PendingClass> out = new ArrayList<>();
        for (Slot s : timetable) {
            LocalDate start = since.get(s.subjectCode());
            if (start == null) {
                continue;
            }
            LocalDate from = start.plusDays(1).isBefore(earliest) ? earliest : start.plusDays(1);
            for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
                if (d.getDayOfWeek() != s.weekday() || holidays.contains(d)) {
                    continue;
                }
                if (d.equals(today) && s.end().isAfter(now)) {
                    continue; // not over yet
                }
                if (marked.contains(s.subjectCode() + "|" + d + "|" + s.start())
                        || markedWholeDay.contains(s.subjectCode() + "|" + d)) {
                    continue;
                }
                out.add(new PendingClass(d, s.start(), s.end(), s.subjectCode()));
            }
        }
        out.sort(Comparator.comparing(PendingClass::date).thenComparing(PendingClass::start));
        return out;
    }

    private static boolean isLaterAndNotFromBaseline(Mark m, Map<String, LocalDate> since, List<Baseline> baselines) {
        // With a baseline, the starting point stays the baseline date: later marks are what we're checking for.
        return baselines.stream().noneMatch(b -> b.subjectCode().equals(m.subjectCode()));
    }
}
