package com.campusmate.gpa;

import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.gpa.domain.MarksScheme;
import com.campusmate.gpa.domain.MarksScheme.Band;
import com.campusmate.gpa.domain.MarksScheme.SeeRounding;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The student's own grading scheme. Until they save one, the typical 50 + 50 scheme is used and flagged as "not yet
 * confirmed", so nothing here writes on a read. Marks-needed answers are only as right as this scheme, so it can be
 * checked against the student's past results ({@link #check}).
 */
@Service
@Transactional(readOnly = true)
public class GradingSchemeService {

    public record BandDto(String grade, int minTotal, int points) {
    }

    /** custom = the student saved their own scheme; false = the typical one, shown only as a starting point. */
    public record SchemeDto(String name, int cieMax, int seeRawMax, int seeScaledMax, int minCie, int minSeeRaw, int minTotal,
                            String rounding, List<BandDto> bands, boolean custom) {
    }

    public record Mismatch(int semester, String subjectCode, int cie, int seeRaw, String recorded, String computed, String reason) {
    }

    /** checked = past rows that have both exam marks and a grade; matched = those where the scheme gives the same grade. */
    public record CheckDto(int checked, int matched, int skipped, List<Mismatch> mismatches, boolean custom) {
    }

    private final GradingSchemeRepository schemes;
    private final SubjectMarkRepository marks;

    public GradingSchemeService(GradingSchemeRepository schemes, SubjectMarkRepository marks) {
        this.schemes = schemes;
        this.marks = marks;
    }

    public MarksScheme scheme(long userId) {
        return schemes.findByUserId(userId).map(GradingScheme::toDomain).orElseGet(MarksScheme::typical);
    }

    public SchemeDto get(long userId) {
        var saved = schemes.findByUserId(userId);
        return toDto(saved.map(GradingScheme::toDomain).orElseGet(MarksScheme::typical), saved.isPresent());
    }

    @Transactional
    public SchemeDto save(long userId, SchemeDto in) {
        MarksScheme s = fromDto(in);
        List<String> problems = s.problems();
        if (!problems.isEmpty()) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, String.join(" ", problems));
        }
        schemes.findByUserId(userId).ifPresentOrElse(x -> x.apply(s), () -> schemes.save(new GradingScheme(userId, s)));
        return toDto(s, true);
    }

    /** Forget the saved scheme and go back to the typical one. */
    @Transactional
    public SchemeDto reset(long userId) {
        schemes.deleteByUserId(userId);
        return toDto(MarksScheme.typical(), false);
    }

    /** Replays every past subject that has CIE, exam marks and a grade through the scheme. */
    public CheckDto check(long userId) {
        boolean custom = schemes.findByUserId(userId).isPresent();
        MarksScheme s = scheme(userId);
        int checked = 0;
        int skipped = 0;
        List<Mismatch> bad = new ArrayList<>();
        for (SubjectMark m : marks.findByUserIdOrderBySemesterAscSubjectCodeAsc(userId)) {
            if (m.getSeeRaw() == null || m.getGrade() == null || m.getCredits() == 0) {
                skipped++;
                continue;
            }
            checked++;
            String recorded = m.getGrade().toUpperCase(Locale.ROOT);
            if (m.getCieMax() != s.cieMax()) {
                bad.add(new Mismatch(m.getSemester(), m.getSubjectCode(), m.getCieObtained(), m.getSeeRaw(), recorded, null,
                        "CIE is out of " + m.getCieMax() + " in your marks but your scheme says " + s.cieMax() + "."));
                continue;
            }
            if (m.getSeeRaw() > s.seeRawMax() || m.getCieObtained() > s.cieMax()) {
                bad.add(new Mismatch(m.getSemester(), m.getSubjectCode(), m.getCieObtained(), m.getSeeRaw(), recorded, null,
                        "These marks are above the maximum in your scheme."));
                continue;
            }
            String computed = s.gradeFor(m.getCieObtained(), m.getSeeRaw());
            if (!computed.equals(recorded)) {
                bad.add(new Mismatch(m.getSemester(), m.getSubjectCode(), m.getCieObtained(), m.getSeeRaw(), recorded, computed,
                        "Your grade card says " + recorded + " but this scheme gives " + computed + "."));
            }
        }
        return new CheckDto(checked, checked - bad.size(), skipped, List.copyOf(bad), custom);
    }

    // ------------------------------------------------------------------ mapping

    static SchemeDto toDto(MarksScheme s, boolean custom) {
        return new SchemeDto(s.name(), s.cieMax(), s.seeRawMax(), s.seeScaledMax(), s.minCie(), s.minSeeRaw(), s.minTotal(),
                s.rounding().name(), s.bands().stream().map(b -> new BandDto(b.grade(), b.minTotal(), b.points())).toList(), custom);
    }

    private static MarksScheme fromDto(SchemeDto d) {
        SeeRounding r;
        try {
            r = SeeRounding.valueOf(String.valueOf(d.rounding()).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Rounding must be NONE, UP, HALF_UP or DOWN.");
        }
        String name = d.name() == null || d.name().isBlank() ? "My grading scheme" : d.name().trim();
        if (name.length() > 80) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "The scheme name is too long (80 characters at most).");
        }
        List<Band> bands = d.bands() == null ? List.of() : d.bands().stream()
                .map(b -> new Band(b.grade() == null ? "" : b.grade().trim().toUpperCase(Locale.ROOT), b.minTotal(), b.points())).toList();
        return new MarksScheme(name, d.cieMax(), d.seeRawMax(), d.seeScaledMax(), d.minCie(), d.minSeeRaw(), d.minTotal(), r, bands);
    }
}
