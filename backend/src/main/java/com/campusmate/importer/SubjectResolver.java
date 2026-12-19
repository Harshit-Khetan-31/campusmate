package com.campusmate.importer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Turns the subject text in a timetable or attendance file into a subject of the student, so the files can come in any
 * order. The text may be the code ("CS301"), the name ("Operating Systems"), what a timetable photo shows ("OS",
 * "CHE", "ENGL", "MAT (T/P)"), and so on. In order:
 * <ol>
 *   <li>the same code, 2. the same name, 3. the initials of a name ("OS"), 4. the start of a name ("CHE" for Chemistry);
 *       steps 3 and 4 count only when exactly one subject fits (a guess between two subjects would be worse than a duplicate);</li>
 *   <li>otherwise a NEW subject is made: its name is the text as written, its code is made from it.</li>
 * </ol>
 * Pure in-memory: nothing is saved until the import is committed, so a preview can show exactly what would happen.
 */
final class SubjectResolver {

    /** A subject that did not exist and will be created when the import is saved. */
    record Created(String code, String name) {
    }

    /** What a piece of text turned into, for showing to the student ("CHE -> Chemistry", "PLC -> new subject"). */
    record Note(String label, String code, String name, boolean isNew) {
    }

    private final Map<String, String> names = new LinkedHashMap<>();   // code -> name
    private final List<Created> created = new ArrayList<>();
    private final Map<String, Note> notes = new LinkedHashMap<>();      // normalised label -> note

    SubjectResolver(Map<String, String> existing) {
        names.putAll(existing);
    }

    /** A subject that now exists (for example one from a subjects file imported earlier in the same request). */
    void add(String code, String name) {
        names.putIfAbsent(code, name == null || name.isBlank() ? code : name);
    }

    List<Created> created() {
        return created;
    }

    List<Note> notes() {
        return new ArrayList<>(notes.values());
    }

    /** @return the code of the subject this text means (an existing one, or a new one that is added to {@link #created()}) */
    String resolve(String label) {
        String raw = label == null ? "" : label.trim().replaceAll("\\s+", " ");
        if (raw.isEmpty()) {
            throw new IllegalArgumentException("the subject is empty");
        }
        String key = norm(raw);
        Note seen = notes.get(key);
        if (seen != null) {
            return seen.code();
        }
        if (quiet.containsKey(key)) {
            return quiet.get(key);
        }
        String base = base(raw);
        String nb = norm(base);

        for (Map.Entry<String, String> e : names.entrySet()) {
            if (norm(e.getKey()).equals(key) || norm(e.getKey()).equals(nb)) {
                return remember(raw, key, e.getKey(), false);
            }
        }
        for (Map.Entry<String, String> e : names.entrySet()) {
            if (norm(e.getValue()).equals(key) || norm(e.getValue()).equals(nb)) {
                return remember(raw, key, e.getKey(), false);
            }
        }
        String byInitials = onlyOne(names, nb.length() >= 2, (n) -> norm(ImportService.initials(n)).equals(nb));
        if (byInitials != null) {
            return remember(raw, key, byInitials, false);
        }
        String byStart = onlyOne(names, nb.length() >= 3, (n) -> norm(n).startsWith(nb));
        if (byStart != null) {
            return remember(raw, key, byStart, false);
        }

        String code = uniqueCode(derive(base.isEmpty() ? raw : base));
        names.put(code, raw);
        created.add(new Created(code, raw));
        return remember(raw, key, code, true);
    }

    private String remember(String raw, String key, String code, boolean isNew) {
        if (isNew || !norm(raw).equals(norm(code))) {
            notes.put(key, new Note(raw, code, names.get(code), isNew));    // worth showing to the student
        } else {
            quiet.put(key, code);                                           // the text was just the code
        }
        return code;
    }

    private final Map<String, String> quiet = new LinkedHashMap<>();

    /** The only code whose name satisfies the test, or null when none or more than one does. */
    private static String onlyOne(Map<String, String> names, boolean allowed, java.util.function.Predicate<String> test) {
        if (!allowed) {
            return null;
        }
        String found = null;
        for (Map.Entry<String, String> e : names.entrySet()) {
            if (test.test(e.getValue())) {
                if (found != null) {
                    return null;
                }
                found = e.getKey();
            }
        }
        return found;
    }

    /** A code for a new subject: the text itself when it is one word ("ESC-I"), else the initials ("IO"). */
    static String derive(String base) {
        String t = base.trim();
        String code;
        if (!t.contains(" ")) {
            code = t.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
        } else {
            code = ImportService.initials(t);
        }
        if (code.isEmpty()) {
            code = "SUB";
        }
        return code.length() > 12 ? code.substring(0, 12) : code;
    }

    private String uniqueCode(String wanted) {
        String code = wanted;
        for (int i = 2; names.containsKey(code); i++) {
            code = wanted + i;
        }
        return code;
    }

    /** Upper case letters and digits only: "ESC-I" and "esc i" are the same text. */
    static String norm(String s) {
        return s == null ? "" : s.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    /** "MAT (T/P)" -> "MAT": the bracket says theory/practical, not which subject. */
    static String base(String s) {
        return s.replaceAll("\\([^)]*\\)", " ").replaceAll("\\s+", " ").trim();
    }

    /** For tests: all codes known now. */
    Set<String> codes() {
        return names.keySet();
    }

    Collection<String> nameList() {
        return names.values();
    }
}
