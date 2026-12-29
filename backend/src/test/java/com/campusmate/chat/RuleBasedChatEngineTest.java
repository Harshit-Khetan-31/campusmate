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
import com.campusmate.attendance.SemesterService.ClassCount;
import com.campusmate.attendance.SemesterService.FitOption;
import com.campusmate.attendance.SemesterService.FitStatus;
import com.campusmate.attendance.SemesterService.Outlook;
import com.campusmate.attendance.SemesterService.PercentFit;
import com.campusmate.attendance.SemesterService.SubjectCount;
import com.campusmate.attendance.SemesterService.SubjectOutlook;
import com.campusmate.attendance.domain.AttendanceFigures;
import com.campusmate.attendance.domain.AttendanceMath;
import com.campusmate.attendance.domain.AttendanceStatus;
import com.campusmate.chat.ChatDtos.ChatReply;
import com.campusmate.chat.ChatDtos.Turn;
import com.campusmate.deadline.DeadlineService.DeadlineDto;
import com.campusmate.gpa.MarksService.LadderDto;
import com.campusmate.gpa.GpaService;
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
        when(tools.myRules(anyLong())).thenReturn(new StudentTools.Rules(75, null));
        when(tools.deadlines(anyLong(), anyInt())).thenReturn(List.of(
                new DeadlineDto(1L, "Java lab record", "CS303", TODAY.plusDays(5), 5, false)));
        mate = new RuleBasedChatEngine(tools, new Random(1));
    }

    private ChatReply ask(String message, Turn... history) {
        return mate.reply(1L, message, List.of(history));
    }

    @Test
    void canIBunkDbmsUsesSafeToSkipAndSaysOneLeft() {
        ChatReply r = ask("can I bunk dbms?");
        assertThat(r.toolsUsed()).containsExactly("safe_to_skip");
        assertThat(r.mood()).isEqualTo("careful");
        assertThat(r.reply()).contains("1 bunk");
        assertThat(r.reply()).contains("77.5%");
        assertThat(r.mode()).isEqualTo("rules");
    }

    @Test
    void osIsMatchedByInitialsAndMotivates() {
        ChatReply r = ask("can i skip os");
        assertThat(r.mood()).isEqualTo("motivate");
        assertThat(r.reply()).contains("12").contains("67.5%");
    }

    @Test
    void neverSuggestsBunkingWhenNoneLeft() {
        ChatReply r = ask("can I bunk networks");
        assertThat(r.mood()).isEqualTo("nudge");
        assertThat(r.reply()).startsWith("Better not").contains("75%");
        assertThat(r.suggestions()).noneMatch(s -> s.startsWith("I'm bunking"));
    }

    private void previewsLikeJava() {
        when(tools.previewTotals(anyLong(), anyString(), any(), any())).thenAnswer(i -> {
            SubjectAttendance now = List.of(DBMS, OS, JAVA, CN).stream().filter(x -> x.subjectCode().equals(i.getArgument(1))).findFirst().orElseThrow();
            com.campusmate.attendance.domain.TotalsUpdate u = i.getArgument(2);
            var c = u.applyTo(new com.campusmate.attendance.domain.AttendanceLedger.Counts(now.attended(), now.total()));
            boolean ok = com.campusmate.attendance.domain.TotalsUpdate.possible(c);
            return new com.campusmate.attendance.AttendanceDtos.TotalsPreview(now, c.attended(), c.total(),
                    ok ? subject(now.subjectCode(), now.subjectName(), c.attended(), c.total()) : null, !u.adjust());
        });
    }

    @Test
    void newTotalsShowOldAndNewWithOneButtonPerSubject() {
        previewsLikeJava();
        ChatReply r = ask("update dbms 34/40 and os is 30 out of 41");
        assertThat(r.reply()).contains("DBMS: 31/40 (77.5%) to 34/40 (85%).").contains("OS: 27/40 (67.5%) to 30/41 (73.2%).")
                .contains("up to today").contains("Until then nothing changes");
        assertThat(r.actions()).extracting(ChatDtos.Action::label).containsExactly("Update DBMS to 34/40", "Update OS to 30/41");
        assertThat(r.actions().get(0).totals()).isEqualTo(new ChatDtos.Totals("CS301", "DBMS", 34, 40, false, null, new com.campusmate.attendance.AttendanceDtos.Figures(31, 40)));
        assertThat(r.actions().get(0).entry()).isNull();
    }

    private void fits(int added, int total, FitOption... options) {
        when(tools.fitPercent(anyLong(), anyString(), any(), any())).thenAnswer(i -> new PercentFit(options.length == 0 ? FitStatus.NOTHING_FITS : FitStatus.OK,
                i.getArgument(1), "", LocalDate.of(2026, 12, 10), i.getArgument(3) == null ? TODAY : i.getArgument(3), added, total, List.of(options)));
    }

    @Test
    void aPercentageIsTurnedIntoClassesByCounting() {
        previewsLikeJava();
        fits(3, 43, new FitOption(37, 43, 86.0, 0));
        ChatReply r = ask("update dbms to 86% till 18 dec");
        assertThat(r.reply()).contains("I count 3 more DBMS classes after Thu 10 Dec, up to Fri 18 Dec.").contains("DBMS: 31/40 (77.5%) to 37/43 (86%).").contains("extra or cancelled");
        assertThat(r.actions()).singleElement().satisfies(a -> {
            assertThat(a.totals().attended()).isEqualTo(37);
            assertThat(a.totals().asOf()).isEqualTo(LocalDate.of(2026, 12, 18));
        });
    }

    @Test
    void theDateInTheNextMessageBelongsToThePercentages() {
        previewsLikeJava();
        fits(3, 43, new FitOption(37, 43, 86.0, 0));
        ChatReply r = ask("the attendace got updated till 18th december so count the classes that has happend in both", new Turn("me", "dbms is 86% and os is 86%"), new Turn("mate", "Ok"));
        assertThat(r.actions()).hasSize(2);
    }

    @Test
    void theLastDayInTheSameMessageGetsItsOwnButton() {
        previewsLikeJava();
        fits(3, 43, new FitOption(37, 43, 86.0, 0));
        assertThat(ask("last working day was 18th december, dbms is 86%, update it").actions()).extracting(ChatDtos.Action::type).containsExactly("LAST_DAY", "TOTALS");
        LocalDate dec18 = LocalDate.of(2026, 12, 18);
        when(tools.countClasses(1L, "CS301", null, dec18)).thenReturn(new com.campusmate.attendance.SemesterService.ClassCount(null, dec18,
                List.of(new com.campusmate.attendance.SemesterService.SubjectCount("CS301", "DBMS", LocalDate.of(2026, 12, 11), 3, 0, false)), List.of(), null));
        assertThat(ask("how many dbms classes till 18 dec", new Turn("me", "dbms is 86%")).actions()).isEmpty();
        assertThat(ask("sem kab khatam hoga?").reply()).contains("Last working day abhi mere paas nahi");
    }

    @Test
    void classesThatHappenedEndToday() {
        LocalDate first = LocalDate.of(2026, 12, 1);
        when(tools.countClasses(1L, "CS301", first, TODAY)).thenReturn(new com.campusmate.attendance.SemesterService.ClassCount(first, TODAY,
                List.of(new com.campusmate.attendance.SemesterService.SubjectCount("CS301", "DBMS", first, 9, 0, false)), List.of(), null));
        assertThat(ask("how many dbms classes happened this month").reply()).contains("9 classes from Tue 1 Dec up to today");
        assertThat(mate.countTo("how many classes will happen this month", TODAY.plusDays(9))).isEqualTo(TODAY.plusDays(9));
    }

    @Test
    void datesAreReadInTheNearestYearAndMarksAreNotMarch() {
        LocalDate dec29 = LocalDate.of(2026, 12, 29);
        assertThat(SpokenDate.all("from 5 jan to 20 january", dec29)).containsExactly(LocalDate.of(2027, 1, 5), LocalDate.of(2027, 1, 20));
        assertThat(SpokenDate.all("dec 30, 10 march 2026", dec29)).contains(LocalDate.of(2026, 3, 10));
        assertThat(SpokenDate.all("i got 10 marks and 2 juniors, 31 feb", dec29)).isEmpty();
    }

    @Test
    void severalOrOnlyNearbyCountsAreSaidHonestly() {
        previewsLikeJava();
        fits(3, 66, new FitOption(57, 66, 86.4, 0), new FitOption(58, 66, 87.9, 0));
        ChatReply two = ask("update dbms to 87%");
        assertThat(two.reply()).contains("can be 57/66 or 58/66. Pick the one your portal shows");
        assertThat(two.actions()).hasSize(2);
        fits(3, 43, new FitOption(38, 44, 86.4, 1));
        assertThat(ask("update dbms to 87%").reply()).contains("no count out of 43 shows as 87%").contains("With 1 more it would be 38/44");
        fits(0, 4);
        assertThat(ask("update dbms to 87%").actions()).isEmpty();
    }

    @Test
    void theLastWorkingDayIsOnlyOffered() {
        ChatReply r = ask("last working day was 30 december");
        assertThat(r.reply()).startsWith("Last working day: Wed 30 Dec.").contains("Tap below");
        assertThat(r.actions()).singleElement().satisfies(a -> assertThat(a.lastDay().date()).isEqualTo(LocalDate.of(2026, 12, 30)));
        when(tools.lastWorkingDay(anyLong())).thenReturn(LocalDate.of(2026, 12, 30));
        assertThat(ask("sem 30 dec ko khatam").actions()).isEmpty();
    }

    @Test
    void aLabCanCountAsMore() {
        when(tools.labCount(anyLong(), anyString())).thenReturn(1);
        ChatReply r = ask("java lab counts as 2 attendance");
        assertThat(r.actions()).singleElement().satisfies(a -> assertThat(a.labCount()).isEqualTo(new ChatDtos.LabCount("CS303", "Java Programming", 2, 1)));
        when(tools.labCount(anyLong(), anyString())).thenReturn(null);
        assertThat(ask("dbms lab counts as 2").reply()).contains("don't see a lab");
    }

    @Test
    void countingAndTheOutlookComeFromJava() {
        when(tools.countClasses(anyLong(), any(), any(), any())).thenReturn(new ClassCount(null, TODAY, List.of(new SubjectCount("CS301", "DBMS", LocalDate.of(2026, 12, 11), 4, 1, false)), List.of(LocalDate.of(2026, 12, 15)), null));
        assertThat(ask("how many dbms classes happened till 19 dec").reply()).contains("DBMS: 4 classes since your totals of Thu 10 Dec, up to today.").contains("holidays (Tue 15 Dec) and 1 cancelled");
        when(tools.outlook(anyLong(), any(), any())).thenReturn(new Outlook(null, null, List.of()));
        assertThat(ask("how many classes are left?").reply()).contains("When is your last working day?");
        when(tools.outlook(anyLong(), any(), any())).thenReturn(new Outlook(LocalDate.of(2026, 12, 30), LocalDate.of(2026, 12, 30),
                List.of(new SubjectOutlook("CS301", "DBMS", 31, 40, 77.5, 6, 80.4, 75, 4, 2, true, false))));
        assertThat(ask("dbms me max kitna percent ho sakta hai").reply()).contains("DBMS: 6, zyada se zyada 80.4%").contains("4 attend kar, 2 miss");
        assertThat(ask("how many classes can I bunk in dbms").toolsUsed()).containsExactly("safe_to_skip");
    }

    @Test
    void grantedClassesKeepUnmarkedOnesOpen() {
        previewsLikeJava();
        ChatReply r = ask("ma'am ne dbms me 3 class de di");
        assertThat(r.reply()).contains("DBMS: 31/40 (77.5%) se 34/40 (85%).").contains("tabhi save hoga").doesNotContain("aaj tak");
        assertThat(r.actions().get(0).totals().adjust()).isTrue();
    }

    @Test
    void aPercentageOrAnImpossibleTotalGetsNoButton() {
        previewsLikeJava();
        when(tools.fitPercent(anyLong(), anyString(), any(), any())).thenAnswer(i -> new PercentFit(FitStatus.NO_TIMETABLE, i.getArgument(1), "", null, TODAY, 0, 40, List.of()));
        ChatReply r = ask("update dbms to 87% and os 86%");
        assertThat(r.actions()).isEmpty();
        assertThat(r.reply()).contains("DBMS isn't in your timetable").contains("DBMS (now 31/40), OS (now 27/40)");
        ChatReply wrong = ask("update dbms 50/40");
        assertThat(wrong.actions()).isEmpty();
        assertThat(wrong.reply()).contains("50/40 can't be right");
        assertThat(ask("update dbms 31/40").actions()).isEmpty();
        assertThat(ask("update my attendance").reply()).contains("Tell me the subject");
    }

    @Test
    void ordersToChangeOtherThingsAreAnsweredHonestly() {
        assertThat(ask("change my OS exam to 5 jan").reply()).startsWith("I can't change that from here");
        assertThat(ask("mera exam ki date badal de").reply()).contains("nahi badal sakta");
        assertThat(ask("when is my next exam?").reply()).doesNotContain("can't change");
    }

    @Test
    void okBunkingItGivesAConfirmButtonButSavesNothing() {
        when(tools.todayClasses(anyLong())).thenReturn(new TimetableService.Today(TODAY, List.of(
                new ClassItem(LocalTime.of(9, 0), LocalTime.of(10, 0), "CS301", "DBMS", "R204", Kind.LECTURE, TimetableService.When.NEXT))));
        when(tools.whatIf(anyLong(), eq("CS301"), eq(0), eq(1))).thenReturn(new WhatIfResult(DBMS, subject("CS301", "DBMS", 31, 41)));

        ChatReply r = ask("ok I'm bunking dbms today");
        assertThat(r.actions()).hasSize(1);
        assertThat(r.actions().get(0).type()).isEqualTo("CHECKIN");
        assertThat(r.actions().get(0).entry().status()).isEqualTo(CheckinStatus.BUNKED);
        assertThat(r.actions().get(0).entry().date()).isEqualTo(TODAY);
        assertThat(r.reply()).contains("75.6%").contains("no bunks left").contains("Tap below");
    }

    @Test
    void deadlines() {
        assertThat(ask("what's pending?").reply()).contains("Java lab record").contains("in 5 days");
    }

    @Test
    void smallTalkNeverCarriesData() {
        for (String m : List.of("hi", "hi whats upp", "whats up", "hey bro", "kaise ho", "thanks yaar", "good night", "i am tired", "ok", "who are you",
                "who won the match yesterday", "tell me a joke", "aur bata", "lol", "bore ho raha hu", "you are useless", "gn", "asdfgh")) {
            ChatReply r = ask(m);
            assertThat(r.toolsUsed()).as(m).isEmpty();
            assertThat(r.reply()).as(m).doesNotContainPattern("\\d").doesNotContainIgnoringCase("operating");
        }
    }

    @Test
    void whatItDoesNotKnowItSays() {
        assertThat(ask("who won the match yesterday").reply()).contains("don't know");
        assertThat(ask("match kaun jeeta kal").reply()).contains("nahi pata");
    }

    @Test
    void anUnknownSubjectIsAskedAboutNotGuessed() {
        for (String m : List.of("whats my attendace in DST", "can i bunk dst", "dst ki attendance", "DST attendance?", "dst")) {
            ChatReply r = ask(m);
            assertThat(r.reply()).as(m).startsWith("DST?").contains(m.contains(" ki ") ? "nahi mila" : "can't find").contains("OS").doesNotContain("%");
        }
    }

    @Test
    void typosAreForgiven() {
        assertThat(ask("my attendace").toolsUsed()).containsExactly("attendance_summary");
        assertThat(ask("attendence in netwroks").reply()).contains("Computer Networks is at 75%");
        assertThat(ask("oprating systems ka kya scene hai").reply()).contains("67.5%");
    }

    @Test
    void everydayWordingIsUnderstood() {
        assertThat(ask("which subject is lowest").toolsUsed()).containsExactly("attendance_summary");
        when(tools.todayClasses(1L)).thenReturn(new TimetableService.Today(TODAY, List.of(new ClassItem(
                LocalTime.of(10, 0), LocalTime.of(11, 0), "CS302", "Operating Systems", "R1", Kind.LECTURE, TimetableService.When.DONE))));
        assertThat(ask("aaj os attend ki").actions()).hasSize(1);
        assertThat(SubjectMatcher.match("maths ka kya scene", List.of(OS, subject("MA3", "Discrete Mathematics", 42, 45)))).get()
                .extracting(SubjectAttendance::subjectCode).isEqualTo("MA3");
    }

    /** The same question in two languages: same tool, same numbers, no word of the other language. */
    @Test
    void everyAnswerIsInTheLanguageOfTheQuestion() {
        when(tools.todayClasses(anyLong())).thenReturn(new TimetableService.Today(TODAY, List.of()));
        when(tools.upcomingExams(anyLong())).thenReturn(List.of());
        when(tools.holidays(anyLong())).thenReturn(List.of());
        when(tools.gpa(anyLong())).thenReturn(new com.campusmate.gpa.GpaService.GpaDto(List.of(), null, 0, null, null, null));
        when(tools.whatIf(anyLong(), anyString(), anyInt(), anyInt())).thenReturn(new WhatIfResult(DBMS, subject("CS301", "DBMS", 31, 42)));
        String[][] pairs = {{"how is my attendance?", "meri attendance kaisi hai"}, {"can I bunk os?", "os bunk kar sakta hu kya"}, {"can I skip java?", "java chhod du kya"},
                {"how many bunks do I have?", "kitne bunk bache hai"}, {"what if I miss 2 dbms classes", "agar dbms ke 2 class miss kar du to"}, {"what's due this week?", "is hafte kya due hai"},
                {"when is my next exam?", "exam kab hai"}, {"do I have classes today?", "aaj ki class kab hai"}, {"what is my cgpa?", "mera cgpa kitna hai"}, {"any holidays?", "holidays kab hai"},
                {"what's my attendance in DST?", "dst ki attendance kitni hai"}, {"I am so stressed", "bohot stressed hu yaar"}, {"what can you do?", "help kar yaar"}, {"who are you?", "tu kaun hai"}};
        for (int seed = 0; seed < 4; seed++) {
            RuleBasedChatEngine m = new RuleBasedChatEngine(tools, new Random(seed));
            for (String[] p : pairs) {
                ChatReply en = m.reply(1L, p[0], List.of()), hi = m.reply(1L, p[1], List.of());
                assertThat(Lang.ENGLISH.mismatch(en.reply())).as(p[0] + " -> " + en.reply()).isFalse();
                assertThat(Lang.ENGLISH.mismatch(hi.reply())).as(p[1] + " -> " + hi.reply()).isTrue();
                assertThat(hi.toolsUsed()).as(p[1]).isEqualTo(en.toolsUsed());
                assertThat(hi.reply().replaceAll("[^0-9.%]+", " ").replaceAll("\\. |\\.$", " ").trim().split(" +"))
                        .as(p[0] + ": " + en.reply() + " | " + hi.reply()).containsExactlyInAnyOrder(en.reply().replaceAll("[^0-9.%]+", " ").replaceAll("\\. |\\.$", " ").trim().split(" +"));
            }
        }
    }

    @Test
    void askingForHolidaysInHindiPlansDaysOff() {
        when(tools.daysOff(anyLong(), any(), any())).thenReturn(com.campusmate.planner.domain.SkipPlanner.plan(TODAY, TODAY, java.util.Map.of(), java.util.Set.of(), java.util.Map.of(), 75));
        assertThat(ask("agle hafte kaunse din chutti le sakta hu").toolsUsed()).containsExactly("days_off");
        assertThat(ask("hindi me bolo").reply()).contains("Hindi mein");
    }

    @Test
    void answersFitTheQuestion() {
        assertThat(ask("os ka kya scene hai").reply()).isEqualTo("Operating Systems 67.5% pe hai, thoda tight hai. Next 12 classes attend kar le, 75% pe aa jayega.");
        assertThat(ask("dbms attendance").reply()).isEqualTo("DBMS is at 77.5%, just 1 bunk left.");
        assertThat(ask("can i bunk java").reply()).isEqualTo("Yeah, you can. 6 bunks left in Java Programming, it's at 85.7%.");
    }

    @Test
    void aFollowUpUsesTheLastSubject() {
        Turn before = new Turn("me", "os ka kya scene hai");
        assertThat(ask("aur dbms?", before).reply()).contains("DBMS 77.5%");
        assertThat(ask("kitne bunk bache?", before).reply()).contains("Operating Systems");
        assertThat(ask("kitne bunk bache?").toolsUsed()).containsExactly("attendance_summary");
    }

    @Test
    void noDataSaysSoInsteadOfGuessing() {
        when(tools.attendanceSummary(anyLong())).thenReturn(new AttendanceSummary(null, 0, 75,
                new Overall(0, 0, null, AttendanceStatus.NO_CLASSES), List.of()));
        assertThat(ask("can i bunk dbms").reply()).contains("don't have your attendance");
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
                ChatReply r = m.reply(1L, msg, List.of());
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
        ChatReply r = ask("how much do I need in dbms for an A+?");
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
        ChatReply r = ask("marks needed in cs302 for o");
        assertThat(r.mood()).isEqualTo("honest");
        assertThat(r.reply()).contains("isn't possible").contains("best you can still get is A");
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
        ChatReply r = ask("what marks do I need for 8.5 cgpa");
        assertThat(r.toolsUsed()).containsExactly("marks_plan");
        assertThat(r.reply()).contains("8.65 SGPA").contains("DBMS A+ (75/100)").contains("typical 50 + 50");
    }

    @Test
    void ordinaryNeedSentencesAreNotMistakenForMarksQuestions() {
        ChatReply r = ask("I need a break, what's pending?");
        assertThat(r.toolsUsed()).doesNotContain("marks_needed", "marks_plan");
        when(tools.gpa(anyLong())).thenReturn(new com.campusmate.gpa.GpaService.GpaDto(List.of(), null, 0, null, null, null));
        ChatReply g = ask("what SGPA do I need for 8.5?");
        assertThat(g.toolsUsed()).contains("gpa").doesNotContain("marks_needed", "marks_plan");
    }
    /** Results added, internal marks not: the student's "maintain a cgpa of 9.5". */
    private void onlyResults(String cgpa, String status, String required, String next, boolean nextReachable) {
        when(tools.marks(anyLong())).thenReturn(new MarksDto(List.of(), null));
        org.mockito.Mockito.doThrow(new com.campusmate.common.CampusMateException(com.campusmate.common.ErrorCode.NO_DATA, "no marks")).when(tools).marksPlan(anyLong(), any(), any());
        when(tools.gpa(anyLong())).thenReturn(new GpaService.GpaDto(List.of(), new BigDecimal(cgpa), 40, null, null, null));
        GpaService.FutureDto f = new GpaService.FutureDto(3, 20, new BigDecimal(required), new BigDecimal("9.50"));
        when(tools.degreePlan(1L, new BigDecimal("9.5"))).thenReturn(new GpaService.DegreeDto(status, new BigDecimal("9.5"), new BigDecimal(cgpa), new BigDecimal(required),
                new BigDecimal("9.40"), new BigDecimal("5.10"), 120, 20, 8, List.of(f, f, f, f, f, f), new GpaService.NextSemDto(3, 20, new BigDecimal(next), nextReachable)));
    }

    @Test
    void aCgpaGoalIsAnsweredFromResultsAlone() {
        onlyResults("9.62", "REACHABLE", "9.46", "9.26", true);
        assertThat(ask("okh so what should i do maintain a cgpa of 9.5").reply()).startsWith("You're at 9.62 now. To stay at 9.5, average at least 9.46 SGPA over the remaining 6 sems. "
                + "For sem 3 alone, 9.26 or more keeps you there.").contains("estimate").doesNotContain("haven't").doesNotContain("Error");
        assertThat(ask("9.5 cgpa maintain kaise karu").reply()).startsWith("Abhi tera CGPA 9.62 hai. 9.5 maintain karne ke liye baaki 6 sems mein average 9.46 SGPA chahiye.");
        onlyResults("9.10", "REACHABLE", "9.64", "10.30", false);
        assertThat(ask("what marks do I need for 9.5 cgpa?").reply()).contains("To finish at 9.5").contains("9.64").contains("One sem alone won't be enough").doesNotContain("10.30");
        onlyResults("7.00", "NOT_REACHABLE", "10.75", "17.00", false);
        ChatReply no = ask("how do I get a cgpa of 9.5");
        assertThat(no.reply()).contains("isn't possible").contains("9.40").doesNotContain("10.75");
        assertThat(no.mood()).isEqualTo("honest");
    }

    @Test
    void aCgpaGoalWithoutResultsAsksForThem() {
        when(tools.gpa(anyLong())).thenReturn(new GpaService.GpaDto(List.of(), null, 0, null, null, null));
        assertThat(ask("how do I get 9.5 cgpa").reply()).contains("don't have your grades");
    }

    // ---------------------------------------------------------------- the college's attendance bands

    @Test
    void whenTheCollegeHasAClearBandMateSaysWhichBandTheStudentIsIn() {
        SubjectAttendance inBand = new SubjectAttendance("CS301", "DBMS", 31, 40, 77.5, AttendanceStatus.WARNING, 1, 0, true,
                com.campusmate.attendance.domain.AttendanceZone.CONDONATION, 0, 17, true, null, null);
        when(tools.attendanceSummary(anyLong())).thenReturn(new AttendanceSummary(TODAY.minusDays(1), 0, 75, 85,
                new Overall(31, 40, 77.5, AttendanceStatus.WARNING), List.of(inBand), List.of()));
        ChatReply r = ask("can I bunk dbms?");
        assertThat(r.reply()).contains("below 85%").contains("not below 75%").contains("condonation").contains("next 17");
        assertThat(EMOJI.matcher(r.reply()).find()).isFalse();
    }

    @Test
    void withoutAClearBandTheAnswersStayAsBefore() {
        ChatReply r = ask("can I bunk dbms?");
        assertThat(r.reply()).doesNotContain("condonation").doesNotContain("band");
    }
}
