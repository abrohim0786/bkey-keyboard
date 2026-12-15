package com.bbgboard.keyboard;

import android.annotation.TargetApi;
import android.content.Context;
import android.os.Build;

import com.google.mlkit.genai.common.DownloadCallback;
import com.google.mlkit.genai.common.FeatureStatus;
import com.google.mlkit.genai.common.GenAiException;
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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Tier 1 on-device GenAI helper (Google ML Kit GenAI / Gemini Nano via AICore) for the full flavor.
 * Runs on English, Hinglish, Benglish, and mixed-language Latin text on supported API 26+ devices,
 * supports automatic LoRA feature download on first use, and returns up to 3 unique variations.
 */
final class OnDeviceGenAiHelper {
    private OnDeviceGenAiHelper() {}

    static List<String> tryRun(Context context, String text, int action, String langCode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null;
        if (context == null || text == null || text.trim().isEmpty()) return null;
        try {
            return Api26Impl.run(context.getApplicationContext(), text.trim(), action, langCode);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @TargetApi(Build.VERSION_CODES.O)
    private static final class Api26Impl {
        private static final long STATUS_TIMEOUT_SEC = 3L;
        private static final long DOWNLOAD_TIMEOUT_SEC = 25L;
        private static final long INFERENCE_TIMEOUT_SEC = 12L;
        private static final int MAX_VARIATIONS = 3;

        private static final DownloadCallback NOOP_DOWNLOAD_CB = new DownloadCallback() {
            @Override public void onDownloadStarted(long bytesToDownload) {}
            @Override public void onDownloadProgress(long totalBytesDownloaded) {}
            @Override public void onDownloadCompleted() {}
            @Override public void onDownloadFailed(GenAiException e) {}
        };

        static List<String> run(Context appContext, String text, int action, String langCode) {
            if (action == WritingToolsEngine.ACTION_PROOFREAD
                    || action == WritingToolsEngine.ACTION_FIX_PUNCTUATION) {
                int lang = mapProofreaderLanguage(langCode);
                return runProofread(appContext, text, lang);
            }
            int outputType = mapRewriterOutputType(action);
            if (outputType < 0) return null;
            int lang = mapRewriterLanguage(langCode);
            return runRewrite(appContext, text, outputType, lang);
        }

        private static List<String> runProofread(Context appContext, String text, int language) {
            Proofreader client = null;
            try {
                ProofreaderOptions options = ProofreaderOptions.builder(appContext)
                        .setInputType(ProofreaderOptions.InputType.KEYBOARD)
                        .setLanguage(language)
                        .build();
                client = Proofreading.getClient(options);
                Integer status = client.checkFeatureStatus().get(STATUS_TIMEOUT_SEC, TimeUnit.SECONDS);
                if (status == null || status == FeatureStatus.UNAVAILABLE) {
                    return null;
                }
                if (status == FeatureStatus.DOWNLOADABLE) {
                    try {
                        client.downloadFeature(NOOP_DOWNLOAD_CB).get(DOWNLOAD_TIMEOUT_SEC, TimeUnit.SECONDS);
                    } catch (Throwable ignored) {
                        // Proceed to inference attempt anyway; if still unavailable it falls through cleanly.
                    }
                }
                ProofreadingRequest request = ProofreadingRequest.builder(text).build();
                ProofreadingResult result = client.runInference(request).get(INFERENCE_TIMEOUT_SEC, TimeUnit.SECONDS);
                if (result == null) return null;
                List<ProofreadingSuggestion> suggestions = result.getResults();
                if (suggestions == null || suggestions.isEmpty()) return null;
                Set<String> unique = new LinkedHashSet<>();
                for (ProofreadingSuggestion sug : suggestions) {
                    if (sug == null) continue;
                    String t = sug.getText();
                    if (t != null && !t.trim().isEmpty()) {
                        unique.add(t.trim());
                        if (unique.size() >= MAX_VARIATIONS) break;
                    }
                }
                return unique.isEmpty() ? null : new ArrayList<>(unique);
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

        private static List<String> runRewrite(Context appContext, String text, int outputType, int language) {
            Rewriter client = null;
            try {
                RewriterOptions options = RewriterOptions.builder(appContext)
                        .setOutputType(outputType)
                        .setLanguage(language)
                        .build();
                client = Rewriting.getClient(options);
                Integer status = client.checkFeatureStatus().get(STATUS_TIMEOUT_SEC, TimeUnit.SECONDS);
                if (status == null || status == FeatureStatus.UNAVAILABLE) {
                    return null;
                }
                if (status == FeatureStatus.DOWNLOADABLE) {
                    try {
                        client.downloadFeature(NOOP_DOWNLOAD_CB).get(DOWNLOAD_TIMEOUT_SEC, TimeUnit.SECONDS);
                    } catch (Throwable ignored) {
                    }
                }
                RewritingRequest request = RewritingRequest.builder(text).build();
                RewritingResult result = client.runInference(request).get(INFERENCE_TIMEOUT_SEC, TimeUnit.SECONDS);
                if (result == null) return null;
                List<RewritingSuggestion> suggestions = result.getResults();
                if (suggestions == null || suggestions.isEmpty()) return null;
                Set<String> unique = new LinkedHashSet<>();
                for (RewritingSuggestion sug : suggestions) {
                    if (sug == null) continue;
                    String t = sug.getText();
                    if (t != null && !t.trim().isEmpty()) {
                        unique.add(t.trim());
                        if (unique.size() >= MAX_VARIATIONS) break;
                    }
                }
                return unique.isEmpty() ? null : new ArrayList<>(unique);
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
            if (KeyboardPreferences.LANG_ES.equals(langCode)) return ProofreaderOptions.Language.SPANISH;
            if (KeyboardPreferences.LANG_FR.equals(langCode)) return ProofreaderOptions.Language.FRENCH;
            if (KeyboardPreferences.LANG_DE.equals(langCode)) return ProofreaderOptions.Language.GERMAN;
            if (KeyboardPreferences.LANG_IT.equals(langCode)) return ProofreaderOptions.Language.ITALIAN;
            return ProofreaderOptions.Language.ENGLISH;
        }

        private static int mapRewriterLanguage(String langCode) {
            if (KeyboardPreferences.LANG_ES.equals(langCode)) return RewriterOptions.Language.SPANISH;
            if (KeyboardPreferences.LANG_FR.equals(langCode)) return RewriterOptions.Language.FRENCH;
            if (KeyboardPreferences.LANG_DE.equals(langCode)) return RewriterOptions.Language.GERMAN;
            if (KeyboardPreferences.LANG_IT.equals(langCode)) return RewriterOptions.Language.ITALIAN;
            return RewriterOptions.Language.ENGLISH;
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
                case WritingToolsEngine.ACTION_ELABORATE:
                    return RewriterOptions.OutputType.ELABORATE;
                default:
                    return -1;
            }
        }
    }
}
