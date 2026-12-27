package com.campusmate.chat;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** The words Mate's basic mode knows, and forgiving spelling ("attendace", "tommorow"). */
final class Words {

    /** Words worth correcting: a typo in one of these would otherwise lose the whole question. */
    private static final List<String> KEYWORDS = List.of("attendance", "percentage", "tomorrow", "timetable", "deadline", "deadlines",
            "assignment", "assignments", "schedule", "holiday", "holidays", "cancelled", "semester", "pending", "classes", "subject",
            "subjects", "today", "lecture", "bunk", "marks", "exams");

    /** Everyday words that can never be a subject the student is asking about. */
    static final Set<String> KNOWN = Set.copyOf(Arrays.asList(("a aa aaj ab abhi about absent ache acha achha add ah all am an and any are attend attended "
            + "attending at aur bacha bache bachi bas batao bata bta be been below bhai bhi bolo bro bunk bunking bunked but buddy by can cancel canceled cancelled "
            + "cgpa chal chalega chahiye chhod chhodu chod chodu chhuttiyan chhutti class classes college could crossed current dekh dekho details did didn do does doing "
            + "done dono dost due dude each ek enough ever everything exam exams far first for from full get gaya gayi gaye give go going gone good gpa had hai hain has have he "
            + "hello help hey hi ho hoga hogi hona how hua hu hum hun i if im in is it its itna ja jaana jana jau just ka kab kaam kaha kahan kaisa kaise kaisi kal kar karna karu "
            + "karun kaun ke keep khatam ki kitna kitne kitni kon konsa koi ko kya kyu kyun last leave lecture lectures left let live low lab maar maarna maaru main man many marks mat may maths "
            + "me mein mera mere meri miss missed missing month more much mujhe my na nahi need next nhi no not now number of off ok okay on one only or out overall pass past "
            + "pata pe pending per percent percentage please plan plz present rahi raha raho rahe safe same sakta sakte sakti scene se sem semester should show skip skipped skipping so sab "
            + "some status still subject subjects such sir take tell than that the theek their them then there these they thik this till time to toh today tomorrow total tu tum "
            + "tera tere teri up us use very wala wale want was we week went were what whats when where which who why will wise with would ya yaar yar ye yeh yes yesterday yet you your "
            + "attendance bunks chance days day monday tuesday wednesday thursday friday saturday sunday parso morning evening night two three four five zero ghar trip rule rules minimum required "
            + "timetable schedule deadline deadlines assignment assignments holiday holidays history record records today's exact exactly really actually kitta bohot bahut zyada kam jyada thoda risk "
            + "result results grade grades sgpa target reach detention detained short shortage teacher prof professor friend friends movie party cricket match boss bol sun hey hii hlo helo").split("\\s+")));

    private Words() {
    }

    /** Lower case, only letters, digits and a few signs, one space around every word, common typos corrected. */
    static String normalise(String message) {
        String m = message.toLowerCase(Locale.ROOT).replace('\u2019', '\'').replaceAll("[^a-z0-9.%' ]", " ").replaceAll("\\.(?!\\d)", " ").replaceAll("\\s+", " ").trim();
        return " " + Arrays.stream(m.split(" ")).map(Words::correct).collect(Collectors.joining(" ")) + " ";
    }

    private static String correct(String w) {
        if (w.length() < 5 || KNOWN.contains(w)) {
            return w;
        }
        return KEYWORDS.stream().filter(k -> typo(w, k)).findFirst().orElse(w);
    }

    /** One wrong, missing, extra or swapped letter; two for words of 8 letters or more. The first letter must be right. */
    static boolean typo(String a, String b) {
        return a.length() >= 5 && b.length() >= 5 && a.charAt(0) == b.charAt(0) && distance(a, b) <= (Math.min(a.length(), b.length()) >= 8 ? 2 : 1);
    }

    private static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            for (int j = 0; j <= b.length(); j++) {
                if (i == 0 || j == 0) {
                    d[i][j] = i + j;
                    continue;
                }
                int same = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + same);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }
}
