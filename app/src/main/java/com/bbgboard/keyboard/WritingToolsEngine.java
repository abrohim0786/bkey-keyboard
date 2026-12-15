package com.bbgboard.keyboard;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Pure-Java hybrid offline + optional cloud AI writing tools engine.
 * Works 100% offline with zero latency and zero API key required. If the user supplies an
 * optional Gemini API key in Advanced settings (and the build has network access), calls the
 * Gemini API on a background executor with an 8s timeout and gracefully falls back to the local
 * offline engine on any error.
 */
final class WritingToolsEngine {
    private WritingToolsEngine() {}

    static final int ACTION_PROOFREAD = 0;
    static final int ACTION_PROFESSIONAL = 1;
    static final int ACTION_FRIENDLY = 2;
    static final int ACTION_CONCISE = 3;
    static final int ACTION_FIX_PUNCTUATION = 4;

    private static final String GEMINI_MODEL = "gemini-4-hydrogen";
    private static final int CLOUD_TIMEOUT_MS = 8_000;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-writing-tools");
        t.setDaemon(true);
        return t;
    });

    interface Callback {
        void onComplete(String result, boolean fromCloud);
    }

    private static final SureMisspellings MISSPELLINGS = new SureMisspellings();
    private static final Map<String, String> CONTRACTIONS = new LinkedHashMap<>();
    private static final Map<String, String> PRO_SHORTHAND = new LinkedHashMap<>();
    private static final Map<String, String> CONCISE_PHRASES = new LinkedHashMap<>();

    static {
        MISSPELLINGS.add(KeyboardPreferences.LANG_EN, EnglishTypos.all());

        // Common missing-apostrophe contractions (safe unambiguous forms only).
        CONTRACTIONS.put("dont", "don't");
        CONTRACTIONS.put("cant", "can't");
        CONTRACTIONS.put("wont", "won't");
        CONTRACTIONS.put("im", "I'm");
        CONTRACTIONS.put("ive", "I've");
        CONTRACTIONS.put("didnt", "didn't");
        CONTRACTIONS.put("doesnt", "doesn't");
        CONTRACTIONS.put("isnt", "isn't");
        CONTRACTIONS.put("arent", "aren't");
        CONTRACTIONS.put("wasnt", "wasn't");
        CONTRACTIONS.put("werent", "weren't");
        CONTRACTIONS.put("hasnt", "hasn't");
        CONTRACTIONS.put("havent", "haven't");
        CONTRACTIONS.put("hadnt", "hadn't");
        CONTRACTIONS.put("shouldnt", "shouldn't");
        CONTRACTIONS.put("couldnt", "couldn't");
        CONTRACTIONS.put("wouldnt", "wouldn't");
        CONTRACTIONS.put("youre", "you're");
        CONTRACTIONS.put("theyre", "they're");
        CONTRACTIONS.put("thats", "that's");
        CONTRACTIONS.put("whats", "what's");
        CONTRACTIONS.put("whos", "who's");
        CONTRACTIONS.put("theres", "there's");
        CONTRACTIONS.put("heres", "here's");
        CONTRACTIONS.put("youll", "you'll");
        CONTRACTIONS.put("theyll", "they'll");
        CONTRACTIONS.put("youve", "you've");
        CONTRACTIONS.put("theyve", "they've");
        CONTRACTIONS.put("weve", "we've");
        CONTRACTIONS.put("couldve", "could've");
        CONTRACTIONS.put("wouldve", "would've");
        CONTRACTIONS.put("shouldve", "should've");

        // Chat shorthand expansions for Professional mode.
        PRO_SHORTHAND.put("u", "you");
        PRO_SHORTHAND.put("ur", "your");
        PRO_SHORTHAND.put("pls", "please");
        PRO_SHORTHAND.put("plz", "please");
        PRO_SHORTHAND.put("thx", "thank you");
        PRO_SHORTHAND.put("ty", "thank you");
        PRO_SHORTHAND.put("btw", "by the way");
        PRO_SHORTHAND.put("asap", "as soon as possible");
        PRO_SHORTHAND.put("gonna", "going to");
        PRO_SHORTHAND.put("wanna", "want to");
        PRO_SHORTHAND.put("gotta", "need to");
        PRO_SHORTHAND.put("msg", "message");
        PRO_SHORTHAND.put("info", "information");
        PRO_SHORTHAND.put("idk", "I am not sure");
        PRO_SHORTHAND.put("imo", "in my opinion");
        PRO_SHORTHAND.put("tbh", "to be honest");
        PRO_SHORTHAND.put("fyi", "for your information");

        // Redundant filler phrases trimmed in Concise mode (longest first).
        CONCISE_PHRASES.put("at this point in time", "now");
        CONCISE_PHRASES.put("at the present time", "now");
        CONCISE_PHRASES.put("due to the fact that", "because");
        CONCISE_PHRASES.put("for the purpose of", "for");
        CONCISE_PHRASES.put("in the event that", "if");
        CONCISE_PHRASES.put("in order to", "to");
        CONCISE_PHRASES.put("with regard to", "about");
        CONCISE_PHRASES.put("in regards to", "about");
        CONCISE_PHRASES.put("a large number of", "many");
        CONCISE_PHRASES.put("has the ability to", "can");
        CONCISE_PHRASES.put("is able to", "can");
        CONCISE_PHRASES.put("make a decision", "decide");
        CONCISE_PHRASES.put("give consideration to", "consider");
    }

    private static final Pattern WORD_PATTERN = Pattern.compile("\\b([A-Za-z]+)\\b");
    private static final Pattern MULTI_SPACE = Pattern.compile("[ \\t]{2,}");
    private static final Pattern SPACE_BEFORE_PUNCT = Pattern.compile("\\s+([,.;:?!])");
    private static final Pattern MISSING_SPACE_AFTER_PUNCT = Pattern.compile("([,.;:?!])([A-Za-z])");
    private static final Pattern STANDALONE_I = Pattern.compile("(?<![A-Za-z'])i(?![A-Za-z'])");
    private static final Pattern FILLER_WORDS = Pattern.compile(
            "(?i)\\b(basically|actually|literally|honestly|just really)\\b\\s*");
    private static final Pattern REPEATED_VERY = Pattern.compile("(?i)\\bvery\\s+very\\b");
    private static final Pattern QUESTION_START = Pattern.compile(
            "(?i)^(what|where|when|why|how|who|which|whose|whom|can you|could you|would you|"
                    + "will you|do you|did you|does|are you|is it|is there|have you|should i|"
                    + "kya|kaise|kahan|kaha|kyun|kyu|kab|kemon|kothay|kem|kasa|epdi|eppadi)\\b.*");

    /**
     * Runs the requested writing tool synchronously on the built-in offline engine.
     * Pure Java, zero network calls, zero Android framework dependencies.
     */
    static String processLocal(String input, int action) {
        if (input == null) return "";
        String trimmed = input.trim();
        if (trimmed.isEmpty()) return "";

        switch (action) {
            case ACTION_FIX_PUNCTUATION:
                return fixPunctuation(trimmed);
            case ACTION_PROFESSIONAL:
                return makeProfessional(trimmed);
            case ACTION_FRIENDLY:
                return makeFriendly(trimmed);
            case ACTION_CONCISE:
                return makeConcise(trimmed);
            case ACTION_PROOFREAD:
            default:
                return proofread(trimmed);
        }
    }

    /**
     * Runs asynchronously: if an optional Gemini API key is configured, attempts the cloud rewrite
     * first and falls back smoothly to the local offline engine on any timeout/network/permission
     * error. When no API key is set, computes locally and invokes the callback immediately on the
     * worker thread (callers marshal to UI thread as needed).
     */
    static void processAsync(String input, int action, String apiKey, Callback callback) {
        final String localResult = processLocal(input, action);
        final String key = apiKey == null ? "" : apiKey.trim();
        if (key.isEmpty() || input == null || input.trim().isEmpty()) {
            callback.onComplete(localResult, false);
            return;
        }
        EXECUTOR.execute(() -> {
            String cloud = tryGeminiRewrite(input.trim(), action, key);
            if (cloud != null && !cloud.trim().isEmpty()) {
                callback.onComplete(cloud.trim(), true);
            } else {
                callback.onComplete(localResult, false);
            }
        });
    }

    static String proofread(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String s = normalizeSpacing(text);
        s = replaceWords(s, true, false);
        s = fixStandaloneI(s);
        s = normalizePunctuationSpacing(s);
        s = capitalizeSentences(s);
        s = ensureTrailingPunctuation(s);
        return s.trim();
    }

    static String fixPunctuation(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String s = normalizeSpacing(text);
        s = fixStandaloneI(s);
        s = normalizePunctuationSpacing(s);
        s = capitalizeSentences(s);
        s = ensureTrailingPunctuation(s);
        return s.trim();
    }

    static String makeProfessional(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String s = normalizeSpacing(text);
        s = replaceWords(s, true, true);
        s = fixStandaloneI(s);
        // Polish overly casual openings/closings
        s = s.replaceFirst("(?i)^hey(\\s+there)?\\b([,!]?)", "Hello$2");
        s = s.replaceFirst("(?i)^hi\\s+guys\\b([,!]?)", "Hello everyone$1");
        s = s.replaceAll("(?i)\\bthanks\\s+a\\s+lot\\b", "thank you very much");
        s = s.replaceAll("(?i)\\bthanks\\b", "thank you");
        s = s.replaceAll("(?i)\\bokay\\b|\\bok\\b", "understood");
        // Replace multiple exclamation marks with a single period for a composed tone
        s = s.replaceAll("!{2,}", ".");
        s = normalizePunctuationSpacing(s);
        s = capitalizeSentences(s);
        s = ensureTrailingPunctuation(s);
        return s.trim();
    }

    static String makeFriendly(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String s = proofread(text);
        s = s.replaceFirst("(?i)^to whom it may concern[,:]?\\s*", "Hi there, ");
        s = s.replaceFirst("(?i)^dear\\s+(sir|madam|sir/madam)[,:]?\\s*", "Hi there, ");
        s = s.replaceAll("(?i)\\bplease be advised that\\b", "just wanted to let you know that");
        s = s.replaceAll("(?i)\\bkindly\\b", "please");
        s = s.replaceAll("(?i)\\bregards,\\s*$", "Warm regards,");
        s = s.replaceAll("(?i)\\bsincerely,\\s*$", "Best wishes,");
        if (s.matches("(?i)^thank you\\.$")) {
            s = "Thanks so much!";
        } else if (s.matches("(?i)^hello\\.$")) {
            s = "Hi there!";
        } else if (s.endsWith(".") && !s.endsWith("...") && s.length() <= 80
                && !s.contains("sorry") && !s.contains("unfortunately")) {
            // Warm short polite notes slightly when appropriate
            String lower = s.toLowerCase(Locale.ROOT);
            if (lower.startsWith("thank") || lower.startsWith("glad") || lower.startsWith("happy")
                    || lower.startsWith("welcome") || lower.startsWith("great")
                    || lower.startsWith("sounds good") || lower.startsWith("see you")) {
                s = s.substring(0, s.length() - 1) + "!";
            }
        }
        s = capitalizeSentences(s);
        return s.trim();
    }

    static String makeConcise(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String s = normalizeSpacing(text);
        for (Map.Entry<String, String> e : CONCISE_PHRASES.entrySet()) {
            Pattern p = Pattern.compile("(?i)\\b" + Pattern.quote(e.getKey()) + "\\b");
            Matcher m = p.matcher(s);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                String match = m.group();
                String rep = matchCase(match, e.getValue());
                m.appendReplacement(sb, Matcher.quoteReplacement(rep));
            }
            m.appendTail(sb);
            s = sb.toString();
        }
        s = FILLER_WORDS.matcher(s).replaceAll("");
        s = REPEATED_VERY.matcher(s).replaceAll("very");
        s = proofread(s);
        return s.trim();
    }

    /**
     * Pure-Java voice transcript post-processor used by Advanced Voice Typing.
     * Capitalizes sentence starts (and after . ? !), inserts automatic ? for clear question
     * phrases (English + Indian Roman questions), adds . to completed statements, and never
     * duplicates punctuation already provided by the speech engine.
     */
    static String formatVoiceTranscript(String raw, boolean atSentenceStart) {
        if (raw == null) return "";
        String s = normalizeSpacing(raw);
        if (s.isEmpty()) return "";
        s = fixStandaloneI(s);
        s = normalizePunctuationSpacing(s);

        if (atSentenceStart) {
            s = capitalizeSentences(s);
        } else {
            // Only capitalize letters following internal sentence-ending punctuation
            s = capitalizeAfterTerminalPunctuation(s);
        }

        char last = s.charAt(s.length() - 1);
        if (!isTerminalPunctuation(last)) {
            if (looksLikeQuestion(s)) {
                s = s + "?";
            } else if (hasMultipleWordsOrSubstantialText(s)) {
                s = s + ".";
            }
        }
        return s;
    }

    private static boolean hasMultipleWordsOrSubstantialText(String s) {
        return s.indexOf(' ') > 0 || s.length() >= 2;
    }

    private static boolean looksLikeQuestion(String s) {
        // Check the last clause/sentence in the transcript
        int lastTerm = Math.max(s.lastIndexOf('.'), Math.max(s.lastIndexOf('!'), s.lastIndexOf('?')));
        String tail = lastTerm >= 0 ? s.substring(lastTerm + 1).trim() : s.trim();
        if (tail.isEmpty()) return false;
        return QUESTION_START.matcher(tail).matches();
    }

    private static boolean isTerminalPunctuation(char c) {
        return c == '.' || c == '?' || c == '!' || c == '؟' || c == '।' || c == '。';
    }

    private static String normalizeSpacing(String text) {
        String s = text.replace("\r\n", "\n").replace('\r', '\n');
        s = MULTI_SPACE.matcher(s).replaceAll(" ");
        return s.trim();
    }

    private static String normalizePunctuationSpacing(String text) {
        String s = SPACE_BEFORE_PUNCT.matcher(text).replaceAll("$1");
        s = MISSING_SPACE_AFTER_PUNCT.matcher(s).replaceAll("$1 $2");
        s = MULTI_SPACE.matcher(s).replaceAll(" ");
        return s;
    }

    private static String fixStandaloneI(String text) {
        return STANDALONE_I.matcher(text).replaceAll("I");
    }

    private static String replaceWords(String text, boolean fixTyposAndContractions, boolean expandShorthand) {
        Matcher m = WORD_PATTERN.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String word = m.group(1);
            String lower = word.toLowerCase(Locale.ROOT);
            String replacement = null;

            if (expandShorthand && PRO_SHORTHAND.containsKey(lower)) {
                replacement = matchCase(word, PRO_SHORTHAND.get(lower));
            } else if (fixTyposAndContractions && CONTRACTIONS.containsKey(lower)) {
                String c = CONTRACTIONS.get(lower);
                replacement = c.startsWith("I'") ? c : matchCase(word, c);
            } else if (fixTyposAndContractions) {
                String fixed = MISSPELLINGS.check(word, Collections.singleton(KeyboardPreferences.LANG_EN));
                if (fixed != null && !fixed.equals(word)) {
                    replacement = fixed;
                }
            }

            if (replacement != null) {
                m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(word));
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String capitalizeSentences(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        boolean capNext = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (capNext && Character.isLetter(c)) {
                sb.append(Character.toUpperCase(c));
                capNext = false;
            } else {
                sb.append(c);
                if (c == '.' || c == '?' || c == '!' || c == '\n') {
                    capNext = true;
                } else if (!Character.isWhitespace(c) && c != '"' && c != '\'' && c != '(') {
                    capNext = false;
                }
            }
        }
        return sb.toString();
    }

    private static String capitalizeAfterTerminalPunctuation(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        boolean capNext = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (capNext && Character.isLetter(c)) {
                sb.append(Character.toUpperCase(c));
                capNext = false;
            } else {
                sb.append(c);
                if (c == '.' || c == '?' || c == '!' || c == '\n') {
                    capNext = true;
                } else if (!Character.isWhitespace(c)) {
                    capNext = false;
                }
            }
        }
        return sb.toString();
    }

    private static String ensureTrailingPunctuation(String text) {
        String s = text.trim();
        if (s.isEmpty()) return s;
        char last = s.charAt(s.length() - 1);
        if (isTerminalPunctuation(last) || last == ':' || last == ';') return s;
        if (looksLikeQuestion(s)) return s + "?";
        return s + ".";
    }

    private static String matchCase(String original, String replacement) {
        if (original == null || original.isEmpty() || replacement == null || replacement.isEmpty()) {
            return replacement;
        }
        if (original.length() > 1 && original.equals(original.toUpperCase(Locale.ROOT))) {
            return replacement.toUpperCase(Locale.ROOT);
        }
        if (Character.isUpperCase(original.charAt(0))) {
            return Character.toUpperCase(replacement.charAt(0)) + replacement.substring(1);
        }
        return replacement;
    }

    private static String promptForAction(int action) {
        switch (action) {
            case ACTION_PROFESSIONAL:
                return "Rewrite the following text in a clear, polite, professional tone. Return only the rewritten text with no quotes or commentary.";
            case ACTION_FRIENDLY:
                return "Rewrite the following text in a warm, natural, friendly tone. Return only the rewritten text with no quotes or commentary.";
            case ACTION_CONCISE:
                return "Make the following text concise and clear while preserving its meaning. Return only the rewritten text with no quotes or commentary.";
            case ACTION_FIX_PUNCTUATION:
                return "Fix only capitalization, spacing, and punctuation in the following text without changing words. Return only the corrected text.";
            case ACTION_PROOFREAD:
            default:
                return "Proofread and fix spelling, grammar, and punctuation in the following text while keeping the same meaning and language. Return only the corrected text.";
        }
    }

    private static String tryGeminiRewrite(String text, int action, String apiKey) {
        HttpsURLConnection conn = null;
        try {
            String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + GEMINI_MODEL + ":generateContent?key="
                    + java.net.URLEncoder.encode(apiKey, "UTF-8");
            conn = (HttpsURLConnection) new URL(endpoint).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CLOUD_TIMEOUT_MS);
            conn.setReadTimeout(CLOUD_TIMEOUT_MS);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setDoOutput(true);

            JSONObject part = new JSONObject();
            part.put("text", promptForAction(action) + "\n\n" + text);
            JSONArray parts = new JSONArray();
            parts.put(part);
            JSONObject content = new JSONObject();
            content.put("parts", parts);
            JSONArray contents = new JSONArray();
            contents.put(content);
            JSONObject body = new JSONObject();
            body.put("contents", contents);

            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }

            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) return null;

            StringBuilder resp = new StringBuilder();
            try (InputStream is = conn.getInputStream();
                 BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) resp.append(line);
            }
            JSONObject json = new JSONObject(resp.toString());
            JSONArray candidates = json.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) return null;
            JSONObject first = candidates.optJSONObject(0);
            if (first == null) return null;
            JSONObject cObj = first.optJSONObject("content");
            if (cObj == null) return null;
            JSONArray cParts = cObj.optJSONArray("parts");
            if (cParts == null || cParts.length() == 0) return null;
            JSONObject p0 = cParts.optJSONObject(0);
            return p0 != null ? p0.optString("text", null) : null;
        } catch (Throwable ignored) {
            // Gracefully fall back to local offline engine (e.g., offline, timeout, or lite build without INTERNET).
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
