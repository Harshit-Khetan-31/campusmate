package com.campusmate.planner.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Finds which days in a date range can be taken fully off while every subject stays at the rule,
 * assuming every other class in the range is attended (attendance-domain skill, "Planner").
 *
 * <ol>
 *   <li>Count upcoming classes per subject in the range (holidays skipped): u_s.</li>
 *   <li>Skip budget per subject if everything else is attended: b_s = max(0, floorDiv(100(a+u) - p(t+u), 100)).</li>
 *   <li>Go through days with classes, fewest classes first then earliest. A day is a full day off when, for every
 *       subject on it, that day's classes fit in the remaining budget; then the budget is spent.</li>
 * </ol>
 * Pure Java, integers only.
 */
public final class SkipPlanner {

    public static final int MAX_RANGE_DAYS = 120;
    public static final String NOTE =
            "A plan based on your imported data, assuming you attend every other class in this range. Confirm on the official portal.";

    private SkipPlanner() {
    }

    /** One class in the weekly timetable. */
    /** countsAs = attendances it counts as: 1, or more for some labs. */
    public record PlannedClass(LocalTime start, String subjectCode, int countsAs) {
        public PlannedClass(LocalTime start, String subjectCode) {
            this(start, subjectCode, 1);
        }
    }

    /** Current counts for a subject. */
    public record Counts(int attended, int total) {
    }

    public enum Decision { SKIP_OK, ATTEND }

    public record ClassDecision(LocalTime start, String subjectCode, Decision decision, String reason, int countsAs) {
    }

    public record DayPlan(LocalDate date, List<ClassDecision> classes) {
    }

    public record SubjectBudget(String subjectCode, int upcoming, int skipBudget, int remainingBudget) {
    }

    /** requiredPercent says what the plan kept every subject at (e.g. 75, or the clear percent 85). */
    public record PlannerResult(LocalDate from, LocalDate to, List<LocalDate> fullDaysOff,
                                List<SubjectBudget> perSubject, List<DayPlan> days, String note, int requiredPercent) {
    }

    public static PlannerResult plan(LocalDate from, LocalDate to,
                                     Map<DayOfWeek, List<PlannedClass>> timetable,
                                     Set<LocalDate> holidays,
                                     Map<String, Counts> current,
                                     int requiredPercent) {
        return plan(from, to, d -> holidays.contains(d) ? List.of() : timetable.getOrDefault(d.getDayOfWeek(), List.of()), current, requiredPercent);
    }

    /** classesOn = the classes that really happen on a date (no holidays, nothing after the last working day). */
    public static PlannerResult plan(LocalDate from, LocalDate to,
                                     java.util.function.Function<LocalDate, List<PlannedClass>> classesOn,
                                     Map<String, Counts> current,
                                     int requiredPercent) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("'to' must be on or after 'from'");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_RANGE_DAYS) {
            throw new IllegalArgumentException("Pick a range of at most " + MAX_RANGE_DAYS + " days");
        }
        if (requiredPercent < 1 || requiredPercent > 100) {
            throw new IllegalArgumentException("required percent must be between 1 and 100");
        }

        // 1. Class days in the range, and upcoming classes per subject.
        Map<LocalDate, List<PlannedClass>> classDays = new TreeMap<>();
        Map<String, Integer> upcoming = new TreeMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            List<PlannedClass> classes = classesOn.apply(d);
            if (classes.isEmpty()) {
                continue;
            }
            List<PlannedClass> sorted = classes.stream().sorted(Comparator.comparing(PlannedClass::start)).toList();
            classDays.put(d, sorted);
            sorted.forEach(c -> upcoming.merge(c.subjectCode(), c.countsAs(), Integer::sum));
        }

        // 2. Skip budget per subject.
        Map<String, Integer> budget = new LinkedHashMap<>();
        upcoming.forEach((code, u) -> {
            Counts c = current.getOrDefault(code, new Counts(0, 0));
            long slack = 100L * (c.attended() + u) - (long) requiredPercent * (c.total() + u);
            budget.put(code, (int) Math.max(0, Math.floorDiv(slack, 100)));
        });
        Map<String, Integer> remaining = new LinkedHashMap<>(budget);

        // 3. Greedy: fewest classes first, then earliest.
        List<LocalDate> order = new ArrayList<>(classDays.keySet());
        order.sort(Comparator.comparingInt((LocalDate d) -> classDays.get(d).size()).thenComparing(d -> d));
        List<LocalDate> fullDaysOff = new ArrayList<>();
        for (LocalDate d : order) {
            Map<String, Integer> needed = countBySubject(classDays.get(d));
            boolean fits = needed.entrySet().stream().allMatch(e -> e.getValue() <= remaining.get(e.getKey()));
            if (fits) {
                needed.forEach((code, n) -> remaining.merge(code, -n, Integer::sum));
                fullDaysOff.add(d);
            }
        }
        fullDaysOff.sort(Comparator.naturalOrder());

        // 4. Per-class decisions with a reason.
        List<DayPlan> days = new ArrayList<>();
        classDays.forEach((d, classes) -> {
            boolean off = fullDaysOff.contains(d);
            List<ClassDecision> decisions = classes.stream().map(c -> off
                    ? new ClassDecision(c.start(), c.subjectCode(), Decision.SKIP_OK,
                            "Part of a full day off. " + c.subjectCode() + " stays at " + requiredPercent + "% if you attend the rest.", c.countsAs())
                    : new ClassDecision(c.start(), c.subjectCode(), Decision.ATTEND, attendReason(c, remaining, requiredPercent), c.countsAs()))
                    .toList();
            days.add(new DayPlan(d, decisions));
        });

        List<SubjectBudget> perSubject = upcoming.entrySet().stream()
                .map(e -> new SubjectBudget(e.getKey(), e.getValue(), budget.get(e.getKey()), remaining.get(e.getKey())))
                .toList();

        return new PlannerResult(from, to, List.copyOf(fullDaysOff), perSubject, List.copyOf(days), NOTE, requiredPercent);
    }

    private static Map<String, Integer> countBySubject(List<PlannedClass> classes) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        classes.forEach(c -> counts.merge(c.subjectCode(), c.countsAs(), Integer::sum));
        return counts;
    }

    private static String attendReason(PlannedClass c, Map<String, Integer> remaining, int p) {
        String code = c.subjectCode();
        int spare = remaining.getOrDefault(code, 0);
        if (spare >= c.countsAs()) {
            return "Go if you can: " + spare + " spare skip" + (spare == 1 ? "" : "s") + " left in " + code
                    + ", but not enough to free this whole day.";
        }
        return "Needed to keep " + code + " at " + p + "%.";
    }
}
