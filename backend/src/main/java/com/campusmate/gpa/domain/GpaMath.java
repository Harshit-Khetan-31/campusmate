package com.campusmate.gpa.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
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

    /** @param cgpaAfter the running CGPA once this semester is included */
    public record SemesterGpa(int semester, BigDecimal sgpa, int credits, BigDecimal cgpaAfter) {
    }

    /** @param totalPoints sum of credit x grade points over every counted course (exact, for target maths) */
    public record GpaSummary(List<SemesterGpa> semesters, BigDecimal cgpa, int totalCredits, long totalPoints) {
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
            allPoints += acc[0];
            allCredits += acc[1];
            semesters.add(new SemesterGpa(e.getKey(), divide(acc[0], acc[1]), (int) acc[1], divide(allPoints, allCredits)));
        }
        // CGPA from the raw points: equal to the credit-weighted average of unrounded SGPAs, with no rounding drift.
        BigDecimal cgpa = allCredits == 0 ? null : divide(allPoints, allCredits);
        return new GpaSummary(List.copyOf(semesters), cgpa, (int) allCredits, allPoints);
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
        return targetFromPoints(targetCgpa, current.multiply(BigDecimal.valueOf(creditsDone)), creditsDone, nextSemCredits, scale);
    }

    /** Same as {@link #target} but from the exact grade points so far (no rounded CGPA in the sum). Rounds the answer UP. */
    public static TargetResult targetFromPoints(BigDecimal targetCgpa, BigDecimal pointsDone, int creditsDone,
                                                int nextSemCredits, GradeScale scale) {
        if (nextSemCredits <= 0) {
            throw new IllegalArgumentException("next semester credits must be more than 0");
        }
        BigDecimal max = BigDecimal.valueOf(scale.maxPoints());
        if (targetCgpa.signum() < 0 || targetCgpa.compareTo(max) > 0) {
            throw new IllegalArgumentException("target must be between 0 and " + scale.maxPoints());
        }
        BigDecimal needed = targetCgpa.multiply(BigDecimal.valueOf((long) creditsDone + nextSemCredits)).subtract(pointsDone);
        BigDecimal exact = needed.divide(BigDecimal.valueOf(nextSemCredits), 10, RoundingMode.HALF_UP);
        boolean reachable = exact.compareTo(max) <= 0;
        return new TargetResult(needed.divide(BigDecimal.valueOf(nextSemCredits), SCALE, RoundingMode.CEILING), reachable);
    }

    // ------------------------------------------------------------------ planning the rest of the degree

    /** What a student needs to score over the semesters still to come. All "required" numbers round UP so they are enough. */
    public enum PlanStatus { SECURED, REACHABLE, NOT_REACHABLE }

    /** One future semester at the required SGPA. projectedCgpa is the CGPA after it if every semester hits that SGPA. */
    public record FutureSemester(int semester, int credits, BigDecimal requiredSgpa, BigDecimal projectedCgpa) {
    }

    /**
     * @param requiredSgpa   average SGPA needed over all remaining semesters (may be 0 or less when already secured)
     * @param maxCgpa        best possible final CGPA (every remaining course an O)
     * @param minPassCgpa    final CGPA if every remaining course only just passes (lowest passing grade)
     */
    public record DegreePlan(PlanStatus status, BigDecimal requiredSgpa, BigDecimal maxCgpa, BigDecimal minPassCgpa,
                             int remainingCredits, List<FutureSemester> semesters) {
    }

    /**
     * Required SGPA averaged over the remaining semesters: (T x (Cdone + Crem) - pointsDone) / Crem, rounded up to 2 decimals.
     * Also the best and the lowest-passing final CGPA, and the CGPA path if each semester hits the required SGPA.
     *
     * @param futureCredits credits of each remaining semester, in order (first is semester firstFutureSemester)
     */
    public static DegreePlan targetPlan(BigDecimal targetCgpa, long pointsDone, int creditsDone, int firstFutureSemester,
                                        List<Integer> futureCredits, GradeScale scale) {
        long remaining = futureCredits.stream().mapToLong(Integer::longValue).sum();
        if (futureCredits.isEmpty() || remaining <= 0 || futureCredits.stream().anyMatch(c -> c <= 0)) {
            throw new IllegalArgumentException("there are no semesters left to plan, or a semester has 0 credits");
        }
        if (creditsDone < 0 || pointsDone < 0) {
            throw new IllegalArgumentException("credits and points done must be 0 or more");
        }
        BigDecimal max = BigDecimal.valueOf(scale.maxPoints());
        if (targetCgpa.signum() < 0 || targetCgpa.compareTo(max) > 0) {
            throw new IllegalArgumentException("target must be between 0 and " + scale.maxPoints());
        }
        long totalCredits = creditsDone + remaining;
        BigDecimal needPoints = targetCgpa.multiply(BigDecimal.valueOf(totalCredits)).subtract(BigDecimal.valueOf(pointsDone));
        BigDecimal exact = needPoints.divide(BigDecimal.valueOf(remaining), 10, RoundingMode.HALF_UP);
        BigDecimal required = needPoints.divide(BigDecimal.valueOf(remaining), SCALE, RoundingMode.CEILING);
        PlanStatus status = exact.signum() <= 0 ? PlanStatus.SECURED
                : exact.compareTo(max) > 0 ? PlanStatus.NOT_REACHABLE : PlanStatus.REACHABLE;
        int lowestPass = scale.points().values().stream().mapToInt(Integer::intValue).filter(v -> v > 0).min().orElse(0);
        BigDecimal maxCgpa = divide(pointsDone + remaining * scale.maxPoints(), totalCredits);
        BigDecimal minPass = divide(pointsDone + remaining * lowestPass, totalCredits);

        // CGPA path at the required SGPA (never below 0, never above the top grade point)
        BigDecimal perCredit = exact.max(BigDecimal.ZERO).min(max);
        List<FutureSemester> path = new ArrayList<>();
        long doneCredits = creditsDone;
        BigDecimal donePoints = BigDecimal.valueOf(pointsDone);
        for (int i = 0; i < futureCredits.size(); i++) {
            int c = futureCredits.get(i);
            doneCredits += c;
            donePoints = donePoints.add(perCredit.multiply(BigDecimal.valueOf(c)));
            BigDecimal cgpa = donePoints.divide(BigDecimal.valueOf(doneCredits), SCALE, RoundingMode.HALF_UP);
            path.add(new FutureSemester(firstFutureSemester + i, c, perCredit.setScale(SCALE, RoundingMode.CEILING), cgpa));
        }
        return new DegreePlan(status, required, maxCgpa, minPass, (int) remaining, List.copyOf(path));
    }

    /**
     * Grade points (credit x points) the next semester must add so that CGPA reaches the target, rounded up.
     * May be 0 or negative (already secured) or more than 10 x nextCredits (out of reach).
     */
    public static long requiredPoints(BigDecimal targetCgpa, long pointsDone, int creditsDone, int nextCredits) {
        if (nextCredits <= 0) {
            throw new IllegalArgumentException("next semester credits must be more than 0");
        }
        BigDecimal need = targetCgpa.multiply(BigDecimal.valueOf((long) creditsDone + nextCredits))
                .subtract(BigDecimal.valueOf(pointsDone));
        return need.setScale(0, RoundingMode.CEILING).longValueExact();
    }

    /** Points needed for a target SGPA over some credits, rounded up. */
    public static long pointsForSgpa(BigDecimal targetSgpa, int credits) {
        return targetSgpa.multiply(BigDecimal.valueOf(credits)).setScale(0, RoundingMode.CEILING).longValueExact();
    }

    /** CGPA or SGPA from raw points, 2 decimals, or null with no credits. */
    public static BigDecimal average(long points, long credits) {
        return credits <= 0 ? null : divide(points, credits);
    }

    private static BigDecimal divide(long numerator, long denominator) {
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator), SCALE, RoundingMode.HALF_UP);
    }
}
