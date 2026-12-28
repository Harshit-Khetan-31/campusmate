package com.campusmate.gpa;

import com.campusmate.attendance.Subject;
import com.campusmate.attendance.SubjectRepository;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.gpa.domain.GpaMath;
import com.campusmate.gpa.domain.GpaMath.GpaSummary;
import com.campusmate.gpa.domain.MarksPlanner;
import com.campusmate.gpa.domain.MarksPlanner.LadderStep;
import com.campusmate.gpa.domain.MarksPlanner.NeedStatus;
import com.campusmate.gpa.domain.MarksPlanner.Needed;
import com.campusmate.gpa.domain.MarksPlanner.Plan;
import com.campusmate.gpa.domain.MarksPlanner.SubjectInput;
import com.campusmate.gpa.domain.MarksPlanner.SubjectPlan;
import com.campusmate.gpa.domain.MarksScheme;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "How many marks do I need?" Reads the student's marks and grading scheme, and hands the maths to {@link MarksPlanner}.
 * Every number here comes from Java; the answers are estimates because they depend on the grading scheme being right.
 */
@Service
@Transactional(readOnly = true)
public class MarksService {

    public record MarkDto(String code, String name, int credits, int cieObtained, int cieMax, Integer seeRaw, String grade) {
    }

    public record MarksSemesterDto(int sem, List<MarkDto> subjects) {
    }

    /** latestSemester: the newest semester that still has a subject without a final grade, else the newest one. */
    public record MarksDto(List<MarksSemesterDto> semesters, Integer latestSemester) {
    }

    public record LadderDto(String grade, String status, int seeNeeded) {
    }

    public record PlannedSubjectDto(String code, String name, int credits, int cie, int cieMax, String grade, int points,
                                    String status, int seeNeeded, boolean chosen, boolean finalResult,
                                    boolean passFailOnly, boolean cannotPass, List<LadderDto> ladder) {
    }

    public record MarksPlanDto(String status, int semester, BigDecimal requiredSgpa, BigDecimal plannedSgpa,
                               BigDecimal projectedCgpa, BigDecimal maxSgpa, BigDecimal maxCgpa, int credits, int seeMax,
                               int totalSee, BigDecimal avgSeePercent, List<PlannedSubjectDto> subjects,
                               String schemeName, boolean schemeConfirmed) {
    }

    public record NeededDto(String subjectCode, String subjectName, int semester, String grade, String status, int seeNeeded,
                            int seeMax, int cie, int cieMax, List<LadderDto> ladder, boolean schemeConfirmed) {
    }

    private final SubjectMarkRepository marks;
    private final GradingSchemeService schemes;
    private final GradingSchemeRepository schemeRows;
    private final GpaService gpa;
    private final SubjectRepository subjects;

    public MarksService(SubjectMarkRepository marks, GradingSchemeService schemes, GradingSchemeRepository schemeRows,
                        GpaService gpa, SubjectRepository subjects) {
        this.marks = marks;
        this.schemes = schemes;
        this.schemeRows = schemeRows;
        this.gpa = gpa;
        this.subjects = subjects;
    }

    public MarksDto list(long userId) {
        Map<String, String> names = names(userId);
        Map<Integer, List<MarkDto>> bySem = new TreeMap<>();
        for (SubjectMark m : marks.findByUserIdOrderBySemesterAscSubjectCodeAsc(userId)) {
            bySem.computeIfAbsent(m.getSemester(), k -> new java.util.ArrayList<>()).add(new MarkDto(m.getSubjectCode(),
                    names.get(m.getSubjectCode()), m.getCredits(), m.getCieObtained(), m.getCieMax(), m.getSeeRaw(), m.getGrade()));
        }
        List<MarksSemesterDto> out = bySem.entrySet().stream().map(e -> new MarksSemesterDto(e.getKey(), e.getValue())).toList();
        return new MarksDto(out, latestSemester(out));
    }

    /**
     * @param chosen grades the student wants for particular subjects (code -> grade); the rest is optimised
     */
    public MarksPlanDto plan(long userId, Integer semester, BigDecimal targetCgpa, BigDecimal targetSgpa, Map<String, String> chosen) {
        if ((targetCgpa == null) == (targetSgpa == null)) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Give either a target CGPA or a target SGPA, not both.");
        }
        BigDecimal target = targetCgpa != null ? targetCgpa : targetSgpa;
        if (target.signum() < 0 || target.compareTo(BigDecimal.TEN) > 0) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "The target must be between 0 and 10.");
        }
        int sem = semester != null ? semester : requireLatest(userId);
        List<SubjectMark> rows = marks.findByUserIdAndSemesterOrderBySubjectCodeAsc(userId, sem);
        if (rows.isEmpty()) {
            throw new CampusMateException(ErrorCode.NO_DATA, "No marks for semester " + sem + " yet. Add them on the Your data page.");
        }
        MarksScheme scheme = schemes.scheme(userId);
        boolean confirmed = schemeRows.findByUserId(userId).isPresent();
        Map<String, String> names = names(userId);

        List<SubjectInput> inputs = new java.util.ArrayList<>();
        int credits = 0;
        for (SubjectMark m : rows) {
            if (m.getCredits() > 0) {
                requireMatchingScheme(m, scheme);   // pass/fail courses are not graded by the scheme
            }
            inputs.add(new SubjectInput(m.getSubjectCode(), m.getCredits(), m.getCieObtained(), m.getGrade()));
            credits += m.getCredits();
        }
        GpaSummary before = gpa.summary(userId, sem);
        long required = 0;
        if (credits > 0) {
            required = targetCgpa != null
                    ? GpaMath.requiredPoints(targetCgpa, before.totalPoints(), before.totalCredits(), credits)
                    : GpaMath.pointsForSgpa(targetSgpa, credits);
        }
        Map<String, String> wanted = new HashMap<>();
        if (chosen != null) {
            chosen.forEach((k, v) -> {
                if (k != null && v != null && !v.isBlank()) {
                    wanted.put(k.trim().toUpperCase(Locale.ROOT), v);
                }
            });
        }
        Plan plan;
        try {
            plan = MarksPlanner.plan(scheme, inputs, required, wanted);
        } catch (IllegalArgumentException e) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }

        Map<String, SubjectMark> byCode = new HashMap<>();
        rows.forEach(m -> byCode.put(m.getSubjectCode(), m));
        List<PlannedSubjectDto> subs = plan.subjects().stream().map(sp -> {
            SubjectMark m = byCode.get(sp.code());
            boolean finalResult = m.getGrade() != null && !m.getGrade().isBlank();
            return new PlannedSubjectDto(sp.code(), names.get(sp.code()), sp.credits(), sp.cie(), m.getCieMax(), sp.grade(),
                    sp.points(), statusOf(sp, finalResult), sp.needed().seeRaw(), sp.fixed() && !finalResult && !sp.cannotPass() && !sp.passFailOnly(),
                    finalResult, sp.passFailOnly(), sp.cannotPass(), ladder(sp.ladder()));
        }).toList();

        BigDecimal requiredSgpa = credits == 0 ? null
                : BigDecimal.valueOf(required).divide(BigDecimal.valueOf(credits), 2, RoundingMode.CEILING);
        BigDecimal maxCgpa = credits == 0 ? null : GpaMath.average(before.totalPoints() + plan.maxPoints(), before.totalCredits() + credits);
        BigDecimal projected = credits == 0 ? null : GpaMath.average(before.totalPoints() + plan.plannedPoints(), before.totalCredits() + credits);
        return new MarksPlanDto(plan.status().name(), sem, requiredSgpa, GpaMath.average(plan.plannedPoints(), credits), projected,
                GpaMath.average(plan.maxPoints(), credits), maxCgpa, credits, scheme.seeRawMax(), plan.totalSee(),
                plan.avgSeePercent(), subs, scheme.name(), confirmed);
    }

    /** SEE marks needed in one subject for one grade, given the internal marks already scored. */
    public NeededDto needed(long userId, Integer semester, String subjectCode, String grade) {
        int sem = semester != null ? semester : requireLatest(userId);
        String wanted = subjectCode == null ? "" : subjectCode.trim().toUpperCase(Locale.ROOT);
        Map<String, String> names = names(userId);
        SubjectMark m = marks.findByUserIdAndSemesterAndSubjectCode(userId, sem, wanted).orElseGet(() -> {
            // fall back to the subject's name ("dbms") when the student did not type the code
            String code = names.entrySet().stream().filter(e -> e.getValue() != null && e.getValue().equalsIgnoreCase(subjectCode == null ? "" : subjectCode.trim()))
                    .map(Map.Entry::getKey).findFirst().orElse(null);
            return code == null ? null : marks.findByUserIdAndSemesterAndSubjectCode(userId, sem, code).orElse(null);
        });
        if (m == null) {
            throw new CampusMateException(ErrorCode.NOT_FOUND, "No marks for " + subjectCode + " in semester " + sem + ".");
        }
        if (m.getCredits() == 0) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, m.getSubjectCode()
                    + " is a pass/fail course (0 credits), so there is no grade to aim for.");
        }
        MarksScheme scheme = schemes.scheme(userId);
        requireMatchingScheme(m, scheme);
        Needed n;
        try {
            n = MarksPlanner.minSeeFor(scheme, m.getCieObtained(), grade == null ? "" : grade);
        } catch (IllegalArgumentException e) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }
        return new NeededDto(m.getSubjectCode(), names.get(m.getSubjectCode()), sem, grade.trim().toUpperCase(Locale.ROOT), n.status().name(),
                n.seeRaw(), scheme.seeRawMax(), m.getCieObtained(), m.getCieMax(), ladder(MarksPlanner.ladder(scheme, m.getCieObtained())),
                schemeRows.findByUserId(userId).isPresent());
    }

    // ------------------------------------------------------------------ helpers

    private static String statusOf(SubjectPlan sp, boolean finalResult) {
        if (sp.passFailOnly()) return "PASS_FAIL";
        if (finalResult) return "DONE";
        if (sp.cannotPass()) return "CANNOT_PASS";
        return sp.needed().status().name();
    }

    private static List<LadderDto> ladder(List<LadderStep> steps) {
        return steps.stream().map(s -> new LadderDto(s.grade(), s.needed().status().name(), s.needed().seeRaw())).toList();
    }

    private static void requireMatchingScheme(SubjectMark m, MarksScheme scheme) {
        if (m.getCieMax() != scheme.cieMax()) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, m.getSubjectCode() + ": your internal marks are out of "
                    + m.getCieMax() + " but your grading scheme has them out of " + scheme.cieMax()
                    + ". Fix the marks or the scheme.");
        }
    }

    private int requireLatest(long userId) {
        Integer latest = list(userId).latestSemester();
        if (latest == null) {
            throw new CampusMateException(ErrorCode.NO_DATA, "For exam marks I need your internal (CIE) marks of this semester. They are separate from your results; add them on the Your data page.");
        }
        return latest;
    }

    private static Integer latestSemester(List<MarksSemesterDto> sems) {
        Integer open = null;
        Integer newest = null;
        for (MarksSemesterDto s : sems) {
            newest = s.sem();
            if (s.subjects().stream().anyMatch(x -> x.credits() > 0 && (x.grade() == null || x.grade().isBlank()))) {
                open = s.sem();
            }
        }
        return open != null ? open : newest;
    }

    private Map<String, String> names(long userId) {
        Map<String, String> names = new HashMap<>();
        for (Subject s : subjects.findByUserIdOrderByCode(userId)) {
            names.put(s.getCode(), s.getName());
        }
        return names;
    }
}
