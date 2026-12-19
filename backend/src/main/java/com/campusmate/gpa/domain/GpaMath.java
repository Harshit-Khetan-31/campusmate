package com.campusmate.gpa.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * SGPA, CGPA and the target calculator. GPA is a weighted average, so it uses BigDecimal (scale 2, HALF_UP),
 * never double. Subjects with 0 credits do not count.
 */
public final class GpaMath {

    private static final int SCALE = 2;

    private GpaMath() {
    }

    /** One graded subject. */
    public record GradeEntry(int semester, String subjectCode, int credits, String grade) {
    }

    public record SemesterGpa(int semester, BigDecimal sgpa, int credits) {
    }

    public record GpaSummary(List<SemesterGpa> semesters, BigDecimal cgpa, int totalCredits) {
    }

    /** @param requiredSgpa SGPA needed next semester (may be below 0 when the target is already secured) */
    public record TargetResult(BigDecimal requiredSgpa, boolean reachable) {
    }

    /** SGPA per semester and CGPA over all of them. CGPA is null when there are no credits yet. */
    public static GpaSummary summarize(List<GradeEntry> grades, GradeScale scale) {
        Map<Integer, long[]> perSem = new TreeMap<>(); // semester -> {credit*points, credits}
        for (GradeEntry g : grades) {
            if (g.credits() < 0) {
                throw new IllegalArgumentException("credits must be 0 or more");
            }
            if (scale.isNonCredit(g.grade())) {
                if (g.credits() > 0) {
                    throw new IllegalArgumentException("grade " + g.grade() + " is only for 0-credit courses ("
                            + g.subjectCode() + " has " + g.credits() + ")");
                }
                continue;
            }
            if (g.credits() == 0) {
                continue;
            }
            long[] acc = perSem.computeIfAbsent(g.semester(), k -> new long[2]);
            acc[0] += (long) g.credits() * scale.pointsFor(g.grade());
            acc[1] += g.credits();
        }
        long allPoints = 0;
        long allCredits = 0;
        List<SemesterGpa> semesters = new java.util.ArrayList<>();
        for (Map.Entry<Integer, long[]> e : perSem.entrySet()) {
            long[] acc = e.getValue();
            semesters.add(new SemesterGpa(e.getKey(), divide(acc[0], acc[1]), (int) acc[1]));
            allPoints += acc[0];
            allCredits += acc[1];
        }
        // CGPA from the raw points: equal to the credit-weighted average of unrounded SGPAs, with no rounding drift.
        BigDecimal cgpa = allCredits == 0 ? null : divide(allPoints, allCredits);
        return new GpaSummary(List.copyOf(semesters), cgpa, (int) allCredits);
    }

    /**
     * SGPA needed next semester: (target * (Cdone + Cnext) - CGPA * Cdone) / Cnext.
     * Not reachable when it is above the top grade point.
     */
    public static TargetResult target(BigDecimal targetCgpa, BigDecimal currentCgpa, int creditsDone,
                                      int nextSemCredits, GradeScale scale) {
        if (nextSemCredits <= 0) {
            throw new IllegalArgumentException("next semester credits must be more than 0");
        }
        if (creditsDone < 0) {
            throw new IllegalArgumentException("credits done must be 0 or more");
        }
        BigDecimal max = BigDecimal.valueOf(scale.maxPoints());
        if (targetCgpa.signum() < 0 || targetCgpa.compareTo(max) > 0) {
            throw new IllegalArgumentException("target must be between 0 and " + scale.maxPoints());
        }
        BigDecimal current = currentCgpa == null ? BigDecimal.ZERO : currentCgpa;
        BigDecimal needed = targetCgpa.multiply(BigDecimal.valueOf((long) creditsDone + nextSemCredits))
                .subtract(current.multiply(BigDecimal.valueOf(creditsDone)));
        BigDecimal exact = needed.divide(BigDecimal.valueOf(nextSemCredits), 10, RoundingMode.HALF_UP);
        boolean reachable = exact.compareTo(max) <= 0;
        return new TargetResult(exact.setScale(SCALE, RoundingMode.HALF_UP), reachable);
    }

    private static BigDecimal divide(long numerator, long denominator) {
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator), SCALE, RoundingMode.HALF_UP);
    }
}
