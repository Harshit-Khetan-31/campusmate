package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the subject a student means: "dbms", "cs301", "os" (initials of Operating Systems), "networks", "maths".
 * Exact code/name/initials beat partial word matches.
 */
final class SubjectMatcher {

    private static final Set<String> STOP = Set.of("and", "of", "the", "for", "in", "to", "lab", "i", "a", "it", "is",
            "can", "my", "me", "on", "at", "do", "go", "so", "if", "im", "ok", "no");

    private SubjectMatcher() {
    }

    static Optional<SubjectAttendance> match(String message, List<SubjectAttendance> subjects) {
        String[] tokens = message.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").trim().split("\\s+");
        SubjectAttendance best = null;
        int bestScore = 0;
        for (SubjectAttendance s : subjects) {
            int score = score(tokens, s);
            if (score > bestScore) {
                best = s;
                bestScore = score;
            }
        }
        return Optional.ofNullable(best);
    }

    private static int score(String[] tokens, SubjectAttendance s) {
        String code = s.subjectCode().toLowerCase(Locale.ROOT);
        String name = s.subjectName().toLowerCase(Locale.ROOT);
        String joined = name.replaceAll("[^a-z0-9]", "");
        List<String> words = new ArrayList<>();
        StringBuilder initials = new StringBuilder();
        for (String w : name.split("[^a-z0-9]+")) {
            if (!w.isEmpty() && !STOP.contains(w)) {
                words.add(w);
                initials.append(w.charAt(0));
            }
        }
        int score = 0;
        for (int i = 0; i < tokens.length; i++) {
            String t = tokens[i];
            if (t.isEmpty() || STOP.contains(t)) {
                continue;
            }
            String pair = i + 1 < tokens.length ? t + tokens[i + 1] : t;
            if (t.equals(code) || t.equals(joined) || pair.equals(joined)) {
                score = Math.max(score, 100);
            } else if (initials.length() >= 2 && t.equals(initials.toString())) {
                score = Math.max(score, 90);
            } else if (t.length() >= 4) {
                for (String w : words) {
                    if (w.equals(t)) {
                        score = Math.max(score, 80);
                    } else if (w.length() >= 4 && (w.startsWith(t) || t.startsWith(w))) {
                        score = Math.max(score, 60);
                    }
                }
            }
        }
        return score;
    }
}
