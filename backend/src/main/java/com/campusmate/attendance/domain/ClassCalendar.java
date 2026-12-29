package com.campusmate.attendance.domain;

import com.campusmate.attendance.RecordStatus;
import com.campusmate.attendance.domain.AttendanceLedger.Mark;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Which classes really happen on a date: the weekly timetable without holidays and without days after the last working day.
 * Lab periods of one subject straight after each other are one session, and a lab session counts as the number of attendances
 * the student set for that subject (normally 1). Every count in the app goes through here, so two pages cannot disagree.
 * Pure Java, integers only.
 */
public final class ClassCalendar {

    /** A short break between two lab periods still makes them one lab. */
    static final int LAB_GAP_MINUTES = 10;

    /** One row of the timetable. */
    public record Period(DayOfWeek weekday, LocalTime start, LocalTime end, String subjectCode, boolean lab) {
    }

    /** One class as attendance sees it. starts = the start of every period in it. */
    public record Session(DayOfWeek weekday, LocalTime start, LocalTime end, String subjectCode, int countsAs, Set<LocalTime> starts) {
    }

    /** classes = attendances held; cancelled = attendances not counted because the student marked them as cancelled. */
    public record Held(int classes, int cancelled) {
    }

    private final Map<DayOfWeek, List<Session>> week = new LinkedHashMap<>();
    private final Set<String> labs = new TreeSet<>();
    private final Set<LocalDate> holidays;
    private final LocalDate lastWorkingDay;

    public ClassCalendar(List<Period> timetable, Map<String, Integer> labCountsAs, Set<LocalDate> holidays, LocalDate lastWorkingDay) {
        this.holidays = Set.copyOf(holidays);
        this.lastWorkingDay = lastWorkingDay;
        List<Period> sorted = timetable.stream().sorted(Comparator.comparing(Period::start)).toList();
        for (Period p : sorted) {
            if (p.lab()) {
                labs.add(p.subjectCode());
            }
            List<Session> day = week.computeIfAbsent(p.weekday(), k -> new ArrayList<>());
            int joined = p.lab() ? openLab(day, p, sorted) : -1;
            if (joined >= 0) {
                Session s = day.get(joined);
                Set<LocalTime> starts = new TreeSet<>(s.starts());
                starts.add(p.start());
                day.set(joined, new Session(s.weekday(), s.start(), p.end().isAfter(s.end()) ? p.end() : s.end(), s.subjectCode(), s.countsAs(), starts));
            } else {
                day.add(new Session(p.weekday(), p.start(), p.end(), p.subjectCode(), p.lab() ? labCountsAs.getOrDefault(p.subjectCode(), 1) : 1, Set.of(p.start())));
            }
        }
    }

    /** The lab session of the same subject that this period continues, or -1. */
    private static int openLab(List<Session> day, Period p, List<Period> all) {
        for (int i = day.size() - 1; i >= 0; i--) {
            Session s = day.get(i);
            boolean lab = all.stream().anyMatch(x -> x.lab() && x.weekday() == s.weekday() && x.subjectCode().equals(s.subjectCode()) && x.start().equals(s.start()));
            if (lab && s.subjectCode().equals(p.subjectCode()) && !p.start().isAfter(s.end().plusMinutes(LAB_GAP_MINUTES))) {
                return i;
            }
        }
        return -1;
    }

    public LocalDate lastWorkingDay() {
        return lastWorkingDay;
    }

    public Set<LocalDate> holidays() {
        return holidays;
    }

    public boolean hasClasses(String subjectCode) {
        return week.values().stream().flatMap(List::stream).anyMatch(s -> s.subjectCode().equals(subjectCode));
    }

    public boolean hasLab(String subjectCode) {
        return labs.contains(subjectCode);
    }

    public Map<DayOfWeek, List<Session>> week() {
        return week;
    }

    public boolean over(LocalDate d) {
        return lastWorkingDay != null && d.isAfter(lastWorkingDay);
    }

    /** Classes on one date, in order. */
    public List<Session> on(LocalDate d) {
        return holidays.contains(d) || over(d) ? List.of() : week.getOrDefault(d.getDayOfWeek(), List.of());
    }

    /**
     * The student's marks with the weight of their class. Two marks inside one joined lab become one: the mark of its first
     * period, or the other one when the first was never marked.
     */
    public List<Mark> weigh(List<Mark> marks) {
        Map<String, Mark> out = new LinkedHashMap<>();
        Set<String> exact = new TreeSet<>();
        for (Mark m : marks) {
            List<Session> day = week.getOrDefault(m.date().getDayOfWeek(), List.of()).stream().filter(s -> s.subjectCode().equals(m.subjectCode())).toList();
            Session s = m.start() == null ? (day.size() == 1 ? day.get(0) : null)
                    : day.stream().filter(x -> x.starts().contains(m.start())).findFirst().orElse(null);
            LocalTime start = s == null || m.start() == null ? m.start() : s.start();
            String key = m.subjectCode() + "|" + m.date() + "|" + start;
            boolean first = s == null || m.start() == null || m.start().equals(s.start());
            if (!out.containsKey(key) || (first && !exact.contains(key))) {
                out.put(key, new Mark(m.subjectCode(), m.date(), start, m.status(), s == null ? 1 : s.countsAs()));
            }
            if (first) {
                exact.add(key);
            }
        }
        return List.copyOf(out.values());
    }

    /**
     * Attendances of one subject from {@code from} to {@code to} (both included): the timetable, corrected by the student's marks
     * (cancelled classes are left out, extra classes they marked are added). {@code weighed} comes from {@link #weigh}.
     */
    public Held held(String subjectCode, LocalDate from, LocalDate to, List<Mark> weighed) {
        int classes = 0, cancelled = 0;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            LocalDate day = d;
            List<Mark> marks = weighed.stream().filter(m -> m.subjectCode().equals(subjectCode) && m.date().equals(day)).toList();
            Mark whole = marks.stream().filter(m -> m.start() == null).findFirst().orElse(null);
            if (whole != null) { // one mark for the day, as in an imported daily file
                classes += whole.status() == RecordStatus.CANCELLED ? 0 : whole.weight();
                cancelled += whole.status() == RecordStatus.CANCELLED ? whole.weight() : 0;
                continue;
            }
            List<Session> sessions = on(d).stream().filter(s -> s.subjectCode().equals(subjectCode)).toList();
            for (Session s : sessions) {
                boolean off = marks.stream().anyMatch(m -> m.start().equals(s.start()) && m.status() == RecordStatus.CANCELLED);
                classes += off ? 0 : s.countsAs();
                cancelled += off ? s.countsAs() : 0;
            }
            classes += marks.stream().filter(m -> m.status() != RecordStatus.CANCELLED && sessions.stream().noneMatch(s -> s.start().equals(m.start())))
                    .mapToInt(Mark::weight).sum();
        }
        return new Held(classes, cancelled);
    }
}
