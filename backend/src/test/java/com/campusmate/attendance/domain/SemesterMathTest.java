package com.campusmate.attendance.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusmate.attendance.domain.SemesterMath.Fit;
import com.campusmate.attendance.domain.SemesterMath.Outlook;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class SemesterMathTest {

    private static BigDecimal p(String s) {
        return new BigDecimal(s);
    }

    @Test
    void outlookByHand() {
        assertThat(SemesterMath.outlook(40, 49, 6, 85)).isEqualTo(new Outlook(6, 46, 55, 7, 0, false)); // 46/55 = 83.6
        assertThat(SemesterMath.outlook(40, 49, 6, 75)).isEqualTo(new Outlook(6, 46, 55, 2, 4, true));   // 42/55 = 76.4, 41/55 = 74.5
        assertThat(SemesterMath.outlook(50, 50, 5, 75)).isEqualTo(new Outlook(5, 55, 55, 0, 5, true));
        assertThat(SemesterMath.outlook(30, 40, 0, 75)).isEqualTo(new Outlook(0, 30, 40, 0, 0, true));   // exactly at the rule
        assertThat(SemesterMath.outlook(0, 0, 4, 100)).isEqualTo(new Outlook(4, 4, 4, 4, 0, true));
    }

    @Test
    void mustAttendIsTheSmallestNumberThatWorks() {
        for (int t = 0; t <= 30; t++) for (int a = 0; a <= t; a++) for (int left = 0; left <= 8; left++) for (int pct : new int[]{75, 85, 100}) {
            Outlook o = SemesterMath.outlook(a, t, left, pct);
            int smallest = 0;
            while (smallest <= left && 100 * (a + smallest) < pct * (t + left)) smallest++;
            assertThat(o.reachable()).isEqualTo(smallest <= left);
            if (o.reachable()) assertThat(o.mustAttend()).isEqualTo(smallest);
        }
    }

    @Test
    void aPercentageBecomesTheCountThatShowsAsIt() {
        assertThat(SemesterMath.fits(p("87"), 52)).containsExactly(new Fit(45, 52, 0));   // 86.54 shows as 87
        assertThat(SemesterMath.fits(p("86.5"), 52)).containsExactly(new Fit(45, 52, 0));
        assertThat(SemesterMath.fits(p("86.54"), 52)).containsExactly(new Fit(45, 52, 0));
        assertThat(SemesterMath.fits(p("86"), 52)).containsExactly(new Fit(45, 52, 0));   // only when the portal cuts off
        assertThat(SemesterMath.fits(p("100"), 10)).containsExactly(new Fit(10, 10, 0));
        assertThat(SemesterMath.fits(p("87"), 150)).containsExactly(new Fit(130, 150, 0), new Fit(131, 150, 0));
    }

    @Test
    void whenNothingFitsTheNearestTotalsAreSuggested() {
        List<Fit> f = SemesterMath.fits(p("87"), 49); // 42/49 = 85.7, 43/49 = 87.76 which a portal can cut to 87
        assertThat(f).containsExactly(new Fit(43, 49, 0));
        List<Fit> near = SemesterMath.fits(p("87"), 50); // 43/50 = 86, 44/50 = 88
        assertThat(near).isNotEmpty().allSatisfy(x -> assertThat(Math.abs(x.extra())).isBetween(1, 3));
        assertThat(SemesterMath.fits(p("87"), 2)).allSatisfy(x -> assertThat(x.total()).isPositive());
        assertThat(SemesterMath.fits(p("101"), 50)).isEmpty();
    }
}
