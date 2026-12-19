package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.AttendanceSummary;
import com.campusmate.attendance.AttendanceDtos.CheckinEntry;
import com.campusmate.attendance.AttendanceDtos.CheckinStatus;
import com.campusmate.attendance.AttendanceDtos.PendingCheckin;
import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.AttendanceDtos.WhatIfResult;
import com.campusmate.attendance.domain.AttendanceStatus;
import com.campusmate.chat.ChatDtos.Action;
import com.campusmate.chat.ChatDtos.Brief;
import com.campusmate.chat.ChatDtos.ChatReply;
import com.campusmate.common.CampusMateException;
import com.campusmate.deadline.DeadlineService.DeadlineDto;
import com.campusmate.exam.ExamService.ExamDto;
import com.campusmate.gpa.GpaService;
import com.campusmate.gpa.MarksService;
import com.campusmate.gpa.domain.GpaMath.TargetResult;
import com.campusmate.planner.domain.SkipPlanner.Decision;
import com.campusmate.planner.domain.SkipPlanner.PlannerResult;
import com.campusmate.timetable.TimetableService;
import com.campusmate.timetable.TimetableService.ClassItem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Mate without any AI: keyword intents, fuzzy subject names, and friendly Hinglish templates (no emojis).
 * Works with no API key and is the fallback whenever the AI fails. Every number comes from a {@link StudentTools} result.
 */
@Component
public class RuleBasedChatEngine implements ChatEngine {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    private static final Pattern NUMBER = Pattern.compile("(\\d+(?:\\.\\d+)?)");

    private final StudentTools tools;
    private final Random random;

    @org.springframework.beans.factory.annotation.Autowired
    public RuleBasedChatEngine(StudentTools tools) {
        this(tools, new Random());
    }

    RuleBasedChatEngine(StudentTools tools, Random random) {
        this.tools = tools;
        this.random = random;
    }

    @Override
    public String mode() {
        return "rules";
    }

    @Override
    public ChatReply reply(long userId, String message) {
        String m = " " + message.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9.%' ]", " ").replaceAll("\\s+", " ") + " ";
        try {
            Optional<ChatReply> marks = marksQuestion(userId, message);
            if (marks.isPresent()) {
                return marks.get();
            }
            return route(userId, m);
        } catch (CampusMateException e) {
            return reply(e.getMessage(), Mood.NEUTRAL, List.of(), List.of("how's my attendance?", "help"), List.of());
        }
    }

    /**
     * Cases the rule engine must answer even when the AI is on: confirm buttons ("ok bunking it") and the
     * "mark your past classes first" guard, because both produce actions the AI is not allowed to make.
     */
    public Optional<ChatReply> mustHandle(long userId, String message) {
        String m = " " + message.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9.%' ]", " ").replaceAll("\\s+", " ") + " ";
        if (isConfirmation(m)) {
            return Optional.of(reply(userId, message));
        }
        boolean attendanceQuestion = has(m, "bunk", "skip", "miss", "leave", "off", "attendance", "percentage", "percent",
                "safe", "go to", "should i", "status", "how am i", "plan", "what if");
        if (attendanceQuestion) {
            List<PendingCheckin> pending = tools.pendingCheckins(userId);
            if (!pending.isEmpty() && !tools.attendanceSummary(userId).subjects().isEmpty()) {
                return Optional.of(askPending(pending));
            }
        }
        return Optional.empty();
    }

    private ChatReply route(long userId, String m) {
        if (has(m, "hi", "hello", "hey", "hii", "yo", "namaste", "good morning", "good evening") && m.trim().split(" ").length <= 4) {
            return greet(userId);
        }
        if (has(m, "help", "what can you do", "commands")) {
            return help();
        }
        if (has(m, "motivate", "motivation", "demotivated", "tired", "sad", "stressed", "low", "give up")) {
            return motivate(userId);
        }
        if (isConfirmation(m)) {
            return confirm(userId, m);
        }
        if (has(m, "gpa", "cgpa", "sgpa", "grade", "grades", "pointer")) {
            return gpa(userId, m);
        }
        if (has(m, "exam", "exams", "midsem", "mid sem", "endsem", "end sem", "test", "viva", "paper")) {
            return exams(userId);
        }
        if (has(m, "deadline", "deadlines", "due", "assignment", "assignments", "submit", "submission", "pending",
                "homework", "project", "record", "work")) {
            return deadlines(userId);
        }
        if (has(m, "next class", "today's classes", "todays classes", "classes today", "schedule", "timetable", "class now")) {
            return today(userId);
        }

        AttendanceSummary summary = tools.attendanceSummary(userId);
        if (summary.subjects().isEmpty()) {
            return reply("I don't have your attendance yet. Add it from Your data (quick add takes a minute) and ask me again.",
                    Mood.NEUTRAL, List.of("attendance_summary"), List.of("help"), List.of());
        }
        // Never answer bunk questions on stale data: ask about unmarked classes first.
        List<PendingCheckin> pending = tools.pendingCheckins(userId);
        boolean attendanceQuestion = has(m, "bunk", "skip", "miss", "leave", "off", "attendance", "percentage", "percent",
                "safe", "go to", "should i", "status", "how am i", "plan", "what if");
        if (attendanceQuestion && !pending.isEmpty()) {
            return askPending(pending);
        }

        Optional<SubjectAttendance> subject = SubjectMatcher.match(m, summary.subjects());
        Matcher whatIf = Pattern.compile("what if i (miss|bunk|skip|attend|go to) (\\d+)").matcher(m);
        if (whatIf.find()) {
            return whatIf(userId, summary, subject, whatIf.group(1), Integer.parseInt(whatIf.group(2)));
        }
        if (has(m, "tomorrow") && has(m, "bunk", "skip", "go", "off", "college", "class", "classes", "miss")) {
            return dayCheck(userId, summary, tools.today().plusDays(1), "tomorrow");
        }
        if (has(m, "today") && has(m, "bunk", "skip", "off", "miss")) {
            return dayCheck(userId, summary, tools.today(), "today");
        }
        if (has(m, "days off", "day off", "full day", "trip", "go home", "holiday", "chhutti", "vacation", "leave", "plan")) {
            return daysOff(userId, summary);
        }
        if (has(m, "bunk", "skip", "miss", "can i leave")) {
            return subject.map(s -> skip(summary, s)).orElseGet(() -> skipOverview(summary));
        }
        if (subject.isPresent()) {
            return skip(summary, subject.get());
        }
        if (has(m, "attendance", "percentage", "percent", "status", "how am i", "safe", "overall")) {
            return attendance(summary);
        }
        return help();
    }

    // ---------------------------------------------------------------- intents

    private ChatReply greet(long userId) {
        Brief b = brief(userId);
        return reply(b.greeting() + " " + b.verdict(), Mood.valueOf(b.mood().toUpperCase(Locale.ROOT)),
                List.of("attendance_summary", "pending_checkins"), b.chips(), List.of());
    }

    private ChatReply help() {
        return reply("I'm Mate. Ask me things like: can I bunk DBMS, which days can I take off, what's due this week, "
                        + "when's my next exam, or what SGPA I need for an 8.5. I answer from your own data, never guesses.",
                Mood.NEUTRAL, List.of(), List.of("can I bunk tomorrow?", "what's pending?", "how's my attendance?", "plan my days off"), List.of());
    }

    private ChatReply motivate(long userId) {
        AttendanceSummary s = tools.attendanceSummary(userId);
        Optional<SubjectAttendance> weakest = weakest(s);
        String line = pick(
                "One class at a time, bhai. Showing up is half the battle, and you're still in it.",
                "Rough day? Happens to everyone. Tomorrow's attendance counts just as much as today's.",
                "You don't need to be perfect, just consistent. Small wins add up fast.");
        if (weakest.isPresent() && weakest.get().status() == AttendanceStatus.DANGER && weakest.get().reachable()) {
            SubjectAttendance w = weakest.get();
            line += " Focus on " + w.subjectName() + ": " + w.mustAttend() + " classes in a row and you're back to "
                    + s.thresholdPercent() + "%.";
            return reply(line, Mood.MOTIVATE, List.of("attendance_summary"), List.of("when's my next " + shortName(w) + " class?"), List.of());
        }
        return reply(line, Mood.MOTIVATE, List.of("attendance_summary"), List.of("how's my attendance?"), List.of());
    }

    private ChatReply attendance(AttendanceSummary s) {
        List<SubjectAttendance> danger = s.subjects().stream().filter(x -> x.status() == AttendanceStatus.DANGER).toList();
        List<SubjectAttendance> edge = s.subjects().stream().filter(x -> x.status() != AttendanceStatus.DANGER
                && x.status() != AttendanceStatus.NO_CLASSES && x.canSkip() == 0).toList();
        String overall = "Overall you're at " + pct(s.overall().percent()) + ".";
        if (danger.isEmpty() && edge.isEmpty()) {
            return reply(overall + " Every subject is above " + s.thresholdPercent() + "% with room to spare. Total scene.",
                    Mood.CHILL, List.of("attendance_summary"), List.of("plan my days off", "what's pending?"), List.of());
        }
        StringBuilder b = new StringBuilder(overall);
        if (!danger.isEmpty()) {
            b.append(" Below ").append(s.thresholdPercent()).append("%: ")
                    .append(danger.stream().map(x -> x.subjectName() + " " + pct(x.percent())
                            + (x.reachable() ? " (attend next " + x.mustAttend() + ")" : " (can't recover this sem)"))
                            .collect(Collectors.joining(", ")))
                    .append(".");
        }
        if (!edge.isEmpty()) {
            b.append(" On the edge, no bunks: ").append(edge.stream().map(SubjectAttendance::subjectName).collect(Collectors.joining(", "))).append(".");
        }
        Mood mood = danger.stream().anyMatch(x -> !x.reachable()) ? Mood.HONEST : danger.isEmpty() ? Mood.NUDGE : Mood.MOTIVATE;
        return reply(b.toString(), mood, List.of("attendance_summary"), List.of("can I bunk tomorrow?", "plan my days off"), List.of());
    }

    private ChatReply skip(AttendanceSummary s, SubjectAttendance x) {
        int rule = s.thresholdPercent();
        String name = x.subjectName();
        String p = pct(x.percent());
        String counts = x.attended() + " of " + x.total();
        Mood mood = Mood.of(x);
        String text = switch (mood) {
            case CHILL -> pick(
                    name + " is at " + p + " (" + counts + "). You can bunk " + x.canSkip() + " and still stay at " + rule
                            + "%. Total scene, but maybe save a few for exam week.",
                    "Chill, " + name + " is sitting pretty at " + p + ". " + x.canSkip() + " bunks in hand right now. Use them wisely, bhai.");
            case CAREFUL -> pick(
                    name + " is at " + p + " (" + counts + "). One bunk left. Use it only if it's really worth it.",
                    "Bas ek bunk bacha hai in " + name + " (" + p + " now). Spend it on something that matters.");
            case NUDGE -> pick(
                    name + " is at " + p + ", right on the edge of " + rule + "%. No bunks right now, bhai. Go to the next one and you'll breathe easy.",
                    "Not this time. " + name + " is at " + p + " and one more miss drops you below " + rule + "%.");
            case MOTIVATE -> pick(
                    name + " is at " + p + " (" + counts + "). Attend the next " + x.mustAttend() + " classes and you're back at "
                            + rule + "%. Tough, but doable. I'm with you.",
                    name + " needs you now: " + p + " today. " + x.mustAttend() + " classes in a row gets you back to " + rule + "%. Let's do this.");
            case HONEST -> "Straight talk: even attending every class, " + name + " can't reach " + rule + "% this sem (" + p
                    + " now). Talk to your faculty or HoD soon, there may still be a way.";
            case NEUTRAL -> name + " has no classes counted yet, so nothing to bunk or worry about.";
        };
        List<String> chips = x.canSkip() > 0
                ? List.of("I'm bunking " + shortName(x) + " today", "what if I miss 2 " + shortName(x), "plan my days off")
                : List.of("what if I attend 5 " + shortName(x), "how's my attendance?");
        return reply(text + zoneNote(s, x), mood, List.of("safe_to_skip"), chips, List.of());
    }

    /** The college's bands, when the student has them: what "clear" (85% or more) needs, and what the middle band means. */
    private static String zoneNote(AttendanceSummary s, SubjectAttendance x) {
        if (x.zone() == null || s.clearPercent() == null) {
            return "";
        }
        int rule = s.thresholdPercent();
        int clear = s.clearPercent();
        return switch (x.zone()) {
            case CLEAR -> x.canSkipClear() < x.canSkip()
                    ? " To stay clear (" + clear + "% or more) you can bunk " + x.canSkipClear() + ". Below " + clear + "% (down to " + rule + "%) you would need the HOD to condone it."
                    : "";
            case CONDONATION -> " Note: that is below " + clear + "% (and at least " + rule + "%), so you would need the HOD's condonation."
                    + (x.clearReachable() ? " Attend the next " + x.mustAttendClear() + " to be clear (" + clear + "% or more)." : "");
            case NOT_ELIGIBLE -> " That is below " + rule + "%, which means not eligible in this course.";
            case NO_CLASSES -> "";
        };
    }

    private ChatReply skipOverview(AttendanceSummary s) {
        List<SubjectAttendance> can = s.subjects().stream().filter(x -> x.canSkip() > 0).toList();
        List<SubjectAttendance> cannot = s.subjects().stream().filter(x -> x.canSkip() == 0 && x.status() != AttendanceStatus.NO_CLASSES).toList();
        if (can.isEmpty()) {
            return reply("Honestly, no bunks anywhere right now. Every subject is at or below " + s.thresholdPercent() + "%. Show up this week and I'll find you room.",
                    Mood.NUDGE, List.of("attendance_summary"), List.of("how's my attendance?"), List.of());
        }
        String text = "Right now you can bunk: " + can.stream().map(x -> x.subjectName() + " (" + x.canSkip() + ")").collect(Collectors.joining(", ")) + "."
                + (cannot.isEmpty() ? "" : " No bunks in: " + cannot.stream().map(SubjectAttendance::subjectName).collect(Collectors.joining(", ")) + ".");
        return reply(text, Mood.CAREFUL, List.of("attendance_summary"), List.of("can I bunk tomorrow?", "plan my days off"), List.of());
    }

    private ChatReply whatIf(long userId, AttendanceSummary s, Optional<SubjectAttendance> subject, String verb, int n) {
        if (subject.isEmpty()) {
            return askWhichSubject(s, "what if I miss " + n + " ");
        }
        boolean attend = verb.equals("attend") || verb.equals("go to");
        WhatIfResult r = tools.whatIf(userId, subject.get().subjectCode(), attend ? n : 0, attend ? 0 : n);
        SubjectAttendance a = r.after();
        String change = (attend ? "attend " : "miss ") + n + " more";
        String verdict = a.status() == AttendanceStatus.DANGER
                ? "that's below " + s.thresholdPercent() + "%" + (a.reachable() ? ", and you'd need " + a.mustAttend() + " in a row to recover." : ".")
                : a.canSkip() > 0 ? "still safe, with " + a.canSkip() + " bunk" + (a.canSkip() == 1 ? "" : "s") + " left." : "right at the edge, no bunks left.";
        return reply("If you " + change + " " + a.subjectName() + " classes, you'd be at " + pct(a.percent()) + " (" + a.attended() + " of "
                        + a.total() + "): " + verdict, Mood.of(a), List.of("what_if"), List.of("how's my attendance?"), List.of());
    }

    private ChatReply dayCheck(long userId, AttendanceSummary s, LocalDate day, String word) {
        PlannerResult plan = tools.daysOff(userId, day, day);
        if (plan.days().isEmpty()) {
            return reply("No classes " + word + " as per your timetable. Enjoy, bhai.", Mood.CHILL,
                    List.of("days_off"), List.of("what's pending?"), List.of());
        }
        if (plan.fullDaysOff().contains(day)) {
            String subjects = plan.days().get(0).classes().stream().map(c -> c.subjectCode()).distinct().collect(Collectors.joining(", "));
            return reply("Yes, " + word + " (" + DAY.format(day) + ") can be a full day off. " + subjects
                            + " all stay at " + s.thresholdPercent() + "% if you attend the rest. Save it for when you really need it though.",
                    Mood.CHILL, List.of("days_off"), List.of("plan my days off"), List.of());
        }
        List<String> must = plan.days().get(0).classes().stream()
                .filter(c -> c.decision() == Decision.ATTEND && c.reason().startsWith("Needed"))
                .map(c -> nameOf(s, c.subjectCode()) + " at " + c.start()).distinct().toList();
        String text = "Better go " + word + ". " + (must.isEmpty()
                ? "Skipping the whole day would eat too much of your bunk budget."
                : "You need " + String.join(", ", must) + " to stay at " + s.thresholdPercent() + "%.");
        return reply(text, Mood.NUDGE, List.of("days_off"), List.of("plan my days off", "how's my attendance?"), List.of());
    }

    private ChatReply daysOff(long userId, AttendanceSummary s) {
        LocalDate from = tools.today().plusDays(1);
        PlannerResult plan = tools.daysOff(userId, from, from.plusDays(13));
        if (plan.fullDaysOff().isEmpty()) {
            String blocker = weakest(s).map(SubjectAttendance::subjectName).orElse("your subjects");
            return reply("No full day off fits in the next 2 weeks without dropping below " + s.thresholdPercent() + "%. "
                            + blocker + " is the blocker. Attend this week and ask me again.",
                    Mood.NUDGE, List.of("days_off"), List.of("how's my attendance?"), List.of());
        }
        String days = plan.fullDaysOff().stream().map(DAY::format).collect(Collectors.joining(", "));
        return reply("In the next 2 weeks you can take " + days + " fully off and stay at " + s.thresholdPercent()
                        + "% everywhere, as long as you attend everything else. It's a plan, so double-check the portal.",
                Mood.CHILL, List.of("days_off"), List.of("can I bunk tomorrow?"), List.of());
    }

    private ChatReply today(long userId) {
        TimetableService.Today t = tools.todayClasses(userId);
        Optional<ClassItem> now = t.classes().stream().filter(c -> c.nowOrNext() == TimetableService.When.NOW).findFirst();
        Optional<ClassItem> next = t.classes().stream().filter(c -> c.nowOrNext() == TimetableService.When.NEXT).findFirst();
        long left = t.classes().stream().filter(c -> c.nowOrNext() != TimetableService.When.DONE).count();
        if (t.classes().isEmpty()) {
            return reply("No classes today as per your timetable.", Mood.CHILL, List.of("today_classes"), List.of("what's pending?"), List.of());
        }
        if (now.isEmpty() && next.isEmpty()) {
            return reply("That's it for today, all " + t.classes().size() + " classes are done. Don't forget to mark them.",
                    Mood.CHILL, List.of("today_classes"), List.of("what's pending?"), List.of());
        }
        StringBuilder b = new StringBuilder();
        now.ifPresent(c -> b.append("Right now: ").append(c.subjectName()).append(room(c)).append(" till ").append(c.end()).append(". "));
        next.ifPresent(c -> b.append("Next up: ").append(c.subjectName()).append(" at ").append(c.start()).append(room(c)).append(". "));
        b.append(left).append(" class").append(left == 1 ? "" : "es").append(" left today.");
        return reply(b.toString().trim(), Mood.NEUTRAL, List.of("today_classes"), List.of("can I bunk today?", "what's pending?"), List.of());
    }

    private ChatReply deadlines(long userId) {
        List<DeadlineDto> open = tools.deadlines(userId, 14).stream().filter(d -> !d.done()).toList();
        if (open.isEmpty()) {
            return reply("Nothing due in the next 2 weeks. Rare scene, enjoy it.", Mood.CHILL, List.of("deadlines"),
                    List.of("when's my next exam?"), List.of());
        }
        String list = open.stream().limit(4).map(d -> d.title() + " (" + due(d.daysLeft()) + ")").collect(Collectors.joining(", "));
        DeadlineDto first = open.get(0);
        String nudge = first.daysLeft() <= 2 ? " Start " + first.title() + " today, bhai." : "";
        return reply(open.size() + " thing" + (open.size() == 1 ? "" : "s") + " due soon: " + list + "." + nudge,
                first.daysLeft() <= 2 ? Mood.NUDGE : Mood.CAREFUL, List.of("deadlines"), List.of("when's my next exam?"), List.of());
    }

    private ChatReply exams(long userId) {
        List<ExamDto> list = tools.upcomingExams(userId);
        if (list.isEmpty()) {
            return reply("No exams coming up in your data. Add them from Your data so I can count down with you.",
                    Mood.NEUTRAL, List.of("upcoming_exams"), List.of("what's pending?"), List.of());
        }
        ExamDto e = list.get(0);
        String more = list.size() > 1 ? " After that: " + list.stream().skip(1).limit(3)
                .map(x -> x.name() + " on " + DAY.format(x.date())).collect(Collectors.joining(", ")) + "." : "";
        return reply("Next exam: " + e.name() + " on " + DAY.format(e.date()) + (e.start() == null ? "" : " at " + e.start())
                        + (e.room() == null ? "" : " in " + e.room()) + ", " + e.daysLeft() + " days from now." + more,
                e.daysLeft() <= 7 ? Mood.NUDGE : Mood.NEUTRAL, List.of("upcoming_exams"), List.of("what's pending?"), List.of());
    }

    // ---------------------------------------------------------------- marks needed

    /** "for an a+", "for o", "get b+": a grade the student asks about (a bare "a" counts only at the end of the sentence). */
    private static final Pattern GRADE_WORD = Pattern.compile(
            "\\b(?:for|get|score|want|reach|aim|grade|of)\\s+(?:an?\\s+)?(a\\+|b\\+|o|a|b|c|p)(?=\\s*(?:grade\\b|[?.!,]|$))");

    /**
     * Questions about exam marks ("how much do I need in DBMS for an A+", "what marks for 8.5 CGPA"). Handled before the
     * normal routing because the "+" of A+ is lost when the message is cleaned. Returns empty for everything else.
     */
    private Optional<ChatReply> marksQuestion(long userId, String message) {
        String raw = " " + message.toLowerCase(Locale.ROOT).trim() + " ";
        boolean asksMarks = raw.contains(" marks") || raw.contains(" need ") || raw.contains("how much") || raw.contains(" score ");
        if (!asksMarks) {
            return Optional.empty();
        }
        Matcher grade = GRADE_WORD.matcher(raw.trim());
        boolean gradeAsked = grade.find();
        BigDecimal target = null;
        Matcher num = NUMBER.matcher(raw);
        while (num.find()) {
            BigDecimal v = new BigDecimal(num.group(1));
            if (v.compareTo(BigDecimal.ZERO) > 0 && v.compareTo(BigDecimal.TEN) <= 0) {
                target = v;
            }
        }
        boolean planAsked = target != null && (raw.contains("cgpa") || raw.contains("sgpa") || raw.contains("target")
                || raw.contains("gpa")) && raw.contains("marks");
        if (!gradeAsked && !planAsked) {
            return Optional.empty();
        }
        if (planAsked && !gradeAsked) {
            boolean sgpa = raw.contains("sgpa");
            MarksService.MarksPlanDto p = tools.marksPlan(userId, sgpa ? null : target, sgpa ? target : null);
            return Optional.of(marksPlanReply(p, target, sgpa));
        }
        String code = findMarksSubject(userId, raw);
        if (code == null) {
            return Optional.of(reply("Which subject? Ask like: how much do I need in DBMS for an A+.", Mood.NEUTRAL,
                    List.of(), List.of("marks for 8.5 CGPA"), List.of()));
        }
        String g = grade.group(1).toUpperCase(Locale.ROOT);
        MarksService.NeededDto n = tools.marksNeeded(userId, code, g);
        return Optional.of(marksNeededReply(n));
    }

    private String findMarksSubject(long userId, String raw) {
        MarksService.MarksDto d = tools.marks(userId);
        if (d != null && d.latestSemester() != null) {
            for (MarksService.MarksSemesterDto s : d.semesters()) {
                if (s.sem() != d.latestSemester()) {
                    continue;
                }
                for (MarksService.MarkDto mk : s.subjects()) {
                    if (raw.contains(mk.code().toLowerCase(Locale.ROOT))
                            || (mk.name() != null && raw.contains(mk.name().toLowerCase(Locale.ROOT)))) {
                        return mk.code();
                    }
                }
            }
        }
        AttendanceSummary summary = tools.attendanceSummary(userId);
        if (summary == null) {
            return null;
        }
        return SubjectMatcher.match(raw.replaceAll("[^a-z0-9 ]", " "), summary.subjects()).map(SubjectAttendance::subjectCode).orElse(null);
    }

    private ChatReply marksNeededReply(MarksService.NeededDto n) {
        String who = n.subjectName() != null ? n.subjectName() : n.subjectCode();
        String internals = "your internals are " + n.cie() + "/" + n.cieMax();
        String text;
        Mood mood = Mood.NEUTRAL;
        switch (n.status()) {
            case "ALREADY_SAFE" -> text = "In " + who + " " + internals + ", so " + n.grade() + " or better is already yours.";
            case "NEEDED" -> {
                text = "For " + n.grade() + " in " + who + " you need " + n.seeNeeded() + " out of " + n.seeMax()
                        + " in the end-sem exam (" + internals + ").";
                mood = Mood.MOTIVATE;
            }
            default -> {
                String best = n.ladder().stream().filter(s -> !"NOT_REACHABLE".equals(s.status())).map(MarksService.LadderDto::grade)
                        .findFirst().orElse(null);
                text = "Straight talk: " + n.grade() + " in " + who + " is out of reach with " + internals + "."
                        + (best == null ? " Even passing is not possible with these internals." : " The best you can still get is " + best + ".");
                mood = Mood.HONEST;
            }
        }
        return reply(text + schemeNote(n.schemeConfirmed()), mood, List.of("marks_needed"), List.of("marks for 8.5 CGPA"), List.of());
    }

    private ChatReply marksPlanReply(MarksService.MarksPlanDto p, BigDecimal target, boolean sgpa) {
        String what = target + (sgpa ? " SGPA" : " CGPA");
        String text;
        Mood mood = Mood.NEUTRAL;
        switch (p.status()) {
            case "NOTHING_TO_PLAN" -> text = "I don't see any credit courses in your marks for semester " + p.semester() + ".";
            case "NOT_REACHABLE" -> {
                text = "Straight talk: " + what + " is out of reach this semester. With the best grades your SGPA tops out at "
                        + p.maxSgpa() + (p.maxCgpa() == null ? "" : " and your CGPA at " + p.maxCgpa()) + ".";
                mood = Mood.HONEST;
            }
            case "SECURED" -> text = "Passing every subject already keeps you at or above " + what + " this semester.";
            default -> {
                String subs = p.subjects().stream().filter(s -> !s.passFailOnly() && s.grade() != null && !s.finalResult())
                        .limit(7).map(s -> (s.name() != null ? s.name() : s.code()) + " " + s.grade()
                                + ("NEEDED".equals(s.status()) ? " (" + s.seeNeeded() + "/" + p.seeMax() + ")" : ""))
                        .collect(Collectors.joining(", "));
                text = "For " + what + " you need " + p.requiredSgpa() + " SGPA this semester. The cheapest way: " + subs
                        + (p.avgSeePercent() == null ? "." : ", about " + p.avgSeePercent() + "% in the exams on average.");
                mood = Mood.MOTIVATE;
            }
        }
        return reply(text + schemeNote(p.schemeConfirmed()), mood, List.of("marks_plan"), List.of("what's my CGPA?"), List.of());
    }

    private static String schemeNote(boolean confirmed) {
        return confirmed ? " This is an estimate from your grading scheme."
                : " This is an estimate: I'm using the typical 50 + 50 grading scheme until you save yours on the GPA page.";
    }

    private ChatReply gpa(long userId, String m) {
        Matcher num = NUMBER.matcher(m);
        BigDecimal target = null;
        int credits = 20;
        while (num.find()) {
            BigDecimal v = new BigDecimal(num.group(1));
            int end = num.end();
            if (m.startsWith(" credit", end) || m.startsWith("credit", end)) {
                credits = v.intValue();
            } else if (v.compareTo(BigDecimal.ZERO) > 0 && v.compareTo(BigDecimal.TEN) <= 0) {
                target = v;
            }
        }
        GpaService.GpaDto g = tools.gpa(userId);
        if (g.cgpa() == null) {
            return reply("I don't have your grades yet. Add your grade card from Your data and I'll work out your CGPA.",
                    Mood.NEUTRAL, List.of("gpa"), List.of("help"), List.of());
        }
        if (target != null) {
            TargetResult t = tools.gpaTarget(userId, target, credits);
            String text = t.reachable()
                    ? (t.requiredSgpa().signum() <= 0
                            ? "You've already locked in " + target + ". Even a bad sem keeps you there. Still, don't relax too much."
                            : "To reach " + target + " CGPA you need " + t.requiredSgpa() + " SGPA next sem (" + credits + " credits). Doable, bhai.")
                    : "Straight talk: " + target + " CGPA needs " + t.requiredSgpa() + " SGPA next sem, which is above 10. Aim for it over two sems instead.";
            return reply(text, t.reachable() ? Mood.MOTIVATE : Mood.HONEST, List.of("gpa", "gpa_target"), List.of("what's my CGPA?"), List.of());
        }
        String last = g.semesters().stream().filter(x -> x.sgpa() != null).reduce((a, b) -> b)
                .map(x -> " Last sem SGPA: " + x.sgpa() + ".").orElse("");
        return reply("Your CGPA is " + g.cgpa() + " over " + g.totalCredits() + " credits." + last,
                Mood.NEUTRAL, List.of("gpa"), List.of("what SGPA for 8.5?"), List.of());
    }

    // ---------------------------------------------------------------- check-in confirmations

    private static boolean isConfirmation(String m) {
        boolean question = m.contains(" can i ") || m.contains(" should i ") || m.contains(" what if ") || m.trim().endsWith("?");
        if (question) {
            return false;
        }
        return Pattern.compile(" (i'?m|im|i am|ok|okay|theek|chal|fine) .*(bunk|skip|miss)").matcher(m).find()
                || has(m, "bunking", "skipping", "bunked", "skipped", "missed", "i went", "attended", "i was there",
                "cancelled", "canceled", "no class happened");
    }

    private ChatReply confirm(long userId, String m) {
        AttendanceSummary s = tools.attendanceSummary(userId);
        CheckinStatus status = has(m, "went", "attended", "was there") ? CheckinStatus.WENT
                : has(m, "cancelled", "canceled", "no class") ? CheckinStatus.CANCELLED : CheckinStatus.BUNKED;
        Optional<SubjectAttendance> subject = SubjectMatcher.match(m, s.subjects());
        if (subject.isEmpty()) {
            String verb = status == CheckinStatus.WENT ? "I went to " : status == CheckinStatus.CANCELLED ? "cancelled " : "I'm bunking ";
            return askWhichSubject(s, verb);
        }
        SubjectAttendance x = subject.get();
        TimetableService.Today t = tools.todayClasses(userId);
        List<ClassItem> todays = t.classes().stream().filter(c -> c.subjectCode().equals(x.subjectCode())).toList();
        if (todays.isEmpty()) {
            return reply("You don't have " + x.subjectName() + " today as per your timetable, so there's nothing to mark. "
                            + "For another day, use the check-in card on Today.",
                    Mood.NEUTRAL, List.of("today_classes"), List.of("how's my attendance?"), List.of());
        }
        ClassItem c = todays.stream().filter(i -> i.nowOrNext() != TimetableService.When.LATER).reduce((a, b) -> b).orElse(todays.get(0));
        CheckinEntry entry = new CheckinEntry(t.date(), c.start(), x.subjectCode(), status);
        String label = "Mark " + x.subjectName() + " today (" + c.start() + ") as " + status.name().toLowerCase(Locale.ROOT);
        if (status == CheckinStatus.BUNKED) {
            WhatIfResult after = tools.whatIf(userId, x.subjectCode(), 0, 1);
            SubjectAttendance a = after.after();
            String effect = a.status() == AttendanceStatus.DANGER
                    ? "Heads up: that puts you at " + pct(a.percent()) + ", below " + s.thresholdPercent() + "%."
                    : "After this you'd be at " + pct(a.percent()) + " with " + a.canSkip() + " bunk" + (a.canSkip() == 1 ? "" : "s") + " left.";
            return reply("Theek hai. Tap below once you've actually skipped it and I'll update " + x.subjectName() + ". " + effect,
                    Mood.of(a), List.of("today_classes", "what_if"), List.of("how's my attendance?"), List.of(Action.checkin(label, entry)));
        }
        String text = status == CheckinStatus.WENT ? "Nice, that's the spirit. Tap below to count it." : "Got it. Tap below and it won't count either way.";
        return reply(text, status == CheckinStatus.WENT ? Mood.CHILL : Mood.NEUTRAL, List.of("today_classes"), List.of(),
                List.of(Action.checkin(label, entry)));
    }

    private ChatReply askPending(List<PendingCheckin> pending) {
        PendingCheckin p = pending.get(0);
        String when = p.date().equals(tools.today()) ? "today" : "on " + DAY.format(p.date());
        String more = pending.size() > 1 ? " (" + (pending.size() - 1) + " more after this.)" : "";
        List<Action> actions = new ArrayList<>();
        for (CheckinStatus st : CheckinStatus.values()) {
            String label = switch (st) { case WENT -> "Went"; case BUNKED -> "Bunked"; case CANCELLED -> "Cancelled"; };
            actions.add(Action.checkin(label, new CheckinEntry(p.date(), p.start(), p.subjectCode(), st)));
        }
        return reply("Quick one first, so my numbers are right: did you go to " + p.subjectName() + " " + when + " at " + p.start() + "?" + more,
                Mood.CAREFUL, List.of("pending_checkins"), List.of(), actions);
    }

    private ChatReply askWhichSubject(AttendanceSummary s, String prefix) {
        List<String> chips = s.subjects().stream().limit(5).map(x -> prefix + shortName(x)).toList();
        return reply("Which subject? Tap one below.", Mood.NEUTRAL, List.of("attendance_summary"), chips, List.of());
    }

    // ---------------------------------------------------------------- the brief on the Today page

    public Brief brief(long userId) {
        String name = tools.firstName(userId);
        int h = tools.hour();
        String greeting = (h < 12 ? "Morning" : h < 17 ? "Hey" : "Evening") + (name.isEmpty() ? "!" : ", " + name + "!");
        AttendanceSummary s = tools.attendanceSummary(userId);
        if (s.subjects().isEmpty()) {
            return new Brief(greeting, "Add your timetable and attendance once, and I'll take it from there.", Mood.NEUTRAL.wire(),
                    List.of("help"));
        }
        List<PendingCheckin> pending = tools.pendingCheckins(userId);
        if (!pending.isEmpty()) {
            PendingCheckin p = pending.get(0);
            return new Brief(greeting, (pending.size() == 1 ? "One class" : pending.size() + " classes") + " to mark first, starting with "
                    + p.subjectName() + " at " + p.start() + ". Tell me if you went, so your numbers stay true.", Mood.CAREFUL.wire(),
                    List.of("how's my attendance?", "what's pending?"));
        }
        List<SubjectAttendance> danger = s.subjects().stream().filter(x -> x.status() == AttendanceStatus.DANGER).toList();
        if (danger.size() == 1) {
            SubjectAttendance d = danger.get(0);
            String v = d.reachable()
                    ? "You're fine everywhere except " + d.subjectName() + ". Attend the next " + d.mustAttend() + " " + shortName(d)
                    + " classes and you're back to " + s.thresholdPercent() + "%."
                    : d.subjectName() + " can't reach " + s.thresholdPercent() + "% this sem. Talk to your faculty soon.";
            return new Brief(greeting, v, (d.reachable() ? Mood.MOTIVATE : Mood.HONEST).wire(),
                    List.of("can I bunk " + shortName(weakestSafe(s).orElse(d)) + "?", "what's pending?", "plan my days off"));
        }
        if (danger.size() > 1) {
            return new Brief(greeting, danger.size() + " subjects are below " + s.thresholdPercent() + "%: "
                    + danger.stream().map(SubjectAttendance::subjectName).collect(Collectors.joining(", ")) + ". This week, no bunks there.",
                    Mood.MOTIVATE.wire(), List.of("how's my attendance?", "what's pending?"));
        }
        boolean edge = s.subjects().stream().anyMatch(x -> x.status() != AttendanceStatus.NO_CLASSES && x.canSkip() == 0);
        return new Brief(greeting, edge ? "All subjects are at " + s.thresholdPercent() + "% or above, but a few are on the edge. Go easy on bunks."
                : "Every subject is safe right now. Total scene.", (edge ? Mood.NUDGE : Mood.CHILL).wire(),
                List.of("can I bunk tomorrow?", "what's pending?", "plan my days off"));
    }

    // ---------------------------------------------------------------- helpers

    private static Optional<SubjectAttendance> weakest(AttendanceSummary s) {
        return s.subjects().stream().filter(x -> x.percent() != null).min(Comparator.comparing(SubjectAttendance::percent));
    }

    private static Optional<SubjectAttendance> weakestSafe(AttendanceSummary s) {
        return s.subjects().stream().filter(x -> x.canSkip() > 0).min(Comparator.comparing(SubjectAttendance::percent));
    }

    private static String nameOf(AttendanceSummary s, String code) {
        return s.subjects().stream().filter(x -> x.subjectCode().equals(code)).map(SubjectAttendance::subjectName).findFirst().orElse(code);
    }

    /** "Operating Systems" -> "OS", "DBMS" -> "DBMS": what a student would type. */
    static String shortName(SubjectAttendance s) {
        String[] words = s.subjectName().trim().split("\\s+");
        if (words.length == 1) {
            return s.subjectName();
        }
        StringBuilder b = new StringBuilder();
        for (String w : words) {
            if (!w.isEmpty() && Character.isLetter(w.charAt(0))) {
                b.append(Character.toUpperCase(w.charAt(0)));
            }
        }
        return b.length() >= 2 ? b.toString() : s.subjectName();
    }

    static String pct(Double p) {
        if (p == null) {
            return "no classes yet";
        }
        return (p == Math.rint(p) ? String.valueOf(p.intValue()) : String.valueOf(p)) + "%";
    }

    private static String due(long days) {
        if (days < 0) {
            return "overdue by " + (-days) + " day" + (days == -1 ? "" : "s");
        }
        return days == 0 ? "due today" : days == 1 ? "due tomorrow" : "in " + days + " days";
    }

    private static String room(ClassItem c) {
        return c.room() == null ? "" : " in " + c.room();
    }

    private static boolean has(String m, String... words) {
        for (String w : words) {
            if (m.contains(" " + w + " ") || (w.contains(" ") && m.contains(w))) {
                return true;
            }
        }
        return false;
    }

    private String pick(String... options) {
        return options[random.nextInt(options.length)];
    }

    private ChatReply reply(String text, Mood mood, List<String> tools, List<String> suggestions, List<Action> actions) {
        return new ChatReply(text, mode(), mood.wire(), tools, suggestions, actions);
    }
}
