package com.campusmate.attendance.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusmate.attendance.RecordStatus;
import com.campusmate.attendance.domain.AttendanceLedger.Baseline;
import com.campusmate.attendance.domain.AttendanceLedger.Counts;
import com.campusmate.attendance.domain.AttendanceLedger.Mark;
import com.campusmate.attendance.domain.AttendanceLedger.PendingClass;
import com.campusmate.attendance.domain.AttendanceLedger.Slot;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AttendanceLedgerTest {

    static final LocalDate AS_OF = LocalDate.of(2026, 12, 18); // Friday
    static final LocalTime NINE = LocalTime.of(9, 0);
    static final LocalTime TEN = LocalTime.of(10, 0);

    @Test
    void bunkAfterBaselineAddsOneToTotal() {
        Map<String, Counts> c = AttendanceLedger.liveCounts(
                List.of(new Baseline("CS301", 31, 40, AS_OF)),
                List.of(new Mark("CS301", AS_OF.plusDays(1), NINE, RecordStatus.ABSENT)));
        assertThat(c.get("CS301")).isEqualTo(new Counts(31, 41));
        assertThat(AttendanceMath.canSkip(31, 41, 75)).isZero(); // the bunk used up the last spare class
    }

    @Test
    void presentCountsBothCancelledCountsNothingLeaveCountsAbsent() {
        Map<String, Counts> c = AttendanceLedger.liveCounts(
                List.of(new Baseline("A", 10, 10, AS_OF)),
                List.of(new Mark("A", AS_OF.plusDays(1), NINE, RecordStatus.PRESENT),
                        new Mark("A", AS_OF.plusDays(2), NINE, RecordStatus.CANCELLED),
                        new Mark("A", AS_OF.plusDays(3), NINE, RecordStatus.LEAVE)));
        assertThat(c.get("A")).isEqualTo(new Counts(11, 12));
    }

    @Test
    void marksOnOrBeforeTheBaselineAreAlreadyCounted() {
        Map<String, Counts> c = AttendanceLedger.liveCounts(
                List.of(new Baseline("A", 30, 40, AS_OF)),
                List.of(new Mark("A", AS_OF, NINE, RecordStatus.ABSENT),
                        new Mark("A", AS_OF.minusDays(3), NINE, RecordStatus.ABSENT)));
        assertThat(c.get("A")).isEqualTo(new Counts(30, 40));
    }

    @Test
    void dailyRecordsWithoutBaselineAreCountedFromZero() {
        Map<String, Counts> c = AttendanceLedger.liveCounts(List.of(),
                List.of(new Mark("B", AS_OF, null, RecordStatus.PRESENT), new Mark("B", AS_OF.plusDays(1), null, RecordStatus.ABSENT)));
        assertThat(c.get("B")).isEqualTo(new Counts(1, 2));
    }

    @Test
    void pendingListsEndedClassesWithNoMark() {
        List<Slot> tt = List.of(new Slot(DayOfWeek.SATURDAY, NINE, TEN, "CS301"),
                new Slot(DayOfWeek.MONDAY, NINE, TEN, "CS301"));
        LocalDate saturday = AS_OF.plusDays(1);
        List<Baseline> base = List.of(new Baseline("CS301", 31, 40, AS_OF));

        // Saturday 09:30: class not over yet -> nothing pending.
        assertThat(AttendanceLedger.pending(tt, Set.of(), base, List.of(), saturday, LocalTime.of(9, 30))).isEmpty();
        // Saturday 10:05: the 9-10 class needs a mark.
        assertThat(AttendanceLedger.pending(tt, Set.of(), base, List.of(), saturday, LocalTime.of(10, 5)))
                .containsExactly(new PendingClass(saturday, NINE, TEN, "CS301"));
        // Once marked, nothing pending.
        assertThat(AttendanceLedger.pending(tt, Set.of(), base,
                List.of(new Mark("CS301", saturday, NINE, RecordStatus.ABSENT)), saturday, LocalTime.of(10, 5))).isEmpty();
    }

    @Test
    void pendingSkipsHolidaysAndSubjectsWithNoData() {
        List<Slot> tt = List.of(new Slot(DayOfWeek.SATURDAY, NINE, TEN, "CS301"), new Slot(DayOfWeek.SATURDAY, TEN, LocalTime.of(11, 0), "NEW"));
        LocalDate saturday = AS_OF.plusDays(1);
        assertThat(AttendanceLedger.pending(tt, Set.of(saturday), List.of(new Baseline("CS301", 1, 1, AS_OF)), List.of(),
                saturday, LocalTime.of(12, 0))).isEmpty();
    }

    @Test
    void pendingLooksBackAtMostTwoWeeks() {
        List<Slot> tt = List.of(new Slot(DayOfWeek.MONDAY, NINE, TEN, "A"));
        LocalDate today = LocalDate.of(2027, 3, 1);
        List<PendingClass> p = AttendanceLedger.pending(tt, Set.of(), List.of(new Baseline("A", 1, 1, AS_OF)), List.of(),
                today, LocalTime.of(18, 0));
        assertThat(p).allMatch(c -> !c.date().isBefore(today.minusDays(AttendanceLedger.PENDING_LOOKBACK_DAYS)));
        assertThat(p).hasSize(3); // Mondays 15 Feb, 22 Feb, 1 Mar
    }
}
