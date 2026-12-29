package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.CheckinStatus;
import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.AttendanceDtos.SubjectInfo;
import com.campusmate.attendance.domain.TotalsUpdate;
import com.campusmate.chat.ChatDtos.Action;
import com.campusmate.chat.ChatDtos.ChatReply;
import com.campusmate.chat.ChatDtos.Turn;
import com.campusmate.chat.ChatService.AiUnavailable;
import com.campusmate.common.CampusMateException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.campusmate.planner.domain.SkipPlanner.PlannerResult;
import com.campusmate.planner.domain.SkipPlanner.SubjectBudget;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Mate with an AI (Groq, OpenAI-compatible) using our own tool loop over plain {@link HttpClient}. It reads every message first.
 * The AI only chooses tools from {@link StudentTools} and words the reply; Java computes every number and {@link NumberCheck}
 * refuses a reply with any other number (one rewrite is allowed). Any failure throws, and {@link ChatService} uses the
 * rule-based Mate.
 */
@Component
public class LlmChatEngine implements ChatEngine {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(LlmChatEngine.class);
    /** "hasSpareBunks", "safe_to_skip": names of ours that no student should read. */
    private static final Pattern INTERNAL = Pattern.compile("\\b[a-z]+(?:[A-Z][a-z]+)+\\b|\\b[a-z]+_[a-z_]+\\b");
    private static final Map<Lang, String> LANGUAGE = Map.of(
            Lang.ENGLISH, "The student writes in English. Reply only in casual, friendly English: no Hindi words at all, whatever language earlier messages used.",
            Lang.HINGLISH, "The student writes Hindi in Roman letters. Reply the same way, mostly in simple Hindi words. Keep English only for words students always use in English (attendance, class, bunk, exam, CGPA).",
            Lang.HINDI, "The student writes in Hindi script. Reply in simple Hindi in Devanagari; subject names and digits stay as they are.");
    private static final int MAX_TOOL_ROUNDS = 4;
    private static final long TOTAL_MILLIS = 28_000;
    private static final int MAX_WAIT_SECONDS = 8;
    private static final Pattern EMOJI = Pattern.compile("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]");
    private static final DateTimeFormatter CALENDAR = DateTimeFormatter.ofPattern("EEE yyyy-MM-dd", Locale.ENGLISH);

    private final StudentTools tools;
    private final RuleBasedChatEngine rules;
    private final ObjectMapper json;
    private final HttpClient http;
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final String backupModel;
    private final String persona;

    public LlmChatEngine(StudentTools tools, RuleBasedChatEngine rules, ObjectMapper json,
                         @Value("${app.groq.api-key:}") String apiKey,
                         @Value("${app.groq.base-url}") String baseUrl,
                         @Value("${app.groq.model}") String model,
                         @Value("${app.groq.backup-model:}") String backupModel) {
        this.tools = tools;
        this.rules = rules;
        this.json = json;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.model = model;
        this.backupModel = backupModel;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        this.persona = loadPersona();
    }

    public boolean enabled() {
        return !apiKey.isBlank();
    }

    @Override
    public String mode() {
        return "ai";
    }

    @Override
    public ChatReply reply(long userId, String message, List<Turn> history) {
        long until = System.currentTimeMillis() + TOTAL_MILLIS;
        List<SubjectInfo> subjects = tools.subjects(userId);
        NumberCheck check = new NumberCheck(subjects, tools.today());
        ArrayNode messages = json.createArrayNode();
        messages.add(msg("system", persona + situation(subjects)));
        history.forEach(t -> messages.add(msg(t.fromStudent() ? "user" : "assistant", t.text())));
        Lang lang = Lang.of(message, history);
        messages.add(msg("system", LANGUAGE.get(lang))); // right before the question, so older messages in another language don't win
        messages.add(msg("user", message));

        Set<String> used = new LinkedHashSet<>();
        List<Action> actions = new ArrayList<>();
        Mood mood = Mood.NEUTRAL;
        boolean rewritten = false;
        boolean translated = false;
        for (int round = 0; round <= MAX_TOOL_ROUNDS + 1; round++) {
            JsonNode answer = ask(messages, round < MAX_TOOL_ROUNDS, until);
            JsonNode calls = answer.path("tool_calls");
            if (!calls.isArray() || calls.isEmpty()) {
                String text = clean(answer.path("content").asText(""));
                if (text.isBlank()) {
                    throw new AiUnavailable("empty AI reply");
                }
                Set<String> bad = check.unsupported(text);
                boolean wrongLanguage = lang.mismatch(text);
                if (actions.isEmpty() && claimsSaved(text)) { // Mate cannot save anything; the student must never think it is done
                    if (rewritten) {
                        throw new AiUnavailable("said it saved something");
                    }
                    rewritten = true;
                    messages.add(msg("assistant", text));
                    messages.add(msg("user", "(App check, not the student: nothing was saved, you cannot save. For new attendance totals call offer_totals, for one of today's classes offer_checkin; "
                            + "otherwise say honestly that you can't change it here. Do not mention this check.)"));
                    continue;
                }
                if (bad.isEmpty() && !translated && !rewritten && (wrongLanguage || INTERNAL.matcher(text).find())) {
                    translated = true; // asked once; an awkward reply is still better than none
                    messages.add(msg("assistant", text));
                    messages.add(msg("user", "(App check, not the student: " + (wrongLanguage ? "wrong language. " : "an internal field name is in your reply; use plain words. ") + LANGUAGE.get(lang) + " Say the same again, with the same numbers. Do not mention this check.)"));
                    continue;
                }
                if (bad.isEmpty()) {
                    if (!message.toLowerCase(Locale.ROOT).contains("code")) {
                        text = withNames(text, subjects);
                    }
                    if (!actions.isEmpty()) {
                        text += lang.english() ? "\nTap below to save it." : "\nNeeche tap karega tabhi save hoga.";
                    }
                    return new ChatReply(text, mode(), mood.wire(), List.copyOf(used), suggestions(used, lang.english()), List.copyOf(actions), null);
                }
                if (rewritten) {
                    throw new AiUnavailable("numbers not in the tool results, twice");
                }
                rewritten = true;
                messages.add(msg("assistant", text));
                messages.add(msg("user", "(App check, not the student: " + String.join(", ", bad) + " did not come from a tool result for that subject. "
                        + "Call the right tool if you need it, then answer the student again using only numbers copied from tool results. Do not mention this check.)"));
                continue;
            }
            fixYears(calls, message, history);
            Optional<ChatReply> worded = worded(userId, calls, subjects, message, history, lang.english());
            if (worded.isPresent()) {
                return worded.get();
            }
            if (calls.size() == 1 && "offer_checkin".equals(calls.path(0).path("function").path("name").asText())) {
                Optional<ChatReply> button = button(userId, parseArgs(calls.path(0).path("function").path("arguments").asText("{}")), subjects, lang.english());
                if (button.isPresent()) {
                    return button.get();
                }
            }
            if (calls.size() == 1 && used.isEmpty() && "days_off".equals(calls.path(0).path("function").path("name").asText())) {
                Optional<ChatReply> day = oneDay(userId, parseArgs(calls.path(0).path("function").path("arguments").asText("{}")), lang.english());
                if (day.isPresent()) {
                    return day.get();
                }
            }
            if (calls.size() == 1 && Set.of("gpa").containsAll(used)) {
                Optional<ChatReply> goal = goal(userId, calls.path(0).path("function"), lang.english());
                if (goal.isPresent()) {
                    return goal.get();
                }
            }
            ObjectNode turn = json.createObjectNode(); // only the fields the API needs back
            turn.put("role", "assistant");
            turn.set("tool_calls", calls);
            messages.add(turn);
            for (JsonNode c : calls) {
                String name = c.path("function").path("name").asText();
                JsonNode args = parseArgs(c.path("function").path("arguments").asText("{}"));
                Object result = "offer_checkin".equals(name) ? offer(userId, args, actions) : runToolSafely(userId, name, args);
                if (result instanceof SubjectAttendance s) {
                    mood = Mood.of(s);
                }
                JsonNode out = compact(json.valueToTree(result));
                if (!"offer_checkin".equals(name)) {
                    check.proof(args);
                }
                check.proof(out);
                used.add(name);
                ObjectNode toolMsg = json.createObjectNode();
                toolMsg.put("role", "tool");
                toolMsg.put("tool_call_id", c.path("id").asText());
                toolMsg.put("content", out.toString());
                messages.add(toolMsg);
            }
        }
        throw new AiUnavailable("too many tool rounds");
    }

    /** What the AI knows before any tool: today, a small calendar for "next Monday", and the subject names (no figures). */
    private String situation(List<SubjectInfo> subjects) {
        LocalDate today = tools.today();
        String calendar = IntStream.rangeClosed(1, 14).mapToObj(i -> CALENDAR.format(today.plusDays(i))).collect(Collectors.joining(", "));
        String list = subjects.isEmpty() ? "none yet (they can add data on the Your data page)"
                : subjects.stream().map(s -> s.code() + " = " + s.name()).collect(Collectors.joining("; "));
        return "\nToday: " + CALENDAR.format(today) + ". Coming days: " + calendar + ".\nTheir subjects: " + list + ".";
    }

    /** At most two short follow-ups that fit the answer; none after small talk. */
    private static List<String> suggestions(Set<String> used, boolean english) {
        if (used.isEmpty() || used.contains("offer_checkin")) {
            return List.of();
        }
        String first = used.iterator().next();
        return switch (first) {
            case "gpa", "gpa_target" -> List.of(english ? "what SGPA do I need for 8.5?" : "8.5 ke liye kitna SGPA chahiye?");
            case "marks_needed", "marks_plan" -> List.of(english ? "what's my CGPA?" : "mera CGPA kitna hai?");
            case "deadlines", "upcoming_exams" -> english ? List.of("when is my next exam?", "what's due this week?") : List.of("next exam kab hai?", "is week kya due hai?");
            case "days_off", "holidays" -> List.of(english ? "where can I bunk?" : "kahan bunk ki jagah hai?");
            case "today_classes", "week_timetable", "timetable_day" -> List.of(english ? "what can I bunk today?" : "aaj kya bunk kar sakte hain?");
            default -> english ? List.of("can I bunk tomorrow?", "which subject is at risk?") : List.of("kal bunk kar sakte hain?", "kaunsa subject risk pe hai?");
        };
    }

    private static final Pattern SAVED = Pattern.compile("^\\s*(?:updated|saved)\\b|\\b(?:done|ok|okay|i|i've|i have|it's|is|are|been|now|just|all) (?:\\w+ )?(?:updated|saved)\\b|\\b(?:(?:i(?:'ve| have)?|i just) (?:changed|set|marked|added)|(?:update|save|mark|set|add|change) (?:kar diya|kar di|ho gaya|ho gayi))\\b");
    private static final Pattern NOT_SAVED = Pattern.compile("\\b(?:not|nothing|can't|cannot|won't|isn't|hasn't|haven't|until|once|after|if|nahi|nahin|tabhi|jab)\\b");

    static boolean claimsSaved(String text) {
        for (String sentence : text.toLowerCase(Locale.ROOT).replace('\u2019', '\'').split("[.!?,\\n]+")) {
            if (SAVED.matcher(sentence).find() && !NOT_SAVED.matcher(sentence).find()) {
                return true;
            }
        }
        return false;
    }

    /** Java words these answers itself: a wrong word around a right number would be harmful, and several can come in one message. */
    private static final Set<String> JAVA_WORDED = Set.of("offer_totals", "offer_last_working_day", "offer_lab_count", "count_classes", "semester_outlook");
    private static final Pattern DAY_WORD = Pattern.compile("\\b(?:today|aaj|yesterday|tomorrow|kal|parso|mon|tue|wed|thu|fri|sat|sun)[a-z]*\\b");

    /**
     * New totals, the semester's last day and class counts. The AI only says which number or date belongs to which subject: what the
     * student did not type (or is not the current figure) is thrown away.
     */
    private Optional<ChatReply> worded(long userId, JsonNode calls, List<SubjectInfo> subjects, String message, List<Turn> history, boolean english) {
        List<JsonNode> mine = new ArrayList<>();
        calls.forEach(c -> {
            if (JAVA_WORDED.contains(name(c))) {
                mine.add(c);
            }
        });
        boolean offers = mine.stream().anyMatch(c -> name(c).startsWith("offer_"));
        if (mine.isEmpty() || (mine.size() < calls.size() && !offers)) {
            return Optional.empty(); // mixed with other lookups: the AI answers from all results together
        }
        Optional<ChatReply> end = offers ? Optional.empty() : rules.semesterEnd(userId, message, english);
        if (end.isPresent()) {
            return end.map(r -> RuleBasedChatEngine.join(List.of(r), mode()));
        }
        List<ChatReply> parts = new ArrayList<>();
        LocalDate lastDay = null;
        // "it's updated till 30 Dec, count both": the percentages came a message earlier, and the AI often only counts classes
        Optional<List<TotalsText.Ask>> carried = mine.stream().anyMatch(c -> "offer_totals".equals(name(c)) && !args(c).path("updates").isEmpty())
                ? Optional.empty() : rules.carried(userId, message, history);
        if (carried.isEmpty() && mine.stream().allMatch(c -> "offer_last_working_day".equals(name(c)))) { // figures next to the last day, which the AI skipped
            carried = rules.totalsIn(userId, message, List.of()).filter(x -> !x.isEmpty());
        }
        try {
            for (JsonNode c : mine) {
                if ("offer_last_working_day".equals(name(c))) {
                    LocalDate d = date(args(c).path("date"));
                    if (d != null && typed(d, message, history)) {
                        lastDay = d;
                        parts.add(rules.lastDay(userId, d, english));
                    }
                }
            }
            if (lastDay == null && (offers || carried.isPresent())) {
                lastDay = rules.lastDayIn(message).orElse(null); // the AI left it out
                if (lastDay != null) {
                    parts.add(rules.lastDay(userId, lastDay, english));
                }
            }
            if (carried.isPresent()) {
                parts.add(rules.totals(userId, carried.get(), List.of(), english));
                return Optional.of(RuleBasedChatEngine.join(parts, mode()));
            }
            for (JsonNode c : mine) {
                JsonNode a = args(c);
                String code = subjects.stream().map(SubjectInfo::code).filter(x -> x.equalsIgnoreCase(a.path("subjectCode").asText("").trim())).findFirst().orElse(null);
                if (code == null && !a.path("subjectCode").asText("").isBlank()) {
                    continue; // not one of their subjects
                }
                switch (name(c)) {
                    case "offer_lab_count" -> {
                        int n = a.path("countsAs").asInt(0);
                        if (code != null && message.toLowerCase(Locale.ROOT).matches("(?s).*\\b(?:" + n + "|one|two|three|four|ek|do|teen|char|chaar|double)\\b.*")) {
                            parts.add(rules.labCount(userId, code, n, english));
                        }
                    }
                    case "count_classes" -> {
                        LocalDate to = date(a.path("to"));
                        if (RuleBasedChatEngine.asksWhatIsLeft(message)) {
                            parts.add(rules.outlook(userId, code, to != null && to.isAfter(tools.today()) ? to : lastDay, english));
                        } else if (to != null || lastDay != null) {
                            parts.add(rules.count(userId, code, date(a.path("from")), rules.countTo(message, to == null || (lastDay != null && to.isAfter(lastDay)) ? lastDay : to), english));
                        }
                    }
                    case "semester_outlook" -> {
                        LocalDate until = date(a.path("until"));
                        until = until != null && typed(until, message, history) ? until : rules.aheadIn(message);
                        parts.add(rules.outlook(userId, code, until == null ? lastDay : until, english));
                    }
                    default -> { }
                }
            }
            totals(userId, mine, subjects, message, history, lastDay, english).ifPresent(parts::add);
        } catch (CampusMateException e) {
            if (parts.isEmpty()) {
                return Optional.empty(); // "no timetable yet": the tool result tells the AI
            }
        }
        if (parts.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(RuleBasedChatEngine.join(parts, mode()));
    }

    /** The AI writes full dates and gets the year of "5 jan" wrong around New Year. The student's own words decide, else the nearest such day. */
    private void fixYears(JsonNode calls, String message, List<Turn> history) {
        LocalDate today = tools.today();
        List<LocalDate> spoken = SpokenDate.all(history.stream().filter(Turn::fromStudent).map(Turn::text).collect(Collectors.joining(" ; ")) + " ; " + message, today);
        for (JsonNode c : calls) {
            if (c.path("function") instanceof ObjectNode f) {
                JsonNode args = args(c);
                fixYears(args, spoken, today);
                f.put("arguments", args.toString());
            }
        }
    }

    private static void fixYears(JsonNode n, List<LocalDate> spoken, LocalDate today) {
        if (n instanceof ObjectNode o) {
            for (String key : List.of("date", "from", "to", "until")) {
                LocalDate d = date(o.path(key));
                if (d != null) {
                    o.put(key, spoken.stream().filter(x -> x.getMonth() == d.getMonth() && x.getDayOfMonth() == d.getDayOfMonth()).reduce((a, b) -> b)
                            .orElseGet(() -> SpokenDate.nearest(d, today)).toString());
                }
            }
        }
        n.forEach(x -> fixYears(x, spoken, today));
    }

    private static String name(JsonNode call) {
        return call.path("function").path("name").asText();
    }

    private JsonNode args(JsonNode call) {
        return parseArgs(call.path("function").path("arguments").asText("{}"));
    }

    private static LocalDate date(JsonNode n) {
        try {
            return n.asText("").isBlank() ? null : LocalDate.parse(n.asText().trim());
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }

    /** A date to save must be one the student gave: its day number, or a word like "today" or "Friday". */
    private boolean typed(LocalDate d, String message, List<Turn> history) {
        String all = history.stream().filter(Turn::fromStudent).map(Turn::text).collect(Collectors.joining(" ; ")) + " ; " + message;
        return SpokenDate.all(all, tools.today()).contains(d) || TotalsText.typed(message, history).contains(d.getDayOfMonth()) || DAY_WORD.matcher(all.toLowerCase(Locale.ROOT)).find();
    }

    private Optional<ChatReply> totals(long userId, List<JsonNode> calls, List<SubjectInfo> subjects, String message, List<Turn> history, LocalDate lastDay, boolean english) {
        List<TotalsText.Ask> asks = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        Set<Integer> typed = TotalsText.typed(message, history);
        Set<BigDecimal> percents = TotalsText.percents(message, history);
        LocalDate said = SpokenDate.all(message, tools.today()).stream().reduce((a, b) -> b).orElse(lastDay); // the AI sometimes leaves the date out
        List<JsonNode> mine = calls.stream().filter(c -> "offer_totals".equals(name(c))).toList();
        for (JsonNode c : mine) {
            for (JsonNode u : args(c).path("updates")) {
                String code = u.path("subjectCode").asText("").trim();
                Optional<SubjectInfo> s = subjects.stream().filter(x -> x.code().equalsIgnoreCase(code)).findFirst();
                if (s.isEmpty()) {
                    if (!code.isEmpty() && message.toLowerCase(Locale.ROOT).contains(code.toLowerCase(Locale.ROOT))) {
                        unknown.add(code);
                    }
                    continue;
                }
                BigDecimal percent = u.path("percent").isNumber() ? u.path("percent").decimalValue().stripTrailingZeros() : null;
                LocalDate until = date(u.path("until"));
                asks.add(new TotalsText.Ask(s.get().code(), update(userId, s.get().code(), u, typed), percent != null && percents.contains(percent) ? percent : null,
                        until != null && typed(until, message, history) ? until : said));
            }
        }
        boolean nothingYet = mine.size() == 1 && args(mine.get(0)).path("updates").isEmpty(); // "update my attendance": Java asks for the rest
        if ((asks.isEmpty() && !nothingYet) || asks.size() > 20) {
            return Optional.empty(); // the tool result below tells the AI what is missing
        }
        return Optional.of(rules.totals(userId, asks, unknown, english));
    }

    private TotalsUpdate update(long userId, String code, JsonNode u, Set<Integer> typed) {
        if (u.hasNonNull("attended") && u.hasNonNull("total")) {
            Set<Integer> ok = new HashSet<>(typed);
            tools.attendanceSummary(userId).subjects().stream().filter(x -> x.subjectCode().equals(code)).forEach(x -> ok.addAll(List.of(x.attended(), x.total())));
            int a = u.path("attended").asInt(-1), t = u.path("total").asInt(-1);
            return ok.contains(a) && ok.contains(t) ? TotalsUpdate.set(a, t) : null;
        }
        int a = u.path("addAttended").asInt(0), t = u.path("addTotal").asInt(0);
        boolean real = (a != 0 || t != 0) && (a == 0 || typed.contains(a)) && (t == 0 || typed.contains(t));
        return real && a >= 0 && t >= 0 ? TotalsUpdate.add(a, t) : null;
    }

    /** The usual case, one class: Java words the reply itself, so it can never sound as if the class is already saved. */
    private Optional<ChatReply> button(long userId, JsonNode args, List<SubjectInfo> subjects, boolean english) {
        String code = args.path("subjectCode").asText("");
        String status = args.path("status").asText("").toUpperCase(Locale.ROOT);
        if (subjects.stream().noneMatch(s -> s.code().equalsIgnoreCase(code)) || !Set.of("WENT", "BUNKED", "CANCELLED").contains(status)) {
            return Optional.empty();
        }
        ChatReply r = rules.confirm(userId, code, CheckinStatus.valueOf(status), english);
        return Optional.of(new ChatReply(r.reply(), mode(), r.mood(), List.of("offer_checkin"), List.of(), r.actions(), null));
    }

    /** A target CGPA: Java picks the right plan for the data there is, and words it. */
    private Optional<ChatReply> goal(long userId, JsonNode function, boolean english) {
        JsonNode args = parseArgs(function.path("arguments").asText("{}"));
        String name = function.path("name").asText();
        if (!"cgpa_goal".equals(name) && !("marks_plan".equals(name) && args.hasNonNull("targetCgpa"))) {
            return Optional.empty();
        }
        try {
            ChatReply r = rules.goal(userId, new BigDecimal(args.path("targetCgpa").asText("")), english);
            return Optional.of(new ChatReply(r.reply(), mode(), r.mood(), r.toolsUsed(), List.of(), List.of(), null));
        } catch (NumberFormatException | CampusMateException e) {
            return Optional.empty(); // the tool call below tells the AI what is wrong
        }
    }

    /** One day: Java's own yes or no. Empty for a range, a bad date or missing data, which the AI then handles. */
    private Optional<ChatReply> oneDay(long userId, JsonNode args, boolean english) {
        String from = args.path("from").asText(""), to = args.path("to").asText("");
        if (!from.equals(to)) {
            return Optional.empty();
        }
        try {
            ChatReply r = rules.day(userId, LocalDate.parse(from), english);
            return Optional.of(new ChatReply(r.reply(), mode(), r.mood(), r.toolsUsed(), suggestions(Set.of("days_off"), english), List.of(), null));
        } catch (java.time.format.DateTimeParseException | CampusMateException e) {
            return Optional.empty();
        }
    }

    /** Prepares the button only. The class is marked when the student taps it. */
    private Object offer(long userId, JsonNode args, List<Action> actions) {
        try {
            RuleBasedChatEngine.Offer o = rules.offer(userId, args.path("subjectCode").asText(""),
                    CheckinStatus.valueOf(args.path("status").asText("").toUpperCase(Locale.ROOT)));
            if (o.action() == null) {
                return Map.of("buttonShown", false, "reason", "No class of this subject on today's timetable. Other days: the Attendance page.");
            }
            actions.add(o.action());
            return o.after() == null ? Map.of("buttonShown", true, "saved", false) : Map.of("buttonShown", true, "saved", false, "afterTheTap", o.after());
        } catch (IllegalArgumentException e) {
            return Map.of("error", "status must be WENT, BUNKED or CANCELLED");
        } catch (CampusMateException e) {
            return Map.of("error", e.getMessage());
        }
    }

    /** Null fields and database ids only cost tokens. */
    private static JsonNode compact(JsonNode n) {
        if (n instanceof ObjectNode o) {
            List<String> drop = new ArrayList<>();
            o.fields().forEachRemaining(f -> {
                if (f.getValue().isNull() || "id".equals(f.getKey())) {
                    drop.add(f.getKey());
                } else {
                    compact(f.getValue());
                }
            });
            o.remove(drop);
            String feel = switch (o.path("status").asText("")) {
                case "SAFE" -> "comfortable";
                case "WARNING" -> "tight, few bunks left";
                case "DANGER" -> "below the rule";
                default -> null;
            };
            if (feel != null) { // a code like DANGER would end up in the reply
                o.put("status", feel);
            }
        } else if (n.isArray()) {
            n.forEach(LlmChatEngine::compact);
        }
        return n;
    }

    /** A bad argument from the model becomes an error message it can recover from, not a fallback for the whole reply. */
    private Object runToolSafely(long userId, String name, JsonNode args) {
        try {
            return runTool(userId, name, args);
        } catch (java.time.format.DateTimeParseException | NumberFormatException | ArithmeticException e) {
            return Map.of("error", "Invalid argument for " + name + ". Use dates like 2026-12-20 and plain numbers.");
        } catch (CampusMateException e) {
            return Map.of("error", e.getMessage()); // "no data yet", "unknown subject": Mate tells the student
        }
    }

    private static String blankToNull(String s) {
        return s.isBlank() ? null : s;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** The only tools the AI may call, all for the signed-in user. Unknown names are refused. */
    private Object runTool(long userId, String name, JsonNode a) {
        return switch (name) {
            case "attendance_summary" -> tools.attendanceSummary(userId);
            case "safe_to_skip" -> tools.safeToSkip(userId, a.path("subjectCode").asText());
            case "what_if" -> tools.whatIf(userId, a.path("subjectCode").asText(), clamp(a.path("attendNext").asInt(0), 0, 200), clamp(a.path("missNext").asInt(0), 0, 200));
            case "days_off" -> daysOff(userId, LocalDate.parse(a.path("from").asText()), LocalDate.parse(a.path("to").asText()));
            case "today_classes" -> tools.todayClasses(userId);
            case "week_timetable" -> tools.weekTimetable(userId);
            case "deadlines" -> tools.deadlines(userId, clamp(a.path("days").asInt(14), 1, 365));
            case "upcoming_exams" -> tools.upcomingExams(userId);
            case "gpa" -> tools.gpa(userId);
            case "cgpa_goal" -> tools.degreePlan(userId, new BigDecimal(a.path("targetCgpa").asText("0")));
            case "gpa_target" -> tools.gpaTarget(userId, new BigDecimal(a.path("targetCgpa").asText("0")), clamp(a.path("nextSemCredits").asInt(20), 1, 60));
            case "marks_needed" -> tools.marksNeeded(userId, a.path("subjectCode").asText(""), a.path("grade").asText(""));
            case "marks_plan" -> a.hasNonNull("targetSgpa")
                    ? tools.marksPlan(userId, null, new BigDecimal(a.path("targetSgpa").asText("0")))
                    : tools.marksPlan(userId, new BigDecimal(a.path("targetCgpa").asText("0")), null);
            case "pending_checkins" -> tools.pendingCheckins(userId);
            case "timetable_day" -> tools.timetableDay(userId, LocalDate.parse(a.path("date").asText()));
            case "attendance_history" -> tools.attendanceHistory(userId, a.path("subjectCode").asText(""));
            case "holidays" -> tools.holidays(userId);
            case "my_rules" -> tools.myRules(userId);
            case "count_classes" -> tools.countClasses(userId, blankToNull(a.path("subjectCode").asText("")), date(a.path("from")),
                    date(a.path("to")) == null ? tools.today() : date(a.path("to")));
            case "semester_outlook" -> tools.outlook(userId, blankToNull(a.path("subjectCode").asText("")), date(a.path("until")));
            case "offer_last_working_day" -> Map.of("error", "Ask for the date of the last working day.");
            case "offer_lab_count" -> Map.of("error", "Ask which subject's lab, and how many attendances one lab counts as.");
            case "offer_totals" -> Map.of("error", "No known subject in updates. Ask which of their subjects they mean, and for classes attended out of total.");
            default -> Map.of("error", "There is no tool called " + name + ".");
        };
    }

    private Object daysOff(long userId, LocalDate from, LocalDate to) {
        return to.isAfter(from.plusDays(31)) ? Map.of("error", "At most 31 days at a time.") : daysView(tools.daysOff(userId, from, to), tools.subjects(userId));
    }

    record DayClass(String subjectCode, String subjectName, LocalTime start, Integer spareBunks) {
    }

    record DayView(LocalDate date, String wholeDayOff, List<DayClass> dontSkip, List<DayClass> hasSpareBunks) {
    }

    record DaysView(LocalDate from, LocalDate to, int requiredPercent, List<LocalDate> fullDaysOff, List<DayView> days, String note) {
    }

    /**
     * The planner marks every class ATTEND on a day that cannot be completely free, also those with bunks to spare. The AI read
     * that as "attend all three", so Java sorts the classes here. The figures are the planner's own.
     */
    static DaysView daysView(PlannerResult plan, List<SubjectInfo> subjects) {
        Map<String, String> names = subjects.stream().collect(Collectors.toMap(SubjectInfo::code, s -> s.name() == null ? s.code() : s.name(), (a, b) -> a));
        Map<String, Integer> spare = plan.perSubject().stream().collect(Collectors.toMap(SubjectBudget::subjectCode, SubjectBudget::remainingBudget, (a, b) -> a));
        List<DayView> days = plan.days().stream().map(d -> {
            boolean off = plan.fullDaysOff().contains(d.date());
            List<DayClass> stay = new ArrayList<>(), free = new ArrayList<>();
            d.classes().forEach(c -> {
                int left = spare.getOrDefault(c.subjectCode(), 0);
                boolean skippable = off || left >= c.countsAs();
                (skippable ? free : stay).add(new DayClass(c.subjectCode(), names.getOrDefault(c.subjectCode(), c.subjectCode()), c.start(), off || !skippable ? null : left));
            });
            return new DayView(d.date(), off ? "YES" : "NO, only some classes", stay, free);
        }).toList();
        boolean few = days.size() <= 2; // for a longer range the full days off are the answer; the rest only confuses
        return new DaysView(plan.from(), plan.to(), plan.requiredPercent(), plan.fullDaysOff(), few ? days : List.of(),
                days.isEmpty() ? "No classes in this range." : few ? "Say yes only if wholeDayOff is YES." : "Every other class day has at least one class not to skip. Ask for one date to see which.");
    }

    /** The main model first, then the backup model when the main one is busy, slow or answers badly. */
    private JsonNode ask(ArrayNode messages, boolean allowTools, long until) {
        try {
            return call(body(model, messages, allowTools), until);
        } catch (AiUnavailable e) {
            if (backupModel == null || backupModel.isBlank() || "HTTP 401".equals(e.getMessage())) {
                throw e;
            }
            try {
                return call(body(backupModel, messages, allowTools), until);
            } catch (AiUnavailable e2) {
                // Both busy: the free limit is per minute, so a few seconds' wait beats a basic answer.
                AiUnavailable sooner = e.retryAfterSeconds <= e2.retryAfterSeconds ? e : e2;
                if (sooner.retryAfterSeconds > MAX_WAIT_SECONDS) {
                    throw e2;
                }
                pause(sooner.retryAfterSeconds);
                return call(body(sooner == e ? model : backupModel, messages, allowTools), until);
            }
        }
    }

    /** Overridden in tests. */
    void pause(int seconds) {
        try {
            Thread.sleep(seconds * 1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiUnavailable("interrupted");
        }
    }

    private ObjectNode body(String name, ArrayNode messages, boolean allowTools) {
        ObjectNode body = json.createObjectNode();
        body.put("model", name);
        body.put("temperature", 0.5);
        body.put("max_completion_tokens", 1500); // includes the model's own thinking
        if (name.contains("gpt-oss")) {
            body.put("reasoning_effort", "medium");
            body.put("include_reasoning", false);
        }
        body.set("messages", messages);
        body.set("tools", toolSchemas());
        body.put("tool_choice", allowTools ? "auto" : "none");
        return body;
    }

    /** One request to the AI. Overridden in tests. */
    JsonNode call(ObjectNode body, long until) {
        long left = Math.min(15_000, until - System.currentTimeMillis());
        if (left < 1_000) {
            throw new AiUnavailable("out of time");
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                .timeout(Duration.ofMillis(left))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        try {
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            log.debug("Groq {} {}: {}", res.statusCode(), body.path("model").asText(), res.headers().map().entrySet().stream()
                    .filter(h -> h.getKey().startsWith("x-ratelimit") || h.getKey().equals("retry-after")).toList());
            if (res.statusCode() != 200) {
                int wait = res.headers().firstValue("retry-after").filter(v -> v.matches("\\d{1,6}")).map(Integer::parseInt).orElse(Integer.MAX_VALUE);
                throw new AiUnavailable("HTTP " + res.statusCode(), wait);
            }
            return json.readTree(res.body()).path("choices").path(0).path("message");
        } catch (IOException e) {
            throw new AiUnavailable("call failed: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiUnavailable("interrupted");
        }
    }

    private ArrayNode toolSchemas() {
        ArrayNode list = json.createArrayNode();
        list.add(tool("attendance_summary", "All subjects with attended, total, percent, status, canSkip, mustAttend.", null));
        list.add(tool("safe_to_skip", "One subject's attendance and how many classes can be skipped.", params("subjectCode", "string")));
        list.add(tool("what_if", "Attendance after attending or missing more classes.",
                params("subjectCode", "string", "attendNext", "integer", "missNext", "integer")));
        list.add(tool("days_off", "Which days in a range can be taken fully off, and for each day the classes not to skip and those with spare bunks. Same from and to for one day. At most 31 days.", params("from", "string", "to", "string")));
        list.add(tool("today_classes", "Today's classes with NOW/NEXT/DONE/LATER.", null));
        list.add(tool("week_timetable", "The weekly timetable.", null));
        list.add(tool("deadlines", "Deadlines due within N days.", params("days", "integer")));
        list.add(tool("upcoming_exams", "Upcoming exams with days left.", null));
        list.add(tool("gpa", "SGPA per semester and CGPA.", null));
        list.add(tool("cgpa_goal", "How to reach, keep or maintain a target CGPA. Use this for every CGPA goal.", params("targetCgpa", "number")));
        list.add(tool("gpa_target", "SGPA needed in the next semester for a target CGPA. Only if they give next semester's credits.", params("targetCgpa", "number", "nextSemCredits", "integer")));
        list.add(tool("marks_needed", "End-semester exam marks needed in one subject of the current semester for a grade (O, A+, A, B+, B, C, P), given the internal marks.",
                params("subjectCode", "string", "grade", "string")));
        list.add(tool("marks_plan", "Cheapest grade per subject this semester to reach a target SGPA, with exam marks needed.",
                params("targetSgpa", "number")));
        list.add(tool("pending_checkins", "Past classes not yet marked as went/bunked/cancelled.", null));
        list.add(tool("timetable_day", "Classes on one date, and whether it is a holiday.", params("date", "string")));
        list.add(tool("attendance_history", "The last classes marked one by one, with dates. subjectCode may be empty for all.", params("subjectCode", "string")));
        list.add(tool("holidays", "Coming holidays.", null));
        list.add(tool("my_rules", "The attendance percent they must keep.", null));
        ObjectNode offer = params("subjectCode", "string", "status", "string");
        ((ObjectNode) offer.path("properties").path("status")).putArray("enum").add("WENT").add("BUNKED").add("CANCELLED");
        list.add(tool("offer_checkin", "Show a button to mark today's class. Only when the student says they went, bunked, are bunking, or it was cancelled.", offer));
        ObjectNode count = params("subjectCode", "string", "from", "string", "to", "string");
        count.putArray("required").add("to");
        list.add(tool("count_classes", "How many classes were or will be held between two dates. subjectCode empty = all subjects. from empty = since their totals were last updated. When they also gave a percentage to save, use offer_totals instead.", count));
        ObjectNode outlook = params("subjectCode", "string", "until", "string");
        outlook.putArray("required");
        list.add(tool("semester_outlook", "Classes left until a date (empty = the last working day), the highest percent still possible, how many must be attended and can be missed. Also for 'when does the sem end'. subjectCode empty = all.", outlook));
        list.add(tool("offer_last_working_day", "Button to save the last working day of the semester. Whenever they say when the semester or classes end or ended.", params("date", "string")));
        list.add(tool("offer_lab_count", "Button to save how many attendances one lab session of a subject counts as.", params("subjectCode", "string", "countsAs", "integer")));
        ObjectNode totals = params("updates", "array");
        ObjectNode item = params("subjectCode", "string", "attended", "integer", "total", "integer", "addAttended", "integer", "addTotal", "integer", "percent", "number", "until", "string");
        item.putArray("required").add("subjectCode");
        ((ObjectNode) totals.path("properties").path("updates")).set("items", item);
        list.add(tool("offer_totals", "Show buttons to update attendance totals. Whenever the student tells new attendance or asks to update it, also with only a percentage. Copy only numbers they typed, never calculate. "
                + "'43 out of 49': attended 43, total 49. 'she gave me 3 classes': addAttended 3. 'I went to 2 more': addAttended 2, addTotal 2. Only '87%': percent 87, the app counts the classes itself. until = the date their figures are from, if they gave one, also when it comes in a later message (repeat the percents then). No subject or numbers yet: an empty list.", totals));
        return list;
    }

    private ObjectNode tool(String name, String description, ObjectNode parameters) {
        ObjectNode fn = json.createObjectNode();
        fn.put("name", name);
        fn.put("description", description);
        fn.set("parameters", parameters == null ? params() : parameters);
        ObjectNode t = json.createObjectNode();
        t.put("type", "function");
        t.set("function", fn);
        return t;
    }

    private ObjectNode params(String... nameType) {
        ObjectNode p = json.createObjectNode();
        p.put("type", "object");
        ObjectNode props = p.putObject("properties");
        ArrayNode required = p.putArray("required");
        for (int i = 0; i + 1 < nameType.length; i += 2) {
            props.putObject(nameType[i]).put("type", nameType[i + 1]);
            required.add(nameType[i]);
        }
        return p;
    }

    private ObjectNode msg(String role, String content) {
        ObjectNode m = json.createObjectNode();
        m.put("role", role);
        m.put("content", content);
        return m;
    }

    private JsonNode parseArgs(String raw) {
        try {
            return json.readTree(raw.isBlank() ? "{}" : raw);
        } catch (IOException e) {
            throw new AiUnavailable("bad tool arguments");
        }
    }

    /** No emojis, ever (student's rule), no markdown marks, plain spaces and hyphens, trimmed. */
    /** This model sometimes sends two drafts glued together ("...laga le.Thoda padh..."). */
    private static final Pattern GLUED = Pattern.compile("(?<=(?:\\p{Ll}{2}|\\d%)[.!?])(?=\\p{Lu}\\p{Ll}*\\s)");

    private static String oneDraft(String text) {
        Matcher m = GLUED.matcher(text);
        if (!m.find()) {
            return text;
        }
        int at = m.start();
        boolean second = at >= 25 && text.length() - at >= at / 2 && at >= (text.length() - at) / 2; // similar length: the same answer twice
        return second ? text.substring(0, at) : text.substring(0, at) + " " + oneDraft(text.substring(at));
    }

    /** Friends say "Computer Networks", not "CS304". */
    static String withNames(String text, List<SubjectInfo> subjects) {
        for (SubjectInfo s : subjects) {
            if (s.name() == null || s.name().isBlank() || s.name().equalsIgnoreCase(s.code())) {
                continue;
            }
            String code = Pattern.quote(s.code());
            text = text.replaceAll("(?i)\\s*\\(" + code + "\\)", "")
                    .replaceAll("(?i)(?<![\\p{L}\\d])" + code + "(?![\\p{L}\\d])", Matcher.quoteReplacement(s.name()));
        }
        return text;
    }

    static String clean(String raw) {
        String text = oneDraft(raw);
        return EMOJI.matcher(text).replaceAll("").replaceFirst("(?i)^\\s*error:\\s*", "").replaceAll("\\*\\*|__|`", "").replaceAll("(?m)^#+\\s*", "")
                .replace('\u202F', ' ').replace('\u00A0', ' ').replace('\u2011', '-').replaceAll("[ \\t]{2,}", " ").replaceAll("\\n{3,}", "\n\n").trim();
    }

    private static String loadPersona() {
        try (InputStream in = new ClassPathResource("mate-persona.md").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "You are Mate, a friendly college buddy. Use only tool results for numbers. No emojis.";
        }
    }
}
