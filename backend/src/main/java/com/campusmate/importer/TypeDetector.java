package com.campusmate.importer;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Tells what a file is from its (canonical) headers, so students can drop all files at once.
 * Checked from the most specific column set to the least, so e.g. exams (subject_code, name, date) are not mistaken for holidays.
 */
public final class TypeDetector {

    private static final List<ImportType> MOST_SPECIFIC_FIRST = List.of(
            ImportType.TIMETABLE, ImportType.MARKS, ImportType.GRADES, ImportType.ATTENDANCE_SUMMARY, ImportType.ATTENDANCE_DAILY,
            ImportType.EXAMS, ImportType.DEADLINES, ImportType.HOLIDAYS, ImportType.SUBJECTS);

    private TypeDetector() {
    }

    /** @param sheetName optional hint from an Excel sheet named after a type ("timetable", "holidays", ...) */
    public static Optional<ImportType> detect(Set<String> headers, String sheetName) {
        Optional<ImportType> byName = ImportType.fromSlug(sheetName);
        if (byName.isPresent() && byName.get().matches(withSubjectCodeAsCode(headers, byName.get()))) {
            return byName;
        }
        for (ImportType t : MOST_SPECIFIC_FIRST) {
            if (t == ImportType.SUBJECTS) {
                if (withSubjectCodeAsCode(headers, t).containsAll(t.required()) && !headers.contains("date")) {
                    return Optional.of(t);
                }
            } else if (t.matches(headers)) {
                return Optional.of(t);
            }
        }
        return Optional.empty();
    }

    /** A subjects file may say "subject_code" instead of "code". */
    static Set<String> withSubjectCodeAsCode(Set<String> headers, ImportType t) {
        if (t == ImportType.SUBJECTS && headers.contains("subject_code") && !headers.contains("code")) {
            java.util.Set<String> h = new java.util.HashSet<>(headers);
            h.add("code");
            return h;
        }
        return headers;
    }
}
