package com.campusmate.gpa.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusmate.gpa.domain.GpaMath.GpaSummary;
import com.campusmate.gpa.domain.GpaMath.GradeEntry;
import com.campusmate.gpa.domain.GpaMath.TargetResult;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class GpaMathTest {

    static final GradeScale TEN = GradeScale.TEN_POINT;

    static final List<GradeEntry> GRADES = List.of(
            new GradeEntry(1, "MA101", 4, "A"),   // 32
            new GradeEntry(1, "CS101", 4, "A+"),  // 36
            new GradeEntry(1, "PH101", 3, "B+"),  // 21 -> 89/11 = 8.09
            new GradeEntry(2, "MA201", 4, "O"),   // 40
            new GradeEntry(2, "CS201", 3, "b"),   // 18 -> 58/7 = 8.29 (lower-case grade accepted)
            new GradeEntry(2, "NSS", 0, "P"));    // 0 credits: ignored

    @Test
    void sgpaPerSemesterAndCgpa() {
        GpaSummary s = GpaMath.summarize(GRADES, TEN);
        assertThat(s.semesters()).hasSize(2);
        assertThat(s.semesters().get(0).sgpa()).isEqualByComparingTo("8.09");
        assertThat(s.semesters().get(0).credits()).isEqualTo(11);
        assertThat(s.semesters().get(1).sgpa()).isEqualByComparingTo("8.29");
        assertThat(s.semesters().get(1).credits()).isEqualTo(7);
        assertThat(s.cgpa()).isEqualByComparingTo("8.17"); // 147/18 = 8.1667
        assertThat(s.totalCredits()).isEqualTo(18);
    }

    @Test
    void noCreditsMeansNoCgpa() {
        GpaSummary s = GpaMath.summarize(List.of(new GradeEntry(1, "NSS", 0, "P")), TEN);
        assertThat(s.semesters()).isEmpty();
        assertThat(s.cgpa()).isNull();
    }

    @Test
    void unknownGradeIsRejected() {
        assertThatThrownBy(() -> GpaMath.summarize(List.of(new GradeEntry(1, "X", 3, "Z")), TEN))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** The real Sem 1 grade card that failed to import: 7 graded courses plus one 0-credit PP course. */
    @Test
    void ppZeroCreditCourseIsShownButNotCounted() {
        List<GradeEntry> sem1 = List.of(
                new GradeEntry(1, "25CS1ESIPP", 4, "O"),
                new GradeEntry(1, "25CS1ETIAA", 3, "O"),
                new GradeEntry(1, "25CY1BSCCS", 4, "O"),
                new GradeEntry(1, "25MA1AECEN", 1, "A"),
                new GradeEntry(1, "25MA1BSMCS", 4, "O"),
                new GradeEntry(1, "25MA1HSICE", 0, "PP"),
                new GradeEntry(1, "25ME1AEDL", 1, "O"),
                new GradeEntry(1, "25ME1ESIME", 3, "O"));
        GpaSummary s = GpaMath.summarize(sem1, TEN);
        // 19 credits x 10 + 1 credit x 8 = 198 over 20 credits = 9.90
        assertThat(s.totalCredits()).isEqualTo(20);
        assertThat(s.semesters().get(0).sgpa()).isEqualByComparingTo("9.90");
        assertThat(s.cgpa()).isEqualByComparingTo("9.90");
    }

    @Test
    void ppAndNpAreKnownLowerCaseTooButHaveNoPoints() {
        assertThat(TEN.isKnown("pp")).isTrue();
        assertThat(TEN.isKnown("NP")).isTrue();
        assertThat(TEN.isNonCredit(" pp ")).isTrue();
        assertThat(TEN.isNonCredit("P")).isFalse();
        assertThatThrownBy(() -> TEN.pointsFor("PP")).isInstanceOf(IllegalArgumentException.class);
        assertThat(TEN.describe()).isEqualTo("O, A+, A, B+, B, C, P, F, PP, NP");
    }

    @Test
    void nonCreditGradeWithCreditsIsRejected() {
        assertThatThrownBy(() -> GpaMath.summarize(List.of(new GradeEntry(1, "HS101", 2, "PP")), TEN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GpaMath.summarize(List.of(new GradeEntry(1, "HS101", 1, "NP")), TEN))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void semesterWithOnlyPassFailCourseHasNoSgpa() {
        GpaSummary s = GpaMath.summarize(List.of(
                new GradeEntry(1, "MA101", 4, "A"),
                new GradeEntry(2, "HS201", 0, "PP"),
                new GradeEntry(2, "HS202", 0, "NP")), TEN);
        assertThat(s.semesters()).hasSize(1);
        assertThat(s.semesters().get(0).semester()).isEqualTo(1);
        assertThat(s.cgpa()).isEqualByComparingTo("8.00");
    }

    @Test
    void targetReachable() {
        // (8.5 * 38 - 8.17 * 18) / 20 = 8.797
        TargetResult r = GpaMath.target(new BigDecimal("8.5"), new BigDecimal("8.17"), 18, 20, TEN);
        assertThat(r.requiredSgpa()).isEqualByComparingTo("8.80");
        assertThat(r.reachable()).isTrue();
    }

    @Test
    void targetNotReachableThisSem() {
        TargetResult r = GpaMath.target(new BigDecimal("9.8"), new BigDecimal("8.0"), 100, 20, TEN);
        assertThat(r.requiredSgpa()).isEqualByComparingTo("18.80");
        assertThat(r.reachable()).isFalse();
    }

    @Test
    void targetAlreadySecured() {
        TargetResult r = GpaMath.target(new BigDecimal("5"), new BigDecimal("9"), 100, 20, TEN);
        assertThat(r.requiredSgpa()).isEqualByComparingTo("-15.00");
        assertThat(r.reachable()).isTrue();
    }

    @Test
    void targetValidation() {
        assertThatThrownBy(() -> GpaMath.target(new BigDecimal("8"), new BigDecimal("8"), 10, 0, TEN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GpaMath.target(new BigDecimal("11"), new BigDecimal("8"), 10, 20, TEN))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
