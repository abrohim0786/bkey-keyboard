package com.bbgboard.keyboard;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Splits joined tokens:
 * <ul>
 *   <li>Soft-punctuation joins like {@code "French,indoi"} into {@code "French"} and {@code "indoi"}.</li>
 *   <li>Compound joined words like {@code "Rohimkhan"} -> {@code "Rohim Khan"},
 *       {@code "goodmorning"} -> {@code "good morning"}, {@code "kemonacho"} -> {@code "kemon acho"},
 *       {@code "kyahua"} -> {@code "kya hua"}, or any pair of known dictionary/learned words.</li>
 * </ul>
 */
final class WordSplit {
    private WordSplit() {}

    interface WordChecker {
        /** Returns a positive familiarity/frequency score (> 0) if the lowercase word is known, or 0 otherwise. */
        int wordScore(String lowerWord);
    }

    private static final Map<String, String[]> COMMON_COMPOUNDS = new HashMap<>();
    private static final Set<String> INDIAN_SURNAMES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "khan", "sharma", "singh", "patel", "kumar", "verma", "gupta", "das", "roy", "sen",
            "ali", "ahmed", "ahmad", "hussain", "husain", "islam", "rahman", "uddin", "sheikh",
            "shaikh", "ansari", "malik", "alam", "begum", "devi", "bose", "dutta", "nair", "reddy",
            "rao", "iyer", "joshi", "mehta", "jain", "agarwal", "mishra", "tiwari", "pandey",
            "yadav", "chauhan", "thakur", "kapoor", "malhotra", "bhatia", "chatterjee", "mukherjee",
            "banerjee", "ghosh", "mondal", "sarkar", "biswas", "hasan", "hassan", "chowdhury",
            "chaudhury", "prasad", "sinha", "kulkarni", "deshmukh", "patil", "naidu", "menon"
    )));
    private static final Set<String> COMMON_FIRST_NAMES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "rohim", "rahim", "karim", "imran", "salman", "shah", "amir", "aamir", "farhan", "arjun",
            "rohan", "rahul", "priya", "ananya", "pooja", "neha", "amit", "sumit", "vikram", "sanjay",
            "vijay", "ajay", "deepak", "ravi", "suresh", "ramesh", "abrohim", "ibrahim", "arman",
            "sohel", "tanvir", "rakib", "sakib", "tariq", "zain", "ayesha", "fatima", "sana", "zara",
            "kabir", "aryan", "aditya", "nikhil", "ankit", "rohit", "mohit", "virat", "sachin"
    )));
    private static final Set<String> SHORT_JOIN_WORDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "to", "in", "on", "at", "of", "by", "is", "it", "me", "my", "we", "he", "go", "do", "so",
            "no", "up", "ho", "ki", "na", "ka", "ke", "se", "pe", "tu", "ya", "hi"
    )));

    static {
        COMMON_COMPOUNDS.put("goodmorning", new String[]{"good", "morning"});
        COMMON_COMPOUNDS.put("goodnight", new String[]{"good", "night"});
        COMMON_COMPOUNDS.put("goodevening", new String[]{"good", "evening"});
        COMMON_COMPOUNDS.put("goodafternoon", new String[]{"good", "afternoon"});
        COMMON_COMPOUNDS.put("thankyou", new String[]{"thank", "you"});
        COMMON_COMPOUNDS.put("takecare", new String[]{"take", "care"});
        COMMON_COMPOUNDS.put("howareyou", new String[]{"how", "are you"});
        COMMON_COMPOUNDS.put("seeyou", new String[]{"see", "you"});
        COMMON_COMPOUNDS.put("missyou", new String[]{"miss", "you"});
        COMMON_COMPOUNDS.put("loveyou", new String[]{"love", "you"});
        COMMON_COMPOUNDS.put("kemonacho", new String[]{"kemon", "acho"});
        COMMON_COMPOUNDS.put("kemonachen", new String[]{"kemon", "achen"});
        COMMON_COMPOUNDS.put("kikorcho", new String[]{"ki", "korcho"});
        COMMON_COMPOUNDS.put("kiholo", new String[]{"ki", "holo"});
        COMMON_COMPOUNDS.put("bhaloacho", new String[]{"bhalo", "acho"});
        COMMON_COMPOUNDS.put("bhaloachi", new String[]{"bhalo", "achi"});
        COMMON_COMPOUNDS.put("kyahua", new String[]{"kya", "hua"});
        COMMON_COMPOUNDS.put("kyakar", new String[]{"kya", "kar"});
        COMMON_COMPOUNDS.put("kyahaal", new String[]{"kya", "haal"});
        COMMON_COMPOUNDS.put("kyahal", new String[]{"kya", "hal"});
        COMMON_COMPOUNDS.put("kaiseho", new String[]{"kaise", "ho"});
        COMMON_COMPOUNDS.put("kahanho", new String[]{"kahan", "ho"});
        COMMON_COMPOUNDS.put("kahaho", new String[]{"kaha", "ho"});
        COMMON_COMPOUNDS.put("thikhai", new String[]{"thik", "hai"});
        COMMON_COMPOUNDS.put("theekhai", new String[]{"theek", "hai"});
        COMMON_COMPOUNDS.put("nahihai", new String[]{"nahi", "hai"});
        COMMON_COMPOUNDS.put("nhihai", new String[]{"nhi", "hai"});
        COMMON_COMPOUNDS.put("hogaya", new String[]{"ho", "gaya"});
        COMMON_COMPOUNDS.put("kemcho", new String[]{"kem", "cho"});
        COMMON_COMPOUNDS.put("kasaahes", new String[]{"kasa", "ahes"});
        COMMON_COMPOUNDS.put("meranaam", new String[]{"mera", "naam"});
    }

    /** Brackets and quotes that open before a word and are not part of it. */
    private static final String BRACKETS = "([{<«‹“„";
    private static final String OPENING = BRACKETS + "\"'‘¿¡";

    private static boolean isSoft(char c) {
        return c == ',' || c == ';' || c == ':' || c == '،' || c == '؛' || BRACKETS.indexOf(c) >= 0;
    }

    /** Where the word of the token starts: after its opening marks when a letter follows them, or
     *  when there is nothing else; otherwise 0 ("(5", "<3"). A word in single quotes keeps both:
     *  the one that closes it looks like an apostrophe. */
    static int wordStart(String token) {
        int n = token.length(), i = 0;
        boolean quoted = n > 1 && isSingleQuote(token.charAt(n - 1));
        while (i < n && OPENING.indexOf(token.charAt(i)) >= 0 && !(quoted && isSingleQuote(token.charAt(i)))) i++;
        return i == n || Character.isLetter(token.charAt(i)) || isSingleQuote(token.charAt(i)) ? i : 0;
    }

    private static boolean isSingleQuote(char c) {
        return c == '\'' || c == '‘' || c == '’';
    }

    /** A letter, or a vowel sign after it (Bangla, Hindi, Arabic). */
    private static boolean endsWord(char c) {
        int t = Character.getType(c);
        return Character.isLetter(c) || t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK;
    }

    static boolean isOpening(char c) {
        return OPENING.indexOf(c) >= 0;
    }

    /** Returns {head, tail} when the token is letters + separator + letters, otherwise null. */
    static String[] splitAtSoftPunct(String token) {
        if (token == null || token.length() < 3) return null;
        if (token.indexOf('@') >= 0 || token.contains("://") || token.contains("www.")) return null;
        for (int i = 0; i < token.length(); i++) {
            if (Character.isDigit(token.charAt(i))) return null;
        }
        int cut = -1;
        for (int i = token.length() - 1; i >= 1; i--) {
            if (isSoft(token.charAt(i))) { cut = i; break; }
        }
        if (cut < 1) return null;
        int end = cut;
        while (end > 0 && isSoft(token.charAt(end - 1))) end--;
        int start = cut + 1;
        if (end <= 0 || start >= token.length()) return null;
        if (!endsWord(token.charAt(end - 1)) || !Character.isLetter(token.charAt(start))) return null;
        return new String[]{token.substring(0, end), token.substring(start)};
    }

    /**
     * Suggests a space-separated split (e.g. {@code "Rohimkhan"} -> {@code "Rohim Khan"},
     * {@code "goodmorning"} -> {@code "good morning"}, {@code "kemonacho"} -> {@code "kemon acho"})
     * when {@code rawToken} is a joined compound of two valid words and NOT already a known single word.
     * Returns {@code null} when no confident split exists.
     */
    static String splitCompoundWord(String rawToken, WordChecker checker) {
        if (rawToken == null) return null;
        String token = rawToken.trim();
        int len = token.length();
        if (len < 5 || len > 28) return null;
        for (int i = 0; i < len; i++) {
            char c = token.charAt(i);
            if (!((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z'))) return null;
        }

        String lower = token.toLowerCase(Locale.ROOT);
        boolean firstUpper = Character.isUpperCase(token.charAt(0));
        boolean allUpper = token.equals(token.toUpperCase(Locale.ROOT));

        // 1. High-confidence built-in English & Indian Roman compound phrases
        String[] preset = COMMON_COMPOUNDS.get(lower);
        if (preset != null) {
            return formatSplit(preset[0], preset[1], firstUpper, allUpper, false);
        }

        // Never split a word that is already a legitimate single dictionary/learned word
        if (checker != null && checker.wordScore(lower) > 0) {
            return null;
        }

        // 2. Explicit camelCase join like "RohimKhan" or "goodMorning"
        int camelCut = findSingleCamelSplit(token);
        if (camelCut >= 2 && len - camelCut >= 2) {
            String left = lower.substring(0, camelCut);
            String right = lower.substring(camelCut);
            boolean rightIsName = INDIAN_SURNAMES.contains(right);
            if (isValidPart(left, checker) && isValidPart(right, checker)) {
                return formatSplit(left, right, firstUpper, allUpper, true || rightIsName);
            }
        }

        // 3. Name + Indian surname join (e.g. "Rohimkhan" -> "Rohim Khan", "amitsharma" -> "Amit Sharma")
        for (int i = 3; i <= len - 3; i++) {
            String left = lower.substring(0, i);
            String right = lower.substring(i);
            if (INDIAN_SURNAMES.contains(right)) {
                boolean leftKnown = COMMON_FIRST_NAMES.contains(left)
                        || (checker != null && checker.wordScore(left) > 0)
                        || (firstUpper && left.length() >= 4);
                if (leftKnown) {
                    return formatSplit(left, right, firstUpper || COMMON_FIRST_NAMES.contains(left),
                            allUpper, true);
                }
            }
        }

        // 4. General dictionary + user-learned two-word split (choose highest combined familiarity)
        if (checker == null) return null;
        String bestLeft = null;
        String bestRight = null;
        long bestScore = 0;

        for (int i = 2; i <= len - 2; i++) {
            String left = lower.substring(0, i);
            String right = lower.substring(i);
            if (left.length() == 2 && !SHORT_JOIN_WORDS.contains(left)) continue;
            if (right.length() == 2 && !SHORT_JOIN_WORDS.contains(right)) continue;
            if (left.length() == 2 && right.length() < 3) continue;
            if (right.length() == 2 && left.length() < 3) continue;

            int ls = checker.wordScore(left);
            int rs = checker.wordScore(right);
            if (ls <= 0 || rs <= 0) continue;

            // Prefer balanced splits (avoid splitting common suffixes/prefixes accidentally)
            long balanceBonus = (left.length() >= 3 && right.length() >= 3) ? 500L : 0L;
            long score = (long) Math.min(ls, rs) * 4L + (long) ls + (long) rs + balanceBonus;
            if (score > bestScore) {
                bestScore = score;
                bestLeft = left;
                bestRight = right;
            }
        }

        if (bestLeft != null && bestRight != null) {
            boolean capSecond = INDIAN_SURNAMES.contains(bestRight);
            return formatSplit(bestLeft, bestRight, firstUpper, allUpper, capSecond);
        }
        return null;
    }

    private static boolean isValidPart(String lower, WordChecker checker) {
        return INDIAN_SURNAMES.contains(lower)
                || COMMON_FIRST_NAMES.contains(lower)
                || SHORT_JOIN_WORDS.contains(lower)
                || (checker != null && checker.wordScore(lower) > 0);
    }

    private static int findSingleCamelSplit(String token) {
        int cut = -1;
        for (int i = 1; i < token.length(); i++) {
            if (Character.isUpperCase(token.charAt(i)) && Character.isLowerCase(token.charAt(i - 1))) {
                if (cut != -1) return -1;
                cut = i;
            }
        }
        return cut;
    }

    private static String formatSplit(String left, String right, boolean firstUpper,
                                      boolean allUpper, boolean capSecond) {
        if (allUpper) {
            return left.toUpperCase(Locale.ROOT) + " " + right.toUpperCase(Locale.ROOT);
        }
        String l = firstUpper ? capFirst(left) : left;
        String r = capSecond ? capFirst(right) : right;
        return l + " " + r;
    }

    private static String capFirst(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
