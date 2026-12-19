package com.campusmate.planner.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusmate.attendance.domain.AttendanceMath;
import com.campusmate.planner.domain.SkipPlanner.Counts;
import com.campusmate.planner.domain.SkipPlanner.Decision;
import com.campusmate.planner.domain.SkipPlanner.PlannedClass;
import com.campusmate.planner.domain.SkipPlanner.PlannerResult;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SkipPlannerTest {

    static final LocalTime NINE = LocalTime.of(9, 0);
    static final LocalTime TEN = LocalTime.of(10, 0);
    // Mon 21 Dec 2026 .. Sun 27 Dec 2026, Christmas (Fri 25) is a holiday.
    static final LocalDate MON = LocalDate.of(2026, 12, 21);
    static final LocalDate SUN = LocalDate.of(2026, 12, 27);

    static final Map<DayOfWeek, List<PlannedClass>> TIMETABLE = Map.of(
            DayOfWeek.MONDAY, List.of(new PlannedClass(TEN, "B"), new PlannedClass(NINE, "A")),
            DayOfWeek.TUESDAY, List.of(new PlannedClass(NINE, "A")),
            DayOfWeek.FRIDAY, List.of(new PlannedClass(NINE, "B")));

    @Test
    void picksTheDaysThatFitTheBudget() {
        // A 40/50 (80%), B 30/40 (75%). Upcoming: A=2 (Mon, Tue), B=1 (Mon; Fri is a holiday).
        // Budget A = floor((100*42 - 75*52)/100) = 3, B = floor((100*31 - 75*41)/100) = 0.
        PlannerResult r = SkipPlanner.plan(MON, SUN, TIMETABLE, Set.of(LocalDate.of(2026, 12, 25)),
                Map.of("A", new Counts(40, 50), "B", new Counts(30, 40)), 75);

        assertThat(r.fullDaysOff()).containsExactly(LocalDate.of(2026, 12, 22));
        assertThat(r.perSubject()).containsExactly(
                new SkipPlanner.SubjectBudget("A", 2, 3, 2),
                new SkipPlanner.SubjectBudget("B", 1, 0, 0));
        assertThat(r.days()).hasSize(2);

        SkipPlanner.DayPlan monday = r.days().get(0);
        assertThat(monday.date()).isEqualTo(MON);
        assertThat(monday.classes()).extracting(SkipPlanner.ClassDecision::start).containsExactly(NINE, TEN);
        assertThat(monday.classes()).allMatch(c -> c.decision() == Decision.ATTEND);
        assertThat(monday.classes().get(1).reason()).contains("Needed to keep B at 75%");

        assertThat(r.days().get(1).classes()).allMatch(c -> c.decision() == Decision.SKIP_OK);
        assertThat(r.note()).contains("assuming you attend every other class");
    }

    @Test
    void followingThePlanKeepsEverySubjectAtTheRule() {
        Map<String, Counts> current = Map.of("A", new Counts(40, 50), "B", new Counts(30, 40));
        PlannerResult r = SkipPlanner.plan(MON, SUN, TIMETABLE, Set.of(LocalDate.of(2026, 12, 25)), current, 75);

        Map<String, int[]> after = new HashMap<>();
        current.forEach((k, v) -> after.put(k, new int[]{v.attended(), v.total()}));
        r.days().forEach(day -> day.classes().forEach(c -> {
            int[] at = after.get(c.subjectCode());
            at[1]++;
            if (c.decision() == Decision.ATTEND) {
                at[0]++;
            }
        }));
        after.forEach((code, at) -> assertThat(100L * at[0]).as(code).isGreaterThanOrEqualTo(75L * at[1]));
        assertThat(AttendanceMath.canSkip(after.get("A")[0], after.get("A")[1], 75)).isGreaterThanOrEqualTo(0);
    }

    @Test
    void rangeWithOnlyHolidays() {
        LocalDate xmas = LocalDate.of(2026, 12, 25);
        PlannerResult r = SkipPlanner.plan(xmas, xmas, TIMETABLE, Set.of(xmas), Map.of(), 75);
        assertThat(r.days()).isEmpty();
        assertThat(r.fullDaysOff()).isEmpty();
        assertThat(r.perSubject()).isEmpty();
    }

    @Test
    void emptyTimetable() {
        PlannerResult r = SkipPlanner.plan(MON, SUN, Map.of(), Set.of(), Map.of(), 75);
        assertThat(r.days()).isEmpty();
        assertThat(r.fullDaysOff()).isEmpty();
    }

    @Test
    void subjectInTimetableWithoutAttendanceCountsAsNoClassesYet() {
        Map<DayOfWeek, List<PlannedClass>> tt = Map.of(DayOfWeek.WEDNESDAY, List.of(new PlannedClass(NINE, "X")));
        LocalDate wed = LocalDate.of(2026, 12, 23);
        PlannerResult r = SkipPlanner.plan(wed, wed, tt, Set.of(), Map.of(), 75);
        assertThat(r.perSubject()).containsExactly(new SkipPlanner.SubjectBudget("X", 1, 0, 0));
        assertThat(r.fullDaysOff()).isEmpty();
    }

    @Test
    void fewestClassesFirstThenEarliest() {
        // Plenty of budget for A only: both single-class days off before the two-class day.
        Map<DayOfWeek, List<PlannedClass>> tt = Map.of(
                DayOfWeek.MONDAY, List.of(new PlannedClass(NINE, "A"), new PlannedClass(TEN, "A")),
                DayOfWeek.TUESDAY, List.of(new PlannedClass(NINE, "A")),
                DayOfWeek.WEDNESDAY, List.of(new PlannedClass(NINE, "A")));
        // A 90/100: upcoming 4, budget floor((9400 - 7800)/100) = 16 -> every day fits.
        PlannerResult r = SkipPlanner.plan(MON, MON.plusDays(2), tt, Set.of(), Map.of("A", new Counts(90, 100)), 75);
        assertThat(r.fullDaysOff()).containsExactly(MON, MON.plusDays(1), MON.plusDays(2));

        // A 76/100: budget floor((8000 - 7800)/100) = 2 -> Tue and Wed (1 class each) win over Mon (2 classes).
        PlannerResult tight = SkipPlanner.plan(MON, MON.plusDays(2), tt, Set.of(), Map.of("A", new Counts(76, 100)), 75);
        assertThat(tight.fullDaysOff()).containsExactly(MON.plusDays(1), MON.plusDays(2));
    }

    @Test
    void rejectsBadRanges() {
        assertThatThrownBy(() -> SkipPlanner.plan(SUN, MON, TIMETABLE, Set.of(), Map.of(), 75))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SkipPlanner.plan(MON, MON.plusDays(200), TIMETABLE, Set.of(), Map.of(), 75))
                .isInstanceOf(IllegalArgumentException.class);
    }
    @Test
    void planningAgainstTheClearPercentGivesFewerOrEqualDaysOffThanTheRule() {
        Map<DayOfWeek, List<PlannedClass>> week = new java.util.EnumMap<>(DayOfWeek.class);
        for (DayOfWeek d : DayOfWeek.values()) {
            week.put(d, List.of(new PlannedClass(NINE, "A")));
        }
        // 30 of 33 now; 7 upcoming classes of A. Attending all gives 37 of 40 = 92.5%.
        Map<String, Counts> now = Map.of("A", new Counts(30, 33));
        PlannerResult atRule = SkipPlanner.plan(MON, SUN, week, Set.of(), now, 75);
        PlannerResult clear = SkipPlanner.plan(MON, SUN, week, Set.of(), now, 85);
        // at 85%: slack = 100*37 - 85*40 = 300 -> 3 skips; at 75%: 3700 - 3000 = 700 -> 7 skips
        assertThat(clear.perSubject().get(0).skipBudget()).isEqualTo(3);
        assertThat(atRule.perSubject().get(0).skipBudget()).isEqualTo(7);
        assertThat(clear.requiredPercent()).isEqualTo(85);
        assertThat(clear.fullDaysOff().size()).isLessThanOrEqualTo(atRule.fullDaysOff().size());
    }
}
