package com.campusmate.timetable;

import com.campusmate.attendance.CalendarService;
import com.campusmate.attendance.Subject;
import com.campusmate.attendance.SubjectRepository;
import com.campusmate.attendance.domain.ClassCalendar;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TimetableService {

    public enum When { DONE, NOW, NEXT, LATER }

    public record ClassItem(LocalTime start, LocalTime end, String subjectCode, String subjectName, String room,
                            Kind kind, When nowOrNext, int countsAs) {
        public ClassItem(LocalTime start, LocalTime end, String subjectCode, String subjectName, String room, Kind kind, When nowOrNext) {
            this(start, end, subjectCode, subjectName, room, kind, nowOrNext, 1);
        }
    }

    /** lastWorkingDay: null when not known. After it there are no classes, so no "next class" either. */
    public record Today(LocalDate date, List<ClassItem> classes, LocalDate lastWorkingDay) {
        public Today(LocalDate date, List<ClassItem> classes) {
            this(date, classes, null);
        }
    }

    public record Week(Map<DayOfWeek, List<ClassItem>> days) {
    }

    private final TimetableSlotRepository slots;
    private final SubjectRepository subjects;
    private final Clock clock;
    private final CalendarService calendars;

    public TimetableService(TimetableSlotRepository slots, SubjectRepository subjects, Clock clock, CalendarService calendars) {
        this.slots = slots;
        this.subjects = subjects;
        this.clock = clock;
        this.calendars = calendars;
    }

    public Today today(long userId) {
        LocalDate date = LocalDate.now(clock);
        LocalTime now = LocalTime.now(clock);
        Map<String, String> names = names(userId);
        List<TimetableSlot> list = slots.findByUserIdAndWeekdayOrderByStartTime(userId, date.getDayOfWeek());
        ClassCalendar calendar = calendars.of(userId);
        List<ClassCalendar.Session> sessions = calendar.over(date) ? List.of() : calendar.week().getOrDefault(date.getDayOfWeek(), List.of());
        boolean nextGiven = false;
        List<ClassItem> items = new java.util.ArrayList<>();
        for (ClassCalendar.Session c : sessions) {
            TimetableSlot s = list.stream().filter(x -> x.getStartTime().equals(c.start()) && x.getSubjectCode().equals(c.subjectCode())).findFirst().orElseThrow();
            When w;
            if (!c.end().isAfter(now)) {
                w = When.DONE;
            } else if (!s.getStartTime().isAfter(now)) {
                w = When.NOW;
            } else if (!nextGiven) {
                w = When.NEXT;
                nextGiven = true;
            } else {
                w = When.LATER;
            }
            items.add(new ClassItem(c.start(), c.end(), s.getSubjectCode(), names.getOrDefault(s.getSubjectCode(), s.getSubjectCode()), s.getRoom(), s.getKind(), w, c.countsAs()));
        }
        return new Today(date, items, calendar.lastWorkingDay());
    }

    public Week week(long userId) {
        Map<String, String> names = names(userId);
        Map<DayOfWeek, List<ClassItem>> days = new LinkedHashMap<>();
        for (DayOfWeek d : DayOfWeek.values()) {
            days.put(d, new java.util.ArrayList<>());
        }
        slots.findByUserIdOrderByWeekdayAscStartTimeAsc(userId)
                .forEach(s -> days.get(s.getWeekday()).add(item(s, names, When.LATER)));
        days.values().removeIf(List::isEmpty);
        return new Week(days);
    }

    private static ClassItem item(TimetableSlot s, Map<String, String> names, When w) {
        return new ClassItem(s.getStartTime(), s.getEndTime(), s.getSubjectCode(),
                names.getOrDefault(s.getSubjectCode(), s.getSubjectCode()), s.getRoom(), s.getKind(), w);
    }

    private Map<String, String> names(long userId) {
        return subjects.findByUserIdOrderByCode(userId).stream()
                .collect(Collectors.toMap(Subject::getCode, Subject::getName, (a, b) -> a));
    }
}
