package com.campusmate.attendance.domain;

import com.campusmate.attendance.domain.AttendanceLedger.Baseline;
import com.campusmate.attendance.domain.AttendanceLedger.Counts;
import java.time.LocalDate;

/**
 * New totals for one subject, told by the student: either the full figures ("43 out of 49") or classes added to the
 * current ones ("ma'am gave me 3 classes"). Integers only, no Spring.
 */
public record TotalsUpdate(int attended, int total, boolean adjust) {

    public static final int MAX = 10_000;

    public static TotalsUpdate set(int attended, int total) {
        return new TotalsUpdate(attended, total, false);
    }

    /** Classes added to the current figures. "She gave me 3" adds to attended only; "I went to 2 more" adds to both. */
    public static TotalsUpdate add(int attended, int total) {
        return new TotalsUpdate(attended, total, true);
    }

    /** The figures after this update. They can be impossible: see {@link #possible}. */
    public Counts applyTo(Counts now) {
        return adjust ? new Counts(now.attended() + attended, now.total() + total) : new Counts(attended, total);
    }

    public static boolean possible(Counts c) {
        return c.attended() >= 0 && c.total() >= 1 && c.attended() <= c.total() && c.total() <= MAX;
    }

    /**
     * The baseline to store so that the live figures become {@code target}. Full figures count up to {@code asOf} (today, or the day the college updated them). An adjustment keeps
     * the old date, so classes that are not marked yet are still asked about; only when that is impossible (no baseline, or it
     * would hold more attended than total) the target is stored as of that day instead.
     */
    public static Baseline baseline(String code, Baseline old, Counts live, Counts target, boolean adjust, LocalDate asOf) {
        if (adjust && old != null) {
            Counts moved = new Counts(old.attended() + target.attended() - live.attended(), old.total() + target.total() - live.total());
            if (possible(moved)) {
                return new Baseline(code, moved.attended(), moved.total(), old.asOf());
            }
        }
        return new Baseline(code, target.attended(), target.total(), asOf);
    }
}
