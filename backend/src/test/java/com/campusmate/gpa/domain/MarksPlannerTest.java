package com.campusmate.gpa.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusmate.gpa.domain.MarksPlanner.NeedStatus;
import com.campusmate.gpa.domain.MarksPlanner.Needed;
import com.campusmate.gpa.domain.MarksPlanner.Plan;
import com.campusmate.gpa.domain.MarksPlanner.PlanStatus;
import com.campusmate.gpa.domain.MarksPlanner.SubjectInput;
import com.campusmate.gpa.domain.MarksPlanner.SubjectPlan;
import com.campusmate.gpa.domain.MarksScheme.Band;
import com.campusmate.gpa.domain.MarksScheme.SeeRounding;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class MarksPlannerTest {

    static final MarksScheme S = MarksScheme.typical(); // 50 + 100/2, min CIE 20, SEE 35, total 40, HALF_UP

    @Test
    void marksNeededForEachGradeGivenInternalMarks() {
        assertThat(MarksPlanner.minSeeFor(S, 40, "A+")).isEqualTo(new Needed(NeedStatus.NEEDED, 79));  // 39.5 -> 40
        assertThat(MarksPlanner.minSeeFor(S, 40, "O")).isEqualTo(new Needed(NeedStatus.NEEDED, 99));   // 49.5 -> 50
        assertThat(MarksPlanner.minSeeFor(S, 40, "P")).isEqualTo(new Needed(NeedStatus.NEEDED, 35));   // SEE minimum beats the total
        assertThat(MarksPlanner.minSeeFor(S, 50, "O")).isEqualTo(new Needed(NeedStatus.NEEDED, 79));
    }

    @Test
    void gradeOutOfReachIsSaidSo() {
        assertThat(MarksPlanner.minSeeFor(S, 20, "O").status()).isEqualTo(NeedStatus.NOT_REACHABLE); // 20 + 50 = 70 max
        assertThat(MarksPlanner.minSeeFor(S, 25, "A")).isEqualTo(new Needed(NeedStatus.NEEDED, 89)); // 44.5 -> 45
        assertThat(MarksPlanner.minSeeFor(S, 19, "P").status()).isEqualTo(NeedStatus.NOT_REACHABLE); // CIE below minimum
    }

    @Test
    void alreadySafeWhenNoExamMarksAreNeeded() {
        MarksScheme easy = new MarksScheme("easy", 50, 100, 50, 0, 0, 0, SeeRounding.HALF_UP, S.bands());
        assertThat(MarksPlanner.minSeeFor(easy, 45, "P")).isEqualTo(new Needed(NeedStatus.ALREADY_SAFE, 0)); // 45 >= 40
        assertThat(MarksPlanner.minSeeFor(easy, 45, "B").status()).isEqualTo(NeedStatus.NEEDED);             // 55 needs 10
    }

    @Test
    void unknownGradeIsRejected() {
        assertThatThrownBy(() -> MarksPlanner.minSeeFor(S, 40, "Z")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cheapestPlanReachesTheRequiredPoints() {
        // two 4-credit subjects, CIE 40 and 30. Need 70 points of 80: average 8.75 SGPA.
        List<SubjectInput> subs = List.of(new SubjectInput("A1", 4, 40, null), new SubjectInput("B1", 4, 30, null));
        Plan p = MarksPlanner.plan(S, subs, 70, Map.of());
        assertThat(p.status()).isEqualTo(PlanStatus.PLAN);
        assertThat(p.plannedPoints()).isGreaterThanOrEqualTo(70);
        assertThat(p.maxPoints()).isEqualTo(4 * 10 + 4 * 9); // CIE 30 can reach at most A+ (30 + 50 = 80)
        assertThat(p.subjects()).allSatisfy(sp -> assertThat(sp.needed().status()).isEqualTo(NeedStatus.NEEDED));
    }

    @Test
    void securedWhenPassingEverythingIsEnough() {
        List<SubjectInput> subs = List.of(new SubjectInput("A1", 4, 40, null), new SubjectInput("B1", 3, 35, null));
        Plan p = MarksPlanner.plan(S, subs, 20, Map.of()); // 7 credits x P(4) = 28 >= 20
        assertThat(p.status()).isEqualTo(PlanStatus.SECURED);
        assertThat(p.subjects()).allSatisfy(sp -> {
            assertThat(sp.grade()).isEqualTo("P");
            assertThat(sp.needed().seeRaw()).isEqualTo(35);
        });
        assertThat(p.totalSee()).isEqualTo(70);
    }

    @Test
    void targetOutOfReachGivesTheBestPossible() {
        List<SubjectInput> subs = List.of(new SubjectInput("A1", 4, 30, null), new SubjectInput("B1", 4, 30, null));
        Plan p = MarksPlanner.plan(S, subs, 80, Map.of()); // best is A+ in both = 72
        assertThat(p.status()).isEqualTo(PlanStatus.NOT_REACHABLE);
        assertThat(p.plannedPoints()).isEqualTo(72);
        assertThat(p.maxPoints()).isEqualTo(72);
        assertThat(p.subjects()).allSatisfy(sp -> assertThat(sp.grade()).isEqualTo("A+"));
    }

    @Test
    void zeroCreditCoursesAreNotPlanned() {
        List<SubjectInput> subs = List.of(new SubjectInput("HS1", 0, 30, null), new SubjectInput("A1", 4, 40, null));
        Plan p = MarksPlanner.plan(S, subs, 36, Map.of());
        SubjectPlan hs = p.subjects().get(0);
        assertThat(hs.passFailOnly()).isTrue();
        assertThat(hs.grade()).isNull();
        assertThat(p.credits()).isEqualTo(4);
        assertThat(p.status()).isEqualTo(PlanStatus.PLAN);
    }

    @Test
    void onlyZeroCreditCoursesMeansNothingToPlan() {
        Plan p = MarksPlanner.plan(S, List.of(new SubjectInput("HS1", 0, 30, null)), 10, Map.of());
        assertThat(p.status()).isEqualTo(PlanStatus.NOTHING_TO_PLAN);
    }

    @Test
    void subjectWithLowInternalsCannotPassAndCountsAsF() {
        List<SubjectInput> subs = List.of(new SubjectInput("A1", 4, 10, null), new SubjectInput("B1", 4, 40, null));
        Plan p = MarksPlanner.plan(S, subs, 30, Map.of());
        SubjectPlan a = p.subjects().get(0);
        assertThat(a.cannotPass()).isTrue();
        assertThat(a.grade()).isEqualTo("F");
        assertThat(a.points()).isZero();
        assertThat(p.status()).isEqualTo(PlanStatus.PLAN); // B1 alone must give 30 of its 40: A or better
        assertThat(p.subjects().get(1).points()).isGreaterThanOrEqualTo(8);
    }

    @Test
    void finishedSubjectsKeepTheirGradeAndNeedNoExam() {
        List<SubjectInput> subs = List.of(new SubjectInput("A1", 4, 40, "O"), new SubjectInput("B1", 4, 40, null));
        Plan p = MarksPlanner.plan(S, subs, 72, Map.of()); // 40 from A1 + 32 from B1 = grade A
        SubjectPlan a = p.subjects().get(0);
        assertThat(a.fixed()).isTrue();
        assertThat(a.grade()).isEqualTo("O");
        assertThat(a.needed().seeRaw()).isZero();
        assertThat(p.subjects().get(1).grade()).isEqualTo("A");
    }

    @Test
    void studentCanPickTheGradeForOneSubject() {
        List<SubjectInput> subs = List.of(new SubjectInput("A1", 4, 40, null), new SubjectInput("B1", 4, 40, null));
        Plan p = MarksPlanner.plan(S, subs, 64, Map.of("A1", "A+")); // A1 = 36, B1 must give 28 -> A (32)
        assertThat(p.subjects().get(0).grade()).isEqualTo("A+");
        assertThat(p.subjects().get(0).fixed()).isTrue();
        assertThat(p.subjects().get(1).points()).isGreaterThanOrEqualTo(7);
        Plan out = MarksPlanner.plan(S, List.of(new SubjectInput("A1", 4, 25, null)), 10, Map.of("A1", "O"));
        assertThat(out.subjects().get(0).needed().status()).isEqualTo(NeedStatus.NOT_REACHABLE);
    }

    @Test
    void planIsTheCheapestPossible_bruteForceCrossCheck() {
        Random rnd = new Random(42);
        for (int round = 0; round < 60; round++) {
            int n = 2 + rnd.nextInt(3);
            List<SubjectInput> subs = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                subs.add(new SubjectInput("S" + i, 1 + rnd.nextInt(4), 20 + rnd.nextInt(31), null));
            }
            int credits = subs.stream().mapToInt(SubjectInput::credits).sum();
            long required = rnd.nextInt(credits * 10 + 1);
            Plan p = MarksPlanner.plan(S, subs, required, Map.of());
            Best best = bruteForce(subs, 0, 0, 0, 0, required);
            if (best == null) {
                assertThat(p.status()).isEqualTo(PlanStatus.NOT_REACHABLE);
                continue;
            }
            assertThat(p.status()).isNotEqualTo(PlanStatus.NOT_REACHABLE);
            assertThat(p.plannedPoints()).isGreaterThanOrEqualTo(required);
            assertThat(p.totalSee()).as("round %d required %d %s", round, required, subs).isEqualTo(best.see);
            assertThat(p.subjects().stream().mapToInt(sp -> sp.needed().seeRaw()).max().orElse(0)).isEqualTo(best.top);
        }
    }

    private record Best(int see, int top) {
    }

    /** Tries every grade for every subject; keeps the combination with the fewest SEE marks, then the lowest maximum. */
    private static Best bruteForce(List<SubjectInput> subs, int i, long points, int see, int top, long required) {
        if (i == subs.size()) {
            return points >= required ? new Best(see, top) : null;
        }
        SubjectInput in = subs.get(i);
        Best best = null;
        for (Band b : S.bands()) {
            Needed need = MarksPlanner.minSeeFor(S, in.cie(), b.grade());
            if (need.status() == NeedStatus.NOT_REACHABLE) {
                continue;
            }
            Best r = bruteForce(subs, i + 1, points + (long) in.credits() * b.points(), see + need.seeRaw(), Math.max(top, need.seeRaw()), required);
            if (r != null && (best == null || r.see < best.see || (r.see == best.see && r.top < best.top))) {
                best = r;
            }
        }
        return best;
    }

    @Test
    void tooManySubjectsAreRefused() {
        List<SubjectInput> subs = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            subs.add(new SubjectInput("S" + i, 1, 40, null));
        }
        assertThatThrownBy(() -> MarksPlanner.plan(S, subs, 10, Map.of())).isInstanceOf(IllegalArgumentException.class);
    }
}
