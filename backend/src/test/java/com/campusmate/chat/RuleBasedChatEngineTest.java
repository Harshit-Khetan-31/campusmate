package com.campusmate.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.campusmate.attendance.AttendanceDtos.AttendanceSummary;
import com.campusmate.attendance.AttendanceDtos.CheckinStatus;
import com.campusmate.attendance.AttendanceDtos.Overall;
import com.campusmate.attendance.AttendanceDtos.PendingCheckin;
import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.AttendanceDtos.WhatIfResult;
import com.campusmate.attendance.domain.AttendanceFigures;
import com.campusmate.attendance.domain.AttendanceMath;
import com.campusmate.attendance.domain.AttendanceStatus;
import com.campusmate.chat.ChatDtos.ChatReply;
import com.campusmate.deadline.DeadlineService.DeadlineDto;
import com.campusmate.gpa.MarksService.LadderDto;
import com.campusmate.gpa.MarksService.MarkDto;
import com.campusmate.gpa.MarksService.MarksDto;
import com.campusmate.gpa.MarksService.MarksPlanDto;
import com.campusmate.gpa.MarksService.MarksSemesterDto;
import com.campusmate.gpa.MarksService.NeededDto;
import com.campusmate.gpa.MarksService.PlannedSubjectDto;
import java.math.BigDecimal;
import com.campusmate.timetable.Kind;
import com.campusmate.timetable.TimetableService;
import com.campusmate.timetable.TimetableService.ClassItem;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Mate's rule engine with fake tools: right tool, right numbers from Java, friendly, and never an emoji. */
class RuleBasedChatEngineTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 19); // Saturday
    static final Pattern EMOJI = Pattern.compile("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}]");

    StudentTools tools;
    RuleBasedChatEngine mate;

    static SubjectAttendance subject(String code, String name, int a, int t) {
        AttendanceFigures f = AttendanceMath.evaluate(a, t, 75);
        return new SubjectAttendance(code, name, a, t, f.percent(), f.status(), f.canSkip(), f.mustAttend(), f.reachable());
    }

    static final SubjectAttendance DBMS = subject("CS301", "DBMS", 31, 40);
    static final SubjectAttendance OS = subject("CS302", "Operating Systems", 27, 40);
    static final SubjectAttendance JAVA = subject("CS303", "Java Programming", 36, 42);
    static final SubjectAttendance CN = subject("CS304", "Computer Networks", 30, 40);

    @BeforeEach
    void setUp() {
        tools = mock(StudentTools.class);
        when(tools.today()).thenReturn(TODAY);
        when(tools.hour()).thenReturn(10);
        when(tools.firstName(anyLong())).thenReturn("Harshit");
        when(tools.attendanceSummary(anyLong())).thenReturn(new AttendanceSummary(TODAY.minusDays(1), 0, 75,
                new Overall(124, 162, 76.5, AttendanceStatus.WARNING), List.of(DBMS, OS, JAVA, CN)));
        when(tools.pendingCheckins(anyLong())).thenReturn(List.of());
        when(tools.deadlines(anyLong(), anyInt())).thenReturn(List.of(
                new DeadlineDto(1L, "Java lab record", "CS303", TODAY.plusDays(5), 5, false)));
        mate = new RuleBasedChatEngine(tools, new Random(1));
    }

    @Test
    void canIBunkDbmsUsesSafeToSkipAndSaysOneLeft() {
        ChatReply r = mate.reply(1L, "can I bunk dbms?");
        assertThat(r.toolsUsed()).containsExactly("safe_to_skip");
        assertThat(r.mood()).isEqualTo("careful");
        assertThat(r.reply()).containsAnyOf("One bunk left", "ek bunk");
        assertThat(r.reply()).contains("77.5%");
        assertThat(r.mode()).isEqualTo("rules");
    }

    @Test
    void osIsMatchedByInitialsAndMotivates() {
        ChatReply r = mate.reply(1L, "can i skip os");
        assertThat(r.mood()).isEqualTo("motivate");
        assertThat(r.reply()).contains("12").contains("67.5%");
    }

    @Test
    void neverSuggestsBunkingWhenNoneLeft() {
        ChatReply r = mate.reply(1L, "can I bunk networks");
        assertThat(r.mood()).isEqualTo("nudge");
        assertThat(r.reply().toLowerCase()).containsAnyOf("no bunks", "not this time");
        assertThat(r.suggestions()).noneMatch(s -> s.startsWith("I'm bunking"));
    }

    @Test
    void asksAboutUnmarkedClassesBeforeGivingBunkAdvice() {
        when(tools.pendingCheckins(anyLong())).thenReturn(List.of(
                new PendingCheckin(TODAY, LocalTime.of(9, 0), LocalTime.of(10, 0), "CS301", "DBMS")));
        ChatReply r = mate.reply(1L, "can I bunk dbms");
        assertThat(r.toolsUsed()).containsExactly("pending_checkins");
        assertThat(r.actions()).hasSize(3);
        assertThat(r.actions()).extracting(a -> a.entry().status())
                .containsExactly(CheckinStatus.WENT, CheckinStatus.BUNKED, CheckinStatus.CANCELLED);
        assertThat(r.reply()).contains("DBMS");
    }

    @Test
    void okBunkingItGivesAConfirmButtonButSavesNothing() {
        when(tools.todayClasses(anyLong())).thenReturn(new TimetableService.Today(TODAY, List.of(
                new ClassItem(LocalTime.of(9, 0), LocalTime.of(10, 0), "CS301", "DBMS", "R204", Kind.LECTURE, TimetableService.When.NEXT))));
        when(tools.whatIf(anyLong(), eq("CS301"), eq(0), eq(1))).thenReturn(new WhatIfResult(DBMS, subject("CS301", "DBMS", 31, 41)));

        ChatReply r = mate.reply(1L, "ok I'm bunking dbms today");
        assertThat(r.actions()).hasSize(1);
        assertThat(r.actions().get(0).type()).isEqualTo("CHECKIN");
        assertThat(r.actions().get(0).entry().status()).isEqualTo(CheckinStatus.BUNKED);
        assertThat(r.actions().get(0).entry().date()).isEqualTo(TODAY);
        assertThat(r.reply()).contains("75.6%").contains("0 bunks left");
    }

    @Test
    void deadlinesAndGreeting() {
        assertThat(mate.reply(1L, "what's pending?").reply()).contains("Java lab record").contains("in 5 days");
        ChatReply hi = mate.reply(1L, "hi");
        assertThat(hi.reply()).startsWith("Morning, Harshit!");
        assertThat(hi.reply()).contains("Operating Systems");
    }

    @Test
    void noDataSaysSoInsteadOfGuessing() {
        when(tools.attendanceSummary(anyLong())).thenReturn(new AttendanceSummary(null, 0, 75,
                new Overall(0, 0, null, AttendanceStatus.NO_CLASSES), List.of()));
        assertThat(mate.reply(1L, "can i bunk dbms").reply()).contains("don't have your attendance yet");
    }

    @Test
    void subjectMatcher() {
        List<SubjectAttendance> all = List.of(DBMS, OS, JAVA, CN);
        assertThat(SubjectMatcher.match(" can i bunk dbms ", all)).contains(DBMS);
        assertThat(SubjectMatcher.match(" skip cs303 ", all)).contains(JAVA);
        assertThat(SubjectMatcher.match(" os class ", all)).contains(OS);
        assertThat(SubjectMatcher.match(" networks lab ", all)).contains(CN);
        assertThat(SubjectMatcher.match(" can i go home ", all)).isEmpty();
    }

    @Test
    void noEmojiInAnyReply() {
        when(tools.todayClasses(anyLong())).thenReturn(new TimetableService.Today(TODAY, List.of()));
        when(tools.upcomingExams(anyLong())).thenReturn(List.of());
        when(tools.safeToSkip(anyLong(), anyString())).thenReturn(DBMS);
        when(tools.daysOff(anyLong(), any(), any())).thenThrow(new com.campusmate.common.CampusMateException(
                com.campusmate.common.ErrorCode.NO_DATA, "Add your timetable first, then I can plan days off."));
        List<String> messages = List.of("hi", "help", "motivate me", "can i bunk dbms", "can i bunk os", "can i bunk java",
                "can i bunk networks", "can i bunk", "how's my attendance", "what's pending", "next exam", "next class",
                "plan my days off", "can i bunk tomorrow", "random words");
        for (int seed = 0; seed < 5; seed++) {
            RuleBasedChatEngine m = new RuleBasedChatEngine(tools, new Random(seed));
            for (String msg : messages) {
                ChatReply r = m.reply(1L, msg);
                assertThat(EMOJI.matcher(r.reply()).find()).as(msg + " -> " + r.reply()).isFalse();
                assertThat(r.reply()).doesNotContain("guaranteed").doesNotContain("100% sure");
            }
        }
    }
    // ---------------------------------------------------------------- marks needed

    private void withMarks() {
        when(tools.marks(anyLong())).thenReturn(new MarksDto(List.of(new MarksSemesterDto(3, List.of(
                new MarkDto("CS301", "DBMS", 4, 42, 50, null, null),
                new MarkDto("CS302", "Operating Systems", 4, 38, 50, null, null)))), 3));
    }

    @Test
    void howMuchDoINeedForAPlusAnswersWithExamMarks() {
        withMarks();
        when(tools.marksNeeded(1L, "CS301", "A+")).thenReturn(new NeededDto("CS301", "DBMS", 3, "A+", "NEEDED", 75, 100, 42, 50,
                List.of(new LadderDto("A+", "NEEDED", 75)), false));
        ChatReply r = mate.reply(1L, "how much do I need in dbms for an A+?");
        assertThat(r.toolsUsed()).containsExactly("marks_needed");
        assertThat(r.reply()).contains("A+").contains("DBMS").contains("75 out of 100").contains("42/50");
        assertThat(r.reply()).contains("estimate");
        assertThat(EMOJI.matcher(r.reply()).find()).isFalse();
    }

    @Test
    void outOfReachGradeIsSaidHonestlyWithTheBestPossible() {
        withMarks();
        when(tools.marksNeeded(1L, "CS302", "O")).thenReturn(new NeededDto("CS302", "Operating Systems", 3, "O", "NOT_REACHABLE", 0,
                100, 38, 50, List.of(new LadderDto("O", "NOT_REACHABLE", 0), new LadderDto("A+", "NOT_REACHABLE", 0),
                new LadderDto("A", "NEEDED", 90)), true));
        ChatReply r = mate.reply(1L, "marks needed in cs302 for o");
        assertThat(r.mood()).isEqualTo("honest");
        assertThat(r.reply()).contains("out of reach").contains("best you can still get is A");
    }

    @Test
    void marksForATargetCgpaGivesTheCheapestPlan() {
        withMarks();
        when(tools.marksPlan(1L, new BigDecimal("8.5"), null)).thenReturn(new MarksPlanDto("PLAN", 3, new BigDecimal("8.65"),
                new BigDecimal("8.75"), new BigDecimal("8.60"), new BigDecimal("9.10"), new BigDecimal("8.90"), 8, 100, 154,
                new BigDecimal("77.0"), List.of(
                new PlannedSubjectDto("CS301", "DBMS", 4, 42, 50, "A+", 9, "NEEDED", 75, false, false, false, false, List.of()),
                new PlannedSubjectDto("CS302", "Operating Systems", 4, 38, 50, "A", 8, "NEEDED", 79, false, false, false, false, List.of())),
                "Typical", false));
        ChatReply r = mate.reply(1L, "what marks do I need for 8.5 cgpa");
        assertThat(r.toolsUsed()).containsExactly("marks_plan");
        assertThat(r.reply()).contains("8.65 SGPA").contains("DBMS A+ (75/100)").contains("77.0%").contains("typical 50 + 50");
    }

    @Test
    void ordinaryNeedSentencesAreNotMistakenForMarksQuestions() {
        ChatReply r = mate.reply(1L, "I need a break, what's pending?");
        assertThat(r.toolsUsed()).doesNotContain("marks_needed", "marks_plan");
        when(tools.gpa(anyLong())).thenReturn(new com.campusmate.gpa.GpaService.GpaDto(List.of(), null, 0, null, null, null));
        ChatReply g = mate.reply(1L, "what SGPA do I need for 8.5?");
        assertThat(g.toolsUsed()).contains("gpa").doesNotContain("marks_needed", "marks_plan");
    }
    // ---------------------------------------------------------------- the college's attendance bands

    @Test
    void whenTheCollegeHasAClearBandMateSaysWhichBandTheStudentIsIn() {
        SubjectAttendance inBand = new SubjectAttendance("CS301", "DBMS", 31, 40, 77.5, AttendanceStatus.WARNING, 1, 0, true,
                com.campusmate.attendance.domain.AttendanceZone.CONDONATION, 0, 17, true, null, null);
        when(tools.attendanceSummary(anyLong())).thenReturn(new AttendanceSummary(TODAY.minusDays(1), 0, 75, 85,
                new Overall(31, 40, 77.5, AttendanceStatus.WARNING), List.of(inBand), List.of()));
        ChatReply r = mate.reply(1L, "can I bunk dbms?");
        assertThat(r.reply()).contains("below 85%").contains("at least 75%").contains("HOD's condonation").contains("next 17").contains("85% or more");
        assertThat(EMOJI.matcher(r.reply()).find()).isFalse();
    }

    @Test
    void withoutAClearBandTheAnswersStayAsBefore() {
        ChatReply r = mate.reply(1L, "can I bunk dbms?");
        assertThat(r.reply()).doesNotContain("condonation").doesNotContain("band");
    }
}
