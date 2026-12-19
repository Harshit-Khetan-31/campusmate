package com.campusmate.importer;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** The nine file types from docs/DATA-FORMAT.md, with their columns and a template example row. */
public enum ImportType {
    SUBJECTS("subjects", List.of("code", "name"), List.of("credits", "faculty", "component_of", "part"),
            "code,name,credits,faculty,component_of,part", "CS301,DBMS,4,Prof. Rao,,"),
    TIMETABLE("timetable", List.of("weekday", "start", "end", "subject_code"), List.of("room", "kind"),
            "weekday,start,end,subject_code,room,kind", "MONDAY,09:00,10:00,CS301,R204,LECTURE"),
    ATTENDANCE_DAILY("attendance-daily", List.of("date", "subject_code", "status"), List.of(),
            "date,subject_code,status", "2026-12-18,CS301,P"),
    ATTENDANCE_SUMMARY("attendance-summary", List.of("subject_code", "attended", "total"), List.of("as_of"),
            "subject_code,attended,total,as_of", "CS301,31,40,2026-12-18"),
    DEADLINES("deadlines", List.of("title", "due_date"), List.of("subject_code"),
            "title,subject_code,due_date", "OS assignment 3,CS302,2026-12-26"),
    EXAMS("exams", List.of("subject_code", "name", "date"), List.of("start", "room"),
            "subject_code,name,date,start,room", "CS301,DBMS Mid-sem,2027-01-12,10:00,Hall A"),
    GRADES("grades", List.of("semester", "subject_code", "credits", "grade"), List.of(),
            "semester,subject_code,credits,grade", "1,MA101,4,A"),
    HOLIDAYS("holidays", List.of("date", "name"), List.of(),
            "date,name", "2026-12-25,Christmas"),
    MARKS("marks", List.of("semester", "subject_code", "credits", "cie_obtained", "cie_max"), List.of("see_raw", "grade"),
            "semester,subject_code,credits,cie_obtained,cie_max,see_raw,grade", "3,CS301,4,42,50,,");

    /** Import order when several files arrive at once: subjects first, so other files can refer to them. */
    public static final List<ImportType> ORDER = List.of(SUBJECTS, TIMETABLE, ATTENDANCE_SUMMARY, ATTENDANCE_DAILY,
            HOLIDAYS, DEADLINES, EXAMS, GRADES, MARKS);

    private final String slug;
    private final List<String> required;
    private final List<String> optional;
    private final String templateHeader;
    private final String templateExample;

    ImportType(String slug, List<String> required, List<String> optional, String templateHeader, String templateExample) {
        this.slug = slug;
        this.required = required;
        this.optional = optional;
        this.templateHeader = templateHeader;
        this.templateExample = templateExample;
    }

    public String slug() { return slug; }
    public List<String> required() { return required; }
    public List<String> optional() { return optional; }

    public String template() {
        return templateHeader + "\n" + templateExample + "\n";
    }

    public static Optional<ImportType> fromSlug(String s) {
        if (s == null) {
            return Optional.empty();
        }
        String n = ColumnAliases.normalize(s).replace('_', '-');
        return Arrays.stream(values()).filter(t -> t.slug.equals(n)).findFirst();
    }

    public boolean matches(Set<String> headers) {
        return headers.containsAll(required);
    }
}
