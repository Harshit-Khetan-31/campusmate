package com.campusmate.attendance.domain;

import static com.campusmate.attendance.RecordStatus.ABSENT;
import static com.campusmate.attendance.RecordStatus.CANCELLED;
import static com.campusmate.attendance.RecordStatus.PRESENT;
import static org.assertj.core.api.Assertions.assertThat;

import com.campusmate.attendance.domain.AttendanceLedger.Baseline;
import com.campusmate.attendance.domain.AttendanceLedger.Counts;
import com.campusmate.attendance.domain.AttendanceLedger.Mark;
import com.campusmate.attendance.domain.ClassCalendar.Held;
import com.campusmate.attendance.domain.ClassCalendar.Period;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClassCalendarTest {

    static final LocalDate MON = LocalDate.of(2026, 12, 21);
    static final LocalTime T9 = LocalTime.of(9, 0), T10 = LocalTime.of(10, 0), T11 = LocalTime.of(11, 0), T12 = LocalTime.of(12, 0), T14 = LocalTime.of(14, 0), T15 = LocalTime.of(15, 0);

    static Period lab(LocalTime a, LocalTime b, String code) {
        return new Period(DayOfWeek.MONDAY, a, b, code, true);
    }

    static Period lecture(DayOfWeek d, LocalTime a, LocalTime b, String code) {
        return new Period(d, a, b, code, false);
    }

    private static ClassCalendar of(List<Period> p, Map<String, Integer> labs, Set<LocalDate> off, LocalDate last) {
        return new ClassCalendar(p, labs, off, last);
    }

    @Test
    void labPeriodsInARowAreOneClassButLecturesAreNot() {
        ClassCalendar c = of(List.of(lab(T9, T10, "OOP"), lab(T10, T11, "OOP"), lab(T11, T12, "OOP"), lab(T14, T15, "OOP"),
                lecture(DayOfWeek.TUESDAY, T9, T10, "DST"), lecture(DayOfWeek.TUESDAY, T10, T11, "DST")), Map.of(), Set.of(), null);
        assertThat(c.on(MON)).hasSize(2);
        assertThat(c.on(MON).get(0).end()).isEqualTo(T12);
        assertThat(c.on(MON.plusDays(1))).hasSize(2);
        assertThat(c.held("OOP", MON, MON.plusDays(6), List.of())).isEqualTo(new Held(2, 0));
    }

    @Test
    void aLectureNextToALabOfTheSameSubjectStaysItsOwnClass() {
        ClassCalendar c = of(List.of(lecture(DayOfWeek.MONDAY, T9, T10, "OOP"), lab(T10, T11, "OOP"), lab(T11, T12, "OOP")), Map.of("OOP", 2), Set.of(), null);
        assertThat(c.on(MON)).hasSize(2);
        assertThat(c.held("OOP", MON, MON, List.of()).classes()).isEqualTo(3); // lecture 1 + lab 2
    }

    @Test
    void holidaysAndDaysAfterTheLastOneAreNotCounted() {
        List<Period> week = List.of(lecture(DayOfWeek.MONDAY, T9, T10, "DST"), lecture(DayOfWeek.WEDNESDAY, T9, T10, "DST"), lecture(DayOfWeek.FRIDAY, T9, T10, "DST"));
        assertThat(of(week, Map.of(), Set.of(), null).held("DST", MON, MON.plusDays(13), List.of()).classes()).isEqualTo(6);
        assertThat(of(week, Map.of(), Set.of(MON.plusDays(4)), null).held("DST", MON, MON.plusDays(13), List.of()).classes()).isEqualTo(5);
        ClassCalendar ended = of(week, Map.of(), Set.of(MON.plusDays(4)), MON.plusDays(9)); // Wed 30 Dec, itself a working day
        assertThat(ended.held("DST", MON, MON.plusDays(30), List.of()).classes()).isEqualTo(4);
        assertThat(ended.on(MON.plusDays(9))).hasSize(1);
        assertThat(ended.on(MON.plusDays(11))).isEmpty();
    }

    @Test
    void cancelledClassesAreLeftOutAndExtraOnesAdded() {
        ClassCalendar c = of(List.of(lecture(DayOfWeek.MONDAY, T9, T10, "DST"), lecture(DayOfWeek.MONDAY, T14, T15, "DST")), Map.of(), Set.of(), null);
        List<Mark> marks = c.weigh(List.of(new Mark("DST", MON, T9, CANCELLED), new Mark("DST", MON.plusDays(1), T11, PRESENT), new Mark("OS", MON, T9, PRESENT)));
        assertThat(c.held("DST", MON, MON.plusDays(1), marks)).isEqualTo(new Held(2, 1));
    }

    @Test
    void bothHoursOfAJoinedLabCountOnceAndTheFirstHourDecides() {
        ClassCalendar c = of(List.of(lab(T9, T10, "OOP"), lab(T10, T11, "OOP")), Map.of(), Set.of(), null);
        List<Mark> marks = c.weigh(List.of(new Mark("OOP", MON, T10, ABSENT), new Mark("OOP", MON, T9, PRESENT)));
        assertThat(AttendanceLedger.liveCounts(List.of(), marks).get("OOP")).isEqualTo(new Counts(1, 1));
        assertThat(AttendanceLedger.liveCounts(List.of(), c.weigh(List.of(new Mark("OOP", MON, T10, ABSENT)))).get("OOP")).isEqualTo(new Counts(0, 1));
    }

    @Test
    void aLabThatCountsAsTwoMovesBothFigures() {
        ClassCalendar c = of(List.of(lab(T9, T11, "OOP")), Map.of("OOP", 2), Set.of(), null);
        List<Mark> marks = c.weigh(List.of(new Mark("OOP", MON, T9, PRESENT), new Mark("OOP", MON.plusDays(7), null, ABSENT)));
        assertThat(AttendanceLedger.liveCounts(List.of(new Baseline("OOP", 12, 15, MON.minusDays(1))), marks).get("OOP")).isEqualTo(new Counts(14, 19));
        assertThat(c.held("OOP", MON, MON.plusDays(7), marks).classes()).isEqualTo(4);
    }
}
