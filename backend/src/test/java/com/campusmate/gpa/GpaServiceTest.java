package com.campusmate.gpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.gpa.GpaService.DegreeDto;
import com.campusmate.gpa.GpaService.GpaDto;
import com.campusmate.gpa.GpaService.SemesterDto;
import com.campusmate.user.User;
import com.campusmate.user.UserService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The semester overview and the rest-of-degree planner, on the grade card from the student's own screenshot. */
class GpaServiceTest {

    static final long U = 7L;
    GpaService service;
    User user;

    static List<Grade> card() {
        return List.of(
                new Grade(U, 1, "25CS1ESIPP", 4, "O"), new Grade(U, 1, "25CS1ETIAA", 3, "O"), new Grade(U, 1, "25CY1BSCCS", 4, "O"),
                new Grade(U, 1, "25MA1AECEN", 1, "A"), new Grade(U, 1, "25MA1BSMCS", 4, "O"), new Grade(U, 1, "25MA1HSICE", 0, "PP"),
                new Grade(U, 1, "25ME1AEDL", 1, "O"), new Grade(U, 1, "25ME1ESIME", 3, "O"),
                new Grade(U, 2, "MA201", 4, "A"), new Grade(U, 2, "CS201", 4, "O"), new Grade(U, 2, "EE201", 3, "B"),
                new Grade(U, 3, "HS301", 0, "PP"));
    }

    @BeforeEach
    void setUp() {
        GradeRepository grades = mock(GradeRepository.class);
        when(grades.findByUserIdOrderBySemesterAscSubjectCodeAsc(U)).thenReturn(card());
        UserService users = mock(UserService.class);
        user = new User("Harshit", "h@example.com", "x");
        when(users.get(anyLong())).thenReturn(user);
        service = new GpaService(grades, users);
    }

    @Test
    void overviewHasOneCardPerSemesterWithPassFailCoursesShownButNotCounted() {
        GpaDto g = service.gpa(U);
        assertThat(g.semesters()).extracting(SemesterDto::sem).containsExactly(1, 2, 3);
        SemesterDto s1 = g.semesters().get(0);
        assertThat(s1.sgpa()).isEqualByComparingTo("9.90");
        assertThat(s1.credits()).isEqualTo(20);
        assertThat(s1.subjects()).hasSize(7);
        assertThat(s1.subjects().get(0).points()).isEqualTo(10);
        assertThat(s1.nonCredit()).singleElement().satisfies(n -> {
            assertThat(n.code()).isEqualTo("25MA1HSICE");
            assertThat(n.grade()).isEqualTo("PP");
        });
        assertThat(s1.cgpaAfter()).isEqualByComparingTo("9.90");
    }

    @Test
    void runningCgpaBestSemesterAndChange() {
        GpaDto g = service.gpa(U);
        // sem 2: (32 + 40 + 18) / 11 = 8.18; running CGPA (198 + 90) / 31 = 9.29
        assertThat(g.semesters().get(1).sgpa()).isEqualByComparingTo("8.18");
        assertThat(g.semesters().get(1).cgpaAfter()).isEqualByComparingTo("9.29");
        assertThat(g.cgpa()).isEqualByComparingTo("9.29");
        assertThat(g.totalCredits()).isEqualTo(31);
        assertThat(g.best().sem()).isEqualTo(1);
        assertThat(g.best().sgpa()).isEqualByComparingTo("9.90");
        assertThat(g.latestChange()).isEqualByComparingTo("-1.72");
    }

    @Test
    void semesterWithOnlyAPassFailCourseHasNoSgpa() {
        SemesterDto s3 = service.gpa(U).semesters().get(2);
        assertThat(s3.sgpa()).isNull();
        assertThat(s3.cgpaAfter()).isNull();
        assertThat(s3.credits()).isZero();
        assertThat(s3.subjects()).isEmpty();
        assertThat(s3.nonCredit()).hasSize(1);
    }

    @Test
    void settingsDefaultToEightSemestersAndKnowTheLastOne() {
        assertThat(service.gpa(U).settings().totalSemesters()).isEqualTo(8);
        assertThat(service.gpa(U).settings().lastSemester()).isEqualTo(3);
        assertThat(service.gpa(U).settings().plannedCredits()).isNull();
    }

    @Test
    void degreePlanUsesTheAverageSemesterWhenNoCreditsAreSet() {
        // 288 points over 31 credits; 5 semesters left x 16 credits (average of 20 and 11, rounded); want 9.0
        DegreeDto d = service.degreePlan(U, new BigDecimal("9.0"));
        assertThat(d.plannedCredits()).isEqualTo(16);
        assertThat(d.remainingCredits()).isEqualTo(80);
        assertThat(d.semesters()).hasSize(5);
        assertThat(d.semesters().get(0).sem()).isEqualTo(4);
        assertThat(d.requiredSgpa()).isEqualByComparingTo("8.89");  // (9 x 111 - 288) / 80 = 8.8875
        assertThat(d.status()).isEqualTo("REACHABLE");
        assertThat(d.nextSem().sem()).isEqualTo(4);
        assertThat(d.semesters().get(4).projectedCgpa()).isEqualByComparingTo("9.00");
    }

    @Test
    void studentsOwnCreditsAndSemesterCountWin() {
        service.saveSettings(U, 6, 22);
        DegreeDto d = service.degreePlan(U, new BigDecimal("9.0"));
        assertThat(d.semesters()).hasSize(3);
        assertThat(d.plannedCredits()).isEqualTo(22);
        assertThat(d.remainingCredits()).isEqualTo(66);
    }

    @Test
    void nothingLeftToPlanIsExplained() {
        service.saveSettings(U, 3, null);
        assertThatThrownBy(() -> service.degreePlan(U, new BigDecimal("9")))
                .isInstanceOfSatisfying(CampusMateException.class, e -> {
                    assertThat(e.getMessage()).contains("semester 3").contains("3 semesters");
                });
    }

    @Test
    void settingsAreValidated() {
        assertThatThrownBy(() -> service.saveSettings(U, 0, null)).isInstanceOf(CampusMateException.class);
        assertThatThrownBy(() -> service.saveSettings(U, 13, null)).isInstanceOf(CampusMateException.class);
        assertThatThrownBy(() -> service.saveSettings(U, 8, 61)).isInstanceOf(CampusMateException.class);
        assertThat(ErrorCode.VALIDATION_FAILED.status().value()).isEqualTo(400);
    }

    @Test
    void nextSemesterTargetUsesExactPointsNotTheRoundedCgpa() {
        // CGPA shows 9.29 but the exact value is 288/31 = 9.2903; the target must use the 288
        var t = service.target(U, new BigDecimal("9.0"), 20);
        // exactly (9 x 51 - 288) / 20 = 8.55; with the rounded 9.29 x 31 = 287.99 it would wrongly come out as 8.56
        assertThat(t.requiredSgpa()).isEqualByComparingTo("8.55");
        assertThat(t.reachable()).isTrue();
    }
}
