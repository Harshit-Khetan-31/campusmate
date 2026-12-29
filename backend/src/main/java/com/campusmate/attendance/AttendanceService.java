package com.campusmate.attendance;

import com.campusmate.attendance.AttendanceDtos.AttendanceSummary;
import com.campusmate.attendance.AttendanceDtos.CoursePart;
import com.campusmate.attendance.AttendanceDtos.IntegratedCourse;
import com.campusmate.attendance.AttendanceDtos.Overall;
import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.AttendanceDtos.WhatIfResult;
import com.campusmate.attendance.domain.AttendanceFigures;
import com.campusmate.attendance.domain.AttendanceLedger;
import com.campusmate.attendance.domain.AttendanceMath;
import com.campusmate.attendance.domain.AttendanceStatus;
import com.campusmate.attendance.domain.AttendanceZone;
import com.campusmate.attendance.domain.ClassCalendar;
import com.campusmate.attendance.domain.TotalsUpdate;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.timetable.TimetableSlotRepository;
import com.campusmate.user.UserService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
    private final TimetableSlotRepository slots;
    private final Clock clock;
    private final CalendarService calendars;

    public AttendanceService(SubjectRepository subjects, AttendanceBaselineRepository baselines,
                             AttendanceRecordRepository records, UserService users, CheckinService checkins,
                             TimetableSlotRepository slots, Clock clock, CalendarService calendars) {
        this.slots = slots;
        this.subjects = subjects;
        this.baselines = baselines;
        this.records = records;
        this.users = users;
        this.checkins = checkins;
        this.clock = clock;
        this.calendars = calendars;
    }

    public AttendanceSummary summary(long userId) {
        int p = users.threshold(userId);
        Integer clear = users.clearPercent(userId);
        List<AttendanceBaseline> base = baselines.findByUserId(userId);
        List<AttendanceRecord> recs = records.findByUserId(userId);
        Map<String, Subject> meta = subjectMeta(userId);
        ClassCalendar calendar = calendars.of(userId, List.copyOf(meta.values()));
        Map<String, AttendanceLedger.Counts> live = AttendanceLedger.liveCounts(toBaselines(base), calendar.weigh(toMarks(recs)));
        Map<String, String> names = subjectNames(userId);
        Map<String, List<String>> partsOf = partsOf(meta);

        List<SubjectAttendance> list = new ArrayList<>();
        int sumA = 0;
        int sumT = 0;
        for (Map.Entry<String, AttendanceLedger.Counts> e : live.entrySet()) {
            AttendanceLedger.Counts c = e.getValue();
            list.add(dto(e.getKey(), names.getOrDefault(e.getKey(), e.getKey()), AttendanceMath.evaluate(c.attended(), c.total(), p),
                    p, clear, meta.get(e.getKey()), partsOf));
            sumA += c.attended();
            sumT += c.total();
        }
        list.sort(Comparator.comparing(SubjectAttendance::subjectCode));
        AttendanceFigures all = AttendanceMath.evaluate(sumA, sumT, p);
        LocalDate asOf = latest(base, recs);
        return new AttendanceSummary(asOf, checkins.pending(calendar, base, recs, names).size(), p, clear,
                new Overall(sumA, sumT, all.percent(), all.status()), list, integrated(list, names));
    }

    /** All figures for one subject, plus the college bands when the student has them. */
    private static SubjectAttendance dto(String code, String name, AttendanceFigures f, int floor, Integer clear, Subject meta,
                                         Map<String, List<String>> partsOf) {
        String course = meta == null ? null : meta.getComponentOf() != null ? meta.getComponentOf()
                : partsOf.containsKey(code) ? code : null;
        String part = meta == null ? null : meta.getPart();
        if (clear == null) {
            return new SubjectAttendance(code, name, f.attended(), f.total(), f.percent(), f.status(), f.canSkip(), f.mustAttend(),
                    f.reachable(), null, null, null, true, course, part);
        }
        AttendanceMath.Recovery back = AttendanceMath.mustAttend(f.attended(), f.total(), clear);
        return new SubjectAttendance(code, name, f.attended(), f.total(), f.percent(), f.status(), f.canSkip(), f.mustAttend(),
                f.reachable(), AttendanceMath.zone(f.attended(), f.total(), floor, clear),
                AttendanceMath.canSkip(f.attended(), f.total(), clear), back.classes(), back.reachable(), course, part);
    }

    /** Courses made of several parts (theory + lab): the weakest part decides. */
    private static List<IntegratedCourse> integrated(List<SubjectAttendance> subjects, Map<String, String> names) {
        Map<String, List<SubjectAttendance>> byCourse = new LinkedHashMap<>();
        for (SubjectAttendance s : subjects) {
            if (s.courseCode() != null && s.part() != null) {
                byCourse.computeIfAbsent(s.courseCode(), k -> new ArrayList<>()).add(s);
            }
        }
        List<IntegratedCourse> out = new ArrayList<>();
        byCourse.forEach((course, parts) -> {
            if (parts.size() < 2) {
                return;
            }
            AttendanceStatus worst = parts.stream().map(SubjectAttendance::status).filter(x -> x != AttendanceStatus.NO_CLASSES)
                    .max(Comparator.naturalOrder()).orElse(AttendanceStatus.NO_CLASSES);
            boolean zones = parts.stream().allMatch(x -> x.zone() != null);
            AttendanceZone zone = zones ? AttendanceZone.worst(parts.stream().map(SubjectAttendance::zone).toList()) : null;
            SubjectAttendance weakest = parts.stream().filter(x -> x.percent() != null)
                    .min(Comparator.comparing(SubjectAttendance::percent)).orElse(parts.get(0));
            out.add(new IntegratedCourse(course, names.getOrDefault(course, course), worst, zone, weakest.subjectCode(),
                    parts.stream().map(x -> new CoursePart(x.subjectCode(), x.subjectName(), x.part(), x.percent(), x.status(), x.zone())).toList()));
        });
        return List.copyOf(out);
    }

    /**
     * Every subject of the student with where it already appears: attendance (so the quick-add form only asks for the
     * ones that still need it) and the timetable. Subjects from a timetable photo show up here before any attendance.
     */
    public List<AttendanceDtos.SubjectInfo> subjectList(long userId) {
        java.util.Set<String> withAttendance = new java.util.HashSet<>();
        baselines.findByUserId(userId).forEach(b -> withAttendance.add(b.getSubjectCode()));
        records.findByUserId(userId).forEach(r -> withAttendance.add(r.getSubjectCode()));
        java.util.Set<String> inTimetable = new java.util.HashSet<>();
        slots.findByUserIdOrderByWeekdayAscStartTimeAsc(userId).forEach(x -> inTimetable.add(x.getSubjectCode()));
        return subjects.findByUserIdOrderByCode(userId).stream()
                .map(x -> new AttendanceDtos.SubjectInfo(x.getCode(), x.getName(), x.getCredits(), x.getPart(), x.getComponentOf(),
                        withAttendance.contains(x.getCode()), inTimetable.contains(x.getCode())))
                .toList();
    }

    /** Timetable photos give short names; the student can fix a name (and credits) here. */
    @Transactional
    public List<AttendanceDtos.SubjectInfo> renameSubject(long userId, String code, String name, Integer credits) {
        Subject s = subjects.findByUserIdAndCode(userId, code.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new CampusMateException(ErrorCode.NOT_FOUND, "No subject " + code + "."));
        s.update(name.trim(), credits == null ? s.getCredits() : credits, s.getFaculty());
        return subjectList(userId);
    }

    /**
     * Links a subject as the theory or lab part of another subject (or unlinks it). Both stay separate attendance
     * figures, as the college counts each part on its own; the link only lets the app show the course as one.
     */
    @Transactional
    public AttendanceSummary setComponent(long userId, String code, String componentOf, String part) {
        Subject s = subjects.findByUserIdAndCode(userId, code.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new CampusMateException(ErrorCode.NOT_FOUND, "No subject " + code + "."));
        String oldParent = s.getComponentOf();
        if (componentOf == null || componentOf.isBlank()) {
            s.setComponent(null, null);
        } else {
            String parentCode = componentOf.trim().toUpperCase(Locale.ROOT);
            if (parentCode.equals(s.getCode())) {
                throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "A subject cannot be a part of itself.");
            }
            Subject parent = subjects.findByUserIdAndCode(userId, parentCode)
                    .orElseThrow(() -> new CampusMateException(ErrorCode.NOT_FOUND, "No subject " + componentOf + " to link to."));
            if (parent.getComponentOf() != null) {
                throw new CampusMateException(ErrorCode.VALIDATION_FAILED, parent.getCode() + " is already a part of "
                        + parent.getComponentOf() + ". Link to the main subject instead.");
            }
            if (!subjects.findByUserIdAndComponentOf(userId, s.getCode()).isEmpty()) {
                throw new CampusMateException(ErrorCode.VALIDATION_FAILED, s.getCode() + " already has parts of its own, so it cannot be a part of another subject.");
            }
            String mine = part == null || part.isBlank() ? "LAB" : part;
            s.setComponent(parent.getCode(), mine);
            if (parent.getPart() == null) {
                parent.setComponent(null, "LAB".equals(mine) ? "THEORY" : "LAB");
            }
        }
        // a main subject with no parts left is a plain subject again
        if (oldParent != null && !oldParent.equals(s.getComponentOf())) {
            subjects.flush();
            if (subjects.findByUserIdAndComponentOf(userId, oldParent).isEmpty()) {
                subjects.findByUserIdAndCode(userId, oldParent).ifPresent(o -> o.setComponent(null, null));
            }
        }
        return summary(userId);
    }

    public SubjectAttendance subject(long userId, String code) {
        return summary(userId).subjects().stream()
                .filter(s -> s.subjectCode().equalsIgnoreCase(code))
                .findFirst()
                .orElseThrow(() -> new CampusMateException(ErrorCode.NOT_FOUND, "No attendance for subject " + code + "."));
    }

    // ---------------------------------------------------------------- totals told by the student

    /** Old and new figures for the student to check. Saves nothing. */
    @Transactional(readOnly = true)
    public AttendanceDtos.TotalsPreview previewTotals(long userId, String code, TotalsUpdate update, LocalDate upTo) {
        String subject = existing(userId, code);
        AttendanceLedger.Counts live = live(userId, subject);
        AttendanceLedger.Counts now = live == null ? new AttendanceLedger.Counts(0, 0) : live;
        AttendanceLedger.Counts target = update.applyTo(now);
        SubjectAttendance before = live == null ? null : subject(userId, subject);
        if (!TotalsUpdate.possible(target)) {
            return new AttendanceDtos.TotalsPreview(before, target.attended(), target.total(), null, false);
        }
        int p = users.threshold(userId);
        Map<String, Subject> meta = subjectMeta(userId);
        SubjectAttendance after = dto(subject, meta.containsKey(subject) ? meta.get(subject).getName() : subject,
                AttendanceMath.evaluate(target.attended(), target.total(), p), p, users.clearPercent(userId), meta.get(subject), partsOf(meta));
        LocalDate today = LocalDate.now(clock);
        AttendanceLedger.Baseline next = TotalsUpdate.baseline(subject, stored(userId, subject), now, target, update.adjust(), notLater(upTo, today));
        AttendanceLedger.Counts board = AttendanceLedger.liveCounts(List.of(next), marks(userId).stream().filter(m -> m.subjectCode().equals(subject)).toList()).get(subject);
        return new AttendanceDtos.TotalsPreview(before, target.attended(), target.total(), after, next.asOf().equals(today),
                new AttendanceDtos.Figures(board.attended(), board.total()));
    }

    /** Saves new totals after the student confirmed them. Marks are kept, so {@link #undoTotals} can bring everything back. */
    @Transactional
    public AttendanceDtos.TotalsResult setTotals(long userId, AttendanceDtos.TotalsRequest r) {
        String code = existing(userId, r.subjectCode());
        AttendanceLedger.Counts target = new AttendanceLedger.Counts(r.attended(), r.total());
        if (!TotalsUpdate.possible(target)) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Attended (" + r.attended() + ") cannot be more than total (" + r.total() + ").");
        }
        AttendanceLedger.Counts live = live(userId, code);
        if (r.was() != null && !same(live, r.was())) {
            throw changedMeanwhile();
        }
        AttendanceLedger.Baseline old = stored(userId, code);
        AttendanceLedger.Baseline next = TotalsUpdate.baseline(code, old, live == null ? new AttendanceLedger.Counts(0, 0) : live, target,
                r.adjust(), notLater(r.asOf(), LocalDate.now(clock)));
        store(userId, next);
        AttendanceLedger.Counts saved = live(userId, code);
        return new AttendanceDtos.TotalsResult(summary(userId), old == null ? null : new AttendanceDtos.StoredTotals(old.attended(), old.total(), old.asOf()),
                new AttendanceDtos.Figures(saved.attended(), saved.total()));
    }

    @Transactional
    public AttendanceSummary undoTotals(long userId, AttendanceDtos.UndoTotalsRequest r) {
        String code = existing(userId, r.subjectCode());
        if (!same(live(userId, code), r.saved())) {
            throw changedMeanwhile();
        }
        AttendanceDtos.StoredTotals p = r.previous();
        if (p == null) {
            baselines.findByUserIdAndSubjectCode(userId, code).ifPresent(baselines::delete);
            baselines.flush();
        } else if (p.attended() > p.total() || p.asOf().isAfter(LocalDate.now(clock))) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Those earlier totals are not possible.");
        } else {
            store(userId, new AttendanceLedger.Baseline(code, p.attended(), p.total(), p.asOf()));
        }
        return summary(userId);
    }

    /** Totals cannot hold classes that have not happened yet. */
    private static LocalDate notLater(LocalDate asked, LocalDate today) {
        return asked == null || asked.isAfter(today) ? today : asked;
    }

    private void store(long userId, AttendanceLedger.Baseline b) {
        baselines.findByUserIdAndSubjectCode(userId, b.subjectCode()).ifPresentOrElse(
                x -> x.update(b.attended(), b.total(), b.asOf()),
                () -> baselines.save(new AttendanceBaseline(userId, b.subjectCode(), b.attended(), b.total(), b.asOf())));
        baselines.flush();
    }

    AttendanceLedger.Baseline stored(long userId, String code) {
        return toBaselines(baselines.findByUserIdAndSubjectCode(userId, code).stream().toList()).stream().findFirst().orElse(null);
    }

    /** Current figures, or null when this subject has no attendance yet. */
    AttendanceLedger.Counts live(long userId, String code) {
        return AttendanceLedger.liveCounts(toBaselines(baselines.findByUserId(userId)), marks(userId)).get(code);
    }

    /** The student's marks, each with what its class counts as. */
    List<AttendanceLedger.Mark> marks(long userId) {
        return calendars.of(userId).weigh(toMarks(records.findByUserId(userId)));
    }

    private static boolean same(AttendanceLedger.Counts live, AttendanceDtos.Figures f) {
        return live != null && live.attended() == f.attended() && live.total() == f.total();
    }

    private static CampusMateException changedMeanwhile() {
        return new CampusMateException(ErrorCode.VALIDATION_FAILED, "This subject changed in the meantime, so nothing was saved. Check it on the Attendance page.");
    }

    /** The code as stored, only if the student has this subject. */
    String existing(long userId, String code) {
        String c = code.trim().toUpperCase(Locale.ROOT);
        if (subjects.findByUserIdAndCode(userId, c).isEmpty() && baselines.findByUserIdAndSubjectCode(userId, c).isEmpty()) {
            throw new CampusMateException(ErrorCode.NOT_FOUND, "No subject " + c + ".");
        }
        return c;
    }

    public WhatIfResult whatIf(long userId, String code, int attendNext, int missNext) {
        SubjectAttendance before = subject(userId, code);
        int p = users.threshold(userId);
        AttendanceFigures after = AttendanceMath.whatIf(before.attended(), before.total(), attendNext, missNext, p);
        Map<String, Subject> meta = subjectMeta(userId);
        return new WhatIfResult(before, dto(before.subjectCode(), before.subjectName(), after, p, users.clearPercent(userId),
                meta.get(before.subjectCode()), partsOf(meta)));
    }

    private Map<String, Subject> subjectMeta(long userId) {
        Map<String, Subject> meta = new LinkedHashMap<>();
        subjects.findByUserIdOrderByCode(userId).forEach(x -> meta.put(x.getCode(), x));
        return meta;
    }

    /** Main subject code -> codes of its parts. */
    private static Map<String, List<String>> partsOf(Map<String, Subject> meta) {
        Map<String, List<String>> parts = new LinkedHashMap<>();
        meta.values().stream().filter(x -> x.getComponentOf() != null)
                .forEach(x -> parts.computeIfAbsent(x.getComponentOf(), k -> new ArrayList<>()).add(x.getCode()));
        return parts;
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
