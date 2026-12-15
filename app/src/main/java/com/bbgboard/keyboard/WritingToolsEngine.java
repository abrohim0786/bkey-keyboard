package com.bbgboard.keyboard;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 4-Tier AI Writing Tools Engine:
 * <ol>
 *   <li>Tier 1: On-device Google ML Kit GenAI (Gemini Nano via AICore) on supported full-flavor API 26+ devices.</li>
 *   <li>Tier 2: Optional user Gemini Cloud API ({@code gemini-2.5-flash} -> {@code gemini-2.5-flash-lite}).</li>
 *   <li>Tier 3: Zero-key open-source LanguageTool ({@code api.languagetool.org/v2/check}) on full flavor for grammar proofreading.</li>
 *   <li>Tier 4: Built-in 100% offline rule-based engine (zero latency, zero API key required).</li>
 * </ol>
 */
final class WritingToolsEngine {
    private WritingToolsEngine() {}

    static final int ACTION_PROOFREAD = 0;
    static final int ACTION_PROFESSIONAL = 1;
    static final int ACTION_FRIENDLY = 2;
    static final int ACTION_CONCISE = 3;
    static final int ACTION_SHORTEN = ACTION_CONCISE;
    static final int ACTION_FIX_PUNCTUATION = 4;
    static final int ACTION_REPHRASE = 5;
    static final int ACTION_EMOJIFY = 6;
    static final int ACTION_ELABORATE = 7;

    static final String SOURCE_GEMINI_NANO = "Gemini Nano";
    static final String SOURCE_GEMINI_AI = "Gemini AI";
    static final String SOURCE_LANGUAGETOOL = "LanguageTool";
    static final String SOURCE_OFFLINE = "Offline";

    static final String MSG_NO_EMOJI_NEEDED = "Your text works better without adding emojis";

    static final String GEMINI_MODEL = "gemini-2.5-flash";
    static final String GEMINI_FALLBACK_MODEL = "gemini-2.5-flash-lite";
    private static final String LANGUAGETOOL_ENDPOINT = "https://api.languagetool.org/v2/check";
    private static final int CLOUD_TIMEOUT_MS = 10_000;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-writing-tools");
        t.setDaemon(true);
        return t;
    });

    interface Callback {
        void onComplete(List<String> suggestions, String sourceBadge, String statusMessage, String errorHint);
    }

    private static final class CloudResult {
        final String text;
        final int httpCode;
        final String errorHint;

        CloudResult(String text, int httpCode, String errorHint) {
            this.text = text;
            this.httpCode = httpCode;
            this.errorHint = errorHint;
        }
    }

    private static final SureMisspellings MISSPELLINGS = new SureMisspellings();
    private static final Map<String, String> CONTRACTIONS = new LinkedHashMap<>();
    private static final Map<String, String> EXPAND_CONTRACTIONS = new LinkedHashMap<>();
    private static final Map<String, String> PRO_SHORTHAND = new LinkedHashMap<>();
    private static final Map<String, String> CONCISE_PHRASES = new LinkedHashMap<>();
    private static final Map<String, String> REPHRASE_PHRASES = new LinkedHashMap<>();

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

        // Expanded formal forms for offline Elaborate mode.
        EXPAND_CONTRACTIONS.put("don't", "do not");
        EXPAND_CONTRACTIONS.put("can't", "cannot");
        EXPAND_CONTRACTIONS.put("won't", "will not");
        EXPAND_CONTRACTIONS.put("didn't", "did not");
        EXPAND_CONTRACTIONS.put("doesn't", "does not");
        EXPAND_CONTRACTIONS.put("isn't", "is not");
        EXPAND_CONTRACTIONS.put("aren't", "are not");
        EXPAND_CONTRACTIONS.put("i'm", "I am");
        EXPAND_CONTRACTIONS.put("i've", "I have");
        EXPAND_CONTRACTIONS.put("you're", "you are");
        EXPAND_CONTRACTIONS.put("we're", "we are");
        EXPAND_CONTRACTIONS.put("they're", "they are");
        EXPAND_CONTRACTIONS.put("that's", "that is");

        // Chat shorthand expansions for Professional / Elaborate mode.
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

        // Redundant filler phrases trimmed in Shorten/Concise mode (longest first).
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

        // Clean natural phrasing alternatives for offline Rephrase mode.
        REPHRASE_PHRASES.put("a lot of", "plenty of");
        REPHRASE_PHRASES.put("very good", "great");
        REPHRASE_PHRASES.put("very bad", "poor");
        REPHRASE_PHRASES.put("make sure", "ensure");
        REPHRASE_PHRASES.put("right now", "at the moment");
        REPHRASE_PHRASES.put("kind of", "somewhat");
        REPHRASE_PHRASES.put("find out", "discover");
        REPHRASE_PHRASES.put("talk about", "discuss");
        REPHRASE_PHRASES.put("help out", "assist");
        REPHRASE_PHRASES.put("get back to", "reply to");
    }

    private static final Pattern WORD_PATTERN = Pattern.compile("\\b([A-Za-z]+)\\b");
    private static final Pattern MULTI_SPACE = Pattern.compile("[ \\t]{2,}");
    private static final Pattern SPACE_BEFORE_PUNCT = Pattern.compile("\\s+([,.;:?!])");
    private static final Pattern MISSING_SPACE_AFTER_PUNCT = Pattern.compile("([,.;:?!])([A-Za-z])");
    private static final Pattern STANDALONE_I = Pattern.compile("(?<![A-Za-z'])i(?![A-Za-z'])");
    private static final Pattern DUPLICATE_WORD = Pattern.compile(
            "(?i)\\b(the|a|an|is|are|was|were|to|in|of|for|and|or|it|that|this|with|on|at|by|from|you|we|i|he|she|they|my|your|our|ho|hai|kya)\\s+\\1\\b");
    private static final Pattern FILLER_WORDS = Pattern.compile(
            "(?i)\\b(basically|actually|literally|honestly|just really)\\b\\s*");
    private static final Pattern REPEATED_VERY = Pattern.compile("(?i)\\bvery\\s+very\\b");
    private static final Pattern QUESTION_START = Pattern.compile(
            "(?i)^(what|where|when|why|how|who|which|whose|whom|can you|could you|would you|"
                    + "will you|do you|did you|does|are you|is it|is there|have you|should i|"
                    + "kya|kaise|kahan|kaha|kyun|kyu|kab|kemon|kothay|kem|kasa|epdi|eppadi)\\b.*");
    private static final Pattern EMBEDDED_QUESTION_PHRASE = Pattern.compile(
            "(?i).*\\b(kya hua|kya kar|kya hal|kya haal|kya baat|kaise ho|kaise hai|kaise hain|"
                    + "kaisa hai|kaisi hai|kahan ho|kaha ho|kahan hai|kaha hai|kahan ja|kab aoge|"
                    + "kab aaoge|kyun hua|kyu hua|kemon acho|kemon achen|ki korcho|ki korchen|"
                    + "ki holo|ki hoyeche|kothay acho|kem cho|kasa ahes|kashi ahes|theek ho|thik ho)\\b.*");
    private static final Pattern TRAILING_QUESTION_TAG = Pattern.compile(
            "(?i).*(?:,\\s*right|\\b(?:kya|na|huh|isn't it|aren't you|don't you|won't you))$");
    private static final Pattern HINGLISH_BENGLISH_MARKER = Pattern.compile(
            "(?i)\\b(kya|hua|hogaya|gaya|gayi|nahi|nhi|haan|accha|acha|theek|thik|kaise|kahan|kaha|"
                    + "kyun|kyu|kab|bhai|bhaiya|yaar|dost|hai|hain|karo|karna|raha|rahi|mera|tera|tum|"
                    + "aap|hum|abhi|baad|mein|samajh|batao|bata|chal|chalo|kemon|acho|achen|korcho|"
                    + "korchen|tumi|ami|bhalo|kothay|holo|hoyeche|kem|cho|kasa|ahes|shukriya|namaste)\\b");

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
            case ACTION_REPHRASE:
                return makeRephrase(trimmed);
            case ACTION_EMOJIFY:
                return makeEmojify(trimmed);
            case ACTION_ELABORATE:
                return makeElaborate(trimmed);
            case ACTION_PROOFREAD:
            default:
                return proofread(trimmed);
        }
    }

    /**
     * Runs the 4-tier pipeline asynchronously:
     * <ol>
     *   <li>Tier 1: On-device Google ML Kit GenAI (Gemini Nano) returning up to 3 variations.</li>
     *   <li>Tier 2: Optional user Gemini API key ({@code gemini-2.5-flash} -> {@code gemini-2.5-flash-lite}).</li>
     *   <li>Tier 3: Zero-key LanguageTool grammar API on full flavor for proofreading.</li>
     *   <li>Tier 4: Improved offline engine with clear status/hint messaging.</li>
     * </ol>
     */
    static void processAsync(Context context, String input, int action, String apiKey,
                             String langCode, Callback callback) {
        final String trimmed = input == null ? "" : input.trim();
        if (trimmed.isEmpty()) {
            callback.onComplete(Collections.emptyList(), SOURCE_OFFLINE, null, null);
            return;
        }
        final String key = apiKey == null ? "" : apiKey.trim();
        final Context appCtx = context != null ? context.getApplicationContext() : null;

        EXECUTOR.execute(() -> {
            final String localResult = processLocal(trimmed, action);

            // Clean Emojify guard: if text already contains emojis and user runs Emojify,
            // allow Tier 1/2 to try if available, else return the friendly guidance message.
            final boolean alreadyHasEmojis = containsEmoji(trimmed);

            // Tier 1: Official Google ML Kit GenAI On-Device (Gemini Nano, full flavor API 26+)
            List<String> nanoResults = OnDeviceGenAiHelper.tryRun(appCtx, trimmed, action, langCode);
            if (nanoResults != null && !nanoResults.isEmpty()) {
                List<String> cleaned = cleanSuggestionList(nanoResults);
                if (!cleaned.isEmpty()) {
                    if (action == ACTION_EMOJIFY && alreadyHasEmojis && cleaned.size() == 1
                            && cleaned.get(0).equals(trimmed)) {
                        callback.onComplete(cleaned, SOURCE_GEMINI_NANO, MSG_NO_EMOJI_NEEDED, null);
                    } else {
                        callback.onComplete(cleaned, SOURCE_GEMINI_NANO, null, null);
                    }
                    return;
                }
            }

            boolean hasNet = appCtx == null || hasInternetPermission(appCtx);

            // Tier 2: Optional user Gemini Cloud API (gemini-2.5-flash + gemini-2.5-flash-lite fallback)
            String cloudErrorHint = null;
            if (hasNet && !key.isEmpty()) {
                CloudResult cloud = tryGeminiWithFallback(trimmed, action, key);
                if (cloud.text != null && !cloud.text.trim().isEmpty()) {
                    List<String> parsed = parseCloudVariations(cloud.text);
                    if (!parsed.isEmpty()) {
                        if (action == ACTION_EMOJIFY && alreadyHasEmojis && parsed.size() == 1
                                && parsed.get(0).equals(trimmed)) {
                            callback.onComplete(parsed, SOURCE_GEMINI_AI, MSG_NO_EMOJI_NEEDED, null);
                        } else {
                            callback.onComplete(parsed, SOURCE_GEMINI_AI, null, null);
                        }
                        return;
                    }
                }
                cloudErrorHint = cloud.errorHint;
            } else if (!hasNet) {
                cloudErrorHint = "Lite build (offline)";
            } else {
                cloudErrorHint = "Add API key";
            }

            // Tier 3: Zero-key open-source LanguageTool on full flavor for grammar proofreading
            if (hasNet && (action == ACTION_PROOFREAD || action == ACTION_FIX_PUNCTUATION)) {
                String ltResult = tryLanguageToolCheck(trimmed);
                if (ltResult != null && !ltResult.trim().isEmpty()) {
                    callback.onComplete(Collections.singletonList(ltResult.trim()),
                            SOURCE_LANGUAGETOOL, null, null);
                    return;
                }
            }

            // Tier 4: Improved Offline Fallback
            if (action == ACTION_EMOJIFY && alreadyHasEmojis) {
                callback.onComplete(Collections.singletonList(trimmed),
                        SOURCE_OFFLINE, MSG_NO_EMOJI_NEEDED, cloudErrorHint);
                return;
            }
            callback.onComplete(Collections.singletonList(localResult),
                    SOURCE_OFFLINE, null, cloudErrorHint);
        });
    }

    static boolean hasInternetPermission(Context context) {
        if (context == null) return false;
        try {
            return context.checkSelfPermission(Manifest.permission.INTERNET)
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean containsEmoji(String text) {
        if (text == null || text.isEmpty()) return false;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (cp >= 0x1F300 || (cp >= 0x2600 && cp <= 0x27BF)) {
                return true;
            }
        }
        return false;
    }

    static boolean looksLikeHinglishOrBenglish(String text) {
        if (text == null || text.trim().isEmpty()) return false;
        return HINGLISH_BENGLISH_MARKER.matcher(text).find();
    }

    static String proofread(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String s = normalizeSpacing(text);
        s = removeAccidentalDuplicates(s);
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
        s = removeAccidentalDuplicates(s);
        s = replaceWords(s, true, true);
        s = fixStandaloneI(s);
        s = s.replaceFirst("(?i)^hey(\\s+there)?\\b([,!]?)", "Hello$2");
        s = s.replaceFirst("(?i)^hi\\s+guys\\b([,!]?)", "Hello everyone$1");
        s = s.replaceAll("(?i)\\bthanks\\s+a\\s+lot\\b", "thank you very much");
        s = s.replaceAll("(?i)\\bthanks\\b", "thank you");
        s = s.replaceAll("(?i)\\bokay\\b|\\bok\\b", "understood");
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
        s = removeAccidentalDuplicates(s);
        s = applyPhraseMap(s, CONCISE_PHRASES);
        s = FILLER_WORDS.matcher(s).replaceAll("");
        s = REPEATED_VERY.matcher(s).replaceAll("very");
        s = proofread(s);
        return s.trim();
    }

    static String makeRephrase(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String s = normalizeSpacing(text);
        s = removeAccidentalDuplicates(s);
        s = applyPhraseMap(s, REPHRASE_PHRASES);
        s = proofread(s);
        return s.trim();
    }

    static String makeElaborate(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String s = makeProfessional(text);
        s = applyPhraseMap(s, EXPAND_CONTRACTIONS);
        s = capitalizeSentences(s);
        // Add a helpful polite closer when elaborating a very short message.
        if (s.length() < 48 && !s.endsWith("?")) {
            String lower = s.toLowerCase(Locale.ROOT);
            if (!lower.contains("let me know") && !lower.contains("thank")) {
                s = s + " Please let me know if you need any further details.";
            }
        }
        return s.trim();
    }

    static String makeEmojify(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String s = proofread(text);
        if (containsEmoji(s)) return s;
        String lower = s.toLowerCase(Locale.ROOT);
        String emoji;
        if (lower.contains("thank") || lower.contains("shukriya") || lower.contains("dhanyavaad")
                || lower.contains("namaste")) {
            emoji = " 🙏";
        } else if (lower.contains("congrat") || lower.contains("birthday") || lower.contains("celebrat")
                || lower.contains("diwali") || lower.contains("eid") || lower.contains("holi")) {
            emoji = " 🎉";
        } else if (lower.contains("love") || lower.contains("miss you") || lower.contains("heart")) {
            emoji = " ❤️";
        } else if (lower.contains("sorry") || lower.contains("apolog")) {
            emoji = " 🙏";
        } else if (lower.contains("chai") || lower.contains("coffee") || lower.contains("tea")) {
            emoji = " ☕";
        } else if (lower.contains("food") || lower.contains("lunch") || lower.contains("dinner")
                || lower.contains("biryani")) {
            emoji = " 🍽️";
        } else if (lower.contains("good morning") || lower.contains("morning")) {
            emoji = " ☀️";
        } else if (lower.contains("good night") || lower.contains("sleep")) {
            emoji = " 🌙";
        } else if (lower.contains("happy") || lower.contains("great") || lower.contains("awesome")
                || lower.contains("bhalo") || lower.contains("accha") || lower.contains("acha")) {
            emoji = " 😊";
        } else if (s.endsWith("?")) {
            emoji = " 🤔";
        } else {
            emoji = " ✨";
        }
        return s + emoji;
    }

    /**
     * Pure-Java voice transcript post-processor used by Advanced Voice Typing.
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

    static boolean looksLikeQuestion(String s) {
        if (s == null || s.trim().isEmpty()) return false;
        int lastTerm = Math.max(s.lastIndexOf('.'), Math.max(s.lastIndexOf('!'), s.lastIndexOf('?')));
        String tail = lastTerm >= 0 ? s.substring(lastTerm + 1).trim() : s.trim();
        if (tail.isEmpty()) return false;
        return QUESTION_START.matcher(tail).matches()
                || EMBEDDED_QUESTION_PHRASE.matcher(tail).matches()
                || TRAILING_QUESTION_TAG.matcher(tail).matches();
    }

    private static boolean isTerminalPunctuation(char c) {
        return c == '.' || c == '?' || c == '!' || c == '؟' || c == '।' || c == '。';
    }

    private static boolean endsWithEmoji(String s) {
        if (s == null || s.isEmpty()) return false;
        int cp = s.codePointBefore(s.length());
        return cp >= 0x1F300 || (cp >= 0x2600 && cp <= 0x27BF);
    }

    private static String applyPhraseMap(String s, Map<String, String> map) {
        for (Map.Entry<String, String> e : map.entrySet()) {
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
        return s;
    }

    private static String removeAccidentalDuplicates(String text) {
        String s = text;
        for (int i = 0; i < 2; i++) {
            String next = DUPLICATE_WORD.matcher(s).replaceAll("$1");
            if (next.equals(s)) break;
            s = next;
        }
        return s;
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
        if (isTerminalPunctuation(last) || last == ':' || last == ';' || endsWithEmoji(s)) return s;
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

    private static String cleanModelOutput(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")
                && s.indexOf('"', 1) == s.length() - 1) {
            s = s.substring(1, s.length() - 1).trim();
        }
        return s;
    }

    private static List<String> cleanSuggestionList(List<String> raw) {
        Set<String> unique = new LinkedHashSet<>();
        for (String item : raw) {
            String cleaned = cleanModelOutput(item);
            if (!cleaned.isEmpty()) {
                unique.add(cleaned);
                if (unique.size() >= 3) break;
            }
        }
        return new ArrayList<>(unique);
    }

    private static List<String> parseCloudVariations(String raw) {
        if (raw == null || raw.trim().isEmpty()) return Collections.emptyList();
        String[] parts = raw.split("\\|\\|\\|");
        List<String> list = new ArrayList<>();
        for (String p : parts) {
            String cleaned = cleanModelOutput(p);
            if (!cleaned.isEmpty()) list.add(cleaned);
        }
        return cleanSuggestionList(list);
    }

    static String promptForAction(int action) {
        switch (action) {
            case ACTION_PROFESSIONAL:
                return "You are a multilingual keyboard writing assistant fluent in English, Hinglish, Benglish, Hindi, Bangla, Arabic, Urdu, and mixed-language chat. "
                        + "Provide 2 distinct clear, polite, professional rewrites of the user's message separated by ||| (in English, or the user's script if clearly written in a single non-English script). "
                        + "Return ONLY the rewrites separated by ||| with no numbering, quotes, or commentary.";
            case ACTION_FRIENDLY:
                return "You are a multilingual keyboard writing assistant fluent in English, Hinglish, Benglish, Hindi, Bangla, and mixed-language chat. "
                        + "Provide 2 warm, natural, friendly rewrites of the user's message separated by ||| while preserving their intended language and meaning. "
                        + "Return ONLY the rewrites separated by ||| with no numbering, quotes, or commentary.";
            case ACTION_CONCISE:
                return "You are a multilingual keyboard writing assistant fluent in English, Hinglish, Benglish, Hindi, Bangla, and mixed-language chat. "
                        + "Make the user's message shorter, clearer, and direct while preserving its meaning and intended language. "
                        + "Return ONLY the shortened text with no quotes, labels, or commentary.";
            case ACTION_ELABORATE:
                return "You are a multilingual keyboard writing assistant fluent in English, Hinglish, Benglish, Hindi, Bangla, and mixed-language chat. "
                        + "Expand and elaborate on the user's message with clear, helpful detail while preserving its exact intent and language. "
                        + "Return ONLY the elaborated text with no quotes, labels, or commentary.";
            case ACTION_REPHRASE:
                return "You are a multilingual keyboard writing assistant fluent in English, Hinglish, Benglish, Hindi, Bangla, and mixed-language chat. "
                        + "Provide 2 natural, clear rephrasings of the user's message separated by ||| while keeping exact meaning and intended language. "
                        + "Return ONLY the rephrasings separated by ||| with no numbering, quotes, or commentary.";
            case ACTION_EMOJIFY:
                return "You are a multilingual keyboard writing assistant fluent in English, Hinglish, Benglish, Hindi, Bangla, and mixed-language chat. "
                        + "Lightly polish the user's message and add 1 to 3 tasteful, context-appropriate emojis matching the mood while preserving the intended language. "
                        + "Return ONLY the rewritten text with no quotes, labels, or commentary.";
            case ACTION_FIX_PUNCTUATION:
                return "Fix only capitalization, spacing, and punctuation in the following text (which may be English, Hinglish, Benglish, Hindi, Bangla, or mixed-language chat) without changing the user's words or language. "
                        + "Return ONLY the corrected text with no quotes or commentary.";
            case ACTION_PROOFREAD:
            default:
                return "You are a multilingual keyboard proofreading assistant fluent in English, Hinglish, Benglish, Hindi, Bangla, and mixed-language chat. "
                        + "Fix grammar, spelling, clarity, and punctuation while preserving the user's intended language (naturally polishing mixed English/Hinglish/Benglish without losing meaning). "
                        + "Return ONLY the corrected text with no quotes, labels, or commentary.";
        }
    }

    /**
     * Tier 3 zero-key open-source grammar check via LanguageTool public API (full flavor only).
     */
    private static String tryLanguageToolCheck(String text) {
        HttpsURLConnection conn = null;
        try {
            conn = (HttpsURLConnection) new URL(LANGUAGETOOL_ENDPOINT).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(6_000);
            conn.setReadTimeout(6_000);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setDoOutput(true);

            String form = "text=" + URLEncoder.encode(text, "UTF-8") + "&language=auto";
            byte[] payload = form.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return null;

            StringBuilder resp = new StringBuilder();
            try (InputStream is = conn.getInputStream();
                 BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) resp.append(line);
            }
            JSONObject json = new JSONObject(resp.toString());
            JSONArray matches = json.optJSONArray("matches");
            if (matches == null || matches.length() == 0) {
                return proofread(text);
            }

            List<int[]> edits = new ArrayList<>();
            List<String> replacements = new ArrayList<>();
            for (int i = 0; i < matches.length(); i++) {
                JSONObject m = matches.optJSONObject(i);
                if (m == null) continue;
                int offset = m.optInt("offset", -1);
                int length = m.optInt("length", 0);
                JSONArray reps = m.optJSONArray("replacements");
                if (offset < 0 || length < 0 || offset + length > text.length()
                        || reps == null || reps.length() == 0) continue;
                JSONObject r0 = reps.optJSONObject(0);
                String val = r0 != null ? r0.optString("value", "") : "";
                if (val.isEmpty()) continue;
                edits.add(new int[]{offset, length, replacements.size()});
                replacements.add(val);
            }
            if (edits.isEmpty()) return proofread(text);

            // Apply non-overlapping replacements from right to left so offsets stay valid.
            edits.sort(Comparator.comparingInt((int[] a) -> a[0]).reversed());
            StringBuilder sb = new StringBuilder(text);
            int lastStart = text.length() + 1;
            for (int[] e : edits) {
                int start = e[0];
                int end = start + e[1];
                if (end > lastStart) continue;
                sb.replace(start, end, replacements.get(e[2]));
                lastStart = start;
            }
            String out = normalizePunctuationSpacing(normalizeSpacing(sb.toString()));
            out = capitalizeSentences(out);
            out = ensureTrailingPunctuation(out);
            return out.trim();
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static CloudResult tryGeminiWithFallback(String text, int action, String apiKey) {
        CloudResult primary = callGeminiModel(GEMINI_MODEL, text, action, apiKey);
        if (primary.text != null && !primary.text.trim().isEmpty()) {
            return primary;
        }
        if (primary.httpCode == 404 || primary.httpCode == 429 || primary.httpCode == 503) {
            CloudResult fallback = callGeminiModel(GEMINI_FALLBACK_MODEL, text, action, apiKey);
            if (fallback.text != null && !fallback.text.trim().isEmpty()) {
                return fallback;
            }
            return fallback;
        }
        return primary;
    }

    private static CloudResult callGeminiModel(String model, String text, int action, String apiKey) {
        HttpsURLConnection conn = null;
        try {
            String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + model + ":generateContent";
            conn = (HttpsURLConnection) new URL(endpoint).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CLOUD_TIMEOUT_MS);
            conn.setReadTimeout(CLOUD_TIMEOUT_MS);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("x-goog-api-key", apiKey);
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
            if (code != HttpURLConnection.HTTP_OK) {
                return new CloudResult(null, code, describeHttpError(code));
            }

            StringBuilder resp = new StringBuilder();
            try (InputStream is = conn.getInputStream();
                 BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) resp.append(line);
            }
            JSONObject json = new JSONObject(resp.toString());
            JSONArray candidates = json.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) {
                return new CloudResult(null, code, "Empty AI response");
            }
            JSONObject first = candidates.optJSONObject(0);
            if (first == null) return new CloudResult(null, code, "Empty AI response");
            JSONObject cObj = first.optJSONObject("content");
            if (cObj == null) return new CloudResult(null, code, "Empty AI response");
            JSONArray cParts = cObj.optJSONArray("parts");
            if (cParts == null || cParts.length() == 0) {
                return new CloudResult(null, code, "Empty AI response");
            }
            JSONObject p0 = cParts.optJSONObject(0);
            String out = p0 != null ? p0.optString("text", null) : null;
            if (out == null || out.trim().isEmpty()) {
                return new CloudResult(null, code, "Empty AI response");
            }
            return new CloudResult(out, code, null);
        } catch (SecurityException se) {
            return new CloudResult(null, -1, "Lite build (offline)");
        } catch (IOException ioe) {
            return new CloudResult(null, -1, "No internet");
        } catch (Throwable ignored) {
            return new CloudResult(null, -1, "Cloud AI unavailable");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String describeHttpError(int code) {
        if (code == 401 || code == 403 || code == 400) {
            return "Invalid API key (401/403)";
        }
        if (code == 429) {
            return "Quota exceeded (429)";
        }
        if (code == 404) {
            return "Model unavailable (404)";
        }
        if (code == 503 || code >= 500) {
            return "Gemini busy (" + code + ")";
        }
        return "Cloud error (" + code + ")";
    }
}
