package com.bbgboard.keyboard;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java natural voice dictation post-processor for bkey.
 *
 * When verbatim mode is off, cleans spoken hesitation fillers ("um", "uh", "erm", "hmm", "ah"),
 * collapses repeated word stutters ("I I want" -> "I want"), resolves spoken self-corrections
 * ("meet at 5 no wait 6" -> "Meet at 6.", "call Alex I mean Sarah" -> "Call Sarah."),
 * capitalizes sentences and standalone "I", and appends smart terminal punctuation without
 * duplicating existing marks.
 */
final class BkeyVoiceCleaner {

    private BkeyVoiceCleaner() {}

    // Isolated spoken hesitation fillers, optionally followed by comma/spaces.
    private static final Pattern SPOKEN_FILLERS = Pattern.compile(
            "(?i)(?:^|(?<=\\s|[(\\[{\"'\\-,;:]))(?:um+|uh+|erm+|hmm+|ah+)(?=$|\\s|[.,!?;:)\\]\"'\\-])[,\\s]*");

    // Consecutive duplicate word stutters ("I I want" -> "I want", "the the cat" -> "the cat").
    private static final Pattern DUPLICATE_STUTTER = Pattern.compile(
            "(?iu)\\b(\\p{L}+)\\s+\\1\\b");

    // Spoken self-correction markers ("no wait", "wait no", "I mean", "scratch that").
    private static final Pattern SELF_CORRECTION_MARKER = Pattern.compile(
            "(?i)[,;]?\\s*\\b(?:no\\s+wait|wait\\s+no|i\\s+mean|scratch\\s+that)\\b[,:;]?\\s*");

    private static final Pattern FULL_CLAUSE_STARTER = Pattern.compile(
            "(?i)^(i|i'm|i'll|i've|i'd|we|we're|let's|lets|you|he|she|they|it|please|can|could|will|would|should|don't|dont|do|did|never\\s+mind|forget\\s+it|just|make\\s+it|change\\s+it)\\b.*");

    private static final Pattern STANDALONE_I = Pattern.compile("\\bi\\b");
    private static final Pattern I_CONTRACTIONS = Pattern.compile("\\bi'(m|ve|ll|d)\\b");

    private static final Pattern QUESTION_OPENERS = Pattern.compile(
            "(?i)^(who|what|where|when|why|how|is|are|was|were|do|does|did|can|could|will|would|should|have|has|had|may|might|kya|kyun|kyu|kab|kahan|kaun|kaise|kitna|kitne|kemon|kothay|kobe|keno|ki|ke)\\b.*");
    private static final Pattern QUESTION_TRAILERS = Pattern.compile(
            "(?i).*\\b(kya|na|hai na|haina|right|okay|ok|ki|tai na)\\s*$");

    static String clean(String raw, boolean atSentenceStart) {
        return clean(raw, atSentenceStart, false);
    }

    static String clean(String raw, boolean atSentenceStart, boolean verbatim) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";

        if (!verbatim) {
            // 1. Strip hesitation fillers first so self-correction boundaries align cleanly.
            s = SPOKEN_FILLERS.matcher(s).replaceAll(" ");
            s = s.replaceAll("\\s+([,.;:?!])", "$1");
            s = s.replaceAll(",\\s*,+", ",");
            s = s.replaceAll("^[,;:\\s]+", "");
            s = s.replaceAll("[ \\t\\r\\n]+", " ").trim();

            // 2. Resolve spoken self-corrections ("X no wait Y", "X I mean Y", "X scratch that Y").
            s = applySelfCorrections(s);

            // 3. Collapse repeated consecutive word stutters (loop handles triple stutters).
            String prev;
            do {
                prev = s;
                s = DUPLICATE_STUTTER.matcher(s).replaceAll("$1");
            } while (!s.equals(prev));
        }

        s = s.replaceAll("[ \\t\\r\\n]+", " ").trim();
        if (s.isEmpty()) return "";

        // Capitalize standalone English "i" and common contractions ("i'm", "i've", "i'll", "i'd").
        s = STANDALONE_I.matcher(s).replaceAll("I");
        Matcher cm = I_CONTRACTIONS.matcher(s);
        StringBuffer cb = new StringBuffer();
        while (cm.find()) {
            cm.appendReplacement(cb, "I'" + cm.group(1));
        }
        cm.appendTail(cb);
        s = cb.toString();

        // Capitalize sentence start and letters after terminal punctuation.
        StringBuilder out = new StringBuilder(s.length() + 1);
        boolean capNext = atSentenceStart;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (capNext && Character.isLetter(ch)) {
                out.append(Character.toUpperCase(ch));
                capNext = false;
            } else {
                out.append(ch);
                if (ch == '.' || ch == '?' || ch == '!' || ch == '।' || ch == '۔') {
                    capNext = true;
                } else if (!Character.isWhitespace(ch) && ch != '"' && ch != '\'' && ch != '(') {
                    capNext = false;
                }
            }
        }
        String formatted = out.toString().trim();
        if (formatted.isEmpty()) return "";

        char last = formatted.charAt(formatted.length() - 1);
        boolean hasTerminal = (last == '.' || last == '?' || last == '!'
                || last == '।' || last == '۔' || last == ',' || last == ';' || last == ':');
        if (!hasTerminal) {
            String lower = formatted.toLowerCase(Locale.ROOT);
            boolean hasQuestionMarker = QUESTION_OPENERS.matcher(lower).matches()
                    || QUESTION_TRAILERS.matcher(lower).matches();
            if (hasQuestionMarker) {
                formatted = formatted + "?";
            } else if (formatted.indexOf(' ') >= 0 || atSentenceStart) {
                formatted = formatted + ".";
            }
        }
        return formatted;
    }

    /**
     * Resolves spoken self-corrections left-to-right:
     * - "pizza no wait pasta" -> "pasta"
     * - "I want pizza no wait pasta" -> "I want pasta"
     * - "meet at 5 pm no wait 6 pm" -> "meet at 6 pm"
     * - "send it to Alex I mean Sarah" -> "send it to Sarah"
     * - "let's go now no wait let's wait until 5" -> "let's wait until 5"
     */
    static String applySelfCorrections(String input) {
        if (input == null || input.isEmpty()) return "";
        String current = input;
        for (int guard = 0; guard < 6; guard++) {
            Matcher m = SELF_CORRECTION_MARKER.matcher(current);
            if (!m.find()) break;

            String before = current.substring(0, m.start()).trim();
            String after = current.substring(m.end()).trim();

            // If a second marker appears inside `after`, resolve up to that marker first.
            Matcher next = SELF_CORRECTION_MARKER.matcher(after);
            String remainder = "";
            if (next.find()) {
                remainder = after.substring(next.start());
                after = after.substring(0, next.start()).trim();
            }

            if (before.isEmpty()) {
                current = (after + remainder).trim();
                continue;
            }
            if (after.isEmpty()) {
                // "bring the file scratch that" -> drop the last clause.
                int clauseBreak = lastSentenceBreak(before);
                String kept = clauseBreak >= 0 ? before.substring(0, clauseBreak + 1).trim() : "";
                current = (kept + " " + remainder).trim();
                continue;
            }

            // Separate any earlier finished sentences so we only revise the active clause.
            int clauseBreak = lastSentenceBreak(before);
            String prefix = clauseBreak >= 0 ? before.substring(0, clauseBreak + 1).trim() : "";
            String activeClause = clauseBreak >= 0 ? before.substring(clauseBreak + 1).trim() : before;

            String[] clauseWords = activeClause.isEmpty() ? new String[0] : activeClause.split("\\s+");
            String[] afterWords = after.split("\\s+");

            String revisedClause;
            boolean replaceWholeClause = clauseWords.length <= afterWords.length
                    || afterWords.length >= 4
                    || (afterWords.length >= 2 && FULL_CLAUSE_STARTER.matcher(after).matches());

            if (replaceWholeClause) {
                revisedClause = after;
            } else {
                // Replace the trailing N words of the active clause (matching the replacement's length).
                int dropCount = afterWords.length;
                StringBuilder sb = new StringBuilder();
                int keepCount = clauseWords.length - dropCount;
                for (int i = 0; i < keepCount; i++) {
                    if (i > 0) sb.append(' ');
                    sb.append(clauseWords[i]);
                }
                if (sb.length() > 0) sb.append(' ');
                sb.append(after);
                revisedClause = sb.toString();
            }

            String combined = prefix.isEmpty() ? revisedClause : (prefix + " " + revisedClause);
            current = (combined + remainder).trim();
        }
        return current.replaceAll("[ \\t\\r\\n]+", " ").trim();
    }

    private static int lastSentenceBreak(String s) {
        int best = -1;
        for (int i = s.length() - 1; i >= 0; i--) {
            char c = s.charAt(i);
            if (c == '.' || c == '?' || c == '!' || c == '।' || c == '۔') {
                best = i;
                break;
            }
        }
        return best;
    }
}
