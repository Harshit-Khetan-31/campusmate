package com.campusmate.chat;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusmate.chat.ChatDtos.Turn;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Mate answers in the language the student types. */
class LangTest {

    private static void is(Lang lang, String... messages) {
        for (String m : messages) {
            assertThat(Lang.of(m, List.of())).as(m).isEqualTo(lang);
        }
    }

    @Test
    void englishIsEnglish() {
        is(Lang.ENGLISH, "what's my attendance in operating systems?", "can I bunk tomorrow", "hi", "whats up", "I'm so tired of this", "dbms attendance", "next exam",
                "how many classes can I skip in java yaar", "Could you please tell me what is due this week?", "is it safe to skip on monday?", "thanks", "tell me a joke",
                "who are you", "do I have to go to college", "give me the full plan", "which are the main exams", "when is the holiday");
    }

    @Test
    void romanHindiIsHinglish() {
        is(Lang.HINGLISH, "os ka kya scene hai", "kal bunk kar sakta hoon?", "aur dbms?", "mera cgpa kitna hai", "kya haal hai", "hey bhai", "kitne bunk bache", "is hafte kya due hai",
                "bohot stressed hu exams ki wajah se", "aaj java bunk kar raha hu", "os me kitni h", "theek hai", "joke suna", "attendance bata");
    }

    @Test
    void hindiScriptIsHindi() {
        is(Lang.HINDI, "\u092E\u0947\u0930\u0940 attendance \u0915\u093F\u0924\u0928\u0940 \u0939\u0948");
    }

    @Test
    void aBareSubjectFollowsTheChat() {
        Turn hindi = new Turn("me", "os ka kya scene hai"), english = new Turn("me", "how am I doing in os?"), mate = new Turn("mate", "Thoda tight hai yaar.");
        assertThat(Lang.of("dbms?", List.of(hindi, mate))).isEqualTo(Lang.HINGLISH);
        assertThat(Lang.of("dbms?", List.of(english, mate))).isEqualTo(Lang.ENGLISH);
        assertThat(Lang.of("and what about dbms?", List.of(hindi, mate))).isEqualTo(Lang.ENGLISH);
        assertThat(Lang.of("dbms?", List.of(mate))).as("Mate's own words do not count").isEqualTo(Lang.ENGLISH);
    }

    @Test
    void anExplicitWishWins() {
        is(Lang.ENGLISH, "english me baat kar", "reply in English please", "stop replying in hindi", "hindi mat bol yaar");
        is(Lang.HINGLISH, "can you talk in hindi", "hindi me bolo", "answer in hinglish");
        assertThat(Lang.of("os ka kya scene hai", List.of(new Turn("me", "please reply in english"), new Turn("mate", "Sure!")))).isEqualTo(Lang.ENGLISH);
    }

    @Test
    void aReplyInTheWrongLanguageIsNoticed() {
        assertThat(Lang.ENGLISH.mismatch("Thoda tight hai yaar, 67.5% pe hai.")).isTrue();
        assertThat(Lang.ENGLISH.mismatch("A bit tight, yaar. You're at 67.5%.")).isFalse();
        assertThat(Lang.HINGLISH.mismatch("You are at 67.5%, so attend the next 12 classes.")).isTrue();
        assertThat(Lang.HINGLISH.mismatch("DBMS theek hai, 77.5%.")).isFalse();
        assertThat(Lang.HINGLISH.mismatch("DBMS: 1 bunk")).isFalse();
    }
}
