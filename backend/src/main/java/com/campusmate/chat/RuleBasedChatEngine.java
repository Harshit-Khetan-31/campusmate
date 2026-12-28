package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.AttendanceSummary;
import com.campusmate.attendance.AttendanceDtos.CheckinEntry;
import com.campusmate.attendance.AttendanceDtos.CheckinStatus;
import com.campusmate.attendance.AttendanceDtos.Figures;
import com.campusmate.attendance.AttendanceDtos.PendingCheckin;
import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.AttendanceDtos.TotalsPreview;
import com.campusmate.attendance.domain.AttendanceStatus;
import com.campusmate.chat.ChatDtos.Action;
import com.campusmate.chat.ChatDtos.Brief;
import com.campusmate.chat.ChatDtos.ChatReply;
import com.campusmate.chat.ChatDtos.Totals;
import com.campusmate.chat.ChatDtos.Turn;
import com.campusmate.common.CampusMateException;
import com.campusmate.deadline.DeadlineService.DeadlineDto;
import com.campusmate.exam.ExamService.ExamDto;
import com.campusmate.gpa.GpaService;
import com.campusmate.gpa.MarksService;
import com.campusmate.gpa.domain.GpaMath.TargetResult;
import com.campusmate.planner.domain.SkipPlanner;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    /** An order to change something, not a question about it. */
    private static final Pattern CHANGE = Pattern.compile("^ (?:please |pls |can you |mate )?(?:update|change|edit|set|correct|add|delete|remove|move) "
            + "| (?:badal|update kar|change kar|add kar|delete kar|remove kar|hata|daal) ?(?:de|do|dena|dede)? $");
    private static final String[] BUNK = {"bunk", "bunks", "skip", "miss", "leave", "chhod", "chod", "chhodu", "chodu", "maar", "maaru"};

    private final StudentTools tools;
    private final Random random;
    /** The language of this answer. One engine per language, so every sentence below can say {@code t(english, hinglish)}. */
    private final boolean english;

    @org.springframework.beans.factory.annotation.Autowired
    public RuleBasedChatEngine(StudentTools tools) {
        this(tools, new Random());
    }

    RuleBasedChatEngine(StudentTools tools, Random random) {
        this(tools, random, false);
    }

    private RuleBasedChatEngine(StudentTools tools, Random random, boolean english) {
        this.tools = tools;
        this.random = random;
        this.english = english;
    }

    private RuleBasedChatEngine in(boolean wanted) {
        return wanted == english ? this : new RuleBasedChatEngine(tools, random, wanted);
    }

    private String t(String en, String hi) {
        return english ? en : hi;
    }

    /** "1 bunk", "3 bunks" */
    private static String bunks(int n) {
        return n + (n == 1 ? " bunk" : " bunks");
    }

    @Override
    public String mode() {
        return "rules";
    }

    @Override
    public ChatReply reply(long userId, String message, List<Turn> history) {
        return in(Lang.of(message, history).english()).answer(userId, message, history);
    }

    private ChatReply answer(long userId, String message, List<Turn> history) {
        try {
            Optional<ChatReply> marks = marksQuestion(userId, message);
            return marks.isPresent() ? marks.get() : route(userId, message, Words.normalise(message), history);
        } catch (CampusMateException e) {
            return reply(e.getMessage(), Mood.NEUTRAL, List.of());
        }
    }

    private ChatReply route(long userId, String original, String m, List<Turn> history) {
        Optional<List<TotalsText.Ask>> totals = totalsIn(userId, original, history);
        if (totals.isPresent()) {
            return totals(userId, totals.get(), List.of());
        }
        if (CHANGE.matcher(m).find() && has(m, "exam", "exams", "test", "quiz", "deadline", "deadlines", "assignment", "assignments", "marks", "grade", "grades", "cgpa", "sgpa",
                "result", "results", "timetable", "schedule", "holiday", "holidays")) {
            return reply(t("I can't change that from here, only attendance. You can bring in a new file or photo on the Your data page.",
                    "Ye main yahan se nahi badal sakta, sirf attendance. Your data page pe nayi file ya photo daal de."), Mood.NEUTRAL, List.of());
        }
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
        dayOff |= has(m, "chutti", "chuttiyan", "leave") && has(m, "din", "days", "hafte", "week", "kab") && !has(m, "class", "classes");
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
            return reply(t("I don't have your attendance yet. Add it on the Your data page and I'll tell you.", "Teri attendance abhi mere paas nahi hai. Your data page pe add kar de, phir bata dunga."), Mood.NEUTRAL, List.of("attendance_summary"));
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
        return reply(word + t("? I can't find that subject in your data. What's the full name? You have ", "? Ye subject tere data mein nahi mila. Full naam kya hai? Tere paas ")
                + s.subjects().stream().map(RuleBasedChatEngine::shortName).collect(Collectors.joining(", ")) + t(".", " hain."), Mood.NEUTRAL, List.of());
    }

    private ChatReply smallTalk(String m) {
        if (has(m, "hindi", "hinglish", "english")) {
            return reply(t("Sure, English it is.", "Theek hai, ab Hindi mein hi baat karenge."), Mood.CHILL, List.of());
        }
        if (has(m, "lol", "lmao", "haha", "hahaha", "hehe", "xd")) {
            return reply(english ? pick("Haha, fair enough.", "Okay, that got me. So what's going on?")
                    : pick("Haha, sahi hai.", "Hasi toh aa gayi, ab bata kya chal raha hai?"), Mood.CHILL, List.of());
        }
        if (has(m, "joke", "jokes", "bore", "bored", "boring")) {
            return reply(english ? pick("Teacher: why weren't you here yesterday? Student: sir, you said pay attention from tomorrow.", "Attendance is funny. When it's taken nobody teaches, and when they teach nobody takes it.")
                    : pick("Teacher: kal kyun nahi aaye? Student: sir, aapne hi toh bola tha, kal se dhyan dena.",
                    "Attendance bhi ajeeb hai yaar. Jab hoti hai tab padhai nahi, jab padhai hoti hai tab attendance nahi."), Mood.CHILL, List.of());
        }
        if (has(m, "love you", "luv u", "best", "great", "awesome", "mast", "op")) {
            return reply(english ? pick("Aw, stop it.", "You're pretty great too.")
                    : pick("Arre bas bas, sharma jaunga.", "Tu bhi mast hai yaar."), Mood.CHILL, List.of());
        }
        if (has(m, "useless", "bekar", "bakwas", "stupid", "pagal", "bad bot")) {
            return reply(english ? pick("Sorry, what did I get wrong?", "Fair. Ask me again and I'll listen properly.")
                    : pick("Sorry yaar, kya galat hua bata de?", "Theek hai, sunn liya. Phir se pooch, dhyan se bataunga."), Mood.NEUTRAL, List.of());
        }
        if (has(m, "aur bata", "aur suna", "aur bol")) {
            return reply(english ? pick("Same old, honestly. What about you?", "Nothing new here. How was your day?")
                    : pick("Bas yaar, sab same. Tu suna.", "Mera toh wahi roz ka. Tera din kaisa gaya?"), Mood.CHILL, List.of());
        }
        if (has(m, "help", "what can you do", "kya kar sakte", "kya kar sakta")) {
            return reply(t("Ask me about your attendance, bunks, timetable, deadlines, exams or CGPA. Like: can I bunk tomorrow?", "Attendance, bunk, timetable, deadlines, exams aur CGPA, tere data se jo poochna hai pooch le. Jaise: kal bunk kar sakte hain?"),
                    Mood.NEUTRAL, List.of());
        }
        if (has(m, "motivate", "motivation", "demotivated", "tired", "thak", "sad", "stressed", "stress", "low", "give up", "tension", "dukhi", "udaas", "lonely")) {
            return reply(english ? pick("Happens to everyone. Take a short break, drink some water, then start with one small thing.", "I get it. Finish just one thing today, the rest can wait.", "Tough day, huh? You don't have to fix everything at once. One step is enough.")
                    : pick("Arre yaar, hota hai kabhi kabhi. Thoda break le, paani pi, phir ek chhoti cheez se start kar.",
                    "Samajh sakta hoon yaar. Aaj bas ek kaam khatam kar, baaki kal dekhenge.",
                    "Tough day hai na? Koi baat nahi, sab ek saath theek nahi karna. Ek step kaafi hai."), Mood.MOTIVATE, List.of());
        }
        if (has(m, "thanks", "thank you", "thank", "thx", "shukriya", "dhanyavaad", "ty")) {
            return reply(english ? pick("No problem!", "Anytime.", "Happy to help.")
                    : pick("Arre koi na yaar.", "Mention not, bhai.", "Kabhi bhi."), Mood.CHILL, List.of());
        }
        if (has(m, "bye", "good night", "gn", "chalta hu", "chalo bye", "see you")) {
            return reply(english ? pick("See you around.", "Bye, take care.")
                    : pick("Chal, milte hain.", "Bye yaar, dhyan rakhna."), Mood.CHILL, List.of());
        }
        if (has(m, "who are you", "tu kaun", "kaun hai tu", "who made you", "kisne banaya", "your name", "tera naam", "are you ai", "bot")) {
            return reply(t("I'm Mate, your college buddy. I keep track of your attendance, deadlines, exams and CGPA from your data.", "Main Mate hoon, tera college wala dost. Tere data se attendance, deadlines, exams aur CGPA ka hisaab rakhta hoon."), Mood.NEUTRAL, List.of());
        }
        if (has(m, "whats up", "what's up", "wassup", "whatsup", "sup", "how are you", "kaise ho", "kaisa hai", "kaise hai", "kya haal", "kya chal", "kya kar", "how r u", "kya scene")) {
            return reply(english ? pick("All good here, you? How's college going?", "Doing great. What's up with you?", "Pretty good! How about you?")
                    : pick("Bas badhiya bhai, tu bata? College kaisa chal raha hai?", "Sab mast yaar. Tera kya scene hai?", "Badhiya, tu suna."), Mood.CHILL, List.of());
        }
        if (has(m, "hi", "hii", "hiii", "hello", "helo", "hlo", "hey", "heyy", "yo", "namaste", "good morning", "good evening", "good afternoon", "oye", "bhai", "bro")
                && m.trim().split(" ").length <= 4) {
            return reply(english ? pick("Hey! How's it going?", "Hey, what's up?", "Hi! What do you need?")
                    : pick("Hey! Kya haal hai?", "Haan bol yaar, kya scene hai?", "Hey, bata kya chal raha hai?"), Mood.CHILL, List.of());
        }
        if (has(m, "ok", "okay", "acha", "achha", "accha", "theek hai", "hmm", "cool", "nice", "haan", "sahi hai") && m.trim().split(" ").length <= 3) {
            return reply(english ? pick("Cool. What else is up?", "Alright. Anything else?")
                    : pick("Haan, aur bata.", "Sahi hai. Kuch aur?"), Mood.CHILL, List.of());
        }
        return reply(t("That one I don't know. I can help with attendance, timetable, deadlines, exams or CGPA.", "Ye mujhe nahi pata yaar. Attendance, timetable, deadlines, exams ya CGPA ka kuch ho toh pooch."), Mood.NEUTRAL, List.of());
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
        return d.equals(today) ? t("today", "aaj") : d.equals(today.plusDays(1)) ? t("tomorrow", "kal") : t("on ", "") + DAY.format(d) + t("", " ko");
    }

    // ---------------------------------------------------------------- attendance

    private ChatReply attendance(AttendanceSummary s) {
        int rule = s.thresholdPercent();
        List<SubjectAttendance> danger = s.subjects().stream().filter(x -> x.status() == AttendanceStatus.DANGER).toList();
        List<SubjectAttendance> edge = s.subjects().stream().filter(x -> x.status() != AttendanceStatus.DANGER
                && x.status() != AttendanceStatus.NO_CLASSES && x.canSkip() == 0).toList();
        String overall = t("You're at " + pct(s.overall().percent()) + " overall.", "Overall " + pct(s.overall().percent()) + " hai.");
        if (danger.isEmpty() && edge.isEmpty()) {
            return reply(overall + t(" Every subject is at " + rule + "% or above, so relax.", " Har subject " + rule + "% ya upar hai, tension mat le."), Mood.CHILL, List.of("attendance_summary"), t("can I bunk tomorrow?", "kal bunk kar sakte hain?"));
        }
        StringBuilder b = new StringBuilder(overall);
        if (!danger.isEmpty()) {
            b.append(t(" Below " + rule + "%: ", " " + rule + "% ke neeche: ")).append(danger.stream().map(x -> shortName(x) + " " + pct(x.percent())
                    + (x.reachable() ? t(" (attend the next " + x.mustAttend() + ")", " (next " + x.mustAttend() + " attend kar)") : t(" (can't recover this sem)", " (is sem recover nahi hoga)"))).collect(Collectors.joining(", "))).append(".");
        }
        if (!edge.isEmpty()) {
            b.append(t(" On the edge: ", " Edge pe: ")).append(edge.stream().map(RuleBasedChatEngine::shortName).collect(Collectors.joining(", "))).append(".");
        }
        Mood mood = danger.stream().anyMatch(x -> !x.reachable()) ? Mood.HONEST : danger.isEmpty() ? Mood.NUDGE : Mood.MOTIVATE;
        return reply(b.toString(), mood, List.of("attendance_summary"), t("where can I bunk?", "kahan bunk ki jagah hai?"));
    }

    /** "os ka kya scene hai": the percentage, and only the one thing that matters about it. */
    private ChatReply percent(AttendanceSummary s, SubjectAttendance x) {
        int rule = s.thresholdPercent();
        Mood mood = Mood.of(x);
        String name = x.subjectName(), p = pct(x.percent());
        String text = switch (mood) {
            case CHILL -> t(name + " is at " + p + ", you have " + bunks(x.canSkip()) + " left.", name + " " + p + " pe hai, " + x.canSkip() + " bunks bache hain.");
            case CAREFUL -> t(name + " is at " + p + ", just 1 bunk left.", name + " " + p + " pe hai, bas 1 bunk bacha hai.");
            case NUDGE -> t(name + " is at " + p + ", right on the edge. No bunks for now.", name + " " + p + " pe hai, bilkul edge pe. Abhi koi bunk nahi.");
            case MOTIVATE -> t(name + " is at " + p + ", a bit tight. Attend the next " + x.mustAttend() + " classes and you're back at " + rule + "%.",
                    name + " " + p + " pe hai, thoda tight hai. Next " + x.mustAttend() + " classes attend kar le, " + rule + "% pe aa jayega.");
            case HONEST -> hopeless(x, rule);
            case NEUTRAL -> t("No classes counted in " + name + " yet.", name + " mein abhi koi class count nahi hui.");
        };
        return reply(text + zoneNote(s, x), mood, List.of("safe_to_skip"));
    }

    /** "can i bunk dbms": yes or no first. */
    private ChatReply skip(AttendanceSummary s, SubjectAttendance x) {
        int rule = s.thresholdPercent();
        Mood mood = Mood.of(x);
        String name = x.subjectName(), p = pct(x.percent());
        String text = switch (mood) {
            case CHILL -> t("Yeah, you can. " + bunks(x.canSkip()) + " left in " + name + ", it's at " + p + ".", "Haan, " + name + " mein " + x.canSkip() + " bunks bache hain. Abhi " + p + " pe hai.");
            case CAREFUL -> t("You can, but it's your last one: 1 bunk left in " + name + ", at " + p + ".", "Haan, par bas 1 bunk bacha hai. " + name + " " + p + " pe hai.");
            case NUDGE -> t("Better not. " + name + " is at " + p + ", and one miss takes it below " + rule + "%.", "Nahi yaar, " + name + " " + p + " pe hai. Ek bhi miss hui toh " + rule + "% ke neeche.");
            case MOTIVATE -> t("Not now. " + name + " is at " + p + ". Attend the next " + x.mustAttend() + " classes first to get back to " + rule + "%.",
                    "Nahi yaar, " + name + " " + p + " pe hai. Pehle next " + x.mustAttend() + " classes attend kar, tab " + rule + "% hoga.");
            case HONEST -> hopeless(x, rule);
            case NEUTRAL -> t("No classes counted in " + name + " yet.", name + " mein abhi koi class count nahi hui.");
        };
        return reply(text + zoneNote(s, x), mood, List.of("safe_to_skip"));
    }

    private String hopeless(SubjectAttendance x, int rule) {
        return english ? "Honestly? " + x.subjectName() + " is at " + pct(x.percent()) + ", and even attending every class won't get it to " + rule
                + "%. Talk to your faculty or HOD soon."
                : "Sach bolun? " + x.subjectName() + " " + pct(x.percent()) + " pe hai, saari classes attend karke bhi " + rule
                + "% nahi hoga. Faculty ya HOD se jaldi baat kar.";
    }

    /** The college's bands, when the student has them: what "clear" (85% or more) needs, and what the middle band means. */
    private String zoneNote(AttendanceSummary s, SubjectAttendance x) {
        if (x.zone() == null || s.clearPercent() == null) {
            return "";
        }
        int rule = s.thresholdPercent();
        int clear = s.clearPercent();
        return switch (x.zone()) {
            case CLEAR -> x.canSkipClear() < x.canSkip()
                    ? t(" But only " + x.canSkipClear() + " if you want to stay at " + clear + "%; below that you need HOD condonation.",
                    " Par " + clear + "% ke upar rehna hai toh sirf " + x.canSkipClear() + ", uske neeche HOD ka condonation lagega.") : "";
            case CONDONATION -> english ? " Heads up: it's below " + clear + "% (but not below " + rule + "%), so you need HOD condonation."
                    + (x.clearReachable() ? " Attend the next " + x.mustAttendClear() + " to reach " + clear + "%." : "")
                    : " Dhyan de: " + clear + "% se kam hai (" + rule + "% se upar), toh HOD ka condonation lagega."
                    + (x.clearReachable() ? " " + clear + "% ke liye next " + x.mustAttendClear() + " attend karni hain." : "");
            case NOT_ELIGIBLE -> t(" Below " + rule + "% means you're not eligible in this course.", " " + rule + "% ke neeche matlab is course mein eligible nahi.");
            case NO_CLASSES -> "";
        };
    }

    private ChatReply skipOverview(AttendanceSummary s) {
        List<SubjectAttendance> can = s.subjects().stream().filter(x -> x.canSkip() > 0).toList();
        if (can.isEmpty()) {
            return reply(t("No room for bunks anywhere right now. Attend everything this week.", "Abhi kahin bunk ki jagah nahi hai yaar. Is week saari classes attend kar."), Mood.NUDGE, List.of("attendance_summary"));
        }
        List<SubjectAttendance> cannot = s.subjects().stream().filter(x -> x.canSkip() == 0 && x.status() != AttendanceStatus.NO_CLASSES).toList();
        String text = t("Bunks left: ", "Bunk bache hain: ") + can.stream().map(x -> shortName(x) + " " + x.canSkip()).collect(Collectors.joining(", ")) + "."
                + (cannot.isEmpty() ? "" : t(" Don't skip ", " ") + cannot.stream().map(RuleBasedChatEngine::shortName).collect(Collectors.joining(", ")) + t(".", " mat chhodna."));
        return reply(text, Mood.CAREFUL, List.of("attendance_summary"), t("can I bunk tomorrow?", "kal bunk kar sakte hain?"));
    }

    private ChatReply whatIf(long userId, AttendanceSummary s, Optional<SubjectAttendance> subject, String verb, int n) {
        boolean attend = verb.equals("attend") || verb.equals("go to");
        if (subject.isEmpty()) {
            return askWhichSubject(s, english ? "what if I " + (attend ? "attend " : "miss ") + n + " " : "agar " + n + (attend ? " attend karu " : " miss karu "));
        }
        SubjectAttendance a = tools.whatIf(userId, subject.get().subjectCode(), attend ? n : 0, attend ? 0 : n).after();
        boolean below = a.status() == AttendanceStatus.DANGER;
        int rule = s.thresholdPercent();
        String text = english
                ? (attend ? "Attend " : "Miss ") + n + " more and " + a.subjectName() + " goes to " + pct(a.percent())
                + (below ? (attend ? ", still below " : ", below ") + rule + "%." : a.canSkip() > 0 ? ", still safe with " + bunks(a.canSkip()) + " left." : ", right on the edge with no bunks left.")
                : n + (attend ? " aur attend ki toh " : " aur miss ki toh ") + a.subjectName() + " " + pct(a.percent()) + " ho jayega, "
                + (below ? rule + "% ke neeche." : a.canSkip() > 0 ? "phir bhi safe, " + a.canSkip() + " bunk bachenge." : "bilkul edge pe, phir koi bunk nahi.");
        return reply(text, Mood.of(a), List.of("what_if"));
    }

    // ---------------------------------------------------------------- days

    private ChatReply dayCheck(long userId, AttendanceSummary s, LocalDate day) {
        PlannerResult plan = tools.daysOff(userId, day, day);
        String when = dayWord(day);
        if (plan.days().isEmpty()) {
            return reply(t("No classes " + when + ".", up(when) + " toh koi class hi nahi hai."), Mood.CHILL, List.of("days_off"));
        }
        if (plan.fullDaysOff().contains(day)) {
            return reply(t("Yes, you can take the full day off " + when + ". Every subject stays at " + plan.requiredPercent() + "% or above.",
                    "Haan, " + when + " poora din off le sakte ho. Sab subjects " + plan.requiredPercent() + "% ya upar rahenge."), Mood.CHILL, List.of("days_off"));
        }
        List<SkipPlanner.ClassDecision> classes = plan.days().get(0).classes();
        List<String> must = classes.stream().filter(c -> c.decision() == Decision.ATTEND && c.reason().startsWith("Needed"))
                .map(c -> nameOf(s, c.subjectCode()) + " (" + c.start() + ")").toList();
        if (must.isEmpty()) {
            return reply(t("Better not take the whole day off, it would use up your bunks.", "Poora din mat chhod yaar, bunk budget khatam ho jayega."), Mood.NUDGE, List.of("days_off"));
        }
        // Only subjects with a spare bunk for every class of theirs that day
        List<String> free = plan.perSubject().stream()
                .filter(b -> b.remainingBudget() > 0 && classes.stream().filter(c -> c.subjectCode().equals(b.subjectCode())).count() <= b.remainingBudget())
                .map(b -> nameOf(s, b.subjectCode())).toList();
        String keep = String.join(", ", must);
        return reply(t("Not the whole day. Don't skip " + keep + " " + when + "." + (free.isEmpty() ? "" : " You can skip " + String.join(" and ", free) + "."),
                "Poora din nahi. " + up(when) + " " + keep + " mat chhodna." + (free.isEmpty() ? "" : " " + String.join(" aur ", free) + " chhod sakte ho.")),
                Mood.NUDGE, List.of("days_off"));
    }

    /**
     * "Can I take Wednesday off?" for the AI engine as well: a reply that turns "don't skip" into "skip" has only correct
     * numbers, so no check would catch it. Java words this answer itself.
     */
    ChatReply day(long userId, LocalDate date, boolean inEnglish) {
        return in(inEnglish).dayCheck(userId, tools.attendanceSummary(userId), date);
    }

    private ChatReply daysOff(long userId, AttendanceSummary s) {
        LocalDate from = tools.today().plusDays(1);
        PlannerResult plan = tools.daysOff(userId, from, from.plusDays(13));
        if (plan.fullDaysOff().isEmpty()) {
            return reply(t("No full day off possible in the next 2 weeks", "Agle 2 weeks mein poora din off lene ki jagah nahi hai")
                            + weakest(s).map(x -> ", " + x.subjectName() + t(" is the tightest", " sabse tight hai")).orElse("") + ".", Mood.NUDGE, List.of("days_off"));
        }
        return reply(t("In the next 2 weeks you can take these days fully off: ", "Agle 2 weeks mein ye din poore off le sakte ho: ") + plan.fullDaysOff().stream().map(DAY::format).collect(Collectors.joining(", "))
                + t(". Just attend the rest.", ". Bas baaki classes attend karna."), Mood.CHILL, List.of("days_off"));
    }

    private ChatReply holidays(long userId) {
        List<StudentTools.HolidayDay> list = tools.holidays(userId);
        return reply(list.isEmpty() ? t("No upcoming holidays in your data.", "Tere data mein aage koi holiday nahi hai.")
                : (list.size() == 1 ? "Next holiday: " : t("Upcoming holidays: ", "Aage ke holidays: ")) + list.stream().limit(4).map(h -> h.name() + " (" + DAY.format(h.date()) + ")").collect(Collectors.joining(", ")) + ".",
                Mood.NEUTRAL, List.of("holidays"));
    }

    private ChatReply classesOn(long userId, LocalDate date) {
        StudentTools.DayClasses d = tools.timetableDay(userId, date);
        String when = dayWord(date);
        String text = d.holiday() != null ? t("It's a holiday " + when + ", " + d.holiday() + ".", up(when) + " chhutti hai, " + d.holiday() + ".")
                : d.classes().isEmpty() ? t("No classes " + when + ".", up(when) + " koi class nahi hai.")
                : up(when) + ": " + d.classes().stream().map(c -> c.start() + " " + c.subjectName()).collect(Collectors.joining(", ")) + ".";
        return reply(text, Mood.NEUTRAL, List.of("timetable_day"));
    }

    private ChatReply today(long userId) {
        List<ClassItem> classes = tools.todayClasses(userId).classes();
        if (classes.isEmpty()) {
            return reply(t("No classes today.", "Aaj koi class nahi hai."), Mood.CHILL, List.of("today_classes"));
        }
        Optional<ClassItem> now = classes.stream().filter(c -> c.nowOrNext() == TimetableService.When.NOW).findFirst();
        Optional<ClassItem> next = classes.stream().filter(c -> c.nowOrNext() == TimetableService.When.NEXT).findFirst();
        if (now.isEmpty() && next.isEmpty()) {
            return reply(t("You're done with classes for today.", "Aaj ki saari classes khatam."), Mood.CHILL, List.of("today_classes"));
        }
        String text = now.map(c -> t("Right now it's " + c.subjectName() + room(c) + ", till " + c.end() + ". ", "Abhi " + c.subjectName() + " chal rahi hai" + room(c) + ", " + c.end() + " tak. ")).orElse("")
                + next.map(c -> t("Next is " + c.subjectName() + " at " + c.start() + room(c) + ".", "Next " + c.subjectName() + " hai, " + c.start() + " baje" + room(c) + ".")).orElse("");
        return reply(text.trim(), Mood.NEUTRAL, List.of("today_classes"));
    }

    private ChatReply deadlines(long userId, int days) {
        List<DeadlineDto> open = tools.deadlines(userId, days).stream().filter(d -> !d.done()).toList();
        if (open.isEmpty()) {
            return reply(english ? "Nothing due " + (days == 0 ? "today." : days == 7 ? "this week." : "in the next 2 weeks.")
                    : (days == 0 ? "Aaj" : days == 7 ? "Is week" : "Agle 2 weeks mein") + " kuch due nahi hai.", Mood.CHILL, List.of("deadlines"), t("when is my next exam?", "next exam kab hai?"));
        }
        DeadlineDto first = open.get(0);
        return reply(open.stream().limit(4).map(d -> d.title() + " (" + due(d.daysLeft()) + ")").collect(Collectors.joining(", "))
                        + (open.size() > 4 ? t(" and ", " aur ") + (open.size() - 4) + t(" more", " aur") : "") + ".",
                first.daysLeft() <= 2 ? Mood.NUDGE : Mood.CAREFUL, List.of("deadlines"), t("when is my next exam?", "next exam kab hai?"));
    }

    private ChatReply exams(long userId) {
        List<ExamDto> list = tools.upcomingExams(userId);
        if (list.isEmpty()) {
            return reply(t("There are no exams in your data. You can add them on the Your data page.", "Tere data mein koi exam nahi hai. Your data page pe add kar de."), Mood.NEUTRAL, List.of("upcoming_exams"));
        }
        ExamDto e = list.get(0);
        return reply(e.name() + t(" is on ", " ") + DAY.format(e.date()) + t("", " ko hai") + (e.start() == null ? "" : t(" at " + e.start(), ", " + e.start() + " baje"))
                        + (e.room() == null ? "" : ", " + e.room()) + ". " + (e.daysLeft() == 0 ? t("That's today!", "Aaj hi hai!") : e.daysLeft() == 1 ? t("That's tomorrow.", "Kal hi hai.") : e.daysLeft() + t(" days to go.", " din bache hain.")),
                e.daysLeft() <= 7 ? Mood.NUDGE : Mood.NEUTRAL, List.of("upcoming_exams"), t("what's due this week?", "is week kya due hai?"));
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
            return Optional.of(sgpa ? marksPlanReply(tools.marksPlan(userId, null, target), target, true) : goal(userId, target));
        }
        String code = findMarksSubject(userId, raw);
        if (code == null) {
            return Optional.of(reply(t("Which subject? Ask like: how many marks do I need in DBMS for an A+?", "Kis subject mein? Aise pooch: DBMS mein A+ ke liye kitne marks chahiye?"), Mood.NEUTRAL, List.of()));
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
            case "ALREADY_SAFE" -> text = t("You've already got " + n.grade() + " locked in " + who + " (" + internals + ").", who + " mein " + n.grade() + " already pakad liya hai (" + internals + ").");
            case "NEEDED" -> {
                text = t("For " + n.grade() + " in " + who + " you need " + n.seeNeeded() + " out of " + n.seeMax() + " in the end-sem (" + internals + ").",
                        who + " mein " + n.grade() + " ke liye end-sem mein " + n.seeNeeded() + " out of " + n.seeMax() + " chahiye (" + internals + ").");
                mood = Mood.MOTIVATE;
            }
            default -> {
                String best = n.ladder().stream().filter(s -> !"NOT_REACHABLE".equals(s.status())).map(MarksService.LadderDto::grade).findFirst().orElse(null);
                text = t("Honestly? " + n.grade() + " isn't possible in " + who + " any more (" + internals + ").", "Sach bolun? " + who + " mein " + n.grade() + " ab possible nahi hai (" + internals + ").")
                        + (best == null ? t(" Even passing is hard now, so talk to your faculty.", " Pass hona bhi mushkil hai, faculty se baat kar.") : t(" The best you can still get is " + best + ".", " Best " + best + " aa sakta hai."));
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
            case "NOTHING_TO_PLAN" -> text = t("I can't see any course with credits in semester " + p.semester() + ".", "Semester " + p.semester() + " mein koi credit wala course nahi dikh raha.");
            case "NOT_REACHABLE" -> {
                text = t("Honestly? " + what + " isn't possible this sem. Max SGPA ", "Sach bolun? Is sem " + what + " possible nahi hai. Max SGPA ") + p.maxSgpa() + (p.maxCgpa() == null ? "" : ", max CGPA " + p.maxCgpa()) + ".";
                mood = Mood.HONEST;
            }
            case "SECURED" -> text = t("Just pass everything, " + what + " is already safe.", "Bas sab pass kar le, " + what + " already safe hai.");
            default -> {
                text = t("For " + what + " you need " + p.requiredSgpa() + " SGPA this sem. Easiest way: ", what + " ke liye is sem " + p.requiredSgpa() + " SGPA chahiye. Sabse aasan raasta: ") + p.subjects().stream()
                        .filter(s -> !s.passFailOnly() && s.grade() != null && !s.finalResult()).limit(7)
                        .map(s -> (s.name() != null ? s.name() : s.code()) + " " + s.grade() + ("NEEDED".equals(s.status()) ? " (" + s.seeNeeded() + "/" + p.seeMax() + ")" : ""))
                        .collect(Collectors.joining(", ")) + ".";
                mood = Mood.MOTIVATE;
            }
        }
        return reply(text + schemeNote(p.schemeConfirmed()), mood, List.of("marks_plan"));
    }

    private String schemeNote(boolean confirmed) {
        return confirmed ? t(" This is an estimate.", " Ye estimate hai.")
                : t(" This is an estimate using a typical 50 + 50 scheme. Set yours on the GPA page.", " Ye estimate hai, typical 50 + 50 scheme se. Apna scheme GPA page pe daal de.");
    }

    private ChatReply gpa(long userId, String m) {
        Matcher num = NUMBER.matcher(m);
        BigDecimal target = null;
        Integer credits = null;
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
            return reply(t("I don't have your grades yet. Add your grade card on the Your data page.", "Tere grades abhi mere paas nahi hain. Your data page pe grade card daal de."), Mood.NEUTRAL, List.of("gpa"));
        }
        if (target != null && credits == null) {
            return goal(userId, target);
        }
        if (target != null) {
            TargetResult goal = tools.gpaTarget(userId, target, credits);
            String text = !goal.reachable() ? t("Honestly? " + target + " won't happen in one sem, it would need " + goal.requiredSgpa() + " SGPA. Plan it over two.", "Sach bolun? Ek sem mein " + target + " nahi hoga, " + goal.requiredSgpa() + " SGPA chahiye. Do sem ka plan bana.")
                    : goal.requiredSgpa().signum() <= 0 ? t(target + " is already safe.", target + " toh already safe hai.")
                    : t("For " + target + " you need " + goal.requiredSgpa() + " SGPA next sem (assuming " + credits + " credits).", target + " ke liye next sem " + goal.requiredSgpa() + " SGPA chahiye (" + credits + " credits maan ke).");
            return reply(text, goal.reachable() ? Mood.MOTIVATE : Mood.HONEST, List.of("gpa", "gpa_target"));
        }
        if (has(m, "sgpa", "last")) {
            Optional<ChatReply> last = g.semesters().stream().filter(x -> x.sgpa() != null).reduce((a, b) -> b)
                    .map(x -> reply(t("Your sem " + x.sem() + " SGPA was " + x.sgpa() + ".", "Sem " + x.sem() + " ka SGPA " + x.sgpa() + " tha."), Mood.NEUTRAL, List.of("gpa")));
            if (last.isPresent()) {
                return last.get();
            }
        }
        return reply(t("Your CGPA is " + g.cgpa() + ".", "Tera CGPA " + g.cgpa() + " hai."), Mood.NEUTRAL, List.of("gpa"),
                t("what SGPA do I need for 8.5?", "8.5 ke liye kitna SGPA chahiye?"));
    }

    /** "How do I keep a CGPA of 9.5?" Used by both engines. */
    ChatReply goal(long userId, BigDecimal target, boolean inEnglish) {
        return in(inEnglish).goal(userId, target);
    }

    /**
     * With internal marks for a running semester: the exam marks per subject. Otherwise from the results alone: the average
     * SGPA for the rest of the degree. Results without internal marks are normal and never an error.
     */
    private ChatReply goal(long userId, BigDecimal target) {
        if (runningSemesterHasMarks(userId)) {
            try {
                return marksPlanReply(tools.marksPlan(userId, target, null), target, false);
            } catch (CampusMateException e) {
                // for example marks out of another maximum than the grading scheme: the results still give an answer
            }
        }
        if (tools.gpa(userId).cgpa() == null) {
            return reply(t("I don't have your results yet. Add your grade card on the Your data page and I'll work it out.",
                    "Tere results abhi mere paas nahi hain. Your data page pe grade card daal de, phir bata dunga."), Mood.NEUTRAL, List.of("gpa"));
        }
        GpaService.DegreeDto d = tools.degreePlan(userId, target);
        GpaService.NextSemDto next = d.nextSem();
        int sems = d.semesters().size();
        String goal = target.stripTrailingZeros().toPlainString();
        String now = t("You're at " + d.currentCgpa() + " now. ", "Abhi tera CGPA " + d.currentCgpa() + " hai. ");
        String over = t(sems == 1 ? "in your last sem" : "over the remaining " + sems + " sems", sems == 1 ? "last sem mein" : "baaki " + sems + " sems mein");
        boolean there = d.currentCgpa().compareTo(target) >= 0;
        String text;
        Mood mood = Mood.MOTIVATE;
        switch (d.status()) {
            case "SECURED" -> {
                text = now + t("Just pass everything and you'll finish at " + goal + " or more.", "Bas sab pass kar le, end mein " + goal + " ya upar hi rahega.");
                mood = Mood.CHILL;
            }
            case "NOT_REACHABLE" -> {
                text = now + t("Honestly, finishing at " + goal + " isn't possible any more. The most you can reach is " + d.maxCgpa() + ".",
                        "Sach bolun toh end mein " + goal + " ab possible nahi hai. Max " + d.maxCgpa() + " ho sakta hai.");
                mood = Mood.HONEST;
            }
            default -> {
                text = now + t((there ? "To stay at " : "To finish at ") + goal + ", average at least " + d.requiredSgpa() + " SGPA " + over + ".",
                        goal + (there ? " maintain karne ke liye " : " tak pahunchne ke liye ") + over + " average " + d.requiredSgpa() + " SGPA chahiye.");
                if (sems > 1 && next.reachable() && next.requiredSgpa().signum() > 0) {
                    text += t(" For sem " + next.sem() + " alone, " + next.requiredSgpa() + (there ? " or more keeps you there." : " would already get you there."),
                            " Sirf sem " + next.sem() + " mein " + next.requiredSgpa() + (there ? " ya upar laya toh bana rahega." : " laya toh wahin pahunch jayega."));
                } else if (sems > 1 && !next.reachable()) {
                    text += t(" One sem alone won't be enough.", " Ek sem mein nahi hoga, dheere dheere banega.");
                }
            }
        }
        text += t(" This is an estimate with " + d.plannedCredits() + " credits a sem.", " Ye estimate hai, har sem " + d.plannedCredits() + " credits maan ke.");
        if ("REACHABLE".equals(d.status())) {
            text += t("\nWant marks per subject? Add this sem's internals on the Your data page.", "\nSubject wise marks chahiye toh is sem ke internals Your data page pe daal de.");
        }
        return reply(text, mood, List.of("gpa", "cgpa_goal"));
    }

    private boolean runningSemesterHasMarks(long userId) {
        MarksService.MarksDto m = tools.marks(userId);
        return m != null && m.semesters().stream().flatMap(x -> x.subjects().stream())
                .anyMatch(x -> x.credits() > 0 && (x.grade() == null || x.grade().isBlank()));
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

    // ---------------------------------------------------------------- new totals told by the student

    private Optional<List<TotalsText.Ask>> totalsIn(long userId, String message, List<Turn> history) {
        if (!message.matches("(?is).*(?:\\d|class|lecture|attend|board|total).*")) { // most messages: no need to load anything
            return Optional.empty();
        }
        AttendanceSummary s = tools.attendanceSummary(userId);
        return TotalsText.read(message, withoutAttendanceToo(userId, s), lastSubject(history, s));
    }

    /** Also the subjects that only come from the timetable: their first totals can be told to Mate too. */
    private List<SubjectAttendance> withoutAttendanceToo(long userId, AttendanceSummary s) {
        List<SubjectAttendance> all = new ArrayList<>(s.subjects());
        tools.subjects(userId).stream().filter(x -> all.stream().noneMatch(y -> y.subjectCode().equals(x.code())))
                .forEach(x -> all.add(new SubjectAttendance(x.code(), x.name() == null ? x.code() : x.name(), 0, 0, null, AttendanceStatus.NO_CLASSES, 0, 0, true)));
        return all;
    }

    /** Also used by the AI engine, so no reply can claim that new totals are already saved. */
    ChatReply totals(long userId, List<TotalsText.Ask> asks, List<String> unknown, boolean inEnglish) {
        return in(inEnglish).totals(userId, asks, unknown);
    }

    /** Old and new figures with one Update button per subject. Saves nothing. */
    private ChatReply totals(long userId, List<TotalsText.Ask> asks, List<String> unknown) {
        Map<String, TotalsText.Ask> perSubject = new LinkedHashMap<>();
        asks.forEach(a -> perSubject.put(a.subjectCode(), a)); // said twice: the last one counts
        List<SubjectAttendance> known = withoutAttendanceToo(userId, tools.attendanceSummary(userId));
        List<String> lines = new ArrayList<>(), missing = new ArrayList<>();
        List<Action> buttons = new ArrayList<>();
        boolean percent = false, upToToday = false;
        for (TotalsText.Ask a : perSubject.values()) {
            SubjectAttendance now = known.stream().filter(x -> x.subjectCode().equalsIgnoreCase(a.subjectCode())).findFirst().orElse(null);
            if (now == null) {
                continue;
            }
            String name = shortName(now);
            if (a.update() == null) {
                missing.add(name + (now.total() == 0 ? "" : t(" (now ", " (abhi ") + now.attended() + "/" + now.total() + ")"));
                percent |= a.percent();
                continue;
            }
            TotalsPreview p = tools.previewTotals(userId, now.subjectCode(), a.update());
            String to = p.attended() + "/" + p.total();
            if (p.after() == null) {
                lines.add(name + " " + to + t(" can't be right: attended can't be more than the total. Check it once?", " sahi nahi ho sakta, attended total se zyada hai. Ek baar check kar le."));
                continue;
            }
            SubjectAttendance b = p.before();
            if (b != null && b.attended() == p.attended() && b.total() == p.total()) {
                lines.add(name + t(" is already ", " pehle se ") + to + t(".", " hai."));
                continue;
            }
            String after = to + " (" + pct(p.after().percent()) + ")";
            lines.add(name + ": " + (b == null ? after : b.attended() + "/" + b.total() + " (" + pct(b.percent()) + ")" + t(" to ", " se ") + after) + ".");
            upToToday |= p.upToToday();
            buttons.add(Action.totals("Update " + name + t(" to ", ": ") + to, new Totals(now.subjectCode(), now.subjectName(), p.attended(), p.total(),
                    a.update().adjust(), b == null ? null : new Figures(b.attended(), b.total()))));
        }
        if (!buttons.isEmpty()) {
            lines.add((upToToday ? t("These count as your totals up to today, including classes you haven't marked. ", "Ye aaj tak ke total maane jayenge, jo classes mark nahi ki wo bhi inme gini jayengi. ") : "")
                    + t("Tap below to save. Until then nothing changes.", "Neeche tap karega tabhi save hoga."));
        }
        if (!missing.isEmpty()) {
            String list = String.join(", ", missing);
            lines.add(percent ? t("A percentage alone isn't enough, because I save classes. How many classes did you attend, out of how many? " + list + ".",
                    "Sirf percentage se nahi hoga, main classes save karta hoon. Kitni mein se kitni attend ki? " + list + ".")
                    : t("How many classes did you attend, out of how many? " + list + ".", "Kitni mein se kitni classes attend ki? " + list + "."));
        }
        if (!unknown.isEmpty()) {
            lines.add(String.join(", ", unknown) + t("? I can't find that in your subjects.", "? Ye tere subjects mein nahi mila."));
        }
        if (lines.isEmpty()) {
            lines.add(t("Sure. Tell me the subject, and how many classes you attended out of how many.", "Haan, bata. Kaunsa subject, aur kitni mein se kitni classes attend ki?"));
        }
        return new ChatReply(String.join("\n", lines), mode(), Mood.NEUTRAL.wire(), List.of("offer_totals"), List.of(), List.copyOf(buttons), null);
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
            return askWhichSubject(s, switch (status) {
                case WENT -> t("I went to ", "attend kar li ");
                case CANCELLED -> t("class was cancelled: ", "cancel ho gayi ");
                case BUNKED -> t("I'm bunking ", "bunk kar diya ");
            });
        }
        return confirm(userId, subject.get().subjectCode(), status);
    }

    /** The answer with the button. The AI engine uses it too, so no reply can claim that a class is already saved. */
    ChatReply confirm(long userId, String subjectCode, CheckinStatus status, boolean inEnglish) {
        return in(inEnglish).confirm(userId, subjectCode, status);
    }

    private ChatReply confirm(long userId, String subjectCode, CheckinStatus status) {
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
        return new ChatReply(t("Which subject?", "Kaunsa subject?"), mode(), Mood.NEUTRAL.wire(), List.of(), s.subjects().stream().limit(5).map(x -> prefix + shortName(x)).toList(), List.of(), null);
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

    private String due(long days) {
        if (days < 0) {
            return (-days) + t(-days == 1 ? " day late" : " days late", " din late");
        }
        return days == 0 ? t("today", "aaj") : days == 1 ? t("tomorrow", "kal") : t("in " + days + " days", days + " din mein");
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
