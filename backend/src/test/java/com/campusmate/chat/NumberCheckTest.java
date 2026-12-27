package com.campusmate.chat;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusmate.attendance.AttendanceDtos.SubjectInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The last guard before a student reads an AI reply: a number Java did not give never gets through. */
class NumberCheckTest {

    static final List<SubjectInfo> SUBJECTS = List.of(new SubjectInfo("CS301", "DBMS", 4, null, null, true, true),
            new SubjectInfo("CS302", "Operating Systems", 4, null, null, true, true), new SubjectInfo("MA3", "Mathematics 3", 4, null, null, true, true));

    NumberCheck check;

    @BeforeEach
    void setUp() throws Exception {
        check = new NumberCheck(SUBJECTS, LocalDate.of(2026, 12, 28));
        check.proof(new ObjectMapper().readTree("""
                {"thresholdPercent":75,"overall":{"attended":152,"total":192,"percent":79.2},"subjects":[
                 {"subjectCode":"CS301","subjectName":"DBMS","attended":31,"total":40,"percent":77.5,"canSkip":1,"mustAttend":0},
                 {"subjectCode":"CS302","subjectName":"Operating Systems","attended":27,"total":40,"percent":67.5,"canSkip":0,"mustAttend":12}],
                 "deadlines":[{"title":"OS assignment 3","due":"2027-01-14","daysLeft":17}],
                 "exam":{"name":"DBMS Mid-sem","date":"2027-01-21","start":"10:00:00","room":"Hall A"},
                 "slots":[{"start":"14:15:00","end":"15:05:00"}]}"""));
    }

    private void good(String reply) {
        assertThat(check.unsupported(reply)).as(reply).isEmpty();
    }

    private void bad(String reply) {
        assertThat(check.unsupported(reply)).as(reply).isNotEmpty();
    }

    @Test
    void numbersFromJavaPass() {
        good("DBMS 77.5% pe hai, 1 bunk bacha hai.");
        good("Thoda tight hai yaar, OS 67.5% pe hai. Next 12 classes attend kar le, 75% pe aa jayega.");
        good("OS 67.5% pe hai aur DBMS 77.5% pe, overall 79.2%.");
        good("Bas badhiya, tu bata?");
    }

    @Test
    void inventedOrRoundedNumbersAreStopped() {
        bad("DBMS 80% pe hai.");
        bad("OS lagbhag 68% pe hai.");
        bad("You can skip 7 classes.");
        bad("100% safe ho.");
        bad("3 bunks bache hain.");
    }

    @Test
    void aNumberOfOneSubjectCannotBeSaidAboutAnother() {
        bad("DBMS 67.5% pe hai.");
        bad("OS 77.5% pe hai, chill kar.");
        bad("OS overall 79.2% pe hai.");
        good("Operating Systems mein 27 of 40.");
    }

    @Test
    void numbersInWordsCount() {
        bad("DBMS mein do bunk bache hain.");
        bad("OS mein ek bunk bacha hai.");
        good("DBMS mein ek bunk bacha hai.");
        good("Ek kaam kar, thoda so ja.");
    }

    @Test
    void timesAndDatesInAnyStyle() {
        good("Exam 21 Jan ko hai, 10 am, Hall A.");
        good("Exam January 21st at 10:00.");
        good("Class 2:15 pm se hai, 14:15 pe.");
        good("Class 2:15 to 3:05 pm.");
        good("14 Jan ko due hai, 17 din bache.");
        good("21 aur 14 Jan ko dekh le.");
        bad("Exam 22 Jan ko hai.");
        bad("Exam 11 am pe hai.");
        bad("20 aur 21 Jan ko exam hai.");
    }

    @Test
    void digitsInNamesAreNotFigures() {
        good("OS assignment 3 due hai.");
        good("Mathematics 3 ka data nahi hai.");
        bad("Mathematics 3 mein 3 bunks bache hain.");
    }

    @Test
    void aListLengthProvesACountButNotBunks() {
        good("2 subjects hain tere.");
        bad("2 bunks bache hain.");
        bad("DBMS mein 2 classes skip kar sakta hai.");
    }

    @Test
    void idsAreNotProof() throws Exception {
        check.proof(new ObjectMapper().readTree("{\"id\":5}"));
        bad("5 bunks bache hain.");
    }
}
