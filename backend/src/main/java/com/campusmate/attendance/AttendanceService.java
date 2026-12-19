package com.campusmate.attendance;

import com.campusmate.attendance.AttendanceDtos.AttendanceSummary;
import com.campusmate.attendance.AttendanceDtos.Overall;
import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.AttendanceDtos.WhatIfResult;
import com.campusmate.attendance.domain.AttendanceFigures;
import com.campusmate.attendance.domain.AttendanceLedger;
import com.campusmate.attendance.domain.AttendanceMath;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.user.UserService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Live attendance for the signed-in user: baseline + records, then {@link AttendanceMath} for every figure. */
@Service
@Transactional(readOnly = true)
public class AttendanceService {

    private final SubjectRepository subjects;
    private final AttendanceBaselineRepository baselines;
    private final AttendanceRecordRepository records;
    private final UserService users;
    private final CheckinService checkins;

    public AttendanceService(SubjectRepository subjects, AttendanceBaselineRepository baselines,
                             AttendanceRecordRepository records, UserService users, CheckinService checkins) {
        this.subjects = subjects;
        this.baselines = baselines;
        this.records = records;
        this.users = users;
        this.checkins = checkins;
    }

    public AttendanceSummary summary(long userId) {
        int p = users.threshold(userId);
        List<AttendanceBaseline> base = baselines.findByUserId(userId);
        List<AttendanceRecord> recs = records.findByUserId(userId);
        Map<String, AttendanceLedger.Counts> live = AttendanceLedger.liveCounts(toBaselines(base), toMarks(recs));
        Map<String, String> names = subjectNames(userId);

        List<SubjectAttendance> list = new ArrayList<>();
        int sumA = 0;
        int sumT = 0;
        for (Map.Entry<String, AttendanceLedger.Counts> e : live.entrySet()) {
            AttendanceLedger.Counts c = e.getValue();
            list.add(SubjectAttendance.of(e.getKey(), names.getOrDefault(e.getKey(), e.getKey()),
                    AttendanceMath.evaluate(c.attended(), c.total(), p)));
            sumA += c.attended();
            sumT += c.total();
        }
        list.sort(Comparator.comparing(SubjectAttendance::subjectCode));
        AttendanceFigures all = AttendanceMath.evaluate(sumA, sumT, p);
        LocalDate asOf = latest(base, recs);
        return new AttendanceSummary(asOf, checkins.pending(userId, base, recs, names).size(), p,
                new Overall(sumA, sumT, all.percent(), all.status()), list);
    }

    public SubjectAttendance subject(long userId, String code) {
        return summary(userId).subjects().stream()
                .filter(s -> s.subjectCode().equalsIgnoreCase(code))
                .findFirst()
                .orElseThrow(() -> new CampusMateException(ErrorCode.NOT_FOUND, "No attendance for subject " + code + "."));
    }

    public WhatIfResult whatIf(long userId, String code, int attendNext, int missNext) {
        SubjectAttendance before = subject(userId, code);
        AttendanceFigures after = AttendanceMath.whatIf(before.attended(), before.total(), attendNext, missNext, users.threshold(userId));
        return new WhatIfResult(before, SubjectAttendance.of(before.subjectCode(), before.subjectName(), after));
    }

    Map<String, String> subjectNames(long userId) {
        return subjects.findByUserIdOrderByCode(userId).stream()
                .collect(Collectors.toMap(Subject::getCode, Subject::getName, (a, b) -> a));
    }

    static List<AttendanceLedger.Baseline> toBaselines(List<AttendanceBaseline> base) {
        return base.stream().map(b -> new AttendanceLedger.Baseline(b.getSubjectCode(), b.getAttended(), b.getTotal(), b.getAsOf())).toList();
    }

    static List<AttendanceLedger.Mark> toMarks(List<AttendanceRecord> recs) {
        return recs.stream().map(r -> new AttendanceLedger.Mark(r.getSubjectCode(), r.getClassDate(), r.getSlotStart(), r.getStatus())).toList();
    }

    /** "Updated till": the newest of the baseline dates and the record dates (null when there is no data). */
    private static LocalDate latest(List<AttendanceBaseline> base, List<AttendanceRecord> recs) {
        return Stream.concat(base.stream().map(AttendanceBaseline::getAsOf), recs.stream().map(AttendanceRecord::getClassDate))
                .max(Comparator.naturalOrder()).orElse(null);
    }
}
