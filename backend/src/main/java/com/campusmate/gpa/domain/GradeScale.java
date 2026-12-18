package com.campusmate.gpa.domain;

import java.util.Locale;
import java.util.Map;

/** Letter grade to grade points. Default is the common 10-point scale; can be replaced per college later. */
public record GradeScale(Map<String, Integer> points) {

    public static final GradeScale TEN_POINT = new GradeScale(Map.of(
            "O", 10, "A+", 9, "A", 8, "B+", 7, "B", 6, "C", 5, "P", 4, "F", 0));

    public GradeScale {
        points = Map.copyOf(points);
    }

    public boolean isKnown(String grade) {
        return grade != null && points.containsKey(grade.trim().toUpperCase(Locale.ROOT));
    }

    public int pointsFor(String grade) {
        Integer p = grade == null ? null : points.get(grade.trim().toUpperCase(Locale.ROOT));
        if (p == null) {
            throw new IllegalArgumentException("Unknown grade: " + grade);
        }
        return p;
    }

    public int maxPoints() {
        return points.values().stream().mapToInt(Integer::intValue).max().orElse(10);
    }
}
