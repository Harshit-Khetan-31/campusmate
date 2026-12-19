package com.campusmate.chat;

import com.campusmate.chat.ChatDtos.ChatReply;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Mate with an AI (Groq, OpenAI-compatible) using our own tool loop over plain {@link HttpClient}.
 * The AI only chooses tools from {@link StudentTools} and words the reply; Java computes every number.
 * Any failure (no key, timeout, bad output, a number not found in the tool results) throws, and {@link ChatService}
 * falls back to the rule-based Mate.
 */
@Component
public class LlmChatEngine implements ChatEngine {

    private static final int MAX_TOOL_ROUNDS = 3;
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final Pattern NUMBER = Pattern.compile("(?<![\\d.])\\d+(?:\\.\\d+)?");
    private static final Pattern EMOJI = Pattern.compile("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]");

    private final StudentTools tools;
    private final RuleBasedChatEngine rules;
    private final ObjectMapper json;
    private final HttpClient http;
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final String persona;

    public LlmChatEngine(StudentTools tools, RuleBasedChatEngine rules, ObjectMapper json,
                         @Value("${app.groq.api-key:}") String apiKey,
                         @Value("${app.groq.base-url}") String baseUrl,
                         @Value("${app.groq.model}") String model) {
        this.tools = tools;
        this.rules = rules;
        this.json = json;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.model = model;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        this.persona = loadPersona();
    }

    public boolean enabled() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    public String mode() {
        return "ai";
    }

    @Override
    public ChatReply reply(long userId, String message) {
        Optional<ChatReply> forced = rules.mustHandle(userId, message);
        if (forced.isPresent()) {
            return forced.get();
        }
        ArrayNode messages = json.createArrayNode();
        messages.add(msg("system", persona + "\nToday is " + tools.today() + " (" + tools.today().getDayOfWeek() + ")."));
        messages.add(msg("user", message));

        List<String> used = new ArrayList<>();
        // Evidence = tool results, the tool arguments the model chose, and today's date. Not the student's own message.
        StringBuilder toolOutput = new StringBuilder(tools.today().toString()).append(' ');
        Mood mood = Mood.NEUTRAL;
        for (int round = 0; round <= MAX_TOOL_ROUNDS; round++) {
            JsonNode answer = call(messages, round < MAX_TOOL_ROUNDS);
            JsonNode calls = answer.path("tool_calls");
            if (!calls.isArray() || calls.isEmpty()) {
                String text = clean(answer.path("content").asText(""));
                if (text.isBlank()) {
                    throw new IllegalStateException("empty AI reply");
                }
                checkNumbers(text, toolOutput.toString());
                return new ChatReply(text, mode(), mood.wire(), List.copyOf(new LinkedHashSet<>(used)),
                        List.of("how's my attendance?", "what's pending?", "plan my days off"), List.of());
            }
            messages.add(answer);
            for (JsonNode c : calls) {
                String name = c.path("function").path("name").asText();
                JsonNode args = parseArgs(c.path("function").path("arguments").asText("{}"));
                toolOutput.append(args).append(' ');
                Object result = runToolSafely(userId, name, args);
                if (result instanceof com.campusmate.attendance.AttendanceDtos.SubjectAttendance s) {
                    mood = Mood.of(s);
                }
                String out = json.valueToTree(result).toString();
                toolOutput.append(out).append(' ');
                used.add(name);
                ObjectNode toolMsg = json.createObjectNode();
                toolMsg.put("role", "tool");
                toolMsg.put("tool_call_id", c.path("id").asText());
                toolMsg.put("content", out);
                messages.add(toolMsg);
            }
        }
        throw new IllegalStateException("too many tool rounds");
    }

    /** A bad argument from the model becomes an error message it can recover from, not a fallback for the whole reply. */
    private Object runToolSafely(long userId, String name, JsonNode args) {
        try {
            return runTool(userId, name, args);
        } catch (java.time.format.DateTimeParseException | NumberFormatException | ArithmeticException e) {
            return java.util.Map.of("error", "Invalid argument for " + name + ". Use dates like 2026-12-20 and plain numbers.");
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
            case "days_off" -> tools.daysOff(userId, LocalDate.parse(a.path("from").asText()), LocalDate.parse(a.path("to").asText()));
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
            default -> throw new IllegalArgumentException("unknown tool " + name);
        };
    }

    private JsonNode call(ArrayNode messages, boolean allowTools) {
        ObjectNode body = json.createObjectNode();
        body.put("model", model);
        body.put("temperature", 0.4);
        body.put("max_tokens", 300);
        body.set("messages", messages);
        if (allowTools) {
            body.set("tools", toolSchemas());
            body.put("tool_choice", "auto");
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                .timeout(TIMEOUT)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        try {
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                throw new IllegalStateException("AI returned HTTP " + res.statusCode());
            }
            return json.readTree(res.body()).path("choices").path(0).path("message");
        } catch (IOException e) {
            throw new IllegalStateException("AI call failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("AI call interrupted", e);
        }
    }

    private ArrayNode toolSchemas() {
        ArrayNode list = json.createArrayNode();
        list.add(tool("attendance_summary", "All subjects with attended, total, percent, status, canSkip, mustAttend.", null));
        list.add(tool("safe_to_skip", "One subject's attendance and how many classes can be skipped.", params("subjectCode", "string")));
        list.add(tool("what_if", "Attendance after attending or missing more classes.",
                params("subjectCode", "string", "attendNext", "integer", "missNext", "integer")));
        list.add(tool("days_off", "Which days in a range can be taken fully off.", params("from", "string", "to", "string")));
        list.add(tool("today_classes", "Today's classes with NOW/NEXT/DONE/LATER.", null));
        list.add(tool("week_timetable", "The weekly timetable.", null));
        list.add(tool("deadlines", "Deadlines due within N days.", params("days", "integer")));
        list.add(tool("upcoming_exams", "Upcoming exams with days left.", null));
        list.add(tool("gpa", "SGPA per semester and CGPA.", null));
        list.add(tool("gpa_target", "SGPA needed next semester for a target CGPA.", params("targetCgpa", "number", "nextSemCredits", "integer")));
        list.add(tool("marks_needed", "End-semester exam marks needed in one subject of the current semester for a grade (O, A+, A, B+, B, C, P), given the internal marks.",
                params("subjectCode", "string", "grade", "string")));
        list.add(tool("marks_plan", "Cheapest grade per subject this semester to reach a target CGPA (targetCgpa) or SGPA (targetSgpa), with exam marks needed.",
                params("targetCgpa", "number", "targetSgpa", "number")));
        list.add(tool("pending_checkins", "Past classes not yet marked as went/bunked/cancelled.", null));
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
            throw new IllegalArgumentException("bad tool arguments");
        }
    }

    /** No emojis, ever (student's rule), and trimmed. */
    static String clean(String text) {
        return EMOJI.matcher(text).replaceAll("").replaceAll("[ \\t]{2,}", " ").trim();
    }

    /** Every number in the reply must appear, as a whole number, in the tool results or tool arguments. */
    static void checkNumbers(String reply, String evidence) {
        Set<String> allowed = new HashSet<>();
        Matcher e = NUMBER.matcher(evidence);
        while (e.find()) {
            allowed.add(e.group());
        }
        Matcher m = NUMBER.matcher(reply);
        Set<String> missing = new LinkedHashSet<>();
        while (m.find()) {
            if (!allowed.contains(m.group())) {
                missing.add(m.group());
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("AI reply has numbers not in tool results: " + missing);
        }
    }

    private static String loadPersona() {
        try (InputStream in = new ClassPathResource("mate-persona.md").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "You are Mate, a friendly college buddy. Use only tool results for numbers. No emojis.";
        }
    }
}
