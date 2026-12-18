package com.campusmate.importer;

import java.util.Locale;
import java.util.Map;

/**
 * Maps the column names real portal exports use to ours, so students never edit headers by hand.
 * Add new aliases here when a college's export uses different words.
 */
public final class ColumnAliases {

    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("subject", "subject_code"),
            Map.entry("subjectcode", "subject_code"),
            Map.entry("course_code", "subject_code"),
            Map.entry("course", "subject_code"),
            Map.entry("paper_code", "subject_code"),
            Map.entry("subject_name", "name"),
            Map.entry("course_name", "name"),
            Map.entry("title_of_the_course", "name"),
            Map.entry("day", "weekday"),
            Map.entry("start_time", "start"),
            Map.entry("from", "start"),
            Map.entry("end_time", "end"),
            Map.entry("to", "end"),
            Map.entry("type", "kind"),
            Map.entry("present", "attended"),
            Map.entry("classes_attended", "attended"),
            Map.entry("attended_classes", "attended"),
            Map.entry("held", "total"),
            Map.entry("total_classes", "total"),
            Map.entry("classes_held", "total"),
            Map.entry("conducted", "total"),
            Map.entry("asof", "as_of"),
            Map.entry("as_on", "as_of"),
            Map.entry("due", "due_date"),
            Map.entry("deadline", "due_date"),
            Map.entry("duedate", "due_date"),
            Map.entry("exam_date", "date"),
            Map.entry("exam", "name"),
            Map.entry("exam_name", "name"),
            Map.entry("sem", "semester"),
            Map.entry("credit", "credits"),
            Map.entry("holiday", "name"),
            Map.entry("occasion", "name"),
            Map.entry("attendance", "status"),
            Map.entry("teacher", "faculty"),
            Map.entry("professor", "faculty"));

    private ColumnAliases() {
    }

    /** "Subject Code " -> "subject_code" (lower case, spaces and dashes to underscores, BOM removed). */
    public static String normalize(String header) {
        if (header == null) {
            return "";
        }
        return header.replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT)
                .replaceAll("[\\s\\-./]+", "_").replaceAll("[^a-z0-9_]", "").replaceAll("_+", "_")
                .replaceAll("^_|_$", "");
    }

    public static String canonical(String header) {
        String n = normalize(header);
        return ALIASES.getOrDefault(n, n);
    }
}
