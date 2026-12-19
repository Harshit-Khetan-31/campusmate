package com.campusmate.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The subject texts of a real timetable photo, and the ways students write the same subject. */
class SubjectResolverTest {

    static SubjectResolver empty() {
        return new SubjectResolver(Map.of());
    }

    static SubjectResolver withSubjects() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("CS301", "DBMS");
        m.put("CS302", "Operating Systems");
        m.put("CH101", "Chemistry");
        m.put("EN101", "English Communication Skills");
        return new SubjectResolver(m);
    }

    @Test
    void timetableFirstNewSubjectsAreMadeFromWhatThePhotoShows() {
        SubjectResolver r = empty();
        assertThat(r.resolve("PLC")).isEqualTo("PLC");
        assertThat(r.resolve("ESC-I")).isEqualTo("ESC-I");
        assertThat(r.resolve("ETC-I")).isEqualTo("ETC-I");
        assertThat(r.resolve("CHE")).isEqualTo("CHE");
        assertThat(r.resolve("INDUCTION ORIENTATION")).isEqualTo("IO");
        assertThat(r.created()).extracting(SubjectResolver.Created::code).containsExactly("PLC", "ESC-I", "ETC-I", "CHE", "IO");
        assertThat(r.created().get(4).name()).isEqualTo("INDUCTION ORIENTATION");
    }

    @Test
    void theBracketSaysTheoryOrPracticalNotWhichSubject() {
        SubjectResolver r = empty();
        assertThat(r.resolve("MAT (T/P)")).isEqualTo("MAT");
        assertThat(r.resolve("MAT")).isEqualTo("MAT");
        assertThat(r.resolve("mat (t)")).isEqualTo("MAT");
        assertThat(r.created()).hasSize(1);
        assertThat(r.created().get(0).name()).isEqualTo("MAT (T/P)");
    }

    @Test
    void theSameTextTwiceIsOneSubject() {
        SubjectResolver r = empty();
        assertThat(r.resolve("Engineering Drawing")).isEqualTo(r.resolve("  engineering   drawing "));
        assertThat(r.created()).hasSize(1);
    }

    @Test
    void attendanceFirstTheTimetableTextFindsTheSubject() {
        SubjectResolver r = withSubjects();
        assertThat(r.resolve("cs301")).isEqualTo("CS301");          // the code
        assertThat(r.resolve("dbms")).isEqualTo("CS301");           // the name
        assertThat(r.resolve("Operating Systems")).isEqualTo("CS302");
        assertThat(r.resolve("OS")).isEqualTo("CS302");             // initials
        assertThat(r.resolve("CHE")).isEqualTo("CH101");            // the start of the name
        assertThat(r.resolve("ENGL")).isEqualTo("EN101");
        assertThat(r.created()).isEmpty();
    }

    @Test
    void aGuessBetweenTwoSubjectsIsNeverMade() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("M1", "Mathematics I");
        m.put("MS1", "Materials Science");
        SubjectResolver r = new SubjectResolver(m);
        assertThat(r.resolve("MAT")).isEqualTo("MAT");              // both names start with MAT: a new subject, not a guess
        assertThat(r.created()).hasSize(1);
    }

    @Test
    void twoNewSubjectsWithTheSameInitialsGetDifferentCodes() {
        SubjectResolver r = empty();
        assertThat(r.resolve("Data Structures")).isEqualTo("DS");
        assertThat(r.resolve("Digital Systems")).isEqualTo("DS2");
    }

    @Test
    void whatTheStudentShouldCheckIsListed() {
        SubjectResolver r = withSubjects();
        r.resolve("CS301");     // just the code: nothing to explain
        r.resolve("CHE");       // matched by name
        r.resolve("PLC");       // new
        assertThat(r.notes()).extracting(SubjectResolver.Note::label).containsExactly("CHE", "PLC");
        assertThat(r.notes().get(0).isNew()).isFalse();
        assertThat(r.notes().get(0).code()).isEqualTo("CH101");
        assertThat(r.notes().get(1).isNew()).isTrue();
    }

    @Test
    void anEmptySubjectIsAnError() {
        assertThatThrownBy(() -> empty().resolve("  ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> empty().resolve(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void codesAreAlwaysValid() {
        SubjectResolver r = empty();
        for (String label : new String[]{"MAT (T/P)", "A very long subject name that goes on and on and on", "C++ Programming", "***", "ESC-I"}) {
            assertThat(r.resolve(label)).matches("[A-Z0-9_-]{1,20}");
        }
    }
}
