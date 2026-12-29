package com.campusmate.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusmate.importer.ImportService.Parsed;
import com.campusmate.importer.ImportService.Source;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Grade rows are parsed without touching the database, so the repositories are not needed here. */
class ImportGradesTest {

    private final ImportService service = new ImportService(null, null, null, null, null, null, null, null, null,
            Clock.fixed(Instant.parse("2026-12-19T00:00:00Z"), ZoneOffset.UTC), null);

    private Parsed parse(String csv) {
        var table = TableReader.readCsv("grades.csv", csv.getBytes(StandardCharsets.UTF_8));
        return service.parse(new Source("grades.csv", table, ImportType.GRADES), Set.of());
    }

    @Test
    void realGradeCardWithPpRowImportsCleanly() {
        Parsed p = parse("""
                semester,subject_code,credits,grade
                1,25CS1ESIPP,4,O
                1,25CS1ETIAA,3,O
                1,25CY1BSCCS,4,O
                1,25MA1AECEN,1,A
                1,25MA1BSMCS,4,O
                1,25MA1HSICE,0,PP
                1,25ME1AEDL,1,O
                1,25ME1ESIME,3,O
                """);
        assertThat(p.errors()).isEmpty();
        assertThat(p.items()).hasSize(8);
    }

    @Test
    void ppWithCreditsIsARowError() {
        Parsed p = parse("""
                semester,subject_code,credits,grade
                1,HS101,2,pp
                """);
        assertThat(p.items()).isEmpty();
        assertThat(p.errors()).singleElement().satisfies(e -> {
            assertThat(e.field()).isEqualTo("grade");
            assertThat(e.message()).contains("0-credit");
        });
    }

    @Test
    void unknownGradeListsEveryAllowedGrade() {
        Parsed p = parse("""
                semester,subject_code,credits,grade
                1,HS101,0,XX
                """);
        assertThat(p.errors()).singleElement()
                .satisfies(e -> assertThat(e.message()).contains("O, A+, A, B+, B, C, P, F, PP, NP"));
    }
}
