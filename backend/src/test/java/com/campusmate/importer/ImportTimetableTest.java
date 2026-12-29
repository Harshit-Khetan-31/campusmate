package com.campusmate.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusmate.importer.ImportService.Parsed;
import com.campusmate.importer.ImportService.Source;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** A timetable can come first: its subjects are matched or created instead of being refused. */
class ImportTimetableTest {

    private final ImportService service = new ImportService(null, null, null, null, null, null, null, null, null,
            Clock.fixed(Instant.parse("2026-12-19T00:00:00Z"), ZoneOffset.UTC), null);

    /** The rows a timetable photo gave: names and abbreviations, not official codes. */
    static final String PHOTO_ROWS = """
            weekday,start,end,subject_code,room,kind
            MONDAY,10:40,11:35,MAT (T/P),,LECTURE
            MONDAY,11:35,12:30,ETC-I,,LECTURE
            MONDAY,12:30,13:25,CHE,,LECTURE
            MONDAY,13:25,14:20,INDUCTION ORIENTATION,,LECTURE
            TUESDAY,08:30,12:30,ENGL,,LECTURE
            TUESDAY,13:25,14:20,ICO,,LECTURE
            WEDNESDAY,08:30,09:25,PLC,,LECTURE
            WEDNESDAY,09:25,10:20,ESC-I,,LECTURE
            WEDNESDAY,10:40,11:35,MAT,,LECTURE
            """;

    private Parsed parse(String csv, SubjectResolver resolver, Set<String> known) {
        var table = TableReader.readCsv("timetable.csv", csv.getBytes(StandardCharsets.UTF_8));
        return service.parse(new Source("timetable.csv", table, ImportType.TIMETABLE), known, resolver);
    }

    @Test
    void thePhotoRowsThatFailedBeforeNowImportAndCreateTheirSubjects() {
        Parsed p = parse(PHOTO_ROWS, new SubjectResolver(Map.of()), Set.of());
        assertThat(p.errors()).isEmpty();
        assertThat(p.items()).hasSize(9);
        assertThat(p.newSubjects()).extracting(SubjectResolver.Created::code)
                .containsExactly("MAT", "ETC-I", "CHE", "IO", "ENGL", "ICO", "PLC", "ESC-I");
        // the later plain "MAT" row found the subject the first "MAT (T/P)" row made, so only the first is listed
        assertThat(p.notes()).filteredOn(n -> n.label().equals("MAT (T/P)")).singleElement().satisfies(n -> assertThat(n.isNew()).isTrue());
        assertThat(p.notes()).noneMatch(n -> n.label().equals("MAT"));
    }

    @Test
    void withoutAResolverUnknownSubjectsAreStillRefused() {
        Parsed p = parse(PHOTO_ROWS, null, Set.of());
        assertThat(p.errors()).isNotEmpty();
        assertThat(p.items()).isEmpty();
    }

    @Test
    void subjectsTheStudentAlreadyHasAreFoundByNameInitialsOrStart() {
        Map<String, String> existing = Map.of("CS302", "Operating Systems", "CH101", "Chemistry", "EN101", "English Communication Skills");
        Parsed p = parse("""
                weekday,start,end,subject_code
                MONDAY,09:00,10:00,OS
                MONDAY,10:00,11:00,CHE
                TUESDAY,09:00,10:00,ENGL
                TUESDAY,10:00,11:00,Operating Systems
                """, new SubjectResolver(existing), Set.copyOf(existing.keySet()));
        assertThat(p.errors()).isEmpty();
        assertThat(p.newSubjects()).isEmpty();
        assertThat(p.items()).extracting(i -> ((ImportService.SlotRow) i).code()).containsExactly("CS302", "CH101", "EN101", "CS302");
    }

    @Test
    void attendanceFilesCanNameSubjectsToo() {
        var table = TableReader.readCsv("attendance-summary.csv", """
                subject_code,attended,total
                Operating Systems,27,40
                Computer Networks,30,40
                """.getBytes(StandardCharsets.UTF_8));
        Map<String, String> existing = Map.of("CS302", "Operating Systems");
        Parsed p = service.parse(new Source("attendance-summary.csv", table, ImportType.ATTENDANCE_SUMMARY),
                Set.copyOf(existing.keySet()), new SubjectResolver(existing));
        assertThat(p.errors()).isEmpty();
        assertThat(p.items()).extracting(i -> ((ImportService.SummaryRow) i).code()).containsExactly("CS302", "CN");
        assertThat(p.newSubjects()).extracting(SubjectResolver.Created::name).containsExactly("Computer Networks");
    }
}
