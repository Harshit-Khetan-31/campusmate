package com.campusmate.attendance.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusmate.attendance.domain.AttendanceLedger.Baseline;
import com.campusmate.attendance.domain.AttendanceLedger.Counts;
import com.campusmate.attendance.domain.AttendanceLedger.Mark;
import com.campusmate.attendance.RecordStatus;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class TotalsUpdateTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    static final LocalDate OLD = LocalDate.of(2026, 12, 20);

    @Test
    void fullFiguresReplaceAndAddedClassesAreAdded() {
        assertThat(TotalsUpdate.set(43, 49).applyTo(new Counts(40, 49))).isEqualTo(new Counts(43, 49));
        assertThat(TotalsUpdate.add(3, 0).applyTo(new Counts(40, 49))).isEqualTo(new Counts(43, 49));
        assertThat(TotalsUpdate.add(2, 2).applyTo(new Counts(40, 49))).isEqualTo(new Counts(42, 51));
    }

    @Test
    void impossibleFigures() {
        assertThat(TotalsUpdate.possible(new Counts(49, 49))).isTrue();
        assertThat(TotalsUpdate.possible(new Counts(0, 1))).isTrue();
        assertThat(TotalsUpdate.possible(new Counts(50, 49))).isFalse();
        assertThat(TotalsUpdate.possible(new Counts(0, 0))).isFalse();
        assertThat(TotalsUpdate.possible(new Counts(-1, 5))).isFalse();
        assertThat(TotalsUpdate.possible(new Counts(5, 10_001))).isFalse();
    }

    @Test
    void fullFiguresCountUpToToday() {
        assertThat(TotalsUpdate.baseline("DST", new Baseline("DST", 40, 48, OLD), new Counts(40, 49), new Counts(43, 49), false, TODAY))
                .isEqualTo(new Baseline("DST", 43, 49, TODAY));
        assertThat(TotalsUpdate.baseline("DST", null, new Counts(0, 0), new Counts(43, 49), false, TODAY)).isEqualTo(new Baseline("DST", 43, 49, TODAY));
    }

    @Test
    void addedClassesKeepTheDateAndTheMarksAfterIt() {
        Baseline old = new Baseline("DST", 39, 47, OLD);
        List<Mark> marks = List.of(new Mark("DST", OLD.plusDays(1), null, RecordStatus.PRESENT), new Mark("DST", OLD.plusDays(2), null, RecordStatus.ABSENT));
        Counts live = AttendanceLedger.liveCounts(List.of(old), marks).get("DST"); // 40/49
        Baseline next = TotalsUpdate.baseline("DST", old, live, new Counts(43, 49), true, TODAY);
        assertThat(next).isEqualTo(new Baseline("DST", 42, 47, OLD));
        assertThat(AttendanceLedger.liveCounts(List.of(next), marks).get("DST")).isEqualTo(new Counts(43, 49));
    }

    @Test
    void anAdjustmentTheOldDateCannotHoldIsStoredAsOfToday() {
        Baseline full = new Baseline("DST", 10, 10, OLD); // then three classes missed: 10/13
        assertThat(TotalsUpdate.baseline("DST", full, new Counts(10, 13), new Counts(13, 13), true, TODAY)).isEqualTo(new Baseline("DST", 13, 13, TODAY));
        assertThat(TotalsUpdate.baseline("DST", null, new Counts(1, 2), new Counts(2, 2), true, TODAY)).isEqualTo(new Baseline("DST", 2, 2, TODAY));
    }
}
