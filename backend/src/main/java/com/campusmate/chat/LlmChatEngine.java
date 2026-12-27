package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.CheckinStatus;
import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.AttendanceDtos.SubjectInfo;
import com.campusmate.chat.ChatDtos.Action;
import com.campusmate.chat.ChatDtos.ChatReply;
import com.campusmate.chat.ChatDtos.Turn;
import com.campusmate.chat.ChatService.AiUnavailable;
import com.campusmate.common.CampusMateException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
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
        messages.add(msg("user", message));

        Set<String> used = new LinkedHashSet<>();
        List<Action> actions = new ArrayList<>();
        Mood mood = Mood.NEUTRAL;
        boolean rewritten = false;
        for (int round = 0; round <= MAX_TOOL_ROUNDS + 1; round++) {
            JsonNode answer = ask(messages, round < MAX_TOOL_ROUNDS, until);
            JsonNode calls = answer.path("tool_calls");
            if (!calls.isArray() || calls.isEmpty()) {
                String text = clean(answer.path("content").asText(""));
                if (text.isBlank()) {
                    throw new AiUnavailable("empty AI reply");
                }
                Set<String> bad = check.unsupported(text);
                if (bad.isEmpty()) {
                    if (!message.toLowerCase(Locale.ROOT).contains("code")) {
                        text = withNames(text, subjects);
                    }
                    if (!actions.isEmpty()) {
                        text += "\nNeeche tap karega tabhi save hoga.";
                    }
                    return new ChatReply(text, mode(), mood.wire(), List.copyOf(used), suggestions(used), List.copyOf(actions), null);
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
            if (calls.size() == 1 && "offer_checkin".equals(calls.path(0).path("function").path("name").asText())) {
                Optional<ChatReply> button = button(userId, parseArgs(calls.path(0).path("function").path("arguments").asText("{}")), subjects);
                if (button.isPresent()) {
                    return button.get();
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
    private static List<String> suggestions(Set<String> used) {
        if (used.isEmpty() || used.contains("offer_checkin")) {
            return List.of();
        }
        String first = used.iterator().next();
        return switch (first) {
            case "gpa", "gpa_target" -> List.of("8.5 ke liye kitna SGPA chahiye?");
            case "marks_needed", "marks_plan" -> List.of("mera CGPA kitna hai?");
            case "deadlines", "upcoming_exams" -> List.of("next exam kab hai?", "is week kya due hai?");
            case "days_off", "holidays" -> List.of("kahan bunk ki jagah hai?");
            case "today_classes", "week_timetable", "timetable_day" -> List.of("aaj kya bunk kar sakte hain?");
            default -> List.of("kal bunk kar sakte hain?", "kaunsa subject risk pe hai?");
        };
    }

    /** The usual case, one class: Java words the reply itself, so it can never sound as if the class is already saved. */
    private Optional<ChatReply> button(long userId, JsonNode args, List<SubjectInfo> subjects) {
        String code = args.path("subjectCode").asText("");
        String status = args.path("status").asText("").toUpperCase(Locale.ROOT);
        if (subjects.stream().noneMatch(s -> s.code().equalsIgnoreCase(code)) || !Set.of("WENT", "BUNKED", "CANCELLED").contains(status)) {
            return Optional.empty();
        }
        ChatReply r = rules.confirm(userId, code, CheckinStatus.valueOf(status), args.path("english").asBoolean(false));
        return Optional.of(new ChatReply(r.reply(), mode(), r.mood(), List.of("offer_checkin"), List.of(), r.actions(), null));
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
            default -> Map.of("error", "There is no tool called " + name + ".");
        };
    }

    private Object daysOff(long userId, LocalDate from, LocalDate to) {
        return to.isAfter(from.plusDays(31)) ? Map.of("error", "At most 31 days at a time.") : tools.daysOff(userId, from, to);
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
        list.add(tool("days_off", "Which days in a range can be taken fully off, and per class SKIP_OK or ATTEND. Same from and to for one day. At most 31 days.", params("from", "string", "to", "string")));
        list.add(tool("today_classes", "Today's classes with NOW/NEXT/DONE/LATER.", null));
        list.add(tool("week_timetable", "The weekly timetable.", null));
        list.add(tool("deadlines", "Deadlines due within N days.", params("days", "integer")));
        list.add(tool("upcoming_exams", "Upcoming exams with days left.", null));
        list.add(tool("gpa", "SGPA per semester and CGPA.", null));
        list.add(tool("gpa_target", "SGPA needed in the next semester for a target CGPA. Only if they give next semester's credits.", params("targetCgpa", "number", "nextSemCredits", "integer")));
        list.add(tool("marks_needed", "End-semester exam marks needed in one subject of the current semester for a grade (O, A+, A, B+, B, C, P), given the internal marks.",
                params("subjectCode", "string", "grade", "string")));
        list.add(tool("marks_plan", "Cheapest grade per subject this semester to reach a target. Use for \"I want 8.5 CGPA\"; give targetCgpa or SGPA (targetSgpa), with exam marks needed.",
                optional("targetCgpa", "number", "targetSgpa", "number")));
        list.add(tool("pending_checkins", "Past classes not yet marked as went/bunked/cancelled.", null));
        list.add(tool("timetable_day", "Classes on one date, and whether it is a holiday.", params("date", "string")));
        list.add(tool("attendance_history", "The last classes marked one by one, with dates. subjectCode may be empty for all.", params("subjectCode", "string")));
        list.add(tool("holidays", "Coming holidays.", null));
        list.add(tool("my_rules", "The attendance percent they must keep.", null));
        ObjectNode offer = params("subjectCode", "string", "status", "string", "english", "boolean");
        ((ObjectNode) offer.path("properties").path("status")).putArray("enum").add("WENT").add("BUNKED").add("CANCELLED");
        list.add(tool("offer_checkin", "Show a button to mark today's class. Only when the student says they went, bunked, are bunking, or it was cancelled. english = true only when they wrote in English.", offer));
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

    private ObjectNode optional(String... nameType) {
        ObjectNode p = params(nameType);
        p.remove("required");
        return p;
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
        return EMOJI.matcher(text).replaceAll("").replaceAll("\\*\\*|__|`", "").replaceAll("(?m)^#+\\s*", "")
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
