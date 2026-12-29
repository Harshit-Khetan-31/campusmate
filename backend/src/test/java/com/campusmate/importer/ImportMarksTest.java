package com.campusmate.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusmate.gpa.domain.MarksScheme;
import com.campusmate.importer.ImportService.MarksRow;
import com.campusmate.importer.ImportService.Parsed;
import com.campusmate.importer.ImportService.Source;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Marks rows (internal marks, optional exam marks and grade) are parsed without a database. */
class ImportMarksTest {

    private final ImportService service = new ImportService(null, null, null, null, null, null, null, null, null,
            Clock.fixed(Instant.parse("2026-12-19T00:00:00Z"), ZoneOffset.UTC), null);

    private Parsed parse(String csv) {
        var table = TableReader.readCsv("marks.csv", csv.getBytes(StandardCharsets.UTF_8));
        return service.parse(new Source("marks.csv", table, ImportType.MARKS), Set.of());
    }

    @Test
    void examMarksAndGradeAreOptional() {
        Parsed p = parse("""
                semester,subject_code,credits,cie_obtained,cie_max,see_raw,grade
                3,CS301,4,42,50,,
                2,CS201,4,46,50,92,o
                3,HS301,0,32,50,,PP
                """);
        assertThat(p.errors()).isEmpty();
        MarksRow open = (MarksRow) p.items().get(0);
        assertThat(open.seeRaw()).isNull();
        assertThat(open.grade()).isNull();
        MarksRow done = (MarksRow) p.items().get(1);
        assertThat(done.seeRaw()).isEqualTo(92);
        assertThat(done.grade()).isEqualTo("O");
    }

    @Test
    void headersWithoutTheOptionalColumnsStillWork() {
        Parsed p = parse("""
                sem,course_code,credit,cie_obtained,cie_max
                3,CS301,4,42,50
                """);
        assertThat(p.errors()).isEmpty();
        assertThat(p.items()).hasSize(1);
    }

    @Test
    void internalMarksAboveTheMaximumAreARowError() {
        Parsed p = parse("""
                semester,subject_code,credits,cie_obtained,cie_max
                3,CS301,4,51,50
                """);
        assertThat(p.errors()).singleElement().satisfies(e -> {
            assertThat(e.field()).isEqualTo("cie_obtained");
            assertThat(e.message()).contains("cannot be more than");
        });
    }

    @Test
    void ppWithCreditsAndUnknownGradesAreRejected() {
        Parsed p = parse("""
                semester,subject_code,credits,cie_obtained,cie_max,see_raw,grade
                3,CS301,4,40,50,80,PP
                3,CS302,4,40,50,80,Z
                3,CS303,4,40,50,200,A
                3,CS304,4,40,50,201,A
                """);
        // 200 is allowed by the import (the grading scheme's own maximum is checked when it is used); 201 is not
        assertThat(p.errors()).hasSize(3).extracting(e -> e.field()).containsExactly("grade", "grade", "see_raw");
        assertThat(p.items()).hasSize(1);
    }

    @Test
    void marksFilesAndGradeCardsAreToldApart() {
        assertThat(TypeDetector.detect(Set.of("semester", "subject_code", "credits", "cie_obtained", "cie_max"), "Sheet1"))
                .contains(ImportType.MARKS);
        assertThat(TypeDetector.detect(Set.of("semester", "subject_code", "credits", "grade"), "Sheet1"))
                .contains(ImportType.GRADES);
    }

    /** The shipped sample marks must agree with the sample grade card under the typical scheme: the "check my scheme" demo. */
    @Test
    void sampleMarksFileIsCleanAndMatchesTheTypicalScheme() throws IOException {
        Parsed p = parse(Files.readString(Path.of("..", "sample-data", "marks.csv")));
        assertThat(p.errors()).isEmpty();
        MarksScheme scheme = MarksScheme.typical();
        long checked = 0;
        for (Object o : p.items()) {
            MarksRow m = (MarksRow) o;
            if (m.seeRaw() != null && m.grade() != null) {
                checked++;
                assertThat(scheme.gradeFor(m.cieObtained(), m.seeRaw())).as("%s sem %d", m.code(), m.semester()).isEqualTo(m.grade());
            }
        }
        assertThat(checked).isEqualTo(6);
    }
}
