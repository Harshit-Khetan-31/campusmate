package com.campusmate.chat;

import com.campusmate.chat.ChatDtos.Turn;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The language Mate answers in: the one the student is typing. Decided here in Java, so both engines agree. */
enum Lang {
    ENGLISH, HINGLISH, HINDI;

    private static final Pattern DEVANAGARI = Pattern.compile("[\\u0900-\\u097F]");
    private static final String VERB = "(?:speak|talk|reply|replying|answer|respond|write|tell|say|chat|bol|bolo|bolna|baat|batao|bata|likh|likho|jawab)";
    private static final Pattern ASKED = Pattern.compile("\\b" + VERB + "\\b.{0,25}\\b(english|hindi|hinglish)\\b|\\b(english|hindi|hinglish)\\b.{0,20}\\b" + VERB + "\\b");
    private static final Pattern REFUSED = Pattern.compile("\\b(?:not|don'?t|stop|no|mat|without)\\b.{0,25}\\b(hindi|hinglish|english)\\b|\\b(hindi|hinglish|english)\\b.{0,12}\\b(?:mat|nahi|band)\\b");

    /** Words only Hindi speakers type. Words that exist in both ("me", "is", "to", "main", "ho") are left out on purpose. */
    private static final Set<String> HINDI_WORDS = words("kya kia hai hain h hoon hu hun ka ki ke ko kaa mein mera meri mere merko mujhe mujhko tu tum tera teri tere tumhara aap "
            + "kitna kitne kitni kitta kab kaha kahan kaun kaunsa kaunsi konsa konsi kaise kaisa kaisi kese kaisay kyu kyun kyunki kis kisme kisko aaj kal parso abhi "
            + "nahi nhi nai nahin haan han haa bata batao bta btao bolo bol suno suna sunao kar karu karun karna karni karke karta karti karo karle krna kr kru raha rahi rahe rha rhi rhe "
            + "tha thi aur toh bhi sab sabse sabme kuch kuchh koi hoga hogi honge hona hua hui gaya gayi gaye jana jaana jau jaun jao jaa aana aau aaun lena le lu lun dena de du dun "
            + "chahiye sakta sakti sakte bacha bache bachi baki kam zyada jyada thoda bohot bahut accha acha achha theek thik matlab wala wali wale agar lekin phir fir pehle baad "
            + "chhutti chutti chhod chod chhodu chodu maar maaru padega padegi padhai padhna din hafte mahine zaruri kaam ghar ek teen chaar paanch yeh ye woh wo isme usme iska uska "
            + "dekh dekho samajh samjha pata pagal mast badhiya kharab hum apna apni sahi galat chal chalo mat se");
    private static final Set<String> FRIENDLY_HINDI = words("yaar yar bhai bhaiya scene arre are oye");
    private static final Set<String> ENGLISH_WORDS = words("the a an what what's whats when where which who why how my mine i i'm im i've i'll you you're your we it it's this that these those "
            + "can can't cannot could should would will won't do does did don't didn't am are was were have has had be been in on at of for from with and or but if not any many much "
            + "tell give show need want know think please about there their after before more left still get take make going won next");

    static Lang of(String message, List<Turn> history) {
        // "Reply in English please" holds for the rest of the chat we can see.
        Lang wish = wish(message);
        for (int i = history.size() - 1; wish == null && i >= 0; i--) {
            wish = history.get(i).fromStudent() ? wish(history.get(i).text()) : null;
        }
        if (wish != null) {
            return wish;
        }
        Lang own = guess(message);
        // "dbms?" alone says nothing: stay in the language of the chat so far.
        for (int i = history.size() - 1; own == null && i >= 0; i--) {
            own = history.get(i).fromStudent() ? guess(history.get(i).text()) : null;
        }
        return own == null ? ENGLISH : own;
    }

    boolean english() {
        return this == ENGLISH;
    }

    /** Is the reply clearly in another language than this one? Names and single borrowed words are fine. */
    boolean mismatch(String reply) {
        boolean devanagari = DEVANAGARI.matcher(reply).find();
        if (this == HINDI || devanagari) {
            return (this == HINDI) != devanagari;
        }
        int[] n = count(reply);
        return this == ENGLISH ? n[0] >= 2 : n[0] == 0 && n[1] >= 3;
    }

    private static Lang wish(String message) {
        String m = message.toLowerCase(Locale.ROOT).replace('\u2019', '\'');
        Matcher no = REFUSED.matcher(m);
        if (no.find()) {
            return "english".equals(no.group(1) != null ? no.group(1) : no.group(2)) ? HINGLISH : ENGLISH;
        }
        Matcher yes = ASKED.matcher(m);
        if (yes.find()) {
            return "english".equals(yes.group(1) != null ? yes.group(1) : yes.group(2)) ? ENGLISH : HINGLISH;
        }
        return null;
    }

    private static Lang guess(String message) {
        if (DEVANAGARI.matcher(message).find()) {
            return HINDI;
        }
        int[] n = count(message);
        if (n[0] == 0 && n[1] == 0) {
            return n[2] > 0 ? HINGLISH : null; // "hey bhai"
        }
        return n[0] >= n[1] ? HINGLISH : ENGLISH;
    }

    /** Hindi words, English words, friendly words like "yaar" that English sentences borrow too. */
    private static int[] count(String text) {
        int[] n = new int[3];
        for (String w : text.toLowerCase(Locale.ROOT).replace('\u2019', '\'').split("[^a-z']+")) {
            if (HINDI_WORDS.contains(w)) {
                n[0]++;
            } else if (ENGLISH_WORDS.contains(w)) {
                n[1]++;
            } else if (FRIENDLY_HINDI.contains(w)) {
                n[2]++;
            }
        }
        return n;
    }

    private static Set<String> words(String list) {
        return Set.of(list.split(" "));
    }
}
