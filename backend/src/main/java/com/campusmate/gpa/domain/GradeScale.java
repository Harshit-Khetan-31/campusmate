package com.campusmate.gpa.domain;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Letter grade to grade points. Default is the common 10-point scale; can be replaced per college later.
 * Non-credit grades (PP = passed, NP = not passed) belong to 0-credit pass/fail courses: they are valid grades but
 * carry no grade points and never count in SGPA or CGPA.
 */
public record GradeScale(Map<String, Integer> points, Set<String> nonCredit) {

    public static final GradeScale TEN_POINT = new GradeScale(Map.of(
            "O", 10, "A+", 9, "A", 8, "B+", 7, "B", 6, "C", 5, "P", 4, "F", 0),
            Set.of("PP", "NP"));

    public GradeScale {
        points = Map.copyOf(points);
        nonCredit = Set.copyOf(nonCredit);
    }

    public boolean isKnown(String grade) {
        String g = normalise(grade);
        return g != null && (points.containsKey(g) || nonCredit.contains(g));
    }

    /** True for pass/fail grades of 0-credit courses (PP, NP). */
    public boolean isNonCredit(String grade) {
        String g = normalise(grade);
        return g != null && nonCredit.contains(g);
    }

    public int pointsFor(String grade) {
        String g = normalise(grade);
        Integer p = g == null ? null : points.get(g);
        if (p == null) {
            throw new IllegalArgumentException(isNonCredit(grade)
                    ? "Grade " + grade + " is for 0-credit courses and has no grade points"
                    : "Unknown grade: " + grade);
        }
        return p;
    }

    public int maxPoints() {
        return points.values().stream().mapToInt(Integer::intValue).max().orElse(10);
    }

    /** All grades in a readable order, for error messages: "O, A+, A, B+, B, C, P, F, PP, NP". */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        points.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> sb.append(sb.isEmpty() ? "" : ", ").append(e.getKey()));
        nonCredit.stream().sorted(java.util.Comparator.reverseOrder()) // PP before NP
                .forEach(g -> sb.append(", ").append(g));
        return sb.toString();
    }

    private static String normalise(String grade) {
        return grade == null ? null : grade.trim().toUpperCase(Locale.ROOT);
    }
}
