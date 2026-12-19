package com.campusmate.gpa.domain;

import com.campusmate.gpa.domain.MarksScheme.Band;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "How many marks do I need?" All integer maths, exact. Per subject it scans every possible SEE mark (at most
 * seeRawMax + 1 values) through the scheme itself, so any rounding or pass-minimum rule is honoured with no formula
 * drift. For a whole semester it picks one grade per subject with a small exact DP: reach the required grade points
 * with the fewest SEE marks in total (ties: the lowest single-subject requirement). Every subject is planned to pass.
 */
public final class MarksPlanner {

    private static final int MAX_SUBJECTS = 20;

    private MarksPlanner() {
    }

    public enum NeedStatus { ALREADY_SAFE, NEEDED, NOT_REACHABLE }

    /** @param seeRaw SEE marks (out of the scheme's raw maximum) needed; 0 unless status is NEEDED */
    public record Needed(NeedStatus status, int seeRaw) {
    }

    /** One subject of the semester. finalGrade is set once the result is known; such a subject is not planned. */
    public record SubjectInput(String code, int credits, int cie, String finalGrade) {
    }

    public record LadderStep(String grade, int points, Needed needed) {
    }

    /**
     * @param fixed        the DP did not choose this grade (result already known, grade picked by the student, or no choice)
     * @param passFailOnly 0-credit course: nothing to plan, never counted in SGPA
     * @param cannotPass   internal marks are already below the minimum, so no SEE score can pass this subject
     */
    public record SubjectPlan(String code, int credits, int cie, String grade, int points, Needed needed, boolean fixed,
                              boolean passFailOnly, boolean cannotPass, List<LadderStep> ladder) {
    }

    public enum PlanStatus { SECURED, PLAN, NOT_REACHABLE, NOTHING_TO_PLAN }

    /**
     * @param requiredPoints grade points (credits x points, summed) the semester must reach; may be 0 or negative
     * @param plannedPoints  points the chosen grades give
     * @param maxPoints      the most this semester can give with every subject at its best reachable grade
     * @param totalSee       SEE marks to score across the subjects that still have an exam
     * @param avgSeePercent  totalSee as a percentage of the SEE maximum over those subjects (1 decimal), or null
     */
    public record Plan(PlanStatus status, long requiredPoints, long plannedPoints, long maxPoints, int credits,
                       List<SubjectPlan> subjects, int totalSee, BigDecimal avgSeePercent) {
    }

    /** Smallest SEE mark that reaches this grade or better, given the internal marks already scored. */
    public static Needed minSeeFor(MarksScheme scheme, int cie, String grade) {
        String g = grade.trim().toUpperCase(Locale.ROOT);
        if (!scheme.hasGrade(g)) {
            throw new IllegalArgumentException("Unknown grade '" + grade + "' for this grading scheme.");
        }
        int target = scheme.pointsFor(g);
        for (int s = 0; s <= scheme.seeRawMax(); s++) {
            if (scheme.pointsFor(scheme.gradeFor(cie, s)) >= target) {
                return new Needed(s == 0 ? NeedStatus.ALREADY_SAFE : NeedStatus.NEEDED, s);
            }
        }
        return new Needed(NeedStatus.NOT_REACHABLE, 0);
    }

    /** SEE marks needed for each grade in the scheme, best grade first. */
    public static List<LadderStep> ladder(MarksScheme scheme, int cie) {
        List<LadderStep> steps = new ArrayList<>();
        for (Band b : scheme.bands()) {
            steps.add(new LadderStep(b.grade(), b.points(), minSeeFor(scheme, cie, b.grade())));
        }
        steps.sort(Comparator.comparingInt(LadderStep::points).reversed());
        return steps;
    }

    private record Option(String grade, int points, Needed needed) {
        int see() {
            return needed.seeRaw();
        }
    }

    /** One subject while planning: either decided (plan != null) or free for the DP to choose (options != null). */
    private static final class Slot {
        final SubjectInput in;
        final List<LadderStep> ladder;
        SubjectPlan plan;
        List<Option> options;
        boolean hasExam;

        Slot(SubjectInput in, List<LadderStep> ladder) {
            this.in = in;
            this.ladder = ladder;
        }
    }

    /**
     * @param chosenGrades grades the student wants per subject code; those subjects are not optimised
     */
    public static Plan plan(MarksScheme scheme, List<SubjectInput> inputs, long requiredPoints, Map<String, String> chosenGrades) {
        if (inputs.size() > MAX_SUBJECTS) {
            throw new IllegalArgumentException("Too many subjects to plan (" + inputs.size() + ", at most " + MAX_SUBJECTS + ").");
        }
        List<Slot> slots = new ArrayList<>();
        long fixedPoints = 0;
        long maxPoints = 0;
        int credits = 0;

        for (SubjectInput in : inputs) {
            // A 0-credit pass/fail course has no grade, and its internals may be out of a different maximum (e.g. 100).
            Slot s = new Slot(in, in.credits() == 0 ? List.of() : ladder(scheme, in.cie()));
            slots.add(s);
            if (in.credits() == 0) {
                s.plan = new SubjectPlan(in.code(), 0, in.cie(), null, 0, new Needed(NeedStatus.ALREADY_SAFE, 0), true, true, false, s.ladder);
                continue;
            }
            credits += in.credits();
            if (in.finalGrade() != null && !in.finalGrade().isBlank()) {
                String g = in.finalGrade().trim().toUpperCase(Locale.ROOT);
                int pts = scheme.pointsFor(g);
                s.plan = new SubjectPlan(in.code(), in.credits(), in.cie(), g, pts, new Needed(NeedStatus.ALREADY_SAFE, 0), true, false, false, s.ladder);
                fixedPoints += (long) in.credits() * pts;
                maxPoints += (long) in.credits() * pts;
                continue;
            }
            List<Option> options = new ArrayList<>();
            for (LadderStep st : s.ladder) {
                if (st.needed().status() != NeedStatus.NOT_REACHABLE) {
                    options.add(new Option(st.grade(), st.points(), st.needed()));
                }
            }
            options.sort(Comparator.comparingInt(Option::points));
            if (options.isEmpty()) {
                s.plan = new SubjectPlan(in.code(), in.credits(), in.cie(), MarksScheme.FAIL, 0, new Needed(NeedStatus.NOT_REACHABLE, 0), true, false, true, s.ladder);
                continue;
            }
            s.hasExam = true;
            String wanted = chosenGrades.get(in.code().toUpperCase(Locale.ROOT));
            if (wanted != null) {
                String w = wanted.trim().toUpperCase(Locale.ROOT);
                Option o = options.stream().filter(x -> x.grade().equals(w)).findFirst().orElse(null);
                boolean outOfReach = o == null;
                if (outOfReach) {
                    o = options.get(options.size() - 1); // best reachable, flagged below
                }
                s.plan = new SubjectPlan(in.code(), in.credits(), in.cie(), o.grade(), o.points(),
                        outOfReach ? new Needed(NeedStatus.NOT_REACHABLE, 0) : o.needed(), true, false, false, s.ladder);
                fixedPoints += (long) in.credits() * o.points();
                maxPoints += (long) in.credits() * o.points();
                continue;
            }
            s.options = options;
            maxPoints += (long) in.credits() * options.get(options.size() - 1).points();
        }

        List<Slot> free = slots.stream().filter(s -> s.options != null).toList();
        if (credits == 0) {
            return assemble(PlanStatus.NOTHING_TO_PLAN, requiredPoints, 0, 0, 0, slots, scheme);
        }
        if (maxPoints < requiredPoints) {
            for (Slot s : free) {
                Option best = s.options.get(s.options.size() - 1);
                s.plan = chosen(s, best);
            }
            return assemble(PlanStatus.NOT_REACHABLE, requiredPoints, maxPoints, maxPoints, credits, slots, scheme);
        }

        long cheapest = fixedPoints;
        for (Slot s : free) {
            cheapest += (long) s.in.credits() * s.options.get(0).points();
        }
        int cap = (int) Math.max(0, requiredPoints - fixedPoints);
        int n = free.size();
        final int inf = Integer.MAX_VALUE / 4;
        int[][] sum = new int[n + 1][cap + 1];
        int[][] top = new int[n + 1][cap + 1];
        int[][] pick = new int[n + 1][cap + 1];
        int[][] from = new int[n + 1][cap + 1];
        for (int[] row : sum) java.util.Arrays.fill(row, inf);
        sum[0][0] = 0;
        for (int i = 0; i < n; i++) {
            Slot s = free.get(i);
            for (int p = 0; p <= cap; p++) {
                if (sum[i][p] >= inf) continue;
                for (int k = 0; k < s.options.size(); k++) {
                    Option o = s.options.get(k);
                    int np = (int) Math.min(cap, (long) p + (long) s.in.credits() * o.points());
                    int ns = sum[i][p] + o.see();
                    int nm = Math.max(top[i][p], o.see());
                    if (ns < sum[i + 1][np] || (ns == sum[i + 1][np] && nm < top[i + 1][np])) {
                        sum[i + 1][np] = ns;
                        top[i + 1][np] = nm;
                        pick[i + 1][np] = k;
                        from[i + 1][np] = p;
                    }
                }
            }
        }
        int p = cap;
        for (int i = n; i >= 1; i--) {
            Slot s = free.get(i - 1);
            s.plan = chosen(s, s.options.get(pick[i][p]));
            p = from[i][p];
        }
        long planned = 0;
        for (Slot s : slots) {
            planned += (long) s.plan.credits() * s.plan.points();
        }
        PlanStatus status = cheapest >= requiredPoints ? PlanStatus.SECURED : PlanStatus.PLAN;
        return assemble(status, requiredPoints, planned, maxPoints, credits, slots, scheme);
    }

    private static SubjectPlan chosen(Slot s, Option o) {
        return new SubjectPlan(s.in.code(), s.in.credits(), s.in.cie(), o.grade(), o.points(), o.needed(), false, false, false, s.ladder);
    }

    private static Plan assemble(PlanStatus status, long required, long planned, long max, int credits, List<Slot> slots,
                                 MarksScheme scheme) {
        List<SubjectPlan> subjects = new ArrayList<>();
        int totalSee = 0;
        int examSubjects = 0;
        for (Slot s : slots) {
            subjects.add(s.plan);
            if (s.hasExam && s.plan.needed().status() != NeedStatus.NOT_REACHABLE) {
                totalSee += s.plan.needed().seeRaw();
                examSubjects++;
            }
        }
        BigDecimal avg = examSubjects == 0 ? null : BigDecimal.valueOf(totalSee * 100L)
                .divide(BigDecimal.valueOf((long) examSubjects * scheme.seeRawMax()), 1, RoundingMode.HALF_UP);
        return new Plan(status, required, planned, max, credits, List.copyOf(subjects), totalSee, avg);
    }
}
