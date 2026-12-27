package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.AttendanceSummary;
import com.campusmate.attendance.AttendanceDtos.CheckinEntry;
import com.campusmate.attendance.AttendanceDtos.CheckinStatus;
import com.campusmate.attendance.AttendanceDtos.PendingCheckin;
import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.domain.AttendanceStatus;
import com.campusmate.chat.ChatDtos.Action;
import com.campusmate.chat.ChatDtos.Brief;
import com.campusmate.chat.ChatDtos.ChatReply;
import com.campusmate.chat.ChatDtos.Turn;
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
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.time.format.DateTimeFormatter;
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
 * Mate's basic mode, without any AI: keyword intents, forgiving spelling and friendly Hinglish sentences (no emojis).
 * Used when there is no API key or the AI fails. Every number comes from a {@link StudentTools} result, the length fits the
 * question, and what it does not understand it says so.
 */
@Component
public class RuleBasedChatEngine implements ChatEngine {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    private static final Pattern NUMBER = Pattern.compile("(\\d+(?:\\.\\d+)?)");
    private static final Pattern WHAT_IF = Pattern.compile(
            " (?:what if|if|agar) .*?(miss|bunk|skip|chhod|chod|attend|go to)\\D{0,12}(\\d+)| (?:what if|if|agar) .*?(\\d+)\\D{0,20}(miss|bunk|skip|chhod|chod|attend)");
    private static final String[] BUNK = {"bunk", "bunks", "skip", "miss", "leave", "chhod", "chod", "chhodu", "chodu", "maar", "maaru"};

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
    public ChatReply reply(long userId, String message, List<Turn> history) {
        try {
            Optional<ChatReply> marks = marksQuestion(userId, message);
            return marks.isPresent() ? marks.get() : route(userId, message, Words.normalise(message), history);
        } catch (CampusMateException e) {
            return reply(e.getMessage(), Mood.NEUTRAL, List.of());
        }
    }

    private ChatReply route(long userId, String original, String m, List<Turn> history) {
        if (isConfirmation(m)) {
            return confirm(userId, m);
        }
        if (has(m, "gpa", "cgpa", "sgpa", "grade", "grades", "pointer")) {
            return gpa(userId, m);
        }
        if (has(m, "exam", "exams", "midsem", "mid sem", "endsem", "end sem", "test", "tests", "viva", "paper")) {
            return exams(userId);
        }
        if (has(m, "deadline", "deadlines", "due", "assignment", "assignments", "submit", "submission", "pending", "homework", "project", "records", "lab record")) {
            return deadlines(userId, has(m, "today", "aaj") ? 0 : has(m, "week", "hafte") ? 7 : 14);
        }
        if (has(m, "holiday", "holidays")) {
            return holidays(userId);
        }
        Optional<LocalDate> day = day(m);
        boolean bunk = has(m, BUNK);
        boolean dayOff = has(m, "off", "days off", "day off", "trip", "ghar", "go home", "chhutti", "chhuttiyan", "vacation", "plan");
        boolean attendance = has(m, "attendance", "percentage", "percent", "status", "safe", "overall", "risk", "scene", "kitna", "kitni", "short", "shortage", "detained", "detention",
                "lowest", "worst", "weak", "weakest", "kharab", "least");
        dayOff |= day.isPresent() && has(m, "chutti", "leave", "zaruri", "jana", "jaana", "jau", "jaun", "aana", "aau", "aaun");
        if (day.isPresent() && !bunk && has(m, "baje", "what time")) {
            return day.get().equals(tools.today()) ? today(userId) : classesOn(userId, day.get());
        }
        if (!bunk && !dayOff && !attendance && has(m, "class", "classes", "lecture", "lectures", "schedule", "timetable")) {
            return day.isPresent() && !day.get().equals(tools.today()) ? classesOn(userId, day.get()) : today(userId);
        }

        AttendanceSummary summary = tools.attendanceSummary(userId);
        Optional<SubjectAttendance> subject = SubjectMatcher.match(m, summary.subjects());
        boolean followUp = m.trim().split(" ").length <= 5 && (has(m, "aur", "and", "uska", "usme", "isme", "iska", "what about") || bunk || attendance);
        if (!bunk && !dayOff && !attendance && subject.isEmpty()) {
            if (m.trim().matches("[b-df-hj-np-tv-z]{2,5}") && !summary.subjects().isEmpty() && !Words.KNOWN.contains(m.trim())) { // just "dst"
                return notFound(m.trim().toUpperCase(Locale.ROOT), summary);
            }
            return smallTalk(m);
        }
        if (summary.subjects().isEmpty()) {
            return reply("Teri attendance abhi mere paas nahi hai. Your data page pe add kar de, phir bata dunga.", Mood.NEUTRAL, List.of("attendance_summary"));
        }
        if (subject.isEmpty()) {
            Optional<String> unknown = unknownSubject(original, m);
            if (unknown.isPresent()) {
                return notFound(unknown.get(), summary);
            }
        }
        Matcher w = WHAT_IF.matcher(m);
        if (w.find()) {
            String verb = w.group(1) != null ? w.group(1) : w.group(4);
            String n = w.group(2) != null ? w.group(2) : w.group(3);
            return whatIf(userId, summary, subject, verb, n.length() > 3 ? 200 : Math.min(200, Integer.parseInt(n)));
        }
        if (day.isPresent() && subject.isEmpty() && (bunk || dayOff)) {
            return dayCheck(userId, summary, day.get());
        }
        if (dayOff && subject.isEmpty()) {
            return daysOff(userId, summary);
        }
        if (subject.isEmpty() && followUp && !has(m, "overall", "sab", "all", "total", "kaunsa", "konsa", "kis", "kahan", "which", "scene", "meri", "my")) {
            subject = lastSubject(history, summary);
        }
        if (subject.isPresent()) {
            return bunk ? skip(summary, subject.get()) : percent(summary, subject.get());
        }
        return bunk ? skipOverview(summary) : attendance(summary);
    }

    // ---------------------------------------------------------------- just talking

    private ChatReply notFound(String word, AttendanceSummary s) {
        return reply(word + "? Ye subject tere data mein nahi mila. Full naam kya hai? Tere paas "
                + s.subjects().stream().map(RuleBasedChatEngine::shortName).collect(Collectors.joining(", ")) + " hain.", Mood.NEUTRAL, List.of());
    }

    private ChatReply smallTalk(String m) {
        if (has(m, "lol", "lmao", "haha", "hahaha", "hehe", "xd")) {
            return reply(pick("Haha, sahi hai.", "Hasi toh aa gayi, ab bata kya chal raha hai?"), Mood.CHILL, List.of());
        }
        if (has(m, "joke", "jokes", "bore", "bored", "boring")) {
            return reply(pick("Teacher: kal kyun nahi aaye? Student: sir, aapne hi toh bola tha, kal se dhyan dena.",
                    "Attendance bhi ajeeb hai yaar. Jab hoti hai tab padhai nahi, jab padhai hoti hai tab attendance nahi."), Mood.CHILL, List.of());
        }
        if (has(m, "love you", "luv u", "best", "great", "awesome", "mast", "op")) {
            return reply(pick("Arre bas bas, sharma jaunga.", "Tu bhi mast hai yaar."), Mood.CHILL, List.of());
        }
        if (has(m, "useless", "bekar", "bakwas", "stupid", "pagal", "bad bot")) {
            return reply(pick("Sorry yaar, kya galat hua bata de?", "Theek hai, sunn liya. Phir se pooch, dhyan se bataunga."), Mood.NEUTRAL, List.of());
        }
        if (has(m, "aur bata", "aur suna", "aur bol")) {
            return reply(pick("Bas yaar, sab same. Tu suna.", "Mera toh wahi roz ka. Tera din kaisa gaya?"), Mood.CHILL, List.of());
        }
        if (has(m, "help", "what can you do", "kya kar sakte", "kya kar sakta")) {
            return reply("Attendance, bunk, timetable, deadlines, exams aur CGPA, tere data se jo poochna hai pooch le. Jaise: kal bunk kar sakte hain?",
                    Mood.NEUTRAL, List.of());
        }
        if (has(m, "motivate", "motivation", "demotivated", "tired", "thak", "sad", "stressed", "stress", "low", "give up", "tension", "dukhi", "udaas", "lonely")) {
            return reply(pick("Arre yaar, hota hai kabhi kabhi. Thoda break le, paani pi, phir ek chhoti cheez se start kar.",
                    "Samajh sakta hoon yaar. Aaj bas ek kaam khatam kar, baaki kal dekhenge.",
                    "Tough day hai na? Koi baat nahi, sab ek saath theek nahi karna. Ek step kaafi hai."), Mood.MOTIVATE, List.of());
        }
        if (has(m, "thanks", "thank you", "thank", "thx", "shukriya", "dhanyavaad", "ty")) {
            return reply(pick("Arre koi na yaar.", "Mention not, bhai.", "Kabhi bhi."), Mood.CHILL, List.of());
        }
        if (has(m, "bye", "good night", "gn", "chalta hu", "chalo bye", "see you")) {
            return reply(pick("Chal, milte hain.", "Bye yaar, dhyan rakhna."), Mood.CHILL, List.of());
        }
        if (has(m, "who are you", "tu kaun", "kaun hai tu", "who made you", "kisne banaya", "your name", "tera naam", "are you ai", "bot")) {
            return reply("Main Mate hoon, tera college wala dost. Tere data se attendance, deadlines, exams aur CGPA ka hisaab rakhta hoon.", Mood.NEUTRAL, List.of());
        }
        if (has(m, "whats up", "what's up", "wassup", "whatsup", "sup", "how are you", "kaise ho", "kaisa hai", "kaise hai", "kya haal", "kya chal", "kya kar", "how r u", "kya scene")) {
            return reply(pick("Bas badhiya bhai, tu bata? College kaisa chal raha hai?", "Sab mast yaar. Tera kya scene hai?", "Badhiya, tu suna."), Mood.CHILL, List.of());
        }
        if (has(m, "hi", "hii", "hiii", "hello", "helo", "hlo", "hey", "heyy", "yo", "namaste", "good morning", "good evening", "good afternoon", "oye", "bhai", "bro")
                && m.trim().split(" ").length <= 4) {
            return reply(pick("Hey! Kya haal hai?", "Haan bol yaar, kya scene hai?", "Hey, bata kya chal raha hai?"), Mood.CHILL, List.of());
        }
        if (has(m, "ok", "okay", "acha", "achha", "accha", "theek hai", "hmm", "cool", "nice", "haan", "sahi hai") && m.trim().split(" ").length <= 3) {
            return reply(pick("Haan, aur bata.", "Sahi hai. Kuch aur?"), Mood.CHILL, List.of());
        }
        return reply("Ye mujhe nahi pata yaar. Attendance, timetable, deadlines, exams ya CGPA ka kuch ho toh pooch.", Mood.NEUTRAL, List.of());
    }

    /**
     * "whats my attendance in DST": a word where a subject name belongs, but none of the student's subjects.
     * Better to ask than to answer for the wrong subject.
     */
    private static Optional<String> unknownSubject(String original, String m) {
        String[] t = m.trim().split(" ");
        for (int i = 0; i < t.length; i++) {
            if (t[i].length() < 2 || Words.KNOWN.contains(t[i]) || !t[i].matches("[a-z][a-z0-9]*") || t[i].matches("hii+|heyy+")) {
                continue;
            }
            boolean before = i > 0 && List.of("in", "for", "of", "bunk", "skip", "miss", "attend", "aur").contains(t[i - 1]);
            boolean after = i + 1 < t.length && List.of("me", "mein", "ka", "ki", "ke", "attendance", "class", "classes", "lecture", "bunk", "kitna", "kitni").contains(t[i + 1]);
            boolean capitals = t[i].length() <= 6 && original.contains(t[i].toUpperCase(Locale.ROOT)) && !original.equals(original.toUpperCase(Locale.ROOT));
            if (before || after || capitals) {
                return Optional.of(t[i].length() <= 5 ? t[i].toUpperCase(Locale.ROOT) : t[i].substring(0, 1).toUpperCase(Locale.ROOT) + t[i].substring(1));
            }
        }
        return Optional.empty();
    }

    private static Optional<SubjectAttendance> lastSubject(List<Turn> history, AttendanceSummary s) {
        for (int i = history.size() - 1; i >= 0; i--) {
            if (history.get(i).fromStudent()) {
                Optional<SubjectAttendance> x = SubjectMatcher.match(Words.normalise(history.get(i).text()), s.subjects());
                if (x.isPresent()) {
                    return x;
                }
            }
        }
        return Optional.empty();
    }

    /** today, tomorrow, the day after, or the next such weekday. "kal" is read as tomorrow: past days are not planned. */
    private Optional<LocalDate> day(String m) {
        LocalDate today = tools.today();
        if (has(m, "parso", "day after tomorrow")) {
            return Optional.of(today.plusDays(2));
        }
        if (has(m, "tomorrow", "kal", "tmrw", "tmr")) {
            return Optional.of(today.plusDays(1));
        }
        if (has(m, "today", "today's", "aaj", "now", "abhi", "next class")) {
            return Optional.of(today);
        }
        for (DayOfWeek d : DayOfWeek.values()) {
            if (has(m, d.name().toLowerCase(Locale.ROOT), d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).toLowerCase(Locale.ROOT))) {
                return Optional.of(today.with(TemporalAdjusters.next(d)));
            }
        }
        return Optional.empty();
    }

    private String dayWord(LocalDate d) {
        LocalDate today = tools.today();
        return d.equals(today) ? "aaj" : d.equals(today.plusDays(1)) ? "kal" : DAY.format(d) + " ko";
    }

    // ---------------------------------------------------------------- attendance

    private ChatReply attendance(AttendanceSummary s) {
        int rule = s.thresholdPercent();
        List<SubjectAttendance> danger = s.subjects().stream().filter(x -> x.status() == AttendanceStatus.DANGER).toList();
        List<SubjectAttendance> edge = s.subjects().stream().filter(x -> x.status() != AttendanceStatus.DANGER
                && x.status() != AttendanceStatus.NO_CLASSES && x.canSkip() == 0).toList();
        String overall = "Overall " + pct(s.overall().percent()) + " hai.";
        if (danger.isEmpty() && edge.isEmpty()) {
            return reply(overall + " Har subject " + rule + "% ke upar hai, tension mat le.", Mood.CHILL, List.of("attendance_summary"), "kal bunk kar sakte hain?");
        }
        StringBuilder b = new StringBuilder(overall);
        if (!danger.isEmpty()) {
            b.append(" ").append(rule).append("% ke neeche: ").append(danger.stream().map(x -> shortName(x) + " " + pct(x.percent())
                    + (x.reachable() ? " (next " + x.mustAttend() + " attend kar)" : " (is sem recover nahi hoga)")).collect(Collectors.joining(", "))).append(".");
        }
        if (!edge.isEmpty()) {
            b.append(" Edge pe: ").append(edge.stream().map(RuleBasedChatEngine::shortName).collect(Collectors.joining(", "))).append(".");
        }
        Mood mood = danger.stream().anyMatch(x -> !x.reachable()) ? Mood.HONEST : danger.isEmpty() ? Mood.NUDGE : Mood.MOTIVATE;
        return reply(b.toString(), mood, List.of("attendance_summary"), "kahan bunk ki jagah hai?");
    }

    /** "os ka kya scene hai": the percentage, and only the one thing that matters about it. */
    private ChatReply percent(AttendanceSummary s, SubjectAttendance x) {
        int rule = s.thresholdPercent();
        Mood mood = Mood.of(x);
        String at = x.subjectName() + " " + pct(x.percent()) + " pe hai";
        String text = switch (mood) {
            case CHILL -> at + ", " + x.canSkip() + " bunks bache hain.";
            case CAREFUL -> at + ", bas 1 bunk bacha hai.";
            case NUDGE -> at + ", bilkul edge pe. Abhi koi bunk nahi.";
            case MOTIVATE -> at + ", thoda tight hai. Next " + x.mustAttend() + " classes attend kar le, " + rule + "% pe aa jayega.";
            case HONEST -> hopeless(x, rule);
            case NEUTRAL -> x.subjectName() + " mein abhi koi class count nahi hui.";
        };
        return reply(text + zoneNote(s, x), mood, List.of("safe_to_skip"));
    }

    /** "can i bunk dbms": yes or no first. */
    private ChatReply skip(AttendanceSummary s, SubjectAttendance x) {
        int rule = s.thresholdPercent();
        Mood mood = Mood.of(x);
        String name = x.subjectName(), p = pct(x.percent());
        String text = switch (mood) {
            case CHILL -> "Haan, " + name + " mein " + x.canSkip() + " bunks bache hain. Abhi " + p + " pe hai.";
            case CAREFUL -> "Haan, par bas 1 bunk bacha hai. " + name + " " + p + " pe hai.";
            case NUDGE -> "Nahi yaar, " + name + " " + p + " pe hai. Ek bhi miss hui toh " + rule + "% ke neeche.";
            case MOTIVATE -> "Nahi yaar, " + name + " " + p + " pe hai. Pehle next " + x.mustAttend() + " classes attend kar, tab " + rule + "% hoga.";
            case HONEST -> hopeless(x, rule);
            case NEUTRAL -> name + " mein abhi koi class count nahi hui.";
        };
        return reply(text + zoneNote(s, x), mood, List.of("safe_to_skip"));
    }

    private static String hopeless(SubjectAttendance x, int rule) {
        return "Sach bolun? " + x.subjectName() + " " + pct(x.percent()) + " pe hai, saari classes attend karke bhi " + rule
                + "% nahi hoga. Faculty ya HOD se jaldi baat kar.";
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
                    ? " Par " + clear + "% ke upar rehna hai toh sirf " + x.canSkipClear() + ", uske neeche HOD ka condonation lagega." : "";
            case CONDONATION -> " Dhyan de: " + clear + "% se kam hai (" + rule + "% se upar), toh HOD ka condonation lagega."
                    + (x.clearReachable() ? " " + clear + "% ke liye next " + x.mustAttendClear() + " attend karni hain." : "");
            case NOT_ELIGIBLE -> " " + rule + "% ke neeche matlab is course mein eligible nahi.";
            case NO_CLASSES -> "";
        };
    }

    private ChatReply skipOverview(AttendanceSummary s) {
        List<SubjectAttendance> can = s.subjects().stream().filter(x -> x.canSkip() > 0).toList();
        if (can.isEmpty()) {
            return reply("Abhi kahin bunk ki jagah nahi hai yaar. Is week saari classes attend kar.", Mood.NUDGE, List.of("attendance_summary"));
        }
        List<SubjectAttendance> cannot = s.subjects().stream().filter(x -> x.canSkip() == 0 && x.status() != AttendanceStatus.NO_CLASSES).toList();
        String text = "Bunk bache hain: " + can.stream().map(x -> shortName(x) + " " + x.canSkip()).collect(Collectors.joining(", ")) + "."
                + (cannot.isEmpty() ? "" : " " + cannot.stream().map(RuleBasedChatEngine::shortName).collect(Collectors.joining(", ")) + " mat chhodna.");
        return reply(text, Mood.CAREFUL, List.of("attendance_summary"), "kal bunk kar sakte hain?");
    }

    private ChatReply whatIf(long userId, AttendanceSummary s, Optional<SubjectAttendance> subject, String verb, int n) {
        boolean attend = verb.equals("attend") || verb.equals("go to");
        if (subject.isEmpty()) {
            return askWhichSubject(s, "agar " + n + (attend ? " attend karu " : " miss karu "));
        }
        SubjectAttendance a = tools.whatIf(userId, subject.get().subjectCode(), attend ? n : 0, attend ? 0 : n).after();
        String verdict = a.status() == AttendanceStatus.DANGER ? s.thresholdPercent() + "% ke neeche."
                : a.canSkip() > 0 ? "phir bhi safe, " + a.canSkip() + " bunk bachenge." : "bilkul edge pe, phir koi bunk nahi.";
        return reply(n + (attend ? " aur attend ki toh " : " aur miss ki toh ") + a.subjectName() + " " + pct(a.percent()) + " ho jayega, " + verdict,
                Mood.of(a), List.of("what_if"));
    }

    // ---------------------------------------------------------------- days

    private ChatReply dayCheck(long userId, AttendanceSummary s, LocalDate day) {
        PlannerResult plan = tools.daysOff(userId, day, day);
        String when = dayWord(day);
        if (plan.days().isEmpty()) {
            return reply(up(when) + " toh koi class hi nahi hai.", Mood.CHILL, List.of("days_off"));
        }
        if (plan.fullDaysOff().contains(day)) {
            return reply("Haan, " + when + " poora din off le sakte ho. Sab subjects " + plan.requiredPercent() + "% ke upar rahenge.", Mood.CHILL, List.of("days_off"));
        }
        List<String> must = plan.days().get(0).classes().stream()
                .filter(c -> c.decision() == Decision.ATTEND && c.reason().startsWith("Needed"))
                .map(c -> nameOf(s, c.subjectCode()) + " (" + c.start() + ")").distinct().toList();
        return reply(must.isEmpty() ? "Poora din mat chhod yaar, bunk budget khatam ho jayega."
                : up(when) + " " + String.join(", ", must) + " mat chhodna, baaki dekh le.", Mood.NUDGE, List.of("days_off"));
    }

    private ChatReply daysOff(long userId, AttendanceSummary s) {
        LocalDate from = tools.today().plusDays(1);
        PlannerResult plan = tools.daysOff(userId, from, from.plusDays(13));
        if (plan.fullDaysOff().isEmpty()) {
            return reply("Agle 2 weeks mein poora din off lene ki jagah nahi hai"
                            + weakest(s).map(x -> ", " + x.subjectName() + " sabse tight hai").orElse("") + ".", Mood.NUDGE, List.of("days_off"));
        }
        return reply("Agle 2 weeks mein ye din poore off le sakte ho: " + plan.fullDaysOff().stream().map(DAY::format).collect(Collectors.joining(", "))
                + ". Bas baaki classes attend karna.", Mood.CHILL, List.of("days_off"));
    }

    private ChatReply holidays(long userId) {
        List<StudentTools.HolidayDay> list = tools.holidays(userId);
        return reply(list.isEmpty() ? "Tere data mein aage koi holiday nahi hai."
                : (list.size() == 1 ? "Next holiday: " : "Aage ke holidays: ") + list.stream().limit(4).map(h -> h.name() + " (" + DAY.format(h.date()) + ")").collect(Collectors.joining(", ")) + ".",
                Mood.NEUTRAL, List.of("holidays"));
    }

    private ChatReply classesOn(long userId, LocalDate date) {
        StudentTools.DayClasses d = tools.timetableDay(userId, date);
        String when = dayWord(date);
        String text = d.holiday() != null ? up(when) + " chhutti hai, " + d.holiday() + "."
                : d.classes().isEmpty() ? up(when) + " koi class nahi hai."
                : up(when) + ": " + d.classes().stream().map(c -> c.start() + " " + c.subjectName()).collect(Collectors.joining(", ")) + ".";
        return reply(text, Mood.NEUTRAL, List.of("timetable_day"));
    }

    private ChatReply today(long userId) {
        List<ClassItem> classes = tools.todayClasses(userId).classes();
        if (classes.isEmpty()) {
            return reply("Aaj koi class nahi hai.", Mood.CHILL, List.of("today_classes"));
        }
        Optional<ClassItem> now = classes.stream().filter(c -> c.nowOrNext() == TimetableService.When.NOW).findFirst();
        Optional<ClassItem> next = classes.stream().filter(c -> c.nowOrNext() == TimetableService.When.NEXT).findFirst();
        if (now.isEmpty() && next.isEmpty()) {
            return reply("Aaj ki saari classes khatam.", Mood.CHILL, List.of("today_classes"));
        }
        String text = now.map(c -> "Abhi " + c.subjectName() + " chal rahi hai" + room(c) + ", " + c.end() + " tak. ").orElse("")
                + next.map(c -> "Next " + c.subjectName() + " hai, " + c.start() + " baje" + room(c) + ".").orElse("");
        return reply(text.trim(), Mood.NEUTRAL, List.of("today_classes"));
    }

    private ChatReply deadlines(long userId, int days) {
        List<DeadlineDto> open = tools.deadlines(userId, days).stream().filter(d -> !d.done()).toList();
        if (open.isEmpty()) {
            return reply((days == 0 ? "Aaj" : days == 7 ? "Is week" : "Agle 2 weeks mein") + " kuch due nahi hai.", Mood.CHILL, List.of("deadlines"), "next exam kab hai?");
        }
        DeadlineDto first = open.get(0);
        return reply(open.stream().limit(4).map(d -> d.title() + " (" + due(d.daysLeft()) + ")").collect(Collectors.joining(", "))
                        + (open.size() > 4 ? " aur " + (open.size() - 4) + " aur" : "") + ".",
                first.daysLeft() <= 2 ? Mood.NUDGE : Mood.CAREFUL, List.of("deadlines"), "next exam kab hai?");
    }

    private ChatReply exams(long userId) {
        List<ExamDto> list = tools.upcomingExams(userId);
        if (list.isEmpty()) {
            return reply("Tere data mein koi exam nahi hai. Your data page pe add kar de.", Mood.NEUTRAL, List.of("upcoming_exams"));
        }
        ExamDto e = list.get(0);
        return reply(e.name() + " " + DAY.format(e.date()) + " ko hai" + (e.start() == null ? "" : ", " + e.start() + " baje")
                        + (e.room() == null ? "" : ", " + e.room()) + ". " + (e.daysLeft() == 0 ? "Aaj hi hai!" : e.daysLeft() == 1 ? "Kal hi hai." : e.daysLeft() + " din bache hain."),
                e.daysLeft() <= 7 ? Mood.NUDGE : Mood.NEUTRAL, List.of("upcoming_exams"), "is week kya due hai?");
    }

    // ---------------------------------------------------------------- marks and grades

    /** "for an a+", "for o", "get b+": a grade the student asks about (a bare "a" counts only at the end of the sentence). */
    private static final Pattern GRADE_WORD = Pattern.compile(
            "\\b(?:for|get|score|want|reach|aim|grade|of|mein|me)\\s+(?:an?\\s+)?(a\\+|b\\+|o|a|b|c|p)(?=\\s*(?:grade\\b|ke\\b|[?.!,]|$))");

    /**
     * Questions about exam marks ("how much do I need in DBMS for an A+", "what marks for 8.5 CGPA"). Handled before the
     * normal routing because the "+" of A+ is lost when the message is cleaned. Returns empty for everything else.
     */
    private Optional<ChatReply> marksQuestion(long userId, String message) {
        String raw = " " + message.toLowerCase(Locale.ROOT).trim() + " ";
        boolean asksMarks = raw.contains(" marks") || raw.contains(" need ") || raw.contains("how much") || raw.contains(" score ") || raw.contains("chahiye");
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
            return Optional.of(reply("Kis subject mein? Aise pooch: DBMS mein A+ ke liye kitne marks chahiye?", Mood.NEUTRAL, List.of()));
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
        String internals = "internals " + n.cie() + "/" + n.cieMax();
        String text;
        Mood mood = Mood.NEUTRAL;
        switch (n.status()) {
            case "ALREADY_SAFE" -> text = who + " mein " + n.grade() + " already pakad liya hai (" + internals + ").";
            case "NEEDED" -> {
                text = who + " mein " + n.grade() + " ke liye end-sem mein " + n.seeNeeded() + " out of " + n.seeMax() + " chahiye (" + internals + ").";
                mood = Mood.MOTIVATE;
            }
            default -> {
                String best = n.ladder().stream().filter(s -> !"NOT_REACHABLE".equals(s.status())).map(MarksService.LadderDto::grade).findFirst().orElse(null);
                text = "Sach bolun? " + who + " mein " + n.grade() + " ab possible nahi hai (" + internals + ")."
                        + (best == null ? " Pass hona bhi mushkil hai, faculty se baat kar." : " Best " + best + " aa sakta hai.");
                mood = Mood.HONEST;
            }
        }
        return reply(text + schemeNote(n.schemeConfirmed()), mood, List.of("marks_needed"));
    }

    private ChatReply marksPlanReply(MarksService.MarksPlanDto p, BigDecimal target, boolean sgpa) {
        String what = target + (sgpa ? " SGPA" : " CGPA");
        String text;
        Mood mood = Mood.NEUTRAL;
        switch (p.status()) {
            case "NOTHING_TO_PLAN" -> text = "Semester " + p.semester() + " mein koi credit wala course nahi dikh raha.";
            case "NOT_REACHABLE" -> {
                text = "Sach bolun? Is sem " + what + " possible nahi hai. Max SGPA " + p.maxSgpa() + (p.maxCgpa() == null ? "" : ", max CGPA " + p.maxCgpa()) + ".";
                mood = Mood.HONEST;
            }
            case "SECURED" -> text = "Bas sab pass kar le, " + what + " already safe hai.";
            default -> {
                text = what + " ke liye is sem " + p.requiredSgpa() + " SGPA chahiye. Sabse aasan raasta: " + p.subjects().stream()
                        .filter(s -> !s.passFailOnly() && s.grade() != null && !s.finalResult()).limit(7)
                        .map(s -> (s.name() != null ? s.name() : s.code()) + " " + s.grade() + ("NEEDED".equals(s.status()) ? " (" + s.seeNeeded() + "/" + p.seeMax() + ")" : ""))
                        .collect(Collectors.joining(", ")) + ".";
                mood = Mood.MOTIVATE;
            }
        }
        return reply(text + schemeNote(p.schemeConfirmed()), mood, List.of("marks_plan"));
    }

    private static String schemeNote(boolean confirmed) {
        return confirmed ? " Ye estimate hai." : " Ye estimate hai, typical 50 + 50 scheme se. Apna scheme GPA page pe daal de.";
    }

    private ChatReply gpa(long userId, String m) {
        Matcher num = NUMBER.matcher(m);
        BigDecimal target = null;
        int credits = 20;
        while (num.find()) {
            BigDecimal v = new BigDecimal(num.group(1));
            if (m.startsWith(" credit", num.end()) || m.startsWith("credit", num.end())) {
                credits = v.min(BigDecimal.valueOf(60)).max(BigDecimal.ONE).intValue();
            } else if (v.signum() > 0 && v.compareTo(BigDecimal.TEN) <= 0) {
                target = v;
            }
        }
        GpaService.GpaDto g = tools.gpa(userId);
        if (g.cgpa() == null) {
            return reply("Tere grades abhi mere paas nahi hain. Your data page pe grade card daal de.", Mood.NEUTRAL, List.of("gpa"));
        }
        if (target != null) {
            TargetResult t = tools.gpaTarget(userId, target, credits);
            String text = !t.reachable() ? "Sach bolun? Ek sem mein " + target + " nahi hoga, " + t.requiredSgpa() + " SGPA chahiye. Do sem ka plan bana."
                    : t.requiredSgpa().signum() <= 0 ? target + " toh already safe hai."
                    : target + " ke liye next sem " + t.requiredSgpa() + " SGPA chahiye (" + credits + " credits maan ke).";
            return reply(text, t.reachable() ? Mood.MOTIVATE : Mood.HONEST, List.of("gpa", "gpa_target"));
        }
        if (has(m, "sgpa", "last")) {
            Optional<ChatReply> last = g.semesters().stream().filter(x -> x.sgpa() != null).reduce((a, b) -> b)
                    .map(x -> reply("Sem " + x.sem() + " ka SGPA " + x.sgpa() + " tha.", Mood.NEUTRAL, List.of("gpa")));
            if (last.isPresent()) {
                return last.get();
            }
        }
        return reply("Tera CGPA " + g.cgpa() + " hai.", Mood.NEUTRAL, List.of("gpa"), "8.5 ke liye kitna SGPA chahiye?");
    }

    // ---------------------------------------------------------------- check-in confirmations

    /** A prepared button for today's class; action is null when that subject has no class today. after = the result of a bunk. */
    record Offer(Action action, SubjectAttendance after) {
    }

    /** Used by both engines. Saves nothing: the class is marked only when the student taps the button. */
    Offer offer(long userId, String subjectCode, CheckinStatus status) {
        TimetableService.Today t = tools.todayClasses(userId);
        List<ClassItem> todays = t.classes().stream().filter(c -> c.subjectCode().equalsIgnoreCase(subjectCode)).toList();
        if (todays.isEmpty()) {
            return new Offer(null, null);
        }
        ClassItem c = todays.stream().filter(i -> i.nowOrNext() != TimetableService.When.LATER).reduce((a, b) -> b).orElse(todays.get(0));
        String done = switch (status) { case WENT -> "went"; case BUNKED -> "bunked"; case CANCELLED -> "cancelled"; };
        Action button = Action.checkin("Mark " + c.subjectName() + " (" + c.start() + ") as " + done, new CheckinEntry(t.date(), c.start(), c.subjectCode(), status));
        return new Offer(button, status == CheckinStatus.BUNKED ? tools.whatIf(userId, c.subjectCode(), 0, 1).after() : null);
    }

    private static boolean isConfirmation(String m) {
        if (has(m, "can i", "should i", "what if", "agar", "kya", "sakta", "sakte", "sakti", "kitna", "kitni", "kitne", "how many", "did i")) {
            return false;
        }
        return Pattern.compile(" (i'?m|im|i am|ok|okay|theek|chal|fine) .*(bunk|skip|miss)").matcher(m).find()
                || has(m, "bunking", "skipping", "bunked", "skipped", "missed", "i went", "attended", "i was there",
                "cancelled", "canceled", "no class happened", "bunk kar diya", "bunk maar diya", "bunk kiya", "bunk ki", "bunk kar raha", "bunk kar rahi", "bunk maar raha", "bunk maar rahi", "attend kar li", "attend ki", "attend kiya", "cancel ho gayi", "cancel ho gaya");
    }

    private ChatReply confirm(long userId, String m) {
        AttendanceSummary s = tools.attendanceSummary(userId);
        CheckinStatus status = has(m, "went", "attended", "was there", "attend kar li", "attend ki", "attend kiya") ? CheckinStatus.WENT
                : has(m, "cancelled", "canceled", "cancel", "no class") ? CheckinStatus.CANCELLED : CheckinStatus.BUNKED;
        Optional<SubjectAttendance> subject = SubjectMatcher.match(m, s.subjects());
        if (subject.isEmpty()) {
            return askWhichSubject(s, status == CheckinStatus.WENT ? "I went to " : status == CheckinStatus.CANCELLED ? "cancelled " : "I'm bunking ");
        }
        return confirm(userId, subject.get().subjectCode(), status, false);
    }

    /** The answer with the button. The AI engine uses it too, so no reply can claim that a class is already saved. */
    ChatReply confirm(long userId, String subjectCode, CheckinStatus status, boolean english) {
        Offer o = offer(userId, subjectCode, status);
        if (o.action() == null) {
            return reply(english ? "That subject has no class today. For another day, mark it on the Attendance page."
                    : "Aaj toh iski class hi nahi hai. Kisi aur din ki hai toh Attendance page pe mark kar de.", Mood.NEUTRAL, List.of("today_classes"));
        }
        String text;
        Mood mood = status == CheckinStatus.WENT ? Mood.CHILL : Mood.NEUTRAL;
        SubjectAttendance a = o.after();
        if (a == null) {
            text = status == CheckinStatus.WENT ? (english ? "Nice. Tap below and it counts." : "Sahi hai. Neeche tap kar de, count ho jayegi.")
                    : english ? "Okay. Tap below and it won't count." : "Theek hai. Neeche tap kar de, ye count nahi hogi.";
        } else {
            mood = Mood.of(a);
            int rule = tools.myRules(userId).thresholdPercent();
            if (a.status() == AttendanceStatus.DANGER) {
                text = english ? "Okay, but that puts you at " + pct(a.percent()) + ", below " + rule + "%." : "Theek hai, par dekh le, " + pct(a.percent()) + " ho jayega, " + rule + "% ke neeche.";
            } else if (english) {
                text = "Okay. That makes it " + pct(a.percent()) + " with " + (a.canSkip() == 0 ? "no bunks left." : a.canSkip() + (a.canSkip() == 1 ? " bunk left." : " bunks left."));
            } else {
                text = "Theek hai. Iske baad " + pct(a.percent()) + ", " + (a.canSkip() == 0 ? "koi bunk nahi bachega." : a.canSkip() + " bunk bachenge.");
            }
            text += english ? " Tap below to save it." : " Neeche tap karega tabhi save hoga.";
        }
        return new ChatReply(text, mode(), mood.wire(), a == null ? List.of("today_classes") : List.of("today_classes", "what_if"), List.of(), List.of(o.action()), null);
    }

    private ChatReply askWhichSubject(AttendanceSummary s, String prefix) {
        return new ChatReply("Kaunsa subject?", mode(), Mood.NEUTRAL.wire(), List.of(), s.subjects().stream().limit(5).map(x -> prefix + shortName(x)).toList(), List.of(), null);
    }

    // ---------------------------------------------------------------- the brief (GET /mate/brief)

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
        // "Java Programming" is just Java, and nobody calls Discrete Mathematics "DM"
        String name = s.subjectName().trim().replaceAll("(?i)\\s+programming$", "").replaceAll("(?i)mathematics", "Maths");
        String[] words = name.split("\\s+");
        if (words.length == 1 || name.contains("Maths")) {
            return name;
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
            return (-days) + " din late";
        }
        return days == 0 ? "aaj" : days == 1 ? "kal" : days + " din mein";
    }

    private static String room(ClassItem c) {
        return c.room() == null ? "" : ", " + c.room();
    }

    private static String up(String s) {
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    private static boolean has(String m, String... words) {
        for (String w : words) {
            if (m.contains(" " + w + " ")) {
                return true;
            }
        }
        return false;
    }

    private String pick(String... options) {
        return options[random.nextInt(options.length)];
    }

    private ChatReply reply(String text, Mood mood, List<String> tools, String... suggestions) {
        return new ChatReply(text, mode(), mood.wire(), tools, List.of(suggestions), List.of(), null);
    }
}
