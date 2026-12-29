package com.campusmate.importer;

import com.campusmate.attendance.AttendanceBaseline;
import com.campusmate.attendance.AttendanceBaselineRepository;
import com.campusmate.attendance.AttendanceRecord;
import com.campusmate.attendance.AttendanceRecordRepository;
import com.campusmate.attendance.RecordSource;
import com.campusmate.attendance.RecordStatus;
import com.campusmate.attendance.Subject;
import com.campusmate.attendance.SubjectRepository;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.deadline.Deadline;
import com.campusmate.deadline.DeadlineRepository;
import com.campusmate.exam.Exam;
import com.campusmate.exam.ExamRepository;
import com.campusmate.gpa.Grade;
import com.campusmate.gpa.GradeRepository;
import com.campusmate.gpa.SubjectMark;
import com.campusmate.gpa.SubjectMarkRepository;
import com.campusmate.gpa.domain.GradeScale;
import com.campusmate.importer.TableReader.Table;
import com.campusmate.planner.Holiday;
import com.campusmate.planner.HolidayRepository;
import com.campusmate.timetable.Kind;
import com.campusmate.timetable.TimetableSlot;
import com.campusmate.timetable.TimetableSlotRepository;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Imports a student's own files. Every row is checked; a file with any bad row is never partly saved
 * (one transaction per import). Also used by quick-add and the one-click sample data.
 */
@Service
public class ImportService {

    public record RowError(int row, String field, String message) {
    }

    /** What a subject text in a file turned into: an existing subject ("CHE" -> Chemistry) or a new one made from it. */
    public record SubjectNote(String label, String code, String name, boolean isNew) {
    }

    /** subjects: only for timetable / attendance files, the subject texts that were not simply an existing code. */
    public record ImportResult(String fileName, String type, int rowsRead, int valid, int imported,
                               List<Map<String, String>> preview, List<RowError> errors, List<SubjectNote> subjects) {
        public ImportResult(String fileName, String type, int rowsRead, int valid, int imported,
                            List<Map<String, String>> preview, List<RowError> errors) {
            this(fileName, type, rowsRead, valid, imported, preview, errors, List.of());
        }
    }

    /** A file or sheet to import, with its type already known. */
    public record Source(String name, Table table, ImportType type) {
    }

    // Parsed rows, one record per type.
    record SubjectRow(String code, String name, int credits, String faculty, String componentOf, String part) { }
    record SlotRow(DayOfWeek weekday, LocalTime start, LocalTime end, String code, String room, Kind kind) { }
    record DailyRow(LocalDate date, String code, RecordStatus status) { }
    record SummaryRow(String code, int attended, int total, LocalDate asOf) { }
    record DeadlineRow(String title, String code, LocalDate due) { }
    record ExamRow(String code, String name, LocalDate date, LocalTime start, String room) { }
    record GradeRow(int semester, String code, int credits, String grade) { }
    record MarksRow(int semester, String code, int credits, int cieObtained, int cieMax, Integer seeRaw, String grade) { }
    record HolidayRow(LocalDate date, String name) { }

    record Parsed(Source source, List<Object> items, List<Map<String, String>> preview, List<RowError> errors,
                  List<SubjectResolver.Created> newSubjects, List<SubjectNote> notes) {
        Parsed(Source source, List<Object> items, List<Map<String, String>> preview, List<RowError> errors) {
            this(source, items, preview, errors, List.of(), List.of());
        }

        ImportResult result(int imported) {
            return new ImportResult(source.name(), source.type() == null ? null : source.type().slug(),
                    source.table() == null ? 0 : source.table().rows().size(), items.size(), imported,
                    preview, errors, notes);
        }
    }

    private final SubjectRepository subjects;
    private final TimetableSlotRepository slots;
    private final AttendanceBaselineRepository baselines;
    private final AttendanceRecordRepository records;
    private final DeadlineRepository deadlines;
    private final ExamRepository exams;
    private final GradeRepository grades;
    private final SubjectMarkRepository marks;
    private final HolidayRepository holidays;
    private final Clock clock;
    private final com.campusmate.user.UserService users;

    public ImportService(SubjectRepository subjects, TimetableSlotRepository slots, AttendanceBaselineRepository baselines,
                         AttendanceRecordRepository records, DeadlineRepository deadlines, ExamRepository exams,
                         GradeRepository grades, SubjectMarkRepository marks, HolidayRepository holidays, Clock clock,
                         com.campusmate.user.UserService users) {
        this.subjects = subjects;
        this.slots = slots;
        this.baselines = baselines;
        this.records = records;
        this.deadlines = deadlines;
        this.exams = exams;
        this.grades = grades;
        this.marks = marks;
        this.holidays = holidays;
        this.clock = clock;
        this.users = users;
    }

    // ---------------------------------------------------------------- single-type import

    @Transactional(readOnly = true)
    public ImportResult preview(long userId, String fileName, byte[] bytes, String typeSlug) {
        Source src = single(fileName, bytes, typeSlug);
        return parse(src, knownCodes(userId), resolver(userId)).result(0);
    }

    @Transactional
    public ImportResult commit(long userId, String fileName, byte[] bytes, String typeSlug, boolean replace) {
        Source src = single(fileName, bytes, typeSlug);
        Parsed p = parse(src, knownCodes(userId), resolver(userId));
        if (!p.errors().isEmpty()) {
            RowError first = p.errors().get(0);
            throw new CampusMateException(ErrorCode.IMPORT_INVALID, p.errors().size() + " row(s) need fixing, nothing was saved. "
                    + "First one: row " + first.row() + ", " + first.message() + ".");
        }
        return p.result(save(userId, p, replace));
    }

    // ---------------------------------------------------------------- many files at once

    /** Detects each file's (or sheet's) type, imports subjects first, saves every clean file in one transaction. */
    @Transactional
    public List<ImportResult> auto(long userId, List<NamedFile> files, boolean commit, boolean replace) {
        List<ImportResult> results = new ArrayList<>();
        List<Source> sources = new ArrayList<>();
        for (NamedFile f : files) {
            List<Table> tables;
            try {
                tables = TableReader.read(f.name(), f.bytes());
            } catch (CampusMateException e) {
                results.add(new ImportResult(f.name(), null, 0, 0, 0, List.of(), List.of(new RowError(1, "", e.getMessage()))));
                continue;
            }
            for (Table t : tables) {
                String name = tables.size() > 1 ? f.name() + " / " + t.name() : f.name();
                ImportType type = TypeDetector.detect(t.headers(), t.name()).orElse(null);
                if (type == null) {
                    if (!t.rows().isEmpty() || tables.size() == 1) {
                        results.add(new ImportResult(name, null, t.rows().size(), 0, 0, List.of(), List.of(new RowError(1, "",
                                "Could not tell what this file is from its headers. Download a template to see the columns."))));
                    }
                    continue;
                }
                sources.add(new Source(name, t, type));
            }
        }
        sources.sort(Comparator.comparingInt(s -> ImportType.ORDER.indexOf(s.type())));
        Set<String> known = knownCodes(userId);
        SubjectResolver subjectResolver = resolver(userId);
        for (Source s : sources) {
            Parsed p = parse(s, known, subjectResolver);
            boolean clean = p.errors().isEmpty();
            if (s.type() == ImportType.SUBJECTS && clean) {
                p.items().forEach(i -> { known.add(((SubjectRow) i).code()); subjectResolver.add(((SubjectRow) i).code(), ((SubjectRow) i).name()); });
            }
            results.add(p.result(commit && clean ? save(userId, p, replace) : 0));
        }
        return results;
    }

    public record NamedFile(String name, byte[] bytes) {
    }

    // ---------------------------------------------------------------- shared by quick add and sample data

    /** Parses and saves already-read sources in import order; any bad row fails the whole call. */
    @Transactional
    public Map<String, Integer> importAll(long userId, List<Source> sources, boolean replace) {
        List<Source> sorted = new ArrayList<>(sources);
        sorted.sort(Comparator.comparingInt(s -> ImportType.ORDER.indexOf(s.type())));
        Set<String> known = knownCodes(userId);
        SubjectResolver subjectResolver = resolver(userId);
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Source s : sorted) {
            Parsed p = parse(s, known, subjectResolver);
            if (!p.errors().isEmpty()) {
                RowError e = p.errors().get(0);
                throw new CampusMateException(ErrorCode.IMPORT_INVALID, s.name() + " row " + e.row() + ": " + e.message());
            }
            if (s.type() == ImportType.SUBJECTS) {
                p.items().forEach(i -> { known.add(((SubjectRow) i).code()); subjectResolver.add(((SubjectRow) i).code(), ((SubjectRow) i).name()); });
            }
            counts.put(s.type().slug(), save(userId, p, replace));
        }
        return counts;
    }

    /** Deletes every row the user owns (their account stays). */
    @Transactional
    public void clearAll(long userId) {
        records.deleteByUserId(userId);
        baselines.deleteByUserId(userId);
        slots.deleteByUserId(userId);
        deadlines.deleteByUserId(userId);
        exams.deleteByUserId(userId);
        grades.deleteByUserId(userId);
        marks.deleteByUserId(userId);
        holidays.deleteByUserId(userId);
        subjects.deleteByUserId(userId);
        records.flush();
        users.newSemester(userId);
    }

    /** Quick add: subjects + attendance totals typed in by hand. Codes are made from names when left blank. */
    @Transactional
    public void quickAdd(long userId, List<QuickEntry> entries) {
        LocalDate today = LocalDate.now(clock);
        Set<String> used = new HashSet<>();
        subjects.findByUserIdOrderByCode(userId).forEach(s -> used.add(s.getCode()));
        for (QuickEntry e : entries) {
            if (e.attended() > e.total()) {
                throw new CampusMateException(ErrorCode.VALIDATION_FAILED,
                        e.name() + ": attended (" + e.attended() + ") cannot be more than total (" + e.total() + ").");
            }
            String code = e.code() == null || e.code().isBlank() ? existingOrNewCode(userId, e.name(), used) : e.code().trim().toUpperCase(Locale.ROOT);
            used.add(code);
            subjects.findByUserIdAndCode(userId, code).ifPresentOrElse(
                    s -> s.update(e.name().trim(), s.getCredits(), s.getFaculty()),
                    () -> subjects.save(new Subject(userId, code, e.name().trim(), 0, null)));
            baselines.findByUserIdAndSubjectCode(userId, code).ifPresentOrElse(
                    b -> b.update(e.attended(), e.total(), today),
                    () -> baselines.save(new AttendanceBaseline(userId, code, e.attended(), e.total(), today)));
        }
    }

    public record QuickEntry(String code, String name, int attended, int total) {
    }

    // ---------------------------------------------------------------- parsing

    private Source single(String fileName, byte[] bytes, String typeSlug) {
        ImportType type = ImportType.fromSlug(typeSlug)
                .orElseThrow(() -> new CampusMateException(ErrorCode.VALIDATION_FAILED, "Unknown import type: " + typeSlug));
        List<Table> tables = TableReader.read(fileName, bytes);
        Table table = tables.stream().filter(t -> ImportType.fromSlug(t.name()).orElse(null) == type).findFirst()
                .orElse(tables.isEmpty() ? null : tables.get(0));
        if (table == null) {
            throw new CampusMateException(ErrorCode.IMPORT_INVALID, "The file is empty.");
        }
        return new Source(fileName, table, type);
    }

    Parsed parse(Source src, Set<String> knownCodes) {
        return parse(src, knownCodes, null);
    }

    /** @param resolver when given, timetable and attendance rows may name any subject (matched or created); null = codes must exist */
    Parsed parse(Source src, Set<String> knownCodes, SubjectResolver resolver) {
        int createdBefore = resolver == null ? 0 : resolver.created().size();
        int notesBefore = resolver == null ? 0 : resolver.notes().size();
        ImportType type = src.type();
        Table table = src.table();
        List<Object> items = new ArrayList<>();
        List<Map<String, String>> preview = new ArrayList<>();
        List<RowError> errors = new ArrayList<>();

        Set<String> headers = TypeDetector.withSubjectCodeAsCode(table.headers(), type);
        List<String> missing = type.required().stream().filter(c -> !headers.contains(c)).toList();
        if (!missing.isEmpty()) {
            errors.add(new RowError(1, String.join(", ", missing), "Missing column(s): " + String.join(", ", missing)));
            return new Parsed(src, items, preview, errors);
        }

        LocalDate today = LocalDate.now(clock);
        Set<String> seen = new HashSet<>();
        List<Integer> lines = new ArrayList<>();   // the file line of each accepted item
        for (Table.Row row : table.rows()) {
            String[] field = {""};
            try {
                Object item = parseRow(type, row, knownCodes, today, field, resolver);
                String key = dedupeKey(item);
                if (key != null && !seen.add(key)) {
                    throw new IllegalArgumentException("duplicate of an earlier row");
                }
                items.add(item);
                lines.add(row.line());
                if (preview.size() < 20) {
                    preview.add(row.values());
                }
            } catch (IllegalArgumentException e) {
                errors.add(new RowError(row.line(), field[0], e.getMessage()));
            }
        }
        if (table.rows().isEmpty()) {
            errors.add(new RowError(1, "", "No rows under the header."));
        }
        if (type == ImportType.SUBJECTS) {
            // a part of an integrated course must point at a subject that exists (already saved, or in this same file)
            Set<String> available = new HashSet<>(knownCodes);
            items.forEach(i -> available.add(((SubjectRow) i).code()));
            for (int k = 0; k < items.size(); k++) {
                SubjectRow s = (SubjectRow) items.get(k);
                if (s.componentOf() != null && !available.contains(s.componentOf())) {
                    errors.add(new RowError(lines.get(k), "component_of",
                            "'" + s.componentOf() + "' is not one of your subjects. Add it to the file too"));
                }
            }
        }
        if (resolver == null) {
            return new Parsed(src, items, preview, errors);
        }
        List<SubjectResolver.Created> made = List.copyOf(resolver.created().subList(createdBefore, resolver.created().size()));
        List<SubjectNote> notes = resolver.notes().stream().skip(notesBefore)
                .map(n -> new SubjectNote(n.label(), n.code(), n.name(), n.isNew())).toList();
        return new Parsed(src, items, preview, errors, made, notes);
    }

    private Object parseRow(ImportType type, Table.Row r, Set<String> known, LocalDate today, String[] field, SubjectResolver resolver) {
        return switch (type) {
            case SUBJECTS -> {
                String code = f(field, "code", () -> Cells.code(r.get("code").isEmpty() ? r.get("subject_code") : r.get("code")));
                String name = f(field, "name", () -> Cells.maxLen(Cells.required(r.get("name"), "name"), 120, "name"));
                int credits = f(field, "credits", () -> r.get("credits").isEmpty() ? 0 : Cells.integer(r.get("credits"), "credits", 0, 40));
                String faculty = f(field, "faculty", () -> blankToNull(Cells.maxLen(r.get("faculty"), 120, "faculty")));
                String parent = f(field, "component_of", () -> r.get("component_of").isEmpty() ? null : Cells.code(r.get("component_of")));
                String part = f(field, "part", () -> part(r.get("part"), r.get("component_of")));
                if (parent != null && parent.equals(code)) {
                    field[0] = "component_of";
                    throw new IllegalArgumentException("a subject cannot be a part of itself");
                }
                yield new SubjectRow(code, name, credits, faculty, parent, part);
            }
            case TIMETABLE -> {
                DayOfWeek day = f(field, "weekday", () -> Cells.weekday(r.get("weekday")));
                LocalTime start = f(field, "start", () -> Cells.time(r.get("start")));
                LocalTime end = f(field, "end", () -> Cells.time(r.get("end")));
                if (!end.isAfter(start)) {
                    field[0] = "end";
                    throw new IllegalArgumentException("end (" + end + ") must be after start (" + start + ")");
                }
                String code = f(field, "subject_code", () -> subjectCode(r.get("subject_code"), known, resolver));
                String room = f(field, "room", () -> blankToNull(Cells.maxLen(r.get("room"), 40, "room")));
                Kind kind = f(field, "kind", () -> kind(r.get("kind")));
                yield new SlotRow(day, start, end, code, room, kind);
            }
            case ATTENDANCE_DAILY -> {
                LocalDate date = f(field, "date", () -> notFuture(Cells.date(r.get("date")), today));
                String code = f(field, "subject_code", () -> subjectCode(r.get("subject_code"), known, resolver));
                RecordStatus status = f(field, "status", () -> status(r.get("status")));
                yield new DailyRow(date, code, status);
            }
            case ATTENDANCE_SUMMARY -> {
                String code = f(field, "subject_code", () -> subjectCode(r.get("subject_code"), known, resolver));
                int attended = f(field, "attended", () -> Cells.integer(r.get("attended"), "attended", 0, 10000));
                int total = f(field, "total", () -> Cells.integer(r.get("total"), "total", 0, 10000));
                if (attended > total) {
                    field[0] = "attended";
                    throw new IllegalArgumentException("attended (" + attended + ") cannot be more than total (" + total + ")");
                }
                LocalDate asOf = f(field, "as_of", () -> r.get("as_of").isEmpty() ? today : notFuture(Cells.date(r.get("as_of")), today));
                yield new SummaryRow(code, attended, total, asOf);
            }
            case DEADLINES -> {
                String title = f(field, "title", () -> Cells.maxLen(Cells.required(r.get("title"), "title"), 200, "title"));
                String code = f(field, "subject_code", () -> r.get("subject_code").isEmpty() ? null : Cells.code(r.get("subject_code")));
                LocalDate due = f(field, "due_date", () -> Cells.date(r.get("due_date")));
                yield new DeadlineRow(title, code, due);
            }
            case EXAMS -> {
                String code = f(field, "subject_code", () -> Cells.code(r.get("subject_code")));
                String name = f(field, "name", () -> Cells.maxLen(Cells.required(r.get("name"), "name"), 120, "name"));
                LocalDate date = f(field, "date", () -> Cells.date(r.get("date")));
                LocalTime start = f(field, "start", () -> r.get("start").isEmpty() ? null : Cells.time(r.get("start")));
                String room = f(field, "room", () -> blankToNull(Cells.maxLen(r.get("room"), 40, "room")));
                yield new ExamRow(code, name, date, start, room);
            }
            case GRADES -> {
                int sem = f(field, "semester", () -> Cells.integer(r.get("semester"), "semester", 1, 12));
                String code = f(field, "subject_code", () -> Cells.code(r.get("subject_code")));
                int credits = f(field, "credits", () -> Cells.integer(r.get("credits"), "credits", 0, 40));
                String grade = f(field, "grade", () -> grade(r.get("grade")));
                if (credits > 0 && GradeScale.TEN_POINT.isNonCredit(grade)) {
                    field[0] = "grade";
                    throw new IllegalArgumentException("grade '" + grade + "' is only for 0-credit courses; set credits to 0 "
                            + "or use a letter grade");
                }
                yield new GradeRow(sem, code, credits, grade);
            }
            case MARKS -> {
                int sem = f(field, "semester", () -> Cells.integer(r.get("semester"), "semester", 1, 12));
                String code = f(field, "subject_code", () -> Cells.code(r.get("subject_code")));
                int credits = f(field, "credits", () -> Cells.integer(r.get("credits"), "credits", 0, 40));
                int cieMax = f(field, "cie_max", () -> Cells.integer(r.get("cie_max"), "cie_max", 1, 200));
                int cie = f(field, "cie_obtained", () -> Cells.integer(r.get("cie_obtained"), "cie_obtained", 0, 200));
                if (cie > cieMax) {
                    field[0] = "cie_obtained";
                    throw new IllegalArgumentException("cie_obtained (" + cie + ") cannot be more than cie_max (" + cieMax + ")");
                }
                Integer see = f(field, "see_raw", () -> r.get("see_raw").isEmpty() ? null : Cells.integer(r.get("see_raw"), "see_raw", 0, 200));
                String grade = f(field, "grade", () -> r.get("grade").isEmpty() ? null : grade(r.get("grade")));
                if (credits > 0 && grade != null && GradeScale.TEN_POINT.isNonCredit(grade)) {
                    field[0] = "grade";
                    throw new IllegalArgumentException("grade '" + grade + "' is only for 0-credit courses; set credits to 0 "
                            + "or use a letter grade");
                }
                yield new MarksRow(sem, code, credits, cie, cieMax, see, grade);
            }
            case HOLIDAYS -> {
                LocalDate date = f(field, "date", () -> Cells.date(r.get("date")));
                String name = f(field, "name", () -> Cells.maxLen(Cells.required(r.get("name"), "name"), 120, "name"));
                yield new HolidayRow(date, name);
            }
        };
    }

    /** Runs one cell parser and remembers which column failed. */
    private static <T> T f(String[] field, String column, Supplier<T> parse) {
        field[0] = column;
        return parse.get();
    }

    private static String dedupeKey(Object item) {
        return switch (item) {
            case SubjectRow s -> "S|" + s.code();
            case SlotRow s -> "T|" + s.weekday() + "|" + s.start() + "|" + s.code();
            case DailyRow d -> "D|" + d.date() + "|" + d.code();
            case SummaryRow s -> "A|" + s.code();
            case GradeRow g -> "G|" + g.semester() + "|" + g.code();
            case MarksRow m -> "M|" + m.semester() + "|" + m.code();
            case HolidayRow h -> "H|" + h.date();
            default -> null;
        };
    }

    /** With a resolver any subject text works (matched to a subject or made new); without one the code must exist. */
    private static String subjectCode(String v, Set<String> known, SubjectResolver resolver) {
        return resolver != null ? resolver.resolve(v) : knownCode(v, known);
    }

    private static String knownCode(String v, Set<String> known) {
        String code = Cells.code(v);
        if (!known.contains(code)) {
            throw new IllegalArgumentException("unknown subject code " + code + " (add it in your subjects file first)");
        }
        return code;
    }

    private static LocalDate notFuture(LocalDate d, LocalDate today) {
        if (d.isAfter(today)) {
            throw new IllegalArgumentException(d + " is in the future");
        }
        return d;
    }

    private static Kind kind(String v) {
        if (v == null || v.isBlank()) {
            return Kind.LECTURE;
        }
        String s = v.trim().toUpperCase(Locale.ROOT);
        for (Kind k : Kind.values()) {
            if (k.name().equals(s) || k.name().startsWith(s)) {
                return k;
            }
        }
        if (s.equals("PRACTICAL")) {
            return Kind.LAB;
        }
        throw new IllegalArgumentException("kind must be LECTURE, LAB or TUTORIAL");
    }

    private static RecordStatus status(String v) {
        String s = Cells.required(v, "status").toUpperCase(Locale.ROOT);
        return switch (s) {
            case "P", "PRESENT", "1", "Y", "YES" -> RecordStatus.PRESENT;
            case "A", "ABSENT", "0", "N", "NO" -> RecordStatus.ABSENT;
            case "L", "LEAVE", "OD", "ML" -> RecordStatus.LEAVE;
            default -> throw new IllegalArgumentException("status must be P, A or L");
        };
    }

    /** THEORY or LAB for a part of an integrated course; a part with no label is taken as the lab. */
    private static String part(String v, String componentOf) {
        String p = v == null ? "" : v.trim().toUpperCase(Locale.ROOT);
        if (p.isEmpty()) {
            return componentOf == null || componentOf.isBlank() ? null : "LAB";
        }
        if (!p.equals("THEORY") && !p.equals("LAB")) {
            throw new IllegalArgumentException("part '" + v + "' must be THEORY or LAB");
        }
        return p;
    }

    private static String grade(String v) {
        String g = Cells.required(v, "grade").toUpperCase(Locale.ROOT);
        if (!GradeScale.TEN_POINT.isKnown(g)) {
            throw new IllegalArgumentException("grade '" + v + "' is not one of " + GradeScale.TEN_POINT.describe());
        }
        return g;
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    /** The student's subjects by code and name (codes that only have attendance count too, named by their code). */
    private SubjectResolver resolver(long userId) {
        Map<String, String> existing = new LinkedHashMap<>();
        subjects.findByUserIdOrderByCode(userId).forEach(x -> existing.put(x.getCode(), x.getName()));
        baselines.findByUserId(userId).forEach(b -> existing.putIfAbsent(b.getSubjectCode(), b.getSubjectCode()));
        return new SubjectResolver(existing);
    }

    private Set<String> knownCodes(long userId) {
        Set<String> codes = new HashSet<>();
        subjects.findByUserIdOrderByCode(userId).forEach(s -> codes.add(s.getCode()));
        baselines.findByUserId(userId).forEach(b -> codes.add(b.getSubjectCode()));
        return codes;
    }

    private String existingOrNewCode(long userId, String name, Set<String> used) {
        for (Subject s : subjects.findByUserIdOrderByCode(userId)) {
            if (s.getName().equalsIgnoreCase(name.trim())) {
                return s.getCode();
            }
        }
        String base = initials(name);
        String code = base;
        for (int i = 2; used.contains(code); i++) {
            code = base + i;
        }
        return code;
    }

    /** "Operating Systems" -> "OS", "DBMS" -> "DBMS", "Java Programming Lab" -> "JPL". */
    static String initials(String name) {
        String[] words = name.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9 ]", " ").trim().split("\\s+");
        String code;
        if (words.length == 1) {
            code = words[0];
        } else {
            StringBuilder b = new StringBuilder();
            for (String w : words) {
                if (!w.isEmpty() && !Set.of("AND", "OF", "THE", "FOR", "IN", "TO").contains(w)) {
                    b.append(w.charAt(0));
                }
            }
            code = b.toString();
        }
        code = code.isEmpty() ? "SUB" : code;
        return code.length() > 12 ? code.substring(0, 12) : code;
    }

    // ---------------------------------------------------------------- saving

    private int save(long userId, Parsed p, boolean replace) {
        List<Object> items = p.items();
        // subjects first seen in a timetable or attendance file are created (credits unknown, 0)
        for (SubjectResolver.Created c : p.newSubjects()) {
            if (subjects.findByUserIdAndCode(userId, c.code()).isEmpty()) {
                subjects.save(new Subject(userId, c.code(), c.name().length() > 120 ? c.name().substring(0, 120) : c.name(), 0, null));
            }
        }
        switch (p.source().type()) {
            case SUBJECTS -> {
                if (replace) {
                    subjects.deleteByUserId(userId);
                    subjects.flush();
                }
                for (Object o : items) {
                    SubjectRow s = (SubjectRow) o;
                    subjects.findByUserIdAndCode(userId, s.code()).ifPresentOrElse(
                            x -> x.update(s.name(), s.credits(), s.faculty()),
                            () -> subjects.save(new Subject(userId, s.code(), s.name(), s.credits(), s.faculty())));
                }
                subjects.flush();
                for (Object o : items) {
                    SubjectRow s = (SubjectRow) o;
                    if (s.componentOf() == null) {
                        continue;
                    }
                    Subject child = subjects.findByUserIdAndCode(userId, s.code()).orElseThrow();
                    Subject parent = subjects.findByUserIdAndCode(userId, s.componentOf()).orElseThrow(() ->
                            new CampusMateException(ErrorCode.IMPORT_INVALID, s.code() + ": " + s.componentOf() + " is not one of your subjects."));
                    if (parent.getComponentOf() != null) {
                        throw new CampusMateException(ErrorCode.IMPORT_INVALID, s.code() + ": " + parent.getCode()
                                + " is itself a part of " + parent.getComponentOf() + ". Link to the main subject.");
                    }
                    child.setComponent(parent.getCode(), s.part());
                    if (parent.getPart() == null) {
                        parent.setComponent(null, "LAB".equals(s.part()) ? "THEORY" : "LAB");
                    }
                }
            }
            case TIMETABLE -> {
                if (replace) {
                    slots.deleteByUserId(userId);
                    slots.flush();
                    users.newSemester(userId);
                }
                items.forEach(o -> {
                    SlotRow s = (SlotRow) o;
                    slots.save(new TimetableSlot(userId, s.weekday(), s.start(), s.end(), s.code(), s.room(), s.kind()));
                });
            }
            case ATTENDANCE_SUMMARY -> {
                if (replace) {
                    baselines.deleteByUserId(userId);
                    baselines.flush();
                }
                items.forEach(o -> {
                    SummaryRow s = (SummaryRow) o;
                    baselines.findByUserIdAndSubjectCode(userId, s.code()).ifPresentOrElse(
                            b -> b.update(s.attended(), s.total(), s.asOf()),
                            () -> baselines.save(new AttendanceBaseline(userId, s.code(), s.attended(), s.total(), s.asOf())));
                });
            }
            case ATTENDANCE_DAILY -> {
                if (replace) {
                    records.deleteByUserIdAndSource(userId, RecordSource.IMPORT);
                    records.flush();
                }
                items.forEach(o -> {
                    DailyRow d = (DailyRow) o;
                    records.findSlot(userId, d.date(), d.code(), null).ifPresentOrElse(
                            r -> r.mark(d.status(), RecordSource.IMPORT),
                            () -> records.save(new AttendanceRecord(userId, d.date(), d.code(), null, d.status(), RecordSource.IMPORT)));
                });
            }
            case DEADLINES -> {
                if (replace) {
                    deadlines.deleteByUserId(userId);
                    deadlines.flush();
                }
                items.forEach(o -> {
                    DeadlineRow d = (DeadlineRow) o;
                    deadlines.save(new Deadline(userId, d.title(), d.code(), d.due()));
                });
            }
            case EXAMS -> {
                if (replace) {
                    exams.deleteByUserId(userId);
                    exams.flush();
                }
                items.forEach(o -> {
                    ExamRow e = (ExamRow) o;
                    exams.save(new Exam(userId, e.code(), e.name(), e.date(), e.start(), e.room()));
                });
            }
            case GRADES -> {
                if (replace && !items.isEmpty()) {
                    // Replace only the semesters that are in this file, so adding semester 2 never wipes semester 1.
                    grades.deleteByUserIdAndSemesterIn(userId, items.stream().map(o -> ((GradeRow) o).semester()).collect(Collectors.toSet()));
                    grades.flush();
                }
                items.forEach(o -> {
                    GradeRow g = (GradeRow) o;
                    grades.findByUserIdAndSemesterAndSubjectCode(userId, g.semester(), g.code()).ifPresentOrElse(
                            x -> x.update(g.credits(), g.grade()),
                            () -> grades.save(new Grade(userId, g.semester(), g.code(), g.credits(), g.grade())));
                });
            }
            case MARKS -> {
                if (replace && !items.isEmpty()) {
                    marks.deleteByUserIdAndSemesterIn(userId, items.stream().map(o -> ((MarksRow) o).semester()).collect(Collectors.toSet()));
                    marks.flush();
                }
                items.forEach(o -> {
                    MarksRow m = (MarksRow) o;
                    marks.findByUserIdAndSemesterAndSubjectCode(userId, m.semester(), m.code()).ifPresentOrElse(
                            x -> x.update(m.credits(), m.cieObtained(), m.cieMax(), m.seeRaw(), m.grade()),
                            () -> marks.save(new SubjectMark(userId, m.semester(), m.code(), m.credits(), m.cieObtained(),
                                    m.cieMax(), m.seeRaw(), m.grade())));
                });
            }
            case HOLIDAYS -> {
                if (replace) {
                    holidays.deleteByUserId(userId);
                    holidays.flush();
                }
                items.forEach(o -> {
                    HolidayRow h = (HolidayRow) o;
                    if (!holidays.existsByUserIdAndDay(userId, h.date())) {
                        holidays.save(new Holiday(userId, h.date(), h.name()));
                    }
                });
            }
        }
        return items.size();
    }
}
