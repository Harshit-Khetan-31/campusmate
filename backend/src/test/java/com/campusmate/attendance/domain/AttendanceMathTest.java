package com.campusmate.attendance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Every edge case listed in the attendance-domain skill, plus a brute-force cross-check of the formulas. */
class AttendanceMathTest {

    @Test
    void noClassesYet() {
        AttendanceFigures f = AttendanceMath.evaluate(0, 0, 75);
        assertThat(f.status()).isEqualTo(AttendanceStatus.NO_CLASSES);
        assertThat(f.percent()).isNull();
        assertThat(f.canSkip()).isZero();
        assertThat(f.mustAttend()).isZero();
        assertThat(f.reachable()).isTrue();
    }

    @Test
    void exactlyAtTheRuleIsWarningWithNoBunks() {
        AttendanceFigures f = AttendanceMath.evaluate(30, 40, 75);
        assertThat(f.percent()).isEqualTo(75.0);
        assertThat(f.status()).isEqualTo(AttendanceStatus.WARNING);
        assertThat(f.canSkip()).isZero();
        assertThat(f.mustAttend()).isZero();
    }

    @Test
    void oneClassBelowTheRule() {
        AttendanceFigures f = AttendanceMath.evaluate(29, 40, 75);
        assertThat(f.status()).isEqualTo(AttendanceStatus.DANGER);
        assertThat(f.mustAttend()).isEqualTo(4); // 33/44 = 75%
        assertThat(f.canSkip()).isZero();
    }

    @Test
    void sampleDbms31of40CanSkipOne() {
        AttendanceFigures f = AttendanceMath.evaluate(31, 40, 75);
        assertThat(f.percent()).isEqualTo(77.5);
        assertThat(f.status()).isEqualTo(AttendanceStatus.WARNING);
        assertThat(f.canSkip()).isEqualTo(1); // 31/41 ok, 31/42 not
    }

    @Test
    void sampleOs27of40MustAttendTwelve() {
        AttendanceFigures f = AttendanceMath.evaluate(27, 40, 75);
        assertThat(f.percent()).isEqualTo(67.5);
        assertThat(f.status()).isEqualTo(AttendanceStatus.DANGER);
        assertThat(f.mustAttend()).isEqualTo(12);
        assertThat(f.reachable()).isTrue();
    }

    @Test
    void skillExamples() {
        assertThat(AttendanceMath.canSkip(30, 40, 75)).isZero();
        assertThat(AttendanceMath.canSkip(45, 50, 75)).isEqualTo(10);
        assertThat(AttendanceMath.canSkip(36, 42, 75)).isEqualTo(6);
        assertThat(AttendanceMath.mustAttend(30, 40, 75).classes()).isZero();
    }

    @Test
    void safeStartsFivePointsAboveTheRule() {
        assertThat(AttendanceMath.status(32, 40, 75)).isEqualTo(AttendanceStatus.SAFE);    // exactly 80%
        assertThat(AttendanceMath.status(319, 400, 75)).isEqualTo(AttendanceStatus.WARNING); // 79.75%
    }

    @Test
    void fullAttendance() {
        AttendanceFigures f = AttendanceMath.evaluate(40, 40, 75);
        assertThat(f.percent()).isEqualTo(100.0);
        assertThat(f.status()).isEqualTo(AttendanceStatus.SAFE);
        assertThat(f.canSkip()).isEqualTo(13); // 40/53 = 75.47%, 40/54 = 74.07%
    }

    @Test
    void ruleOf100Percent() {
        AttendanceFigures perfect = AttendanceMath.evaluate(40, 40, 100);
        assertThat(perfect.status()).isEqualTo(AttendanceStatus.WARNING);
        assertThat(perfect.canSkip()).isZero();

        AttendanceFigures missedOne = AttendanceMath.evaluate(39, 40, 100);
        assertThat(missedOne.status()).isEqualTo(AttendanceStatus.DANGER);
        assertThat(missedOne.reachable()).isFalse();
    }

    @Test
    void percentIsRoundedToOneDecimalForDisplayOnly() {
        assertThat(AttendanceMath.percent(2, 3)).isEqualTo(66.7);
        assertThat(AttendanceMath.percent(1, 3)).isEqualTo(33.3);
        assertThat(AttendanceMath.percent(36, 42)).isEqualTo(85.7);
    }

    @Test
    void whatIfMissingOneMore() {
        AttendanceFigures after = AttendanceMath.whatIf(31, 40, 0, 1, 75);
        assertThat(after.attended()).isEqualTo(31);
        assertThat(after.total()).isEqualTo(41);
        assertThat(after.canSkip()).isZero();
        assertThat(after.percent()).isEqualTo(75.6);

        AttendanceFigures recover = AttendanceMath.whatIf(27, 40, 12, 0, 75);
        assertThat(recover.status()).isNotEqualTo(AttendanceStatus.DANGER);
    }

    @Test
    void rejectsImpossibleInput() {
        assertThatThrownBy(() -> AttendanceMath.evaluate(41, 40, 75)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AttendanceMath.evaluate(-1, 40, 75)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AttendanceMath.evaluate(1, -1, 75)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AttendanceMath.evaluate(1, 2, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AttendanceMath.evaluate(1, 2, 101)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AttendanceMath.whatIf(1, 2, -1, 0, 75)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void formulasMatchCountingOneByOne() {
        int[] rules = {50, 60, 65, 75, 80, 85, 99, 100};
        for (int p : rules) {
            for (int t = 0; t <= 60; t++) {
                for (int a = 0; a <= t; a++) {
                    // canSkip: largest k with 100a >= p(t+k)
                    int k = 0;
                    while (100L * a >= (long) p * (t + k + 1)) {
                        k++;
                    }
                    if (100L * a < (long) p * t) {
                        k = 0;
                    }
                    assertThat(AttendanceMath.canSkip(a, t, p)).as("canSkip a=%d t=%d p=%d", a, t, p).isEqualTo(k);

                    // mustAttend: smallest n with 100(a+n) >= p(t+n)
                    AttendanceMath.Recovery r = AttendanceMath.mustAttend(a, t, p);
                    int n = 0;
                    boolean found = false;
                    for (; n <= 100_000; n++) {
                        if (100L * (a + n) >= (long) p * (t + n)) {
                            found = true;
                            break;
                        }
                    }
                    assertThat(r.reachable()).as("reachable a=%d t=%d p=%d", a, t, p).isEqualTo(found);
                    if (found) {
                        assertThat(r.classes()).as("mustAttend a=%d t=%d p=%d", a, t, p).isEqualTo(n);
                    }
                }
            }
        }
    }
    // ------------------------------------------------------------------ college bands: clear (>= 85) / condonation (75 to 84) / not eligible (< 75)

    @Test
    void zoneBoundariesAt85And75() {
        // 100 classes held: 85% is the minimum requirement, so exactly 85 is clear; 84 can apply for condonation
        assertThat(AttendanceMath.zone(86, 100, 75, 85)).isEqualTo(AttendanceZone.CLEAR);
        assertThat(AttendanceMath.zone(85, 100, 75, 85)).isEqualTo(AttendanceZone.CLEAR);
        assertThat(AttendanceMath.zone(84, 100, 75, 85)).isEqualTo(AttendanceZone.CONDONATION);
        assertThat(AttendanceMath.zone(75, 100, 75, 85)).isEqualTo(AttendanceZone.CONDONATION);
        assertThat(AttendanceMath.zone(74, 100, 75, 85)).isEqualTo(AttendanceZone.NOT_ELIGIBLE);
        assertThat(AttendanceMath.zone(0, 0, 75, 85)).isEqualTo(AttendanceZone.NO_CLASSES);
        assertThat(AttendanceMath.zone(40, 40, 75, 85)).isEqualTo(AttendanceZone.CLEAR);
        // 34 of 40 = 85.0% exactly, 33 of 40 = 82.5%, 30 of 40 = 75.0% exactly, 29 of 40 = 72.5%
        assertThat(AttendanceMath.zone(34, 40, 75, 85)).isEqualTo(AttendanceZone.CLEAR);
        assertThat(AttendanceMath.zone(33, 40, 75, 85)).isEqualTo(AttendanceZone.CONDONATION);
        assertThat(AttendanceMath.zone(30, 40, 75, 85)).isEqualTo(AttendanceZone.CONDONATION);
        assertThat(AttendanceMath.zone(29, 40, 75, 85)).isEqualTo(AttendanceZone.NOT_ELIGIBLE);
    }

    @Test
    void zoneNeedsAClearPercentAboveTheRule() {
        assertThatThrownBy(() -> AttendanceMath.zone(10, 10, 75, 75)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AttendanceMath.zone(10, 10, 75, 101)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bunksAndRecoveryAgainstTheClearLineUseTheOrdinaryFormulas() {
        // 35 of 40 = 87.5%: missing 1 -> 35/41 = 85.37% (clear), missing 2 -> 35/42 = 83.3% (not clear)
        assertThat(AttendanceMath.canSkip(35, 40, 85)).isEqualTo(1);
        // 34 of 40 = exactly 85%: clear, but missing one more gives 34/41 = 82.9%
        assertThat(AttendanceMath.canSkip(34, 40, 85)).isEqualTo(0);
        assertThat(AttendanceMath.zone(34, 41, 75, 85)).isEqualTo(AttendanceZone.CONDONATION);
        // 31 of 40 = 77.5%: 20 in a row gives 51/60 = exactly 85% (clear), 19 gives 50/59 = 84.7%
        assertThat(AttendanceMath.mustAttend(31, 40, 85)).isEqualTo(new AttendanceMath.Recovery(20, true));
        assertThat(AttendanceMath.zone(51, 60, 75, 85)).isEqualTo(AttendanceZone.CLEAR);
        assertThat(AttendanceMath.zone(50, 59, 75, 85)).isEqualTo(AttendanceZone.CONDONATION);
    }

    @Test
    void aCourseIsAsGoodAsItsWeakestPart() {
        assertThat(AttendanceZone.worst(java.util.List.of(AttendanceZone.CLEAR, AttendanceZone.CONDONATION))).isEqualTo(AttendanceZone.CONDONATION);
        assertThat(AttendanceZone.worst(java.util.List.of(AttendanceZone.CLEAR, AttendanceZone.NOT_ELIGIBLE, AttendanceZone.CONDONATION)))
                .isEqualTo(AttendanceZone.NOT_ELIGIBLE);
        assertThat(AttendanceZone.worst(java.util.List.of(AttendanceZone.CLEAR, AttendanceZone.NO_CLASSES))).isEqualTo(AttendanceZone.CLEAR);
        assertThat(AttendanceZone.worst(java.util.List.of(AttendanceZone.NO_CLASSES))).isEqualTo(AttendanceZone.NO_CLASSES);
    }
}
