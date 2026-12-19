package com.campusmate.gpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.campusmate.attendance.Subject;
import com.campusmate.attendance.SubjectRepository;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.gpa.GradingSchemeService.BandDto;
import com.campusmate.gpa.GradingSchemeService.CheckDto;
import com.campusmate.gpa.GradingSchemeService.SchemeDto;
import com.campusmate.gpa.MarksService.MarksPlanDto;
import com.campusmate.gpa.MarksService.NeededDto;
import com.campusmate.gpa.MarksService.PlannedSubjectDto;
import com.campusmate.user.User;
import com.campusmate.user.UserService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Marks needed, end to end through the services, with the sample student's numbers (repositories are fakes). */
class MarksServiceTest {

    static final long U = 7L;
    GradeRepository grades;
    SubjectMarkRepository markRepo;
    GradingSchemeRepository schemeRepo;
    GradingSchemeService schemes;
    MarksService marks;

    static SubjectMark mark(int sem, String code, int credits, int cie, int cieMax, Integer see, String grade) {
        return new SubjectMark(U, sem, code, credits, cie, cieMax, see, grade);
    }

    @BeforeEach
    void setUp() {
        grades = mock(GradeRepository.class);
        // 290 grade points over 31 credits from semesters 1 and 2: 20 credits of O (200) + A, O, B (90)
        when(grades.findByUserIdOrderBySemesterAscSubjectCodeAsc(U)).thenReturn(List.of(
                new Grade(U, 1, "A1", 4, "O"), new Grade(U, 1, "A2", 4, "O"), new Grade(U, 1, "A3", 4, "O"),
                new Grade(U, 1, "A4", 4, "O"), new Grade(U, 1, "A5", 4, "O"), new Grade(U, 2, "B1", 4, "A"),
                new Grade(U, 2, "B2", 4, "O"), new Grade(U, 2, "B3", 3, "B")));
        UserService users = mock(UserService.class);
        when(users.get(anyLong())).thenReturn(new User("S", "s@example.com", "x"));
        GpaService gpa = new GpaService(grades, users);

        markRepo = mock(SubjectMarkRepository.class);
        when(markRepo.findByUserIdOrderBySemesterAscSubjectCodeAsc(U)).thenReturn(List.of(
                mark(1, "MA101", 4, 38, 50, 80, "A"), mark(1, "CS101", 4, 42, 50, 78, "A+"),
                mark(2, "EE201", 3, 30, 50, 52, "B"),
                mark(3, "CS301", 4, 42, 50, null, null), mark(3, "CS302", 4, 38, 50, null, null),
                mark(3, "CS303", 3, 44, 50, null, null), mark(3, "CS304", 3, 35, 50, null, null),
                mark(3, "MA301", 3, 40, 50, null, null), mark(3, "HS301", 0, 32, 50, null, null)));
        when(markRepo.findByUserIdAndSemesterOrderBySubjectCodeAsc(U, 3)).thenReturn(List.of(
                mark(3, "CS301", 4, 42, 50, null, null), mark(3, "CS302", 4, 38, 50, null, null),
                mark(3, "CS303", 3, 44, 50, null, null), mark(3, "CS304", 3, 35, 50, null, null),
                mark(3, "MA301", 3, 40, 50, null, null), mark(3, "HS301", 0, 32, 50, null, null)));
        when(markRepo.findByUserIdAndSemesterAndSubjectCode(any(), org.mockito.ArgumentMatchers.anyInt(), any())).thenAnswer(inv -> {
            int sem = inv.getArgument(1);
            String code = inv.getArgument(2);
            return markRepo.findByUserIdAndSemesterOrderBySubjectCodeAsc(U, sem).stream().filter(m -> m.getSubjectCode().equals(code)).findFirst();
        });

        schemeRepo = mock(GradingSchemeRepository.class);
        when(schemeRepo.findByUserId(U)).thenReturn(Optional.empty());
        schemes = new GradingSchemeService(schemeRepo, markRepo);
        SubjectRepository subjects = mock(SubjectRepository.class);
        when(subjects.findByUserIdOrderByCode(U)).thenReturn(List.of(new Subject(U, "CS301", "DBMS", 4, null),
                new Subject(U, "CS302", "Operating Systems", 4, null)));
        marks = new MarksService(markRepo, schemes, schemeRepo, gpa, subjects);
    }

    @Test
    void listFindsTheOpenSemesterAndAttachesSubjectNames() {
        var d = marks.list(U);
        assertThat(d.latestSemester()).isEqualTo(3);
        assertThat(d.semesters()).hasSize(3);
        assertThat(d.semesters().get(2).subjects().get(0).name()).isEqualTo("DBMS");
    }

    @Test
    void planForATargetCgpaReachesItWithTheFewestExamMarks() {
        // 31 credits so far; sem 3 has 17 credits; CGPA 9.0 over 48 credits needs 432 - 290 = 142 points
        MarksPlanDto p = marks.plan(U, null, new BigDecimal("9.0"), null, Map.of());
        assertThat(p.status()).isEqualTo("PLAN");
        assertThat(p.semester()).isEqualTo(3);
        assertThat(p.credits()).isEqualTo(17);
        assertThat(p.requiredSgpa()).isEqualByComparingTo("8.36");        // 142 / 17 = 8.3529, rounded up
        assertThat(p.projectedCgpa()).isGreaterThanOrEqualTo(new BigDecimal("9.00"));
        assertThat(p.schemeConfirmed()).isFalse();
        PlannedSubjectDto hs = p.subjects().stream().filter(s -> s.code().equals("HS301")).findFirst().orElseThrow();
        assertThat(hs.status()).isEqualTo("PASS_FAIL");
        assertThat(hs.grade()).isNull();
        assertThat(p.subjects()).filteredOn(s -> !s.passFailOnly()).allSatisfy(s -> {
            assertThat(s.status()).isEqualTo("NEEDED");
            assertThat(s.seeNeeded()).isBetween(35, 100);
            assertThat(s.ladder()).isNotEmpty();
        });
        assertThat(p.avgSeePercent()).isNotNull();
    }

    /** Pass/fail courses (PP) have internals out of 100 on a real grade card: they must not break planning. */
    @Test
    void aPassFailCourseWithInternalsOutOf100DoesNotBreakThePlan() {
        when(markRepo.findByUserIdAndSemesterOrderBySubjectCodeAsc(U, 5)).thenReturn(List.of(
                mark(5, "HS501", 0, 62, 100, null, null), mark(5, "CS501", 4, 44, 50, null, null)));
        MarksPlanDto p = marks.plan(U, 5, null, new BigDecimal("8"), Map.of());
        assertThat(p.status()).isEqualTo("PLAN");
        PlannedSubjectDto hs = p.subjects().stream().filter(s -> s.code().equals("HS501")).findFirst().orElseThrow();
        assertThat(hs.status()).isEqualTo("PASS_FAIL");
        assertThat(hs.cie()).isEqualTo(62);
        assertThat(hs.cieMax()).isEqualTo(100);
        assertThat(hs.ladder()).isEmpty();
        assertThatThrownBy(() -> marks.needed(U, 5, "HS501", "A")).isInstanceOfSatisfying(CampusMateException.class,
                e -> assertThat(e.getMessage()).contains("pass/fail course"));
    }

    @Test
    void aTargetSgpaIsAcceptedInsteadOfACgpa() {
        MarksPlanDto p = marks.plan(U, 3, null, new BigDecimal("8"), Map.of());
        assertThat(p.requiredSgpa()).isEqualByComparingTo("8.00");
        assertThat(p.status()).isEqualTo("PLAN");
    }

    @Test
    void theStudentCanPickOneSubjectsGradeAndTheRestAdjusts() {
        MarksPlanDto p = marks.plan(U, 3, new BigDecimal("9.0"), null, Map.of("cs301", "O"));
        PlannedSubjectDto dbms = p.subjects().stream().filter(s -> s.code().equals("CS301")).findFirst().orElseThrow();
        assertThat(dbms.grade()).isEqualTo("O");
        assertThat(dbms.chosen()).isTrue();
        assertThat(dbms.seeNeeded()).isEqualTo(95);                        // 42 + 48 = 90, and 95/2 = 47.5 rounds half up to 48
        assertThat(p.projectedCgpa()).isGreaterThanOrEqualTo(new BigDecimal("9.00"));
    }

    @Test
    void anOutOfReachTargetSaysSoAndShowsTheBestPossible() {
        MarksPlanDto p = marks.plan(U, 3, null, new BigDecimal("10"), Map.of());
        assertThat(p.status()).isEqualTo("NOT_REACHABLE");
        assertThat(p.maxSgpa()).isLessThan(BigDecimal.TEN);
        assertThat(p.maxCgpa()).isNotNull();
    }

    @Test
    void exactlyOneTargetIsRequired() {
        assertThatThrownBy(() -> marks.plan(U, 3, new BigDecimal("9"), new BigDecimal("9"), Map.of()))
                .isInstanceOf(CampusMateException.class);
        assertThatThrownBy(() -> marks.plan(U, 3, null, null, Map.of())).isInstanceOf(CampusMateException.class);
        assertThatThrownBy(() -> marks.plan(U, 3, new BigDecimal("11"), null, Map.of())).isInstanceOf(CampusMateException.class);
    }

    @Test
    void aSemesterWithoutMarksIsExplained() {
        assertThatThrownBy(() -> marks.plan(U, 5, new BigDecimal("9"), null, Map.of()))
                .isInstanceOfSatisfying(CampusMateException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NO_DATA));
    }

    @Test
    void marksOutOfADifferentMaximumThanTheSchemeAreRefused() {
        when(markRepo.findByUserIdAndSemesterOrderBySubjectCodeAsc(U, 4)).thenReturn(List.of(mark(4, "X1", 4, 30, 40, null, null)));
        assertThatThrownBy(() -> marks.plan(U, 4, new BigDecimal("9"), null, Map.of()))
                .isInstanceOfSatisfying(CampusMateException.class, e -> assertThat(e.getMessage()).contains("out of 40").contains("out of 50"));
    }

    @Test
    void marksNeededForOneSubjectByCodeOrByName() {
        NeededDto byCode = marks.needed(U, null, "cs301", "A+");
        assertThat(byCode.status()).isEqualTo("NEEDED");
        assertThat(byCode.seeNeeded()).isEqualTo(75);                      // 42 + 38 = 80 needs scaled 38 -> raw 75
        assertThat(byCode.seeMax()).isEqualTo(100);
        assertThat(byCode.cie()).isEqualTo(42);
        NeededDto byName = marks.needed(U, 3, "DBMS", "O");
        assertThat(byName.subjectCode()).isEqualTo("CS301");
        assertThat(byName.seeNeeded()).isEqualTo(95);
    }

    @Test
    void anUnknownSubjectOrGradeIsAClearError() {
        assertThatThrownBy(() -> marks.needed(U, 3, "NOPE", "A")).isInstanceOfSatisfying(CampusMateException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThatThrownBy(() -> marks.needed(U, 3, "CS301", "Z")).isInstanceOfSatisfying(CampusMateException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    // ---------------------------------------------------------------- the grading scheme

    @Test
    void theSchemeCheckReplaysPastResultsAndFlagsADisagreement() {
        CheckDto ok = schemes.check(U);
        assertThat(ok.checked()).isEqualTo(3);                              // MA101, CS101, EE201 have exam marks and a grade
        assertThat(ok.matched()).isEqualTo(3);
        assertThat(ok.mismatches()).isEmpty();
        assertThat(ok.custom()).isFalse();

        when(markRepo.findByUserIdOrderBySemesterAscSubjectCodeAsc(U)).thenReturn(List.of(
                mark(1, "MA101", 4, 38, 50, 80, "A"), mark(2, "EE201", 3, 30, 50, 52, "A"), mark(3, "CS301", 4, 42, 50, null, null)));
        CheckDto bad = schemes.check(U);
        assertThat(bad.checked()).isEqualTo(2);
        assertThat(bad.matched()).isEqualTo(1);
        assertThat(bad.skipped()).isEqualTo(1);
        assertThat(bad.mismatches()).singleElement().satisfies(m -> {
            assertThat(m.subjectCode()).isEqualTo("EE201");
            assertThat(m.recorded()).isEqualTo("A");
            assertThat(m.computed()).isEqualTo("B");
        });
    }

    @Test
    void anInvalidSchemeIsRefusedWithReasons() {
        SchemeDto bad = new SchemeDto("x", 50, 100, 50, 20, 35, 40, "HALF_UP",
                List.of(new BandDto("O", 90, 10), new BandDto("A+", 90, 9)), true);
        assertThatThrownBy(() -> schemes.save(U, bad)).isInstanceOfSatisfying(CampusMateException.class,
                e -> assertThat(e.getMessage()).contains("same total"));
        SchemeDto badRounding = new SchemeDto("x", 50, 100, 50, 20, 35, 40, "SIDEWAYS", List.of(new BandDto("O", 90, 10)), true);
        assertThatThrownBy(() -> schemes.save(U, badRounding)).isInstanceOf(CampusMateException.class);
    }

    @Test
    void aValidSchemeIsSavedAndUsedForTheNextPlan() {
        SchemeDto mine = new SchemeDto("My college", 40, 100, 60, 16, 40, 40, "UP",
                List.of(new BandDto("O", 90, 10), new BandDto("A", 75, 8), new BandDto("P", 40, 4)), false);
        SchemeDto saved = schemes.save(U, mine);
        assertThat(saved.custom()).isTrue();
        verify(schemeRepo).save(any(GradingScheme.class));
    }
}
