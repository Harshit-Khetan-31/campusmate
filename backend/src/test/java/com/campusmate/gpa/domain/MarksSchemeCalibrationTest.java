package com.campusmate.gpa.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Calibration against two real provisional grade cards (semesters 1 and 2 of one student, no names or course codes kept).
 * The card prints the exam already scaled to 50 (Total = CIE + SEE), so the raw mark out of 100 is taken as 2 x that.
 * What this proves: bands O >= 90 (88 is A+, 92 is O), A+ starts exactly at 80 (80 is A+, 79 is A) and A holds down to 70.
 * What it does NOT prove: B+ / B / C / P edges, the pass minimums and how the exam scaling rounds. Those need regulation
 * text or more grade cards.
 */
class MarksSchemeCalibrationTest {

    // CIE, SEE as printed, Total as printed, Grade as printed
    static final Object[][] CARDS = {
            {49, 45, 94, "O"}, {48, 44, 92, "O"}, {49, 46, 95, "O"}, {36, 34, 70, "A"}, {49, 50, 99, "O"}, {50, 48, 98, "O"},
            {49, 43, 92, "O"},                                                                   // semester 1
            {48, 38, 86, "A+"}, {45, 38, 83, "A+"}, {44, 42, 86, "A+"}, {41, 39, 80, "A+"}, {46, 42, 88, "A+"},
            {45, 34, 79, "A"}, {46, 47, 93, "O"}};                                               // semester 2

    @Test
    void typicalSchemeReproducesAllFourteenPrintedGrades() {
        MarksScheme s = MarksScheme.typical();
        for (Object[] r : CARDS) {
            int cie = (int) r[0];
            int see = (int) r[1];
            assertThat(cie + see).as("printed total").isEqualTo((int) r[2]);
            assertThat(s.gradeFor(cie, 2 * see)).as("CIE %d, SEE %d (printed total %d)", cie, see, r[2]).isEqualTo(r[3]);
        }
    }

    @Test
    void theResultsDoNotDependOnHowTheExamIsRounded() {
        // raw = 2 x printed SEE scales to exactly the printed number, so every rounding rule must agree
        for (MarksScheme.SeeRounding rounding : MarksScheme.SeeRounding.values()) {
            MarksScheme t = MarksScheme.typical();
            MarksScheme s = new MarksScheme(t.name(), t.cieMax(), t.seeRawMax(), t.seeScaledMax(), t.minCie(), t.minSeeRaw(),
                    t.minTotal(), rounding, t.bands());
            for (Object[] r : CARDS) {
                assertThat(s.gradeFor((int) r[0], 2 * (int) r[1])).as("%s", rounding).isEqualTo(r[3]);
            }
        }
    }

    @Test
    void sgpaOfBothSemestersMatchesTheCards() {
        // semester 1: 4 4 4 1 4 1 3 3 credits with O O O A O O O; printed SGPA 9.90
        var sem1 = java.util.List.of(
                new GpaMath.GradeEntry(1, "a", 4, "O"), new GpaMath.GradeEntry(1, "b", 3, "O"), new GpaMath.GradeEntry(1, "c", 4, "O"),
                new GpaMath.GradeEntry(1, "d", 1, "A"), new GpaMath.GradeEntry(1, "e", 4, "O"), new GpaMath.GradeEntry(1, "f", 0, "PP"),
                new GpaMath.GradeEntry(1, "g", 1, "O"), new GpaMath.GradeEntry(1, "h", 3, "O"));
        // semester 2: A+ A+ A+ A+ PP A+ A O with credits 4 3 4 1 0 1 3 4; printed SGPA 9.05
        var sem2 = java.util.List.of(
                new GpaMath.GradeEntry(2, "a", 4, "A+"), new GpaMath.GradeEntry(2, "b", 3, "A+"), new GpaMath.GradeEntry(2, "c", 4, "A+"),
                new GpaMath.GradeEntry(2, "d", 1, "A+"), new GpaMath.GradeEntry(2, "e", 0, "PP"), new GpaMath.GradeEntry(2, "f", 1, "A+"),
                new GpaMath.GradeEntry(2, "g", 3, "A"), new GpaMath.GradeEntry(2, "h", 4, "O"));
        java.util.List<GpaMath.GradeEntry> both = new java.util.ArrayList<>(sem1);
        both.addAll(sem2);
        var s = GpaMath.summarize(both, GradeScale.TEN_POINT);
        assertThat(s.semesters().get(0).sgpa()).isEqualByComparingTo("9.90");
        assertThat(s.semesters().get(1).sgpa()).isEqualByComparingTo("9.05");
        assertThat(s.totalCredits()).isEqualTo(40);
    }
}
