package com.campusmate.attendance.domain;

/**
 * Attendance maths, all in integers (attendance-domain skill). A student is at the rule when {@code 100*a >= p*t}.
 * <ul>
 *   <li>a = classes attended, t = classes held so far, p = required percent (whole number, 50..100)</li>
 *   <li>No floating point in any decision: percent is computed only for display.</li>
 * </ul>
 * Pure Java, no Spring, so every edge case is unit-tested directly.
 */
public final class AttendanceMath {

    /** SAFE needs this many points above the rule. */
    public static final int SAFE_MARGIN = 5;

    private AttendanceMath() {
    }

    /** All figures for one subject. */
    public static AttendanceFigures evaluate(int attended, int total, int requiredPercent) {
        validate(attended, total, requiredPercent);
        Recovery recovery = mustAttend(attended, total, requiredPercent);
        return new AttendanceFigures(
                attended,
                total,
                percent(attended, total),
                status(attended, total, requiredPercent),
                canSkip(attended, total, requiredPercent),
                recovery.classes(),
                recovery.reachable());
    }

    /** One-decimal percentage for display, or null when no classes were held. */
    public static Double percent(int attended, int total) {
        if (total == 0) {
            return null;
        }
        return Math.round(1000.0 * attended / total) / 10.0;
    }

    public static AttendanceStatus status(int attended, int total, int requiredPercent) {
        validate(attended, total, requiredPercent);
        if (total == 0) {
            return AttendanceStatus.NO_CLASSES;
        }
        long a100 = 100L * attended;
        if (a100 >= (long) (requiredPercent + SAFE_MARGIN) * total) {
            return AttendanceStatus.SAFE;
        }
        if (a100 >= (long) requiredPercent * total) {
            return AttendanceStatus.WARNING;
        }
        return AttendanceStatus.DANGER;
    }

    /**
     * Largest k >= 0 with {@code 100*a >= p*(t+k)}: how many more classes can be missed right now.
     * k = max(0, floorDiv(100a - pt, p)).
     */
    public static int canSkip(int attended, int total, int requiredPercent) {
        validate(attended, total, requiredPercent);
        long surplus = 100L * attended - (long) requiredPercent * total;
        return (int) Math.max(0, Math.floorDiv(surplus, requiredPercent));
    }

    /**
     * Smallest n >= 0 with {@code 100*(a+n) >= p*(t+n)}: classes in a row needed to reach the rule.
     * n = ceilDiv(pt - 100a, 100 - p) when below; impossible when p = 100 and a < t.
     */
    public static Recovery mustAttend(int attended, int total, int requiredPercent) {
        validate(attended, total, requiredPercent);
        long deficit = (long) requiredPercent * total - 100L * attended;
        if (deficit <= 0) {
            return new Recovery(0, true);
        }
        if (requiredPercent == 100) {
            return new Recovery(0, false);
        }
        return new Recovery((int) Math.ceilDiv(deficit, 100L - requiredPercent), true);
    }

    // ------------------------------------------------------------------ the college's bands (clear / condonation / not eligible)

    /**
     * Band for these counts. Clear = at least {@code clearPercent} ({@code 100a >= clear*t}, the college's minimum requirement);
     * below it but at least {@code floorPercent} can apply for condonation; below the floor is not eligible.
     * Bunks and recovery against the clear line are the ordinary {@link #canSkip} and {@link #mustAttend} with p = clearPercent.
     */
    public static AttendanceZone zone(int attended, int total, int floorPercent, int clearPercent) {
        validate(attended, total, floorPercent);
        validateClear(floorPercent, clearPercent);
        if (total == 0) {
            return AttendanceZone.NO_CLASSES;
        }
        long a100 = 100L * attended;
        if (a100 >= (long) clearPercent * total) {
            return AttendanceZone.CLEAR;
        }
        return a100 >= (long) floorPercent * total ? AttendanceZone.CONDONATION : AttendanceZone.NOT_ELIGIBLE;
    }

    static void validateClear(int floorPercent, int clearPercent) {
        if (clearPercent <= floorPercent || clearPercent > 100) {
            throw new IllegalArgumentException("clear percent must be above the rule and at most 100");
        }
    }

    /** Figures after attending {@code attendNext} more classes and missing {@code missNext} more. */
    public static AttendanceFigures whatIf(int attended, int total, int attendNext, int missNext, int requiredPercent) {
        if (attendNext < 0 || missNext < 0) {
            throw new IllegalArgumentException("attendNext and missNext must be 0 or more");
        }
        return evaluate(attended + attendNext, total + attendNext + missNext, requiredPercent);
    }

    static void validate(int attended, int total, int requiredPercent) {
        if (attended < 0 || total < 0) {
            throw new IllegalArgumentException("attended and total must be 0 or more");
        }
        if (attended > total) {
            throw new IllegalArgumentException("attended cannot be more than total");
        }
        if (requiredPercent < 1 || requiredPercent > 100) {
            throw new IllegalArgumentException("required percent must be between 1 and 100");
        }
    }

    /** How many classes in a row are needed, and whether it is possible at all. */
    public record Recovery(int classes, boolean reachable) {
    }
}
