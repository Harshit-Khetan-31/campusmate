package com.campusmate.importer;

import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.importer.ImportService.Source;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads the made-up sample data (sample-data/*.csv, no real students) into the signed-in user's own account.
 * Dates move with the calendar so the attendance baseline is always "yesterday" and deadlines stay upcoming.
 */
@Service
public class SampleDataService {

    /** The baseline date written in sample-data/attendance-summary.csv. */
    static final LocalDate SAMPLE_AS_OF = LocalDate.of(2026, 12, 18);
    private static final Pattern ISO_DATE = Pattern.compile("\\b(\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Map<String, ImportType> FILES = Map.of(
            "subjects.csv", ImportType.SUBJECTS,
            "timetable.csv", ImportType.TIMETABLE,
            "attendance-summary.csv", ImportType.ATTENDANCE_SUMMARY,
            "deadlines.csv", ImportType.DEADLINES,
            "exams.csv", ImportType.EXAMS,
            "grades.csv", ImportType.GRADES,
            "marks.csv", ImportType.MARKS,
            "holidays.csv", ImportType.HOLIDAYS);

    private final ImportService imports;
    private final Clock clock;

    public SampleDataService(ImportService imports, Clock clock) {
        this.imports = imports;
        this.clock = clock;
    }

    @Transactional
    public Map<String, Integer> loadInto(long userId) {
        long shift = ChronoUnit.DAYS.between(SAMPLE_AS_OF, LocalDate.now(clock).minusDays(1));
        List<Source> sources = new ArrayList<>();
        FILES.forEach((file, type) -> {
            String csv = shiftDates(read(file), shift);
            sources.add(new Source(file, TableReader.readCsv(file, csv.getBytes(StandardCharsets.UTF_8)), type));
        });
        imports.clearAll(userId);
        return imports.importAll(userId, sources, false);
    }

    static String shiftDates(String csv, long days) {
        if (days == 0) {
            return csv;
        }
        Matcher m = ISO_DATE.matcher(csv);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(out, LocalDate.parse(m.group(1)).plusDays(days).toString());
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String read(String file) {
        try (InputStream in = new ClassPathResource("sample-data/" + file).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new CampusMateException(ErrorCode.INTERNAL_ERROR, "Sample data is missing from this build.");
        }
    }
}
