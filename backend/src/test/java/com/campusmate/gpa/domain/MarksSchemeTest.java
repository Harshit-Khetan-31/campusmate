package com.campusmate.gpa.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusmate.gpa.domain.MarksScheme.Band;
import com.campusmate.gpa.domain.MarksScheme.SeeRounding;
import java.util.List;
import org.junit.jupiter.api.Test;

class MarksSchemeTest {

    /** 50 internal + 100 exam scaled to 50; pass needs CIE 20, SEE 35, total 40. */
    static MarksScheme scheme(SeeRounding r) {
        MarksScheme t = MarksScheme.typical();
        return new MarksScheme(t.name(), t.cieMax(), t.seeRawMax(), t.seeScaledMax(), t.minCie(), t.minSeeRaw(), t.minTotal(), r, t.bands());
    }

    @Test
    void typicalSchemeIsValid() {
        assertThat(MarksScheme.typical().problems()).isEmpty();
    }

    @Test
    void bandEdgeBetween89And90() {
        MarksScheme s = scheme(SeeRounding.HALF_UP);
        assertThat(s.gradeFor(45, 90)).isEqualTo("O");   // 45 + 45 = 90
        assertThat(s.gradeFor(45, 88)).isEqualTo("A+");  // 45 + 44 = 89
        assertThat(s.gradeFor(40, 80)).isEqualTo("A+");  // 40 + 40 = 80
        assertThat(s.gradeFor(40, 78)).isEqualTo("A");   // 40 + 39 = 79
    }

    @Test
    void seeRoundingDecidesTheEdge() {
        // cie 41 + SEE 77/100 -> scaled 38.5
        assertThat(scheme(SeeRounding.HALF_UP).gradeFor(41, 77)).isEqualTo("A+");  // 39 -> 80
        assertThat(scheme(SeeRounding.UP).gradeFor(41, 77)).isEqualTo("A+");       // 39 -> 80
        assertThat(scheme(SeeRounding.DOWN).gradeFor(41, 77)).isEqualTo("A");      // 38 -> 79
        assertThat(scheme(SeeRounding.NONE).gradeFor(41, 77)).isEqualTo("A");      // 79.5, no rounding
        // cie 41 + SEE 79/100 -> 39.5 -> 80.5 exactly
        assertThat(scheme(SeeRounding.NONE).gradeFor(41, 79)).isEqualTo("A+");
        // cie 40 + SEE 79/100 -> 39.5: only rounding up (or half-up) reaches 80
        assertThat(scheme(SeeRounding.HALF_UP).gradeFor(40, 79)).isEqualTo("A+");
        assertThat(scheme(SeeRounding.DOWN).gradeFor(40, 79)).isEqualTo("A");      // 39 -> 79
        assertThat(scheme(SeeRounding.NONE).gradeFor(40, 79)).isEqualTo("A");      // 79.5
    }

    @Test
    void passMinimumsBeatTheBands() {
        MarksScheme s = scheme(SeeRounding.HALF_UP);
        assertThat(s.gradeFor(50, 34)).isEqualTo("F");  // total 67 but SEE below 35
        assertThat(s.gradeFor(19, 100)).isEqualTo("F"); // total 69 but CIE below 20
        assertThat(s.gradeFor(22, 35)).isEqualTo("P");  // 22 + 18 = 40, every minimum met
        assertThat(s.gradeFor(20, 35)).isEqualTo("F");  // 20 + 18 = 38, below the total minimum of 40
    }

    @Test
    void outOfRangeMarksAreRejected() {
        MarksScheme s = scheme(SeeRounding.HALF_UP);
        assertThatThrownBy(() -> s.gradeFor(51, 50)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> s.gradeFor(40, 101)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> s.gradeFor(-1, 50)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void invalidSchemesAreExplained() {
        MarksScheme t = MarksScheme.typical();
        MarksScheme twice = new MarksScheme("x", 50, 100, 50, 20, 35, 40, SeeRounding.HALF_UP,
                List.of(new Band("O", 90, 10), new Band("A+", 90, 9)));
        assertThat(twice.problems()).anyMatch(p -> p.contains("same total"));
        MarksScheme wrongPoints = new MarksScheme("x", 50, 100, 50, 20, 35, 40, SeeRounding.HALF_UP,
                List.of(new Band("O", 90, 9)));
        assertThat(wrongPoints.problems()).anyMatch(p -> p.contains("10 points"));
        MarksScheme upsideDown = new MarksScheme("x", 50, 100, 50, 20, 35, 40, SeeRounding.HALF_UP,
                List.of(new Band("O", 50, 10), new Band("A", 90, 8)));
        assertThat(upsideDown.problems()).anyMatch(p -> p.contains("lower total cannot earn more"));
        MarksScheme unknown = new MarksScheme("x", 50, 100, 50, 20, 35, 40, SeeRounding.HALF_UP,
                List.of(new Band("Z", 90, 10)));
        assertThat(unknown.problems()).anyMatch(p -> p.contains("'Z'"));
        MarksScheme outside = new MarksScheme("x", 50, 100, 50, 60, 35, 40, SeeRounding.HALF_UP, t.bands());
        assertThat(outside.problems()).anyMatch(p -> p.contains("Minimum CIE"));
        assertThat(new MarksScheme("x", 50, 100, 50, 20, 35, 40, SeeRounding.HALF_UP, List.of()).problems())
                .anyMatch(p -> p.contains("at least one grade band"));
    }
}
