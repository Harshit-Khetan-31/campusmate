package com.campusmate.gpa;

import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.gpa.domain.GpaMath;
import com.campusmate.gpa.domain.GpaMath.DegreePlan;
import com.campusmate.gpa.domain.GpaMath.GpaSummary;
import com.campusmate.gpa.domain.GpaMath.SemesterGpa;
import com.campusmate.gpa.domain.GpaMath.TargetResult;
import com.campusmate.gpa.domain.GradeScale;
import com.campusmate.user.User;
import com.campusmate.user.UserService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class GpaService {

    /** A graded course that counts in SGPA/CGPA. */
    public record SubjectGradeDto(String code, int credits, String grade, int points) {
    }

    /** A 0-credit course (PP/NP, or an audit course): shown on the card, never counted. */
    public record NonCreditDto(String code, String grade) {
    }

    /** sgpa and cgpaAfter are null for a semester that has only 0-credit courses. */
    public record SemesterDto(int sem, BigDecimal sgpa, int credits, BigDecimal cgpaAfter,
                              List<SubjectGradeDto> subjects, List<NonCreditDto> nonCredit) {
    }

    public record BestDto(int sem, BigDecimal sgpa) {
    }

    public record SettingsDto(int totalSemesters, Integer plannedCredits, int lastSemester) {
    }

    public record GpaDto(List<SemesterDto> semesters, BigDecimal cgpa, int totalCredits, BestDto best,
                         BigDecimal latestChange, SettingsDto settings) {
    }

    public record FutureDto(int sem, int credits, BigDecimal requiredSgpa, BigDecimal projectedCgpa) {
    }

    public record NextSemDto(int sem, int credits, BigDecimal requiredSgpa, boolean reachable) {
    }

    public record DegreeDto(String status, BigDecimal targetCgpa, BigDecimal currentCgpa, BigDecimal requiredSgpa,
                            BigDecimal maxCgpa, BigDecimal minPassCgpa, int remainingCredits, int plannedCredits,
                            int totalSemesters, List<FutureDto> semesters, NextSemDto nextSem) {
    }

    private static final int DEFAULT_CREDITS = 20;

    private final GradeRepository grades;
    private final UserService users;

    public GpaService(GradeRepository grades, UserService users) {
        this.grades = grades;
        this.users = users;
    }

    public GpaDto gpa(long userId) {
        List<Grade> rows = grades.findByUserIdOrderBySemesterAscSubjectCodeAsc(userId);
        GpaSummary s = summarize(rows);
        Map<Integer, SemesterGpa> bySem = s.semesters().stream().collect(Collectors.toMap(SemesterGpa::semester, x -> x));
        Map<Integer, List<Grade>> perSem = new TreeMap<>();
        rows.forEach(g -> perSem.computeIfAbsent(g.getSemester(), k -> new ArrayList<>()).add(g));

        List<SemesterDto> out = new ArrayList<>();
        perSem.forEach((sem, list) -> {
            SemesterGpa x = bySem.get(sem);
            List<SubjectGradeDto> counted = list.stream().filter(g -> g.getCredits() > 0)
                    .map(g -> new SubjectGradeDto(g.getSubjectCode(), g.getCredits(), g.getGrade(), GradeScale.TEN_POINT.pointsFor(g.getGrade())))
                    .toList();
            List<NonCreditDto> non = list.stream().filter(g -> g.getCredits() == 0)
                    .map(g -> new NonCreditDto(g.getSubjectCode(), g.getGrade())).toList();
            out.add(new SemesterDto(sem, x == null ? null : x.sgpa(), x == null ? 0 : x.credits(),
                    x == null ? null : x.cgpaAfter(), counted, non));
        });

        List<SemesterDto> scored = out.stream().filter(x -> x.sgpa() != null).toList();
        BestDto best = scored.stream().max(Comparator.comparing(SemesterDto::sgpa))
                .map(x -> new BestDto(x.sem(), x.sgpa())).orElse(null);
        BigDecimal change = scored.size() < 2 ? null
                : scored.get(scored.size() - 1).sgpa().subtract(scored.get(scored.size() - 2).sgpa());
        return new GpaDto(List.copyOf(out), s.cgpa(), s.totalCredits(), best, change, settings(userId, rows));
    }

    public TargetResult target(long userId, BigDecimal targetCgpa, int nextSemCredits) {
        GpaSummary s = summarize(grades.findByUserIdOrderBySemesterAscSubjectCodeAsc(userId));
        try {
            return GpaMath.targetFromPoints(targetCgpa, BigDecimal.valueOf(s.totalPoints()), s.totalCredits(),
                    nextSemCredits, GradeScale.TEN_POINT);
        } catch (IllegalArgumentException e) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }
    }

    /** The rest of the degree: what average SGPA is needed, what is still possible, and the CGPA path. */
    public DegreeDto degreePlan(long userId, BigDecimal targetCgpa) {
        List<Grade> rows = grades.findByUserIdOrderBySemesterAscSubjectCodeAsc(userId);
        GpaSummary s = summarize(rows);
        SettingsDto st = settings(userId, rows);
        int remainingSems = st.totalSemesters() - st.lastSemester();
        if (remainingSems <= 0) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "You have grades up to semester " + st.lastSemester()
                    + " and your degree has " + st.totalSemesters() + " semesters, so there is nothing left to plan. "
                    + "Change 'total semesters' if that is not right.");
        }
        int credits = plannedCredits(st, s);
        List<Integer> future = java.util.Collections.nCopies(remainingSems, credits);
        try {
            DegreePlan p = GpaMath.targetPlan(targetCgpa, s.totalPoints(), s.totalCredits(), st.lastSemester() + 1, future, GradeScale.TEN_POINT);
            TargetResult next = GpaMath.targetFromPoints(targetCgpa, BigDecimal.valueOf(s.totalPoints()), s.totalCredits(), credits, GradeScale.TEN_POINT);
            return new DegreeDto(p.status().name(), targetCgpa, s.cgpa(), p.requiredSgpa(), p.maxCgpa(), p.minPassCgpa(),
                    p.remainingCredits(), credits, st.totalSemesters(),
                    p.semesters().stream().map(x -> new FutureDto(x.semester(), x.credits(), x.requiredSgpa(), x.projectedCgpa())).toList(),
                    new NextSemDto(st.lastSemester() + 1, credits, next.requiredSgpa(), next.reachable()));
        } catch (IllegalArgumentException e) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }
    }

    @Transactional
    public SettingsDto saveSettings(long userId, int totalSemesters, Integer plannedCredits) {
        if (totalSemesters < 1 || totalSemesters > 12) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Total semesters must be between 1 and 12.");
        }
        if (plannedCredits != null && (plannedCredits < 1 || plannedCredits > 60)) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Credits per semester must be between 1 and 60.");
        }
        users.get(userId).setPlanning(totalSemesters, plannedCredits);
        return settings(userId, grades.findByUserIdOrderBySemesterAscSubjectCodeAsc(userId));
    }

    // ------------------------------------------------------------------ helpers

    private SettingsDto settings(long userId, List<Grade> rows) {
        User u = users.get(userId);
        int last = rows.stream().mapToInt(Grade::getSemester).max().orElse(0);
        return new SettingsDto(u.getTotalSemesters(), u.getPlannedCredits(), last);
    }

    /** The student's own number if set, otherwise the average of the semesters so far, otherwise 20. */
    private static int plannedCredits(SettingsDto st, GpaSummary s) {
        if (st.plannedCredits() != null) {
            return st.plannedCredits();
        }
        if (s.semesters().isEmpty()) {
            return DEFAULT_CREDITS;
        }
        return BigDecimal.valueOf(s.totalCredits()).divide(BigDecimal.valueOf(s.semesters().size()), 0, RoundingMode.HALF_UP).intValue();
    }

    /** Summary of every grade row of this user, or of the rows that are not in the given semester. */
    GpaSummary summary(long userId, Integer exceptSemester) {
        List<Grade> rows = grades.findByUserIdOrderBySemesterAscSubjectCodeAsc(userId);
        if (exceptSemester != null) {
            rows = rows.stream().filter(g -> g.getSemester() != exceptSemester).toList();
        }
        return summarize(rows);
    }

    private static GpaSummary summarize(List<Grade> rows) {
        List<GpaMath.GradeEntry> entries = rows.stream()
                .map(g -> new GpaMath.GradeEntry(g.getSemester(), g.getSubjectCode(), g.getCredits(), g.getGrade()))
                .toList();
        return GpaMath.summarize(entries, GradeScale.TEN_POINT);
    }
}
