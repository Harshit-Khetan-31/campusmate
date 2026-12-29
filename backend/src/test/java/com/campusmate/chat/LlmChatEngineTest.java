package com.campusmate.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.campusmate.attendance.AttendanceDtos.AttendanceSummary;
import com.campusmate.attendance.AttendanceDtos.CheckinStatus;
import com.campusmate.attendance.AttendanceDtos.Overall;
import com.campusmate.attendance.AttendanceDtos.PendingCheckin;
import com.campusmate.attendance.AttendanceDtos.SubjectInfo;
import com.campusmate.attendance.domain.AttendanceStatus;
import com.campusmate.chat.ChatDtos.ChatReply;
import com.campusmate.chat.ChatDtos.Turn;
import com.campusmate.chat.ChatService.AiUnavailable;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.planner.domain.SkipPlanner;
import com.campusmate.timetable.Kind;
import com.campusmate.timetable.TimetableService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The AI engine with a scripted AI: what we send, which tools run, and what never reaches the student. */
class LlmChatEngineTest {

    static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule()).disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    StudentTools tools;
    RuleBasedChatEngine rules;
    Deque<Object> script;
    List<ObjectNode> sent;
    List<Integer> waited = new ArrayList<>();
    LlmChatEngine mate;

    @BeforeEach
    void setUp() {
        tools = mock(StudentTools.class);
        when(tools.today()).thenReturn(LocalDate.of(2026, 12, 28));
        when(tools.subjects(anyLong())).thenReturn(List.of(new SubjectInfo("CS301", "DBMS", 4, null, null, true, true),
                new SubjectInfo("CS302", "Operating Systems", 4, null, null, true, true)));
        when(tools.safeToSkip(anyLong(), anyString())).thenReturn(RuleBasedChatEngineTest.DBMS);
        when(tools.attendanceSummary(anyLong())).thenReturn(new AttendanceSummary(null, 0, 75,
                new Overall(31, 40, 77.5, AttendanceStatus.WARNING), List.of(RuleBasedChatEngineTest.DBMS)));
        rules = new RuleBasedChatEngine(tools);
        script = new ArrayDeque<>();
        sent = new ArrayList<>();
        mate = engine("key");
    }

    private LlmChatEngine engine(String key) {
        return new LlmChatEngine(tools, rules, JSON, key, "https://example.invalid", "openai/gpt-oss-120b", "openai/gpt-oss-20b") {
            @Override
            void pause(int seconds) {
                waited.add(seconds);
            }

            @Override
            JsonNode call(ObjectNode body, long until) {
                sent.add(body.deepCopy());
                Object next = script.pop();
                if (next instanceof RuntimeException e) {
                    throw e;
                }
                return (JsonNode) next;
            }
        };
    }

    private static JsonNode says(String text) {
        return JSON.createObjectNode().put("content", text);
    }

    private static JsonNode calls(String tool, String args) {
        ObjectNode n = JSON.createObjectNode();
        ObjectNode c = n.putArray("tool_calls").addObject().put("id", "c1").put("type", "function");
        c.putObject("function").put("name", tool).put("arguments", args);
        return n;
    }

    @Test
    void smallTalkUsesNoToolAndNoData() {
        script.add(says("Bas badhiya, tu bata?"));
        ChatReply r = mate.reply(1L, "kya haal hai", List.of());
        assertThat(r.mode()).isEqualTo("ai");
        assertThat(r.toolsUsed()).isEmpty();
        assertThat(r.suggestions()).isEmpty();
        verify(tools, never()).attendanceSummary(anyLong());
        assertThat(sent.get(0).toString()).contains("CS302 = Operating Systems").doesNotContain("77.5");
    }

    @Test
    void aDataAnswerComesFromTheTool() {
        script.add(calls("safe_to_skip", "{\"subjectCode\":\"CS301\"}"));
        script.add(says("DBMS 77.5% pe hai \uD83D\uDE0E, **1 bunk** bacha hai."));
        ChatReply r = mate.reply(1L, "dbms ka bata", List.of());
        assertThat(r.reply()).isEqualTo("DBMS 77.5% pe hai , 1 bunk bacha hai.");
        assertThat(r.toolsUsed()).containsExactly("safe_to_skip");
        assertThat(r.mood()).isEqualTo("careful");
    }

    @Test
    void aWrongNumberGetsOneRewriteThenIsRefused() {
        script.add(calls("safe_to_skip", "{\"subjectCode\":\"CS301\"}"));
        script.add(says("DBMS 80% pe hai."));
        script.add(says("DBMS 77.5% pe hai."));
        assertThat(mate.reply(1L, "dbms ka bata", List.of()).reply()).isEqualTo("DBMS 77.5% pe hai.");

        script.add(says("DBMS 80% pe hai."));
        script.add(says("DBMS 81% pe hai."));
        assertThatThrownBy(() -> mate.reply(1L, "dbms ka bata", List.of())).isInstanceOf(AiUnavailable.class);
    }

    @Test
    void earlierMessagesAreContextButNotProof() {
        List<Turn> history = List.of(new Turn("me", "os?"), new Turn("mate", "OS 91% pe hai."));
        script.add(says("Haan, 91% pe hai."));
        script.add(says("91% bola na."));
        assertThatThrownBy(() -> mate.reply(1L, "sach me?", history)).isInstanceOf(AiUnavailable.class);
        assertThat(sent.get(0).path("messages")).hasSize(5);
        assertThat(sent.get(0).path("messages").get(2).path("role").asText()).isEqualTo("assistant");
    }

    @Test
    void theBackupModelStepsInWhenTheMainOneIsBusy() {
        script.add(new AiUnavailable("HTTP 429"));
        script.add(says("Haan bol?"));
        assertThat(mate.reply(1L, "hey bhai", List.of()).reply()).isEqualTo("Haan bol?");
        assertThat(sent.get(1).path("model").asText()).isEqualTo("openai/gpt-oss-20b");
    }

    @Test
    void twoDraftsGluedTogetherBecomeOne() {
        assertThat(LlmChatEngine.clean("Exams ka pressure hota hai, thoda break le.Bilkul yaar, thoda relax kar aur break le."))
                .isEqualTo("Exams ka pressure hota hai, thoda break le.");
        assertThat(LlmChatEngine.clean("Haan yaar.Java mein 6 bunks bache hain, aaram se le.")).isEqualTo("Haan yaar. Java mein 6 bunks bache hain, aaram se le.");
        assertThat(LlmChatEngine.clean("OS 67.5% pe hai. B.Tech hai bhai.")).isEqualTo("OS 67.5% pe hai. B.Tech hai bhai.");
    }

    @Test
    void courseCodesBecomeNames() {
        assertThat(LlmChatEngine.withNames("CS302 attend kar, DBMS (CS301) chhod sakte ho.", tools.subjects(1L)))
                .isEqualTo("Operating Systems attend kar, DBMS chhod sakte ho.");
    }

    /** Tomorrow: one class is needed, one has a bunk to spare. The AI must not be told that both are a must. */
    @Test
    void aDayIsSortedIntoNeededAndSpareClasses() {
        LocalDate day = LocalDate.of(2026, 12, 29);
        var plan = SkipPlanner.plan(day, day, java.util.Map.of(day.getDayOfWeek(), List.of(new SkipPlanner.PlannedClass(LocalTime.of(9, 0), "CS301"),
                new SkipPlanner.PlannedClass(LocalTime.of(10, 0), "CS302"))), java.util.Set.of(),
                java.util.Map.of("CS301", new SkipPlanner.Counts(31, 40), "CS302", new SkipPlanner.Counts(27, 40)), 75);
        LlmChatEngine.DayView d = LlmChatEngine.daysView(plan, tools.subjects(1L)).days().get(0);
        when(tools.daysOff(1L, day, day)).thenReturn(plan);
        when(tools.attendanceSummary(1L)).thenReturn(new AttendanceSummary(null, 0, 75, new Overall(58, 80, 72.5, AttendanceStatus.DANGER),
                List.of(RuleBasedChatEngineTest.DBMS, RuleBasedChatEngineTest.OS)));
        script.add(calls("days_off", "{\"from\":\"2026-12-29\",\"to\":\"2026-12-29\"}"));
        assertThat(mate.reply(1L, "can I bunk tomorrow?", List.of()).reply())
                .isEqualTo("Not the whole day. Don't skip Operating Systems (10:00) tomorrow. You can skip DBMS.");
        script.add(calls("days_off", "{\"from\":\"2026-12-29\",\"to\":\"2026-12-29\"}"));
        assertThat(mate.reply(1L, "kal bunk maar lu kya?", List.of()).reply())
                .isEqualTo("Poora din nahi. Kal Operating Systems (10:00) mat chhodna. DBMS chhod sakte ho.");
        assertThat(d.wholeDayOff()).startsWith("NO");
        assertThat(d.dontSkip()).extracting(LlmChatEngine.DayClass::subjectName).containsExactly("Operating Systems");
        assertThat(d.hasSpareBunks()).singleElement().satisfies(c -> assertThat(c.subjectName() + " " + c.spareBunks()).isEqualTo("DBMS 1"));
    }

    @Test
    void internalNamesNeverReachTheStudentUnchecked() {
        script.addAll(List.of(says("Haan, hasSpareBunks wali classes chhod sakte ho."), says("Haan, baaki classes chhod sakte ho.")));
        assertThat(mate.reply(1L, "kal bunk maar lu kya?", List.of()).reply()).isEqualTo("Haan, baaki classes chhod sakte ho.");
    }

    @Test
    void aCgpaGoalNeverAsksForInternalMarks() {
        when(tools.gpa(anyLong())).thenReturn(new com.campusmate.gpa.GpaService.GpaDto(List.of(), new java.math.BigDecimal("9.62"), 40, null, null, null));
        when(tools.degreePlan(anyLong(), any())).thenReturn(new com.campusmate.gpa.GpaService.DegreeDto("SECURED", new java.math.BigDecimal("9.5"), new java.math.BigDecimal("9.62"),
                java.math.BigDecimal.ZERO, null, null, 20, 20, 8, List.of(), new com.campusmate.gpa.GpaService.NextSemDto(8, 20, java.math.BigDecimal.ZERO, true)));
        for (String tool : List.of("cgpa_goal", "marks_plan")) {
            script.add(calls(tool, "{\"targetCgpa\":9.5}"));
            assertThat(mate.reply(1L, "what should I do to maintain a cgpa of 9.5", List.of()).reply()).startsWith("You're at 9.62 now. Just pass everything");
        }
        assertThat(LlmChatEngine.clean("Error: marks nahi mile.")).isEqualTo("marks nahi mile.");
    }

    @Test
    void theAiIsToldTheLanguageAndGetsOneChanceToFixIt() {
        script.addAll(List.of(says("Bas badhiya yaar, tu bata kya haal hai?"), says("All good, you?")));
        assertThat(mate.reply(1L, "how are you doing today?", List.of(new Turn("me", "kya haal hai"))).reply()).isEqualTo("All good, you?");
        assertThat(sent.get(0).path("messages").toString()).contains("Reply only in casual, friendly English");
        assertThat(sent.get(1).path("messages").toString()).contains("wrong language");
        script.addAll(List.of(says("Bas badhiya yaar, tu bata kya haal hai?"), says("Kya haal hai yaar, sab theek?")));
        assertThat(mate.reply(1L, "how are you?", List.of()).reply()).as("shown anyway, never asked twice").startsWith("Kya haal");
    }

    @Test
    void aShortBusyMomentIsWaitedOutButALongOneIsNot() {
        script.addAll(List.of(new AiUnavailable("HTTP 429", 20), new AiUnavailable("HTTP 429", 3), says("Haan bol?")));
        assertThat(mate.reply(1L, "hey bhai", List.of()).reply()).isEqualTo("Haan bol?");
        assertThat(waited).containsExactly(3);
        assertThat(sent.get(2).path("model").asText()).isEqualTo("openai/gpt-oss-20b");
        script.addAll(List.of(new AiUnavailable("HTTP 429", 800), new AiUnavailable("HTTP 429", 900)));
        assertThatThrownBy(() -> mate.reply(1L, "hey bhai", List.of())).isInstanceOf(AiUnavailable.class);
        assertThat(waited).hasSize(1);
    }

    @Test
    void sayingYouBunkedShowsAButtonAndSavesNothing() {
        when(tools.todayClasses(anyLong())).thenReturn(new TimetableService.Today(LocalDate.of(2026, 12, 28), List.of(new TimetableService.ClassItem(
                LocalTime.of(9, 0), LocalTime.of(10, 0), "CS301", "DBMS", "R204", Kind.LECTURE, TimetableService.When.DONE))));
        when(tools.whatIf(anyLong(), anyString(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(new com.campusmate.attendance.AttendanceDtos.WhatIfResult(RuleBasedChatEngineTest.DBMS, RuleBasedChatEngineTest.subject("CS301", "DBMS", 31, 42)));
        when(tools.myRules(anyLong())).thenReturn(new StudentTools.Rules(75, null));
        script.add(calls("offer_checkin", "{\"subjectCode\":\"CS301\",\"status\":\"BUNKED\"}"));
        ChatReply r = mate.reply(1L, "dbms bunk kar diya", List.of());
        assertThat(r.reply()).contains("73.8%").contains("tabhi save hoga");
        assertThat(sent).hasSize(1);
        assertThat(r.actions()).singleElement().satisfies(a -> assertThat(a.entry().status()).isEqualTo(CheckinStatus.BUNKED));
    }

    private void previews(int a, int t) {
        when(tools.previewTotals(anyLong(), anyString(), any(), any())).thenReturn(new com.campusmate.attendance.AttendanceDtos.TotalsPreview(
                RuleBasedChatEngineTest.DBMS, a, t, RuleBasedChatEngineTest.subject("CS301", "DBMS", a, t), true));
    }

    @Test
    void newTotalsAreWordedByJavaAndSaveNothing() {
        previews(34, 40);
        script.add(calls("offer_totals", "{\"updates\":[{\"subjectCode\":\"CS301\",\"attended\":34,\"total\":40}]}"));
        ChatReply r = mate.reply(1L, "ma'am updated my dbms, its 34 out of 40 now", List.of());
        assertThat(r.mode()).isEqualTo("ai");
        assertThat(r.reply()).contains("31/40 (77.5%) to 34/40 (85%)");
        assertThat(r.actions()).singleElement().satisfies(a -> assertThat(a.totals().attended()).isEqualTo(34));
        assertThat(sent).hasSize(1);
    }

    @Test
    void aNumberTheStudentNeverTypedIsNotOffered() {
        previews(35, 40);
        when(tools.fitPercent(anyLong(), anyString(), any(), any())).thenReturn(new com.campusmate.attendance.SemesterService.PercentFit(
                com.campusmate.attendance.SemesterService.FitStatus.NO_TIMETABLE, "CS301", "DBMS", null, LocalDate.of(2026, 12, 28), 0, 40, List.of()));
        script.add(calls("offer_totals", "{\"updates\":[{\"subjectCode\":\"CS301\",\"attended\":35,\"total\":40,\"percent\":87}]}"));
        ChatReply r = mate.reply(1L, "update dbms to 87%", List.of(new Turn("mate", "maybe 35 classes")));
        assertThat(r.actions()).isEmpty();
        assertThat(r.reply()).contains("isn't in your timetable");
        verify(tools, never()).previewTotals(anyLong(), anyString(), any(), any());
    }

    @Test
    void theLastDayAndPercentagesInOneMessageGiveAllButtons() {
        previews(36, 42);
        LocalDate dec24 = LocalDate.of(2026, 12, 24);
        when(tools.fitPercent(1L, "CS301", new java.math.BigDecimal("86"), dec24)).thenReturn(new com.campusmate.attendance.SemesterService.PercentFit(
                com.campusmate.attendance.SemesterService.FitStatus.OK, "CS301", "DBMS", LocalDate.of(2026, 12, 20), dec24, 2, 42,
                List.of(new com.campusmate.attendance.SemesterService.FitOption(36, 42, 85.7, 0))));
        ObjectNode both = (ObjectNode) calls("offer_last_working_day", "{\"date\":\"2026-12-24\"}");
        ((com.fasterxml.jackson.databind.node.ArrayNode) both.path("tool_calls")).add(calls("offer_totals", "{\"updates\":[{\"subjectCode\":\"CS301\",\"percent\":86}]}").path("tool_calls").get(0));
        script.add(both);
        ChatReply r = mate.reply(1L, "last working day was 24 dec, dbms is 86%, update it", List.of());
        assertThat(r.actions()).extracting(ChatDtos.Action::type).containsExactly("LAST_DAY", "TOTALS");
        assertThat(r.reply()).contains("Last working day: Thu 24 Dec").contains("31/40 (77.5%) to 36/42 (85.7%)");
    }

    private void fits() {
        when(tools.fitPercent(anyLong(), anyString(), any(), any())).thenAnswer(i -> new com.campusmate.attendance.SemesterService.PercentFit(
                com.campusmate.attendance.SemesterService.FitStatus.OK, i.getArgument(1), "", LocalDate.of(2026, 12, 20), i.getArgument(3), 2, 42,
                List.of(new com.campusmate.attendance.SemesterService.FitOption(36, 42, 85.7, 0))));
    }

    @Test
    void theYearOfADateComesFromTheStudentsWordsNotFromTheAi() {
        LocalDate from = LocalDate.of(2027, 1, 5), to = LocalDate.of(2027, 1, 20);
        when(tools.countClasses(1L, "CS301", from, to)).thenReturn(new com.campusmate.attendance.SemesterService.ClassCount(from, to,
                List.of(new com.campusmate.attendance.SemesterService.SubjectCount("CS301", "DBMS", from, 8, 0, false)), List.of(), null));
        script.add(calls("count_classes", "{\"subjectCode\":\"CS301\",\"from\":\"2026-01-05\",\"to\":\"2026-01-20\"}"));
        assertThat(mate.reply(1L, "how many dbms classes from 5 jan to 20 jan", List.of()).reply()).contains("8 classes from Tue 5 Jan up to Wed 20 Jan");
    }

    @Test
    void aDateAfterThePercentagesIsAnUpdateForBothSubjectsEvenIfTheAiOnlyCounts() {
        previews(36, 42);
        fits();
        when(tools.attendanceSummary(anyLong())).thenReturn(new AttendanceSummary(null, 0, 75,
                new Overall(58, 80, 72.5, AttendanceStatus.DANGER), List.of(RuleBasedChatEngineTest.DBMS, RuleBasedChatEngineTest.OS)));
        script.add(calls("count_classes", "{\"subjectCode\":\"CS301\",\"to\":\"2026-12-24\"}"));
        ChatReply r = mate.reply(1L, "the attendace got updated till 24th december so count the classes that has happend in both",
                List.of(new Turn("me", "dbms is 86% and os is 86%, update karde"), new Turn("mate", "Ok")));
        assertThat(r.actions()).hasSize(2).allSatisfy(a -> assertThat(a.type()).isEqualTo("TOTALS"));
        verify(tools).fitPercent(1L, "CS302", new java.math.BigDecimal("86"), LocalDate.of(2026, 12, 24));
    }

    @Test
    void theLastDayIsOfferedWhenTheAiLeavesItOut() {
        previews(36, 42);
        fits();
        script.add(calls("offer_totals", "{\"updates\":[{\"subjectCode\":\"CS301\",\"percent\":86}]}"));
        ChatReply r = mate.reply(1L, "last working day was 24 dec, dbms is 86%, update it", List.of());
        assertThat(r.actions()).extracting(ChatDtos.Action::type).containsExactly("LAST_DAY", "TOTALS");
        verify(tools).fitPercent(1L, "CS301", new java.math.BigDecimal("86"), LocalDate.of(2026, 12, 24));
    }

    @Test
    void figuresNextToTheLastDayAreNotLost() {
        previews(36, 42);
        fits();
        script.add(calls("offer_last_working_day", "{\"date\":\"2026-12-24\"}"));
        ChatReply r = mate.reply(1L, "last working day was 24 dec, dbms is 86%, update it", List.of());
        assertThat(r.actions()).extracting(ChatDtos.Action::type).containsExactly("LAST_DAY", "TOTALS");
    }

    @Test
    void whatIsLeftAlsoSaysWhatCanBeMissed() {
        LocalDate jan20 = LocalDate.of(2027, 1, 20);
        when(tools.outlook(1L, "CS301", jan20)).thenReturn(new com.campusmate.attendance.SemesterService.Outlook(jan20, null, List.of(
                new com.campusmate.attendance.SemesterService.SubjectOutlook("CS301", "DBMS", 31, 40, 77.5, 8, 81.3, 75, 5, 3, true, false))));
        script.add(calls("count_classes", "{\"subjectCode\":\"CS301\",\"to\":\"2027-01-20\"}"));
        String en = "how many dbms classes are left till 20 jan and how many can I miss";
        assertThat(mate.reply(1L, en, List.of()).reply()).contains("you can miss 3");
        assertThat(rules.reply(1L, en, List.of()).reply()).contains("you can miss 3");
    }

    @Test
    void anOutlookUsesTheDateInTheMessageAndOnlyTheStudentKnowsTheSemesterEnd() {
        LocalDate jan20 = LocalDate.of(2027, 1, 20);
        when(tools.outlook(1L, "CS301", jan20)).thenReturn(new com.campusmate.attendance.SemesterService.Outlook(jan20, null, List.of(
                new com.campusmate.attendance.SemesterService.SubjectOutlook("CS301", "DBMS", 31, 40, 77.5, 8, 81.3, 75, 5, 3, true, false))));
        script.add(calls("semester_outlook", "{\"subjectCode\":\"CS301\"}"));
        assertThat(mate.reply(1L, "best attendance I can reach in dbms till 20 jan?", List.of()).reply()).contains("DBMS: 8").contains("81.3%");
        script.add(calls("semester_outlook", "{}"));
        assertThat(mate.reply(1L, "when does the sem end?", List.of()).reply()).contains("haven't told me");
        when(tools.lastWorkingDay(1L)).thenReturn(jan20);
        script.add(calls("semester_outlook", "{}"));
        assertThat(mate.reply(1L, "when does the sem end?", List.of()).reply()).isEqualTo("Your last working day is Wed 20 Jan.");
    }

    @Test
    void aDateTheStudentNeverGaveIsNotOffered() {
        script.add(calls("offer_last_working_day", "{\"date\":\"2027-01-15\"}"));
        script.add(says("Which date is it?"));
        assertThat(mate.reply(1L, "the sem is ending soon", List.of()).actions()).isEmpty();
    }

    @Test
    void anUpdateWithoutFiguresIsAskedForByJava() {
        script.add(calls("offer_totals", "{\"updates\":[]}"));
        ChatReply r = mate.reply(1L, "update my attendance", List.of());
        assertThat(r.reply()).startsWith("Sure. Tell me the subject");
        assertThat(r.actions()).isEmpty();
    }

    @Test
    void savedClaimsAreTold() {
        for (String s : List.of("Done, I updated it!", "Your attendance is updated.", "I've changed it to 5 Jan.", "Updated.", "Ho gaya, update kar diya.", "It has been saved"))
            assertThat(LlmChatEngine.claimsSaved(s)).as(s).isTrue();
        for (String s : List.of("Nothing is saved until you tap.", "I can't change exams here, upload an updated file on the Your data page.", "Your saved exams are on the Work page."))
            assertThat(LlmChatEngine.claimsSaved(s)).as(s).isFalse();
    }

    @Test
    void anUnknownSubjectGoesBackToTheAi() {
        script.add(calls("offer_totals", "{\"updates\":[{\"subjectCode\":\"XYZ\",\"attended\":3,\"total\":4}]}"));
        script.add(says("I can't find that subject. Which one do you mean?"));
        assertThat(mate.reply(1L, "xyz is 3/4", List.of()).actions()).isEmpty();
        assertThat(sent.get(1).toString()).contains("No known subject");
    }

    @Test
    void sayingItIsSavedWithoutAButtonIsRefused() {
        script.add(says("Done, I updated it!"));
        script.add(says("I can't change that here."));
        assertThat(mate.reply(1L, "change my exam date", List.of()).reply()).isEqualTo("I can't change that here.");
        script.add(says("Ho gaya, update kar diya."));
        script.add(says("Sab save kar diya bhai."));
        assertThatThrownBy(() -> mate.reply(1L, "exam date badal de", List.of())).isInstanceOf(AiUnavailable.class);
        assertThat(LlmChatEngine.claimsSaved("Nothing is saved until you tap.")).isFalse();
    }

    @Test
    void missingDataOrAnUnknownToolIsToldToTheAiNotACrash() {
        when(tools.daysOff(anyLong(), any(), any())).thenThrow(new CampusMateException(ErrorCode.NO_DATA, "Add your timetable first."));
        script.add(calls("days_off", "{\"from\":\"2026-12-29\",\"to\":\"2026-12-29\"}"));
        script.add(calls("drop_table", "{}"));
        script.add(says("Pehle timetable add kar de."));
        assertThat(mate.reply(1L, "kal off?", List.of()).reply()).contains("timetable");
        assertThat(sent.get(1).toString()).contains("Add your timetable first.");
        assertThat(sent.get(2).toString()).contains("no tool called drop_table");
    }

    @Test
    void theStudentIdNeverComesFromTheAi() {
        script.add(calls("safe_to_skip", "{\"subjectCode\":\"CS301\",\"userId\":2}"));
        script.add(says("DBMS 77.5% pe hai."));
        mate.reply(1L, "dbms ka bata", List.of());
        verify(tools).safeToSkip(1L, "CS301");
        assertThat(sent.get(0).path("tools").toString()).doesNotContainIgnoringCase("userId");
    }

    @Test
    void afterTheDailyLimitOrWithoutAKeyTheBasicModeAnswers() {
        ChatService service = new ChatService(tools, rules, mate, 1);
        script.add(says("Haan bol?"));
        assertThat(service.chat(1L, "hey bhai", List.of()).mode()).isEqualTo("ai");
        assertThat(service.chat(1L, "hey bhai", List.of()).mode()).isEqualTo("rules");
        assertThat(new ChatService(tools, rules, engine(" "), 5).chat(1L, "hey bhai", List.of()).mode()).isEqualTo("rules");
    }

    @Test
    void unmarkedClassesAreASmallNoteUnderAttendanceOnly() {
        when(tools.pendingCheckins(anyLong())).thenReturn(List.of(new PendingCheckin(LocalDate.of(2026, 12, 28), LocalTime.of(9, 0), LocalTime.of(10, 0), "CS301", "DBMS")));
        ChatService service = new ChatService(tools, rules, mate, 10);
        script.add(calls("safe_to_skip", "{\"subjectCode\":\"CS301\"}"));
        script.add(says("DBMS 77.5% pe hai."));
        assertThat(service.chat(1L, "dbms ka bata", List.of()).note()).startsWith("1 class abhi mark nahi hui");
        script.add(says("Haan bol?"));
        assertThat(service.chat(1L, "hey bhai", List.of()).note()).isNull();
    }
}
