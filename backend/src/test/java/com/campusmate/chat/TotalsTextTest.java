package com.campusmate.chat;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.domain.TotalsUpdate;
import com.campusmate.chat.ChatDtos.Turn;
import com.campusmate.chat.TotalsText.Ask;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TotalsTextTest {

    static final List<SubjectAttendance> SUBJECTS = List.of(RuleBasedChatEngineTest.subject("DST", "Data Structures", 40, 49),
            RuleBasedChatEngineTest.subject("CS2", "Object Oriented Programming", 12, 15), RuleBasedChatEngineTest.DBMS);

    private static Optional<List<Ask>> read(String m) {
        return TotalsText.read(m, SUBJECTS, Optional.empty(), LocalDate.of(2026, 12, 30));
    }

    private static Ask set(String code, int a, int t) {
        return new Ask(code, TotalsUpdate.set(a, t));
    }

    @ParameterizedTest
    @ValueSource(strings = {"dst is 43/49 and oops 13 out of 15", "update karde dst 43 out of 49, oop 13/15", "43/49 dst, 13/15 oops",
            "DST 49 me se 43 aur OOPS 15 mein se 13", "my new attendance:\ndst 43 of 49\noops 13 / 15"})
    void readsAttendedOutOfTotalPerSubject(String m) {
        assertThat(read(m)).contains(List.of(set("DST", 43, 49), set("CS2", 13, 15)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ma'am gave me 3 classes in dst", "maam ne dst me 3 class de di", "she gave me three extra classes for dst"})
    void grantedClassesAreAddedToAttendedOnly(String m) {
        assertThat(read(m)).contains(List.of(new Ask("DST", TotalsUpdate.add(3, 0))));
    }

    @Test
    void aPercentageHasNoFigures() {
        assertThat(read("so tu update karde attendace mere board pe dst is 87% and oops is 86%"))
                .contains(List.of(new Ask("DST", null, new BigDecimal("87"), null), new Ask("CS2", null, new BigDecimal("86"), null)));
        assertThat(read("update my attendance")).contains(List.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {"I got 43/50 marks in dst", "dst exam on 28/12", "can I bunk 2 of 3 dst classes", "if dst is 43/49 am I safe?", "dst kitna hai", "hi",
            "what if I attend 5 classes of dst", "how is dst", "I need 85% in dst", "dst is 87%?", "24/7 busy yaar", "sir gave me 2 assignments in dst"})
    void otherMessagesAreNotUpdates(String m) {
        assertThat(read(m)).isEmpty();
    }

    @Test
    void theDateOfTheFiguresIsRead() {
        LocalDate dec30 = LocalDate.of(2026, 12, 30);
        assertThat(read("dst is 87% till 30th december")).contains(List.of(new Ask("DST", null, new BigDecimal("87"), dec30)));
        assertThat(read("dst 43/49 till 28/12")).contains(List.of(new Ask("DST", TotalsUpdate.set(43, 49), null, LocalDate.of(2026, 12, 28))));
        assertThat(SpokenDate.all("from 5 jan to jan 9", dec30)).containsExactly(LocalDate.of(2027, 1, 5));
        assertThat(SpokenDate.all("5 jan se 9 jan tak", dec30)).containsExactly(LocalDate.of(2027, 1, 5), LocalDate.of(2027, 1, 9));
        assertThat(SpokenDate.all("31 feb, 43/49, sem 1/2 done", dec30)).isEmpty();
    }

    @Test
    void onlyNumbersTheStudentTypedCount() {
        List<Turn> chat = List.of(new Turn("me", "dst 43 hai"), new Turn("mate", "Kitni mein se? Abhi 40/49 hai."));
        assertThat(TotalsText.typed("49 mein se, aur 3 classes di, two classes, 87%", chat)).containsExactlyInAnyOrder(43, 49, 3, 2);
    }
}
