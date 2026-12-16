package com.bbgboard.keyboard;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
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

/**
 * 4-Tier Writing Assistant engine for bkey (zero bloat, pure HTTPS + ML Kit + offline fallback):
 *   Tier 1: Google Gemini Cloud AI ({@code gemini-2.5-flash} -> {@code gemini-2.5-flash-lite} via
 *           {@code x-goog-api-key}, {@code full} flavor when API key is configured, badge: {@code "Gemini AI"})
 *   Tier 2A: On-device Google ML Kit GenAI (Gemini Nano, {@code full} flavor API 26+, badge: {@code "On-device AI"})
 *   Tier 2B: Zero-key open-source LanguageTool public API ({@code full} flavor, badge: {@code "LanguageTool"})
 *   Tier 3: Built-in instant rule-based engine (always available on lite/play/full, badge: {@code "Basic Offline"})
 */
final class WritingToolsEngine {

    static final int ACTION_PROOFREAD = 0;
    static final int ACTION_REPHRASE = 1;
    static final int ACTION_PROFESSIONAL = 2;
    static final int ACTION_FRIENDLY = 3;
    static final int ACTION_SHORTEN = 4;
    static final int ACTION_CONCISE = ACTION_SHORTEN;
    static final int ACTION_EMOJIFY = 5;
    static final int ACTION_ELABORATE = 6;

    static final String PRIMARY_GEMINI_MODEL = "gemini-2.5-flash";
    static final String FALLBACK_GEMINI_MODEL = "gemini-2.5-flash-lite";
    static final String LANGUAGETOOL_URL = "https://api.languagetool.org/v2/check";

    static final String BADGE_GEMINI_AI = "Gemini AI";
    static final String BADGE_ON_DEVICE = "On-device AI";
    static final String BADGE_LANGUAGETOOL = "LanguageTool";
    static final String BADGE_BASIC_OFFLINE = "Basic Offline";
    static final String BADGE_OFFLINE = BADGE_BASIC_OFFLINE;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-writing-tools");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setDaemon(true);
        return t;
    });

    // Lazily initialized so pure JVM unit tests never fail on Looper.getMainLooper().
    private static volatile Handler mainHandler;

    private static Handler mainHandler() {
        Handler h = mainHandler;
        if (h == null) {
            synchronized (WritingToolsEngine.class) {
                h = mainHandler;
                if (h == null) {
                    h = new Handler(Looper.getMainLooper());
                    mainHandler = h;
                }
            }
        }
        return h;
    }

    interface Callback {
        void onComplete(List<String> suggestions, String sourceBadge, String errorHint);
    }

    interface TestCallback {
        void onResult(boolean ok, String statusMessage);
    }

    static final class GrammarChip {
        final String wrong;
        final String fix;
        final String label;

        GrammarChip(String wrong, String fix, String label) {
            this.wrong = wrong;
            this.fix = fix;
            this.label = label;
        }
    }

    private WritingToolsEngine() {}

    static String labelForAction(int action) {
        switch (action) {
            case ACTION_PROOFREAD: return "Proofread";
            case ACTION_REPHRASE: return "Rephrase";
            case ACTION_PROFESSIONAL: return "Professional";
            case ACTION_FRIENDLY: return "Casual";
            case ACTION_SHORTEN: return "Concise";
            case ACTION_EMOJIFY: return "Emojify";
            case ACTION_ELABORATE: return "Elaborate";
            default: return "Proofread";
        }
    }

    static String geminiEndpointUrl(String model) {
        return "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent";
    }

    static void process(Context context, String rawText, int action, Callback callback) {
        String key = "";
        if (context != null) {
            try {
                key = new KeyboardPreferences(context.getApplicationContext()).getGeminiApiKey();
            } catch (Throwable ignored) {}
        }
        process(context, rawText, action, key, callback);
    }

    /**
     * Runs the Writing Tools pipeline asynchronously and posts suggestions back on the main thread.
     */
    static void process(Context context, String rawText, int action, String apiKey, Callback callback) {
        if (callback == null) return;
        final String input = rawText == null ? "" : rawText.trim();
        if (input.isEmpty()) {
            mainHandler().post(() -> callback.onComplete(Collections.emptyList(), BADGE_BASIC_OFFLINE, null));
            return;
        }
        final Context appCtx = context != null ? context.getApplicationContext() : null;
        final String cleanKey = apiKey == null ? "" : apiKey.trim();

        EXECUTOR.execute(() -> {
            String errorHint = null;

            // Tier 1: Cloud Gemini AI (full flavor with saved API key).
            if (BuildConfig.OTP_FEATURES_ENABLED && !cleanKey.isEmpty()) {
                CloudResult cloud = callGeminiWithFallback(input, action, cleanKey);
                if (cloud.suggestions != null && !cloud.suggestions.isEmpty()) {
                    List<String> finalOut = cloud.suggestions;
                    mainHandler().post(() -> callback.onComplete(finalOut, BADGE_GEMINI_AI, null));
                    return;
                }
                errorHint = cloud.errorHint;
            }

            // Tier 2A: On-device Google ML Kit GenAI (Gemini Nano on full flavor API 26+).
            if (appCtx != null && OnDeviceGenAiHelper.isSupported()) {
                List<String> onDevice = OnDeviceGenAiHelper.run(appCtx, input, action);
                if (onDevice != null && !onDevice.isEmpty()) {
                    List<String> finalOut = onDevice;
                    String finalHint = errorHint;
                    mainHandler().post(() -> callback.onComplete(finalOut, BADGE_ON_DEVICE, finalHint));
                    return;
                }
            }

            // Tier 2B: Zero-key open-source LanguageTool grammar API + local tone polish (full flavor).
            if (BuildConfig.OTP_FEATURES_ENABLED) {
                String ltFixed = callLanguageTool(input);
                if (ltFixed != null && !ltFixed.isEmpty()) {
                    if (action == ACTION_PROOFREAD) {
                        List<String> ltList = new ArrayList<>();
                        String polished = runOfflinePrimary(ltFixed, ACTION_PROOFREAD);
                        ltList.add(ltFixed);
                        if (!polished.equals(ltFixed)) ltList.add(polished);
                        String finalHint = errorHint;
                        mainHandler().post(() -> callback.onComplete(ltList, BADGE_LANGUAGETOOL, finalHint));
                        return;
                    } else {
                        List<String> styled = runOffline(ltFixed, action);
                        String finalHint = errorHint;
                        mainHandler().post(() -> callback.onComplete(styled, BADGE_LANGUAGETOOL, finalHint));
                        return;
                    }
                }
            }

            // Tier 3: Instant built-in rule-based offline engine (always succeeds immediately).
            List<String> offline = runOffline(input, action);
            String finalHint = errorHint;
            mainHandler().post(() -> callback.onComplete(offline, BADGE_BASIC_OFFLINE, finalHint));
        });
    }

    /**
     * Verifies a user-supplied Gemini API key against {@code gemini-2.5-flash} (with
     * {@code gemini-2.5-flash-lite} fallback) for the Settings "Test Gemini API" button.
     */
    static void testGeminiApiKey(String apiKey, TestCallback callback) {
        if (callback == null) return;
        final String cleanKey = apiKey == null ? "" : apiKey.trim();
        if (cleanKey.isEmpty()) {
            mainHandler().post(() -> callback.onResult(false, "Please enter a Gemini API key first."));
            return;
        }
        if (!BuildConfig.OTP_FEATURES_ENABLED) {
            mainHandler().post(() -> callback.onResult(false, "Cloud AI requires the Full build."));
            return;
        }
        EXECUTOR.execute(() -> {
            CloudResult primary = pingGeminiModel(PRIMARY_GEMINI_MODEL, cleanKey);
            if (primary.suggestions != null && !primary.suggestions.isEmpty()) {
                mainHandler().post(() -> callback.onResult(true, "Connected (" + PRIMARY_GEMINI_MODEL + ")"));
                return;
            }
            if (primary.errorHint != null && (primary.errorHint.contains("404")
                    || primary.errorHint.contains("429")
                    || primary.errorHint.contains("503"))) {
                CloudResult fallback = pingGeminiModel(FALLBACK_GEMINI_MODEL, cleanKey);
                if (fallback.suggestions != null && !fallback.suggestions.isEmpty()) {
                    mainHandler().post(() -> callback.onResult(true, "Connected (" + FALLBACK_GEMINI_MODEL + ")"));
                    return;
                }
                String msg = fallback.errorHint != null ? fallback.errorHint : "Gemini API test failed";
                mainHandler().post(() -> callback.onResult(false, msg));
                return;
            }
            String msg = primary.errorHint != null ? primary.errorHint : "Gemini API test failed";
            mainHandler().post(() -> callback.onResult(false, msg));
        });
    }

    /**
     * Generates 3 short, ready-to-send Smart Replies (Casual, Polite/Warm, Quick/Direct)
     * powered by Cloud Gemini AI on the {@code full} flavor when an API key is saved.
     * Safe no-op on {@code lite}/{@code play} or when no API key is configured.
     */
    static void generateSmartReplies(Context context, String incomingMessage, String langHint, Callback cb) {
        String key = "";
        if (context != null) {
            try {
                key = new KeyboardPreferences(context.getApplicationContext()).getGeminiApiKey();
            } catch (Throwable ignored) {}
        }
        generateSmartReplies(context, incomingMessage, langHint, key, cb);
    }

    static void generateSmartReplies(Context context, String incomingMessage, String langHint, String apiKey, Callback cb) {
        if (cb == null) return;
        final String msg = incomingMessage == null ? "" : incomingMessage.trim();
        final String cleanKey = apiKey == null ? "" : apiKey.trim();
        if (msg.isEmpty()) {
            mainHandler().post(() -> cb.onComplete(Collections.emptyList(), BADGE_BASIC_OFFLINE, null));
            return;
        }
        if (!BuildConfig.OTP_FEATURES_ENABLED || cleanKey.isEmpty()) {
            mainHandler().post(() -> cb.onComplete(Collections.emptyList(), BADGE_BASIC_OFFLINE,
                    "Add a Gemini API key in Settings for AI Smart Reply."));
            return;
        }
        final String prompt = smartReplyPrompt(msg, langHint);
        EXECUTOR.execute(() -> {
            CloudResult res = callGeminiPayload(PRIMARY_GEMINI_MODEL, prompt, cleanKey);
            if ((res.suggestions == null || res.suggestions.isEmpty())
                    && res.errorHint != null && (res.errorHint.contains("404")
                    || res.errorHint.contains("429")
                    || res.errorHint.contains("503"))) {
                res = callGeminiPayload(FALLBACK_GEMINI_MODEL, prompt, cleanKey);
            }
            if (res.suggestions != null && !res.suggestions.isEmpty()) {
                List<String> finalOut = res.suggestions;
                mainHandler().post(() -> cb.onComplete(finalOut, BADGE_GEMINI_AI, null));
            } else {
                String err = res.errorHint != null ? res.errorHint : "Smart Reply unavailable";
                mainHandler().post(() -> cb.onComplete(Collections.emptyList(), BADGE_GEMINI_AI, err));
            }
        });
    }

    static String smartReplyPrompt(String incomingMessage, String langHint) {
        String langNote = (langHint != null && !langHint.trim().isEmpty())
                ? " Preferred keyboard language hint: " + langHint.trim() + "."
                : "";
        return "Generate 3 short, natural, ready-to-send replies to the incoming message below. "
                + "Match the incoming message's exact language, script, and vibe (English, Hinglish, Benglish, Hindi, Bangla, Urdu, or mixed). "
                + "Reply 1 should be Casual, Reply 2 should be Polite/Warm, Reply 3 should be Quick/Direct."
                + langNote
                + " Keep each reply under 14 words. Return ONLY the 3 replies separated by a line containing only '---', "
                + "with NO labels, NO numbering, NO quotes, and NO markdown.\n\nIncoming message:\n"
                + (incomingMessage == null ? "" : incomingMessage.trim());
    }

    static String promptForAction(int action) {
        String multiLangRule = "Handle English, Hinglish, Benglish, Hindi, Bangla, Urdu, and mixed-language chat naturally. "
                + "Return 2 to 3 distinct rewritten options separated by a line containing only '---', "
                + "with NO numbering, NO quotes, NO markdown, and NO commentary.";
        switch (action) {
            case ACTION_PROOFREAD:
                return "Fix grammar, spelling, clarity, and punctuation while preserving the user's intended language "
                        + "(or naturally polishing mixed English/Hinglish/Benglish without losing meaning). "
                        + multiLangRule;
            case ACTION_PROFESSIONAL:
                return "Rewrite in clear, polite, professional tone (using clean English or the user's language if non-English), "
                        + "fixing broken grammar cleanly. " + multiLangRule;
            case ACTION_FRIENDLY:
                return "Rewrite in a warm, relaxed, natural casual/friendly tone. " + multiLangRule;
            case ACTION_SHORTEN:
                return "Make the message short, crisp, clear, and direct while keeping the core meaning. " + multiLangRule;
            case ACTION_EMOJIFY:
                return "Keep the meaning natural and add fitting, tasteful emojis that match the mood. " + multiLangRule;
            case ACTION_ELABORATE:
                return "Expand slightly with natural, helpful detail while staying clear and conversational. " + multiLangRule;
            case ACTION_REPHRASE:
            default:
                return "Rephrase cleanly so it reads smoothly and naturally while preserving the original meaning. " + multiLangRule;
        }
    }

    private static final class CloudResult {
        final List<String> suggestions;
        final String errorHint;
        CloudResult(List<String> suggestions, String errorHint) {
            this.suggestions = suggestions;
            this.errorHint = errorHint;
        }
    }

    private static CloudResult pingGeminiModel(String model, String apiKey) {
        return callGeminiPayload(model, "Reply with the single word OK.", apiKey);
    }

    private static CloudResult callGeminiWithFallback(String input, int action, String apiKey) {
        String prompt = promptForAction(action) + "\n\nText:\n" + input;
        CloudResult primary = callGeminiPayload(PRIMARY_GEMINI_MODEL, prompt, apiKey);
        if (primary.suggestions != null && !primary.suggestions.isEmpty()) return primary;
        if (primary.errorHint != null && (primary.errorHint.contains("404")
                || primary.errorHint.contains("429")
                || primary.errorHint.contains("503"))) {
            CloudResult fallback = callGeminiPayload(FALLBACK_GEMINI_MODEL, prompt, apiKey);
            if (fallback.suggestions != null && !fallback.suggestions.isEmpty()) return fallback;
            return fallback;
        }
        return primary;
    }

    private static CloudResult callGeminiPayload(String model, String promptText, String apiKey) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(geminiEndpointUrl(model));
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(15000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("x-goog-api-key", apiKey);

            JSONObject part = new JSONObject();
            part.put("text", promptText);
            JSONArray parts = new JSONArray().put(part);
            JSONObject content = new JSONObject().put("parts", parts);
            JSONObject body = new JSONObject().put("contents", new JSONArray().put(content));

            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }

            int code = conn.getResponseCode();
            InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            String resp = readAll(stream);
            if (code < 200 || code >= 300) {
                return new CloudResult(null, "Gemini HTTP " + code);
            }
            List<String> parsed = parseGeminiResponse(resp);
            if (parsed.isEmpty()) {
                return new CloudResult(null, "Empty Gemini response");
            }
            return new CloudResult(parsed, null);
        } catch (Exception e) {
            return new CloudResult(null, "Network unavailable");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /**
     * Lightweight Gemini plain-text translation fallback when configured.
     */
    static String translateWithGeminiSync(String apiKey, String sourceLangLabel, String targetLangLabel, String text) {
        if (apiKey == null || apiKey.trim().isEmpty() || text == null || text.trim().isEmpty()) return null;
        String srcHint = (sourceLangLabel == null || sourceLangLabel.isEmpty()
                || "Auto Detect".equalsIgnoreCase(sourceLangLabel))
                ? "the detected source language"
                : sourceLangLabel;
        String prompt = "Translate the following text from " + srcHint + " to " + targetLangLabel
                + ". Return ONLY the translated text with no quotes or explanation:\n\n" + text;
        CloudResult res = callGeminiPayload(PRIMARY_GEMINI_MODEL, prompt, apiKey.trim());
        if (res.suggestions == null || res.suggestions.isEmpty()) {
            res = callGeminiPayload(FALLBACK_GEMINI_MODEL, prompt, apiKey.trim());
        }
        return (res.suggestions != null && !res.suggestions.isEmpty()) ? res.suggestions.get(0) : null;
    }

    static List<String> parseGeminiResponse(String json) {
        List<String> out = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return out;
        try {
            JSONObject root = new JSONObject(json);
            JSONArray candidates = root.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) return out;
            JSONObject first = candidates.optJSONObject(0);
            if (first == null) return out;
            JSONObject content = first.optJSONObject("content");
            JSONArray parts = content != null ? content.optJSONArray("parts") : null;
            if (parts == null || parts.length() == 0) return out;
            StringBuilder raw = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                JSONObject p = parts.optJSONObject(i);
                if (p != null) {
                    String t = p.optString("text", "");
                    if (!t.isEmpty()) raw.append(t);
                }
            }
            return splitVariations(raw.toString());
        } catch (Exception ignored) {}
        return out;
    }

    static List<String> splitGeminiVariations(String rawText) {
        return splitVariations(rawText);
    }

    static List<String> splitVariations(String rawText) {
        List<String> out = new ArrayList<>();
        if (rawText == null) return out;
        String text = rawText.trim();
        if (text.isEmpty()) return out;
        String[] segments = text.split("\\r?\\n\\s*(?:---|\\|\\|\\|)\\s*\\r?\\n");
        Set<String> seen = new LinkedHashSet<>();
        for (String seg : segments) {
            String cleaned = seg.trim().replaceAll("^[\"`]+|[\"`]+$", "").trim();
            if (!cleaned.isEmpty()) {
                seen.add(cleaned);
                if (seen.size() >= 3) break;
            }
        }
        out.addAll(seen);
        return out;
    }

    private static String callLanguageTool(String input) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(LANGUAGETOOL_URL);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(4500);
            conn.setReadTimeout(6500);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");

            String form = "text=" + URLEncoder.encode(input, "UTF-8") + "&language=auto";
            try (OutputStream os = conn.getOutputStream()) {
                os.write(form.getBytes(StandardCharsets.UTF_8));
            }
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            String resp = readAll(conn.getInputStream());
            return applyLanguageToolMatches(input, resp);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /**
     * Parses LanguageTool JSON matches and applies top replacements right-to-left by offset
     * so earlier indices are never shifted.
     */
    static String applyLanguageToolMatches(String original, String json) {
        if (original == null || original.isEmpty() || json == null || json.isEmpty()) return null;
        try {
            JSONObject root = new JSONObject(json);
            JSONArray matches = root.optJSONArray("matches");
            if (matches == null || matches.length() == 0) return original;

            List<int[]> spans = new ArrayList<>();
            List<String> replacements = new ArrayList<>();
            for (int i = 0; i < matches.length(); i++) {
                JSONObject m = matches.optJSONObject(i);
                if (m == null) continue;
                int offset = m.optInt("offset", -1);
                int length = m.optInt("length", 0);
                JSONArray reps = m.optJSONArray("replacements");
                if (offset < 0 || length <= 0 || offset + length > original.length()) continue;
                if (reps == null || reps.length() == 0) continue;
                JSONObject r0 = reps.optJSONObject(0);
                String val = r0 != null ? r0.optString("value", "") : "";
                if (val.isEmpty()) continue;
                spans.add(new int[]{offset, length, spans.size()});
                replacements.add(val);
            }
            if (spans.isEmpty()) return original;

            return applyRightToLeftReplacements(original, spans, replacements);
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Applies offset/length replacements right-to-left (descending offset) and skips overlaps
     * so earlier string indices never shift.
     */
    static String applyRightToLeftReplacements(String original, List<int[]> spans, List<String> replacements) {
        if (original == null || spans == null || replacements == null || spans.isEmpty()) return original;
        List<int[]> indexed = new ArrayList<>(spans.size());
        for (int i = 0; i < spans.size() && i < replacements.size(); i++) {
            int[] sp = spans.get(i);
            if (sp == null || sp.length < 2) continue;
            int offset = sp[0];
            int length = sp[1];
            String val = replacements.get(i);
            if (offset < 0 || length <= 0 || offset + length > original.length() || val == null || val.isEmpty()) {
                continue;
            }
            indexed.add(new int[]{offset, length, i});
        }
        if (indexed.isEmpty()) return original;
        indexed.sort((a, b) -> Integer.compare(b[0], a[0]));
        StringBuilder sb = new StringBuilder(original);
        int lastAppliedStart = Integer.MAX_VALUE;
        for (int[] span : indexed) {
            int start = span[0];
            int end = start + span[1];
            if (end > lastAppliedStart) continue;
            sb.replace(start, end, replacements.get(span[2]));
            lastAppliedStart = start;
        }
        return sb.toString();
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
        }
        return sb.toString();
    }

    // ── Tier 4: Built-in Offline Writing & Grammar Engine ────────────────────────────────────────

    private static final Map<String, String> OFFLINE_TYPO_FIXES = new LinkedHashMap<>();
    private static final Map<String, String> FORMAL_REPLACEMENTS = new LinkedHashMap<>();
    private static final Map<String, String> CASUAL_REPLACEMENTS = new LinkedHashMap<>();
    private static final Map<String, String> CONCISE_FILLERS = new LinkedHashMap<>();

    static {
        OFFLINE_TYPO_FIXES.put("teh", "the");
        OFFLINE_TYPO_FIXES.put("recieve", "receive");
        OFFLINE_TYPO_FIXES.put("seperate", "separate");
        OFFLINE_TYPO_FIXES.put("definately", "definitely");
        OFFLINE_TYPO_FIXES.put("occured", "occurred");
        OFFLINE_TYPO_FIXES.put("untill", "until");
        OFFLINE_TYPO_FIXES.put("tommorow", "tomorrow");
        OFFLINE_TYPO_FIXES.put("tomorow", "tomorrow");
        OFFLINE_TYPO_FIXES.put("becuase", "because");
        OFFLINE_TYPO_FIXES.put("beacuse", "because");
        OFFLINE_TYPO_FIXES.put("dont", "don't");
        OFFLINE_TYPO_FIXES.put("cant", "can't");
        OFFLINE_TYPO_FIXES.put("wont", "won't");
        OFFLINE_TYPO_FIXES.put("didnt", "didn't");
        OFFLINE_TYPO_FIXES.put("doesnt", "doesn't");
        OFFLINE_TYPO_FIXES.put("isnt", "isn't");
        OFFLINE_TYPO_FIXES.put("arent", "aren't");
        OFFLINE_TYPO_FIXES.put("wasnt", "wasn't");
        OFFLINE_TYPO_FIXES.put("werent", "weren't");
        OFFLINE_TYPO_FIXES.put("havent", "haven't");
        OFFLINE_TYPO_FIXES.put("hasnt", "hasn't");
        OFFLINE_TYPO_FIXES.put("shouldnt", "shouldn't");
        OFFLINE_TYPO_FIXES.put("wouldnt", "wouldn't");
        OFFLINE_TYPO_FIXES.put("couldnt", "couldn't");
        OFFLINE_TYPO_FIXES.put("im", "I'm");
        OFFLINE_TYPO_FIXES.put("ive", "I've");
        OFFLINE_TYPO_FIXES.put("id", "I'd");
        OFFLINE_TYPO_FIXES.put("youre", "you're");
        OFFLINE_TYPO_FIXES.put("theyre", "they're");
        OFFLINE_TYPO_FIXES.put("thats", "that's");
        OFFLINE_TYPO_FIXES.put("whats", "what's");
        OFFLINE_TYPO_FIXES.put("plz", "please");
        OFFLINE_TYPO_FIXES.put("pls", "please");
        OFFLINE_TYPO_FIXES.put("thx", "thanks");
        OFFLINE_TYPO_FIXES.put("u", "you");
        OFFLINE_TYPO_FIXES.put("ur", "your");
        OFFLINE_TYPO_FIXES.put("r", "are");
        OFFLINE_TYPO_FIXES.put("gr8", "great");
        OFFLINE_TYPO_FIXES.put("msg", "message");

        FORMAL_REPLACEMENTS.put("hey", "Hello");
        FORMAL_REPLACEMENTS.put("hi", "Hello");
        FORMAL_REPLACEMENTS.put("thanks", "Thank you");
        FORMAL_REPLACEMENTS.put("thx", "Thank you");
        FORMAL_REPLACEMENTS.put("sorry", "I apologize");
        FORMAL_REPLACEMENTS.put("gonna", "going to");
        FORMAL_REPLACEMENTS.put("wanna", "want to");
        FORMAL_REPLACEMENTS.put("gotta", "need to");
        FORMAL_REPLACEMENTS.put("kinda", "somewhat");
        FORMAL_REPLACEMENTS.put("asap", "as soon as possible");
        FORMAL_REPLACEMENTS.put("ok", "understood");
        FORMAL_REPLACEMENTS.put("okay", "understood");
        FORMAL_REPLACEMENTS.put("yeah", "yes");
        FORMAL_REPLACEMENTS.put("yep", "yes");
        FORMAL_REPLACEMENTS.put("nope", "no");

        CASUAL_REPLACEMENTS.put("hello", "Hey");
        CASUAL_REPLACEMENTS.put("regards", "Cheers");
        CASUAL_REPLACEMENTS.put("sincerely", "Best");
        CASUAL_REPLACEMENTS.put("apologize", "am sorry");
        CASUAL_REPLACEMENTS.put("assistance", "help");
        CASUAL_REPLACEMENTS.put("regarding", "about");
        CASUAL_REPLACEMENTS.put("utilize", "use");
        CASUAL_REPLACEMENTS.put("commence", "start");
        CASUAL_REPLACEMENTS.put("terminate", "end");
        CASUAL_REPLACEMENTS.put("purchase", "buy");

        CONCISE_FILLERS.put("in order to", "to");
        CONCISE_FILLERS.put("due to the fact that", "because");
        CONCISE_FILLERS.put("at this point in time", "now");
        CONCISE_FILLERS.put("for the purpose of", "for");
        CONCISE_FILLERS.put("in the event that", "if");
        CONCISE_FILLERS.put("a large number of", "many");
        CONCISE_FILLERS.put("at the moment", "now");
        CONCISE_FILLERS.put("just wanted to say that", "");
        CONCISE_FILLERS.put("basically", "");
        CONCISE_FILLERS.put("actually", "");
        CONCISE_FILLERS.put("really very", "very");
    }

    /**
     * Generates up to 3 offline suggestion variations for the given text and writing action.
     */
    static List<String> runOffline(String raw, int action) {
        if (raw == null || raw.trim().isEmpty()) return Collections.emptyList();
        String base = proofreadOffline(raw);
        Set<String> out = new LinkedHashSet<>();

        switch (action) {
            case ACTION_PROOFREAD:
                out.add(base);
                break;

            case ACTION_PROFESSIONAL: {
                String p1 = replaceWords(base, FORMAL_REPLACEMENTS);
                p1 = ensureSentenceCapitalizedAndPunctuated(p1);
                out.add(p1);
                if (!p1.toLowerCase(Locale.ROOT).startsWith("please ")
                        && !p1.toLowerCase(Locale.ROOT).startsWith("hello")
                        && !p1.toLowerCase(Locale.ROOT).startsWith("thank")) {
                    out.add("Please note: " + lowercaseFirstIfSafe(p1));
                }
                break;
            }

            case ACTION_FRIENDLY: {
                String c1 = replaceWords(base, CASUAL_REPLACEMENTS);
                c1 = ensureSentenceCapitalizedAndPunctuated(c1);
                out.add(c1);
                if (!c1.endsWith("!") && !c1.endsWith("?")) {
                    out.add(stripTrailingPeriod(c1) + "!");
                }
                break;
            }

            case ACTION_SHORTEN: {
                String s1 = applyPhraseMap(base, CONCISE_FILLERS);
                s1 = s1.replaceAll("\\s+", " ").trim();
                s1 = ensureSentenceCapitalizedAndPunctuated(s1);
                out.add(s1);
                break;
            }

            case ACTION_EMOJIFY: {
                String e1 = addContextualEmoji(base, false);
                String e2 = addContextualEmoji(base, true);
                out.add(e1);
                if (!e2.equals(e1)) out.add(e2);
                break;
            }

            case ACTION_ELABORATE: {
                String clean = stripTrailingPeriod(base);
                out.add(clean + " — please let me know if you need any more details.");
                out.add("Just sharing an update: " + lowercaseFirstIfSafe(base));
                break;
            }

            case ACTION_REPHRASE:
            default: {
                out.add(base);
                String alt = replaceWords(base, CASUAL_REPLACEMENTS);
                if (!alt.equals(base)) out.add(ensureSentenceCapitalizedAndPunctuated(alt));
                String formal = replaceWords(base, FORMAL_REPLACEMENTS);
                if (!formal.equals(base)) out.add(ensureSentenceCapitalizedAndPunctuated(formal));
                break;
            }
        }
        return new ArrayList<>(out);
    }

    private static String runOfflinePrimary(String raw, int action) {
        List<String> list = runOffline(raw, action);
        return list.isEmpty() ? raw : list.get(0);
    }

    static String proofreadOffline(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replaceAll("[ \\t\\r\\n]+", " ");
        if (s.isEmpty()) return "";
        // Fix duplicate consecutive words ("the the" -> "the").
        s = s.replaceAll("(?iu)\\b(\\p{L}+)\\s+\\1\\b", "$1");
        // Fix common grammar/spelling slips.
        s = replaceWords(s, OFFLINE_TYPO_FIXES);
        // Fix standalone "i" and contractions.
        s = s.replaceAll("\\bi\\b", "I");
        s = s.replaceAll("\\bi'(m|ve|ll|d)\\b", "I'$1");
        // Clean spaces before punctuation and ensure space after punctuation.
        s = s.replaceAll("\\s+([,.;:?!])", "$1");
        s = s.replaceAll("([,.;:?!])(?=\\p{L})", "$1 ");
        return ensureSentenceCapitalizedAndPunctuated(s);
    }

    /**
     * Extracts fast, zero-latency clickable grammar/spelling fix chips for the suggestion strip.
     */
    static List<GrammarChip> extractGrammarChips(String textBeforeCursor) {
        List<GrammarChip> chips = new ArrayList<>();
        if (textBeforeCursor == null || textBeforeCursor.trim().isEmpty()) return chips;

        String tail = textBeforeCursor.length() > 140
                ? textBeforeCursor.substring(textBeforeCursor.length() - 140)
                : textBeforeCursor;

        // 1. Check for repeated adjacent word ("the the").
        Matcher dup = Pattern.compile("(?iu)\\b(\\p{L}+)\\s+\\1\\b").matcher(tail);
        String lastDupPair = null;
        String lastDupSingle = null;
        while (dup.find()) {
            lastDupPair = dup.group(0);
            lastDupSingle = dup.group(1);
        }
        if (lastDupPair != null && lastDupSingle != null) {
            chips.add(new GrammarChip(lastDupPair, lastDupSingle, "✓ " + lastDupSingle));
        }

        // 2. Check recent words against offline typo/contraction fixes.
        Matcher wordM = Pattern.compile("\\b([A-Za-z]+)\\b").matcher(tail);
        List<String> words = new ArrayList<>();
        while (wordM.find()) words.add(wordM.group(1));
        for (int i = words.size() - 1; i >= Math.max(0, words.size() - 6); i--) {
            String w = words.get(i);
            String lower = w.toLowerCase(Locale.ROOT);
            if ("u".equals(lower) || "r".equals(lower)) continue; // Avoid noisy single-letter chips mid-typing
            String fix = OFFLINE_TYPO_FIXES.get(lower);
            if (fix != null && !fix.equals(w)) {
                String cased = matchCase(w, fix);
                chips.add(new GrammarChip(w, cased, "✓ " + cased));
                if (chips.size() >= 2) break;
            }
        }
        return chips;
    }

    private static String replaceWords(String input, Map<String, String> map) {
        if (input == null || input.isEmpty()) return "";
        Matcher m = Pattern.compile("\\b([A-Za-z']+)\\b").matcher(input);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String token = m.group(1);
            String rep = map.get(token.toLowerCase(Locale.ROOT));
            if (rep != null) {
                m.appendReplacement(sb, Matcher.quoteReplacement(matchCase(token, rep)));
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(token));
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String applyPhraseMap(String input, Map<String, String> phrases) {
        String out = input;
        for (Map.Entry<String, String> e : phrases.entrySet()) {
            Pattern p = Pattern.compile("(?i)\\b" + Pattern.quote(e.getKey()) + "\\b");
            out = p.matcher(out).replaceAll(Matcher.quoteReplacement(e.getValue()));
        }
        return out.replaceAll("\\s+([,.;:?!])", "$1").replaceAll("\\s{2,}", " ").trim();
    }

    private static String ensureSentenceCapitalizedAndPunctuated(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.isEmpty()) return "";
        StringBuilder out = new StringBuilder(s.length() + 1);
        boolean capNext = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (capNext && Character.isLetter(c)) {
                out.append(Character.toUpperCase(c));
                capNext = false;
            } else {
                out.append(c);
                if (c == '.' || c == '?' || c == '!' || c == '।' || c == '۔') {
                    capNext = true;
                } else if (!Character.isWhitespace(c) && c != '"' && c != '\'') {
                    capNext = false;
                }
            }
        }
        String res = out.toString().trim();
        char last = res.charAt(res.length() - 1);
        if (last != '.' && last != '?' && last != '!' && last != '।' && last != '۔') {
            res = res + ".";
        }
        return res;
    }

    private static String matchCase(String original, String replacement) {
        if (original == null || original.isEmpty() || replacement == null || replacement.isEmpty()) {
            return replacement;
        }
        if (replacement.startsWith("I'")) return replacement;
        if (Character.isUpperCase(original.charAt(0))) {
            return Character.toUpperCase(replacement.charAt(0)) + replacement.substring(1);
        }
        return replacement;
    }

    private static String stripTrailingPeriod(String s) {
        if (s != null && s.endsWith(".")) return s.substring(0, s.length() - 1);
        return s == null ? "" : s;
    }

    private static String lowercaseFirstIfSafe(String s) {
        if (s == null || s.length() < 2) return s == null ? "" : s;
        if (s.startsWith("I ") || s.startsWith("I'")) return s;
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    private static String addContextualEmoji(String text, boolean expressive) {
        String lower = text.toLowerCase(Locale.ROOT);
        String emoji = "✨";
        if (lower.contains("thank") || lower.contains("appreciate")) emoji = expressive ? "🙏✨" : "🙏";
        else if (lower.contains("congrat") || lower.contains("awesome") || lower.contains("great") || lower.contains("happy"))
            emoji = expressive ? "🎉🙌" : "🎉";
        else if (lower.contains("love") || lower.contains("miss")) emoji = expressive ? "❤️😊" : "❤️";
        else if (lower.contains("sorry") || lower.contains("apolog")) emoji = expressive ? "🙏😔" : "🙏";
        else if (lower.contains("meet") || lower.contains("time") || lower.contains("tomorrow") || lower.contains("today"))
            emoji = expressive ? "📅👍" : "📅";
        else if (lower.contains("food") || lower.contains("lunch") || lower.contains("dinner") || lower.contains("coffee"))
            emoji = expressive ? "☕🍽️" : "☕";
        else if (lower.contains("?")) emoji = expressive ? "🤔✨" : "🤔";
        else emoji = expressive ? "😊✨" : "😊";
        return text + " " + emoji;
    }
}
