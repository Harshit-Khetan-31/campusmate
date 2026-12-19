package com.campusmate.gpa.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * How a college turns marks into a grade: internal marks (CIE) plus the end-semester exam (SEE, scaled), pass minimums
 * and grade bands. Everything is integer maths. With {@link SeeRounding#NONE} the scaled SEE keeps its fraction and
 * the comparison is done exactly in units of 1/seeRawMax, so there is no rounding at all.
 */
public record MarksScheme(String name, int cieMax, int seeRawMax, int seeScaledMax, int minCie, int minSeeRaw,
                          int minTotal, SeeRounding rounding, List<Band> bands) {

    public enum SeeRounding { NONE, UP, HALF_UP, DOWN }

    /** A grade and the lowest total (CIE + scaled SEE) that earns it. */
    public record Band(String grade, int minTotal, int points) {
    }

    public static final String FAIL = "F";

    public MarksScheme {
        bands = bands.stream().sorted(Comparator.comparingInt(Band::minTotal).reversed()).toList();
    }

    /** The typical "50 internal + 100 exam scaled to 50" scheme. A starting point: the student confirms it. */
    public static MarksScheme typical() {
        return new MarksScheme("Typical 50 + 50 scheme (confirm with your regulations)", 50, 100, 50, 20, 35, 40,
                SeeRounding.HALF_UP, List.of(
                        new Band("O", 90, 10), new Band("A+", 80, 9), new Band("A", 70, 8), new Band("B+", 60, 7),
                        new Band("B", 55, 6), new Band("C", 50, 5), new Band("P", 40, 4)));
    }

    public int maxTotal() {
        return cieMax + seeScaledMax;
    }

    /** SEE after scaling and rounding, as an integer (for display; grading itself is exact for NONE). */
    public int scaledSee(int seeRaw) {
        long num = (long) seeRaw * seeScaledMax;
        return (int) switch (rounding) {
            case UP -> Math.ceilDiv(num, seeRawMax);
            case HALF_UP -> (2 * num + seeRawMax) / (2L * seeRawMax);
            case DOWN, NONE -> Math.floorDiv(num, seeRawMax);
        };
    }

    private boolean totalAtLeast(int cie, int seeRaw, int minimum) {
        if (rounding == SeeRounding.NONE) {
            return (long) cie * seeRawMax + (long) seeRaw * seeScaledMax >= (long) minimum * seeRawMax;
        }
        return cie + scaledSee(seeRaw) >= minimum;
    }

    /** The grade for these marks: F if any pass minimum is missed, otherwise the highest band reached. */
    public String gradeFor(int cie, int seeRaw) {
        if (cie < 0 || cie > cieMax || seeRaw < 0 || seeRaw > seeRawMax) {
            throw new IllegalArgumentException("marks out of range: CIE " + cie + " of " + cieMax + ", SEE " + seeRaw + " of " + seeRawMax);
        }
        if (cie < minCie || seeRaw < minSeeRaw || !totalAtLeast(cie, seeRaw, minTotal)) {
            return FAIL;
        }
        for (Band b : bands) {
            if (totalAtLeast(cie, seeRaw, b.minTotal())) {
                return b.grade();
            }
        }
        return FAIL;
    }

    public int pointsFor(String grade) {
        String g = grade.trim().toUpperCase(Locale.ROOT);
        return bands.stream().filter(b -> b.grade().equals(g)).mapToInt(Band::points).findFirst().orElse(0);
    }

    public boolean hasGrade(String grade) {
        String g = grade.trim().toUpperCase(Locale.ROOT);
        return FAIL.equals(g) || bands.stream().anyMatch(b -> b.grade().equals(g));
    }

    /** Every problem with this scheme, in plain words. Empty means it is usable. */
    public List<String> problems() {
        List<String> p = new ArrayList<>();
        if (cieMax < 1) p.add("CIE maximum must be at least 1.");
        if (seeRawMax < 1) p.add("SEE maximum must be at least 1.");
        if (seeScaledMax < 0) p.add("SEE scaled maximum cannot be negative.");
        if (minCie < 0 || minCie > cieMax) p.add("Minimum CIE must be between 0 and " + cieMax + ".");
        if (minSeeRaw < 0 || minSeeRaw > seeRawMax) p.add("Minimum SEE must be between 0 and " + seeRawMax + ".");
        if (minTotal < 0 || minTotal > maxTotal()) p.add("Minimum total must be between 0 and " + maxTotal() + ".");
        if (bands.isEmpty()) p.add("Add at least one grade band.");
        if (bands.size() > 12) p.add("Use at most 12 grade bands.");
        Set<String> seen = new HashSet<>();
        Set<Integer> mins = new HashSet<>();
        for (Band b : bands) {
            if (!GradeScale.TEN_POINT.points().containsKey(b.grade())) {
                p.add("Grade '" + b.grade() + "' is not one of " + GradeScale.TEN_POINT.describe() + ".");
            } else if (GradeScale.TEN_POINT.pointsFor(b.grade()) != b.points()) {
                p.add("Grade " + b.grade() + " must be worth " + GradeScale.TEN_POINT.pointsFor(b.grade())
                        + " points so that SGPA matches your grade card.");
            }
            if (!seen.add(b.grade())) p.add("Grade " + b.grade() + " appears twice.");
            if (!mins.add(b.minTotal())) p.add("Two grades start at the same total (" + b.minTotal() + ").");
            if (b.minTotal() < 0 || b.minTotal() > maxTotal()) {
                p.add("Grade " + b.grade() + " starts at " + b.minTotal() + ", which is outside 0 to " + maxTotal() + ".");
            }
        }
        // bands are sorted by minTotal descending, so points must strictly fall as the totals fall
        for (int i = 1; i < bands.size(); i++) {
            if (bands.get(i).points() >= bands.get(i - 1).points()) {
                p.add("A lower total cannot earn more points: " + bands.get(i).grade() + " starts at " + bands.get(i).minTotal()
                        + " but " + bands.get(i - 1).grade() + " starts at " + bands.get(i - 1).minTotal() + ".");
                break;
            }
        }
        return p;
    }
}
