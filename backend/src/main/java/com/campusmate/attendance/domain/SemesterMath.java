package com.campusmate.attendance.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** What can still happen until a date, and which class counts a percentage can stand for. Integers only in every decision. */
public final class SemesterMath {

    /** How far the real number of classes may be from the timetable before we stop guessing. */
    static final int MAX_DIFFERENCE = 3;

    private SemesterMath() {
    }

    /** left = classes still to come; best = all of them attended. mustAttend / canMiss are for the wanted percent. */
    public record Outlook(int left, int bestAttended, int bestTotal, int mustAttend, int canMiss, boolean reachable) {
    }

    /** Smallest n with 100(a+n) >= p(t+left), when every coming class is held. */
    public static Outlook outlook(int attended, int total, int left, int percent) {
        long short100 = (long) percent * (total + left) - 100L * attended;
        int must = (int) Math.max(0, Math.ceilDiv(short100, 100));
        boolean reachable = must <= left;
        return new Outlook(left, attended + left, total + left, must, reachable ? left - must : 0, reachable);
    }

    /** extra = how many classes more (or fewer, negative) than the timetable gives. */
    public record Fit(int attended, int total, int extra) {
    }

    /**
     * Counts that show as this percentage. With the counted total first; only when nothing fits there, the nearest other totals
     * (at most two suggestions), because a class may have been extra or cancelled without the timetable knowing.
     */
    public static List<Fit> fits(BigDecimal percent, int total) {
        List<Fit> out = new ArrayList<>();
        attendedFor(percent, total).forEach(a -> out.add(new Fit(a, total, 0)));
        for (int d = 1; d <= MAX_DIFFERENCE && out.isEmpty(); d++) {
            for (int extra : new int[]{d, -d}) {
                List<Integer> a = attendedFor(percent, total + extra);
                if (!a.isEmpty() && out.size() < 2) {
                    out.add(new Fit(a.get(0), total + extra, extra));
                }
            }
        }
        return out;
    }

    /** Every attended count that a portal would show as this percentage: rounded normally, or else cut off. */
    static List<Integer> attendedFor(BigDecimal percent, int total) {
        if (total < 1 || percent.signum() < 0 || percent.compareTo(BigDecimal.valueOf(100)) > 0 || percent.scale() > 2) {
            return List.of();
        }
        int scale = Math.max(0, percent.scale());
        long shown = percent.setScale(scale).unscaledValue().longValue();
        long unit = 100L * BigDecimal.TEN.pow(scale).longValue();
        List<Integer> rounded = new ArrayList<>(), cut = new ArrayList<>();
        for (int a = 0; a <= total; a++) {
            if (Math.floorDiv(2 * a * unit + total, 2L * total) == shown) {
                rounded.add(a);
            }
            if (Math.floorDiv(a * unit, (long) total) == shown) {
                cut.add(a);
            }
        }
        return rounded.isEmpty() ? cut : rounded;
    }
}
