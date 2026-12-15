package com.bbgboard.keyboard;

import android.annotation.TargetApi;
import android.content.Context;
import android.os.Build;

import com.google.mlkit.genai.common.FeatureStatus;
import com.google.mlkit.genai.proofreading.Proofreader;
import com.google.mlkit.genai.proofreading.ProofreaderOptions;
import com.google.mlkit.genai.proofreading.Proofreading;
import com.google.mlkit.genai.proofreading.ProofreadingRequest;
import com.google.mlkit.genai.proofreading.ProofreadingResult;
import com.google.mlkit.genai.proofreading.ProofreadingSuggestion;
import com.google.mlkit.genai.rewriting.Rewriter;
import com.google.mlkit.genai.rewriting.RewriterOptions;
import com.google.mlkit.genai.rewriting.Rewriting;
import com.google.mlkit.genai.rewriting.RewritingRequest;
import com.google.mlkit.genai.rewriting.RewritingResult;
import com.google.mlkit.genai.rewriting.RewritingSuggestion;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Tier 1 on-device GenAI helper (Google ML Kit GenAI / Gemini Nano via AICore) for the full flavor.
 * All ML Kit GenAI calls are strictly isolated inside {@link Api26Impl} behind a
 * {@code Build.VERSION.SDK_INT >= 26} check so minSdk 24 devices never load API 26+ classes.
 */
final class OnDeviceGenAiHelper {
    private OnDeviceGenAiHelper() {}

    /**
     * Attempts on-device Gemini Nano proofreading/rewriting synchronously (must be called on a
     * background thread). Returns {@code null} whenever the device is below API 26, AICore/Nano
     * is unavailable, the language/text is unsupported (e.g. Hinglish/Benglish/non-supported),
     * or any runtime error occurs, allowing seamless fallback to Tier 2 (Gemini Cloud) / Tier 3.
     */
    static String tryRun(Context context, String text, int action, String langCode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null;
        if (context == null || text == null || text.trim().isEmpty()) return null;
        // Skip English-centric on-device Nano for Hinglish/Benglish/non-Latin text so Tier 2
        // (Gemini 2.5 Flash multilingual) handles it without mangling Romanized Indian words.
        if (WritingToolsEngine.looksLikeHinglishOrBenglish(text)) return null;
        if (!isSupportedTextScript(text)) return null;
        try {
            return Api26Impl.run(context.getApplicationContext(), text.trim(), action, langCode);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isSupportedTextScript(String text) {
        int letters = 0;
        int latin = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) {
                letters++;
                if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= 0x00C0 && c <= 0x024F)) {
                    latin++;
                }
            }
        }
        return letters > 0 && latin * 2 >= letters;
    }

    @TargetApi(Build.VERSION_CODES.O)
    private static final class Api26Impl {
        private static final long STATUS_TIMEOUT_SEC = 2L;
        private static final long INFERENCE_TIMEOUT_SEC = 8L;

        static String run(Context appContext, String text, int action, String langCode) {
            if (action == WritingToolsEngine.ACTION_PROOFREAD
                    || action == WritingToolsEngine.ACTION_FIX_PUNCTUATION) {
                int lang = mapProofreaderLanguage(langCode);
                if (lang < 0) return null;
                return runProofread(appContext, text, lang);
            }
            int outputType = mapRewriterOutputType(action);
            int lang = mapRewriterLanguage(langCode);
            if (outputType < 0 || lang < 0) return null;
            return runRewrite(appContext, text, outputType, lang);
        }

        private static String runProofread(Context appContext, String text, int language) {
            Proofreader client = null;
            try {
                ProofreaderOptions options = ProofreaderOptions.builder(appContext)
                        .setInputType(ProofreaderOptions.InputType.KEYBOARD)
                        .setLanguage(language)
                        .build();
                client = Proofreading.getClient(options);
                Integer status = client.checkFeatureStatus().get(STATUS_TIMEOUT_SEC, TimeUnit.SECONDS);
                if (status == null || status != FeatureStatus.AVAILABLE) {
                    return null;
                }
                ProofreadingRequest request = ProofreadingRequest.builder(text).build();
                ProofreadingResult result = client.runInference(request).get(INFERENCE_TIMEOUT_SEC, TimeUnit.SECONDS);
                if (result == null) return null;
                List<ProofreadingSuggestion> suggestions = result.getResults();
                if (suggestions != null && !suggestions.isEmpty()) {
                    String out = suggestions.get(0).getText();
                    if (out != null && !out.trim().isEmpty()) return out.trim();
                }
                return null;
            } catch (Throwable ignored) {
                return null;
            } finally {
                if (client != null) {
                    try {
                        client.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }

        private static String runRewrite(Context appContext, String text, int outputType, int language) {
            Rewriter client = null;
            try {
                RewriterOptions options = RewriterOptions.builder(appContext)
                        .setOutputType(outputType)
                        .setLanguage(language)
                        .build();
                client = Rewriting.getClient(options);
                Integer status = client.checkFeatureStatus().get(STATUS_TIMEOUT_SEC, TimeUnit.SECONDS);
                if (status == null || status != FeatureStatus.AVAILABLE) {
                    return null;
                }
                RewritingRequest request = RewritingRequest.builder(text).build();
                RewritingResult result = client.runInference(request).get(INFERENCE_TIMEOUT_SEC, TimeUnit.SECONDS);
                if (result == null) return null;
                List<RewritingSuggestion> suggestions = result.getResults();
                if (suggestions != null && !suggestions.isEmpty()) {
                    String out = suggestions.get(0).getText();
                    if (out != null && !out.trim().isEmpty()) return out.trim();
                }
                return null;
            } catch (Throwable ignored) {
                return null;
            } finally {
                if (client != null) {
                    try {
                        client.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }

        private static int mapProofreaderLanguage(String langCode) {
            if (langCode == null || langCode.isEmpty()
                    || KeyboardPreferences.LANG_EN.equals(langCode)
                    || KeyboardPreferences.LANG_EN_IN.equals(langCode)) {
                return ProofreaderOptions.Language.ENGLISH;
            }
            if (KeyboardPreferences.LANG_ES.equals(langCode)) return ProofreaderOptions.Language.SPANISH;
            if (KeyboardPreferences.LANG_FR.equals(langCode)) return ProofreaderOptions.Language.FRENCH;
            if (KeyboardPreferences.LANG_DE.equals(langCode)) return ProofreaderOptions.Language.GERMAN;
            if (KeyboardPreferences.LANG_IT.equals(langCode)) return ProofreaderOptions.Language.ITALIAN;
            return -1;
        }

        private static int mapRewriterLanguage(String langCode) {
            if (langCode == null || langCode.isEmpty()
                    || KeyboardPreferences.LANG_EN.equals(langCode)
                    || KeyboardPreferences.LANG_EN_IN.equals(langCode)) {
                return RewriterOptions.Language.ENGLISH;
            }
            if (KeyboardPreferences.LANG_ES.equals(langCode)) return RewriterOptions.Language.SPANISH;
            if (KeyboardPreferences.LANG_FR.equals(langCode)) return RewriterOptions.Language.FRENCH;
            if (KeyboardPreferences.LANG_DE.equals(langCode)) return RewriterOptions.Language.GERMAN;
            if (KeyboardPreferences.LANG_IT.equals(langCode)) return RewriterOptions.Language.ITALIAN;
            return -1;
        }

        private static int mapRewriterOutputType(int action) {
            switch (action) {
                case WritingToolsEngine.ACTION_PROFESSIONAL:
                    return RewriterOptions.OutputType.PROFESSIONAL;
                case WritingToolsEngine.ACTION_FRIENDLY:
                    return RewriterOptions.OutputType.FRIENDLY;
                case WritingToolsEngine.ACTION_CONCISE:
                    return RewriterOptions.OutputType.SHORTEN;
                case WritingToolsEngine.ACTION_REPHRASE:
                    return RewriterOptions.OutputType.REPHRASE;
                case WritingToolsEngine.ACTION_EMOJIFY:
                    return RewriterOptions.OutputType.EMOJIFY;
                default:
                    return -1;
            }
        }
    }
}
