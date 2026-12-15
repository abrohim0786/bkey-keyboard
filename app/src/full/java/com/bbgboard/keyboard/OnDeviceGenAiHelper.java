package com.bbgboard.keyboard;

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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tier-1 On-Device Google ML Kit GenAI (Gemini Nano) helper for the {@code full} flavor.
 *
 * Runs cleanly on all text (including English, Hinglish, Benglish, and multilingual chat),
 * triggers LoRA adapter download automatically when {@link FeatureStatus#DOWNLOADABLE} is reported,
 * and returns up to 3 unique suggestion variations.
 *
 * Guarded for API 26+ so {@code minSdk 24} builds stay 100% crash-free.
 */
final class OnDeviceGenAiHelper {

    private static final int MAX_SUGGESTIONS = 3;
    private static final long STATUS_TIMEOUT_SEC = 4L;
    private static final long DOWNLOAD_TIMEOUT_SEC = 25L;
    private static final long INFERENCE_TIMEOUT_SEC = 18L;

    private OnDeviceGenAiHelper() {}

    static boolean isSupported() {
        return Build.VERSION.SDK_INT >= 26;
    }

    /**
     * Synchronous call intended for a background worker thread.
     * Returns a non-empty list of up to 3 unique suggestions if on-device Gemini Nano succeeds,
     * or {@code null} if unavailable on this device so callers fall through cleanly to Tier 2/3/4.
     */
    static List<String> run(Context context, String text, int action) {
        if (context == null || text == null || text.trim().isEmpty()) return null;
        if (!isSupported()) return null;

        Context appCtx = context.getApplicationContext();
        try {
            if (action == WritingToolsEngine.ACTION_PROOFREAD) {
                return runProofread(appCtx, text);
            }
            return runRewrite(appCtx, text, mapOutputType(action));
        } catch (Throwable t) {
            AppLogger.log("OnDeviceGenAiHelper", "run(action=" + action + ")", t);
            return null;
        }
    }

    private static List<String> runProofread(Context appCtx, String text) throws Exception {
        ProofreaderOptions options = ProofreaderOptions.builder(appCtx)
                .setInputType(ProofreaderOptions.InputType.KEYBOARD)
                .setLanguage(ProofreaderOptions.Language.ENGLISH)
                .build();
        Proofreader client = Proofreading.getClient(options);
        try {
            int status = client.checkFeatureStatus().get(STATUS_TIMEOUT_SEC, TimeUnit.SECONDS);
            if (status == FeatureStatus.UNAVAILABLE) return null;
            if (status == FeatureStatus.DOWNLOADABLE) {
                if (!downloadProofreader(client)) return null;
            }
            ProofreadingRequest request = ProofreadingRequest.builder(text).build();
            ProofreadingResult result = client.runInference(request)
                    .get(INFERENCE_TIMEOUT_SEC, TimeUnit.SECONDS);
            if (result == null || result.getResults() == null) return null;
            Set<String> unique = new LinkedHashSet<>();
            for (ProofreadingSuggestion suggestion : result.getResults()) {
                if (suggestion == null || suggestion.getText() == null) continue;
                String candidate = suggestion.getText().trim();
                if (!candidate.isEmpty()) {
                    unique.add(candidate);
                    if (unique.size() >= MAX_SUGGESTIONS) break;
                }
            }
            return unique.isEmpty() ? null : new ArrayList<>(unique);
        } finally {
            try {
                client.close();
            } catch (Throwable ignored) {}
        }
    }

    private static List<String> runRewrite(Context appCtx, String text, int outputType) throws Exception {
        RewriterOptions options = RewriterOptions.builder(appCtx)
                .setOutputType(outputType)
                .setLanguage(RewriterOptions.Language.ENGLISH)
                .build();
        Rewriter client = Rewriting.getClient(options);
        try {
            int status = client.checkFeatureStatus().get(STATUS_TIMEOUT_SEC, TimeUnit.SECONDS);
            if (status == FeatureStatus.UNAVAILABLE) return null;
            if (status == FeatureStatus.DOWNLOADABLE) {
                if (!downloadRewriter(client)) return null;
            }
            RewritingRequest request = RewritingRequest.builder(text).build();
            RewritingResult result = client.runInference(request)
                    .get(INFERENCE_TIMEOUT_SEC, TimeUnit.SECONDS);
            if (result == null || result.getResults() == null) return null;
            Set<String> unique = new LinkedHashSet<>();
            for (RewritingSuggestion suggestion : result.getResults()) {
                if (suggestion == null || suggestion.getText() == null) continue;
                String candidate = suggestion.getText().trim();
                if (!candidate.isEmpty()) {
                    unique.add(candidate);
                    if (unique.size() >= MAX_SUGGESTIONS) break;
                }
            }
            return unique.isEmpty() ? null : new ArrayList<>(unique);
        } finally {
            try {
                client.close();
            } catch (Throwable ignored) {}
        }
    }

    private static boolean downloadProofreader(Proofreader client) {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean ok = new AtomicBoolean(false);
        try {
            client.downloadFeature(new DownloadCallback() {
                @Override public void onDownloadStarted(long bytesToDownload) {}
                @Override public void onDownloadProgress(long totalBytesDownloaded) {}
                @Override public void onDownloadFailed(GenAiException e) {
                    latch.countDown();
                }
                @Override public void onDownloadCompleted() {
                    ok.set(true);
                    latch.countDown();
                }
            });
            latch.await(DOWNLOAD_TIMEOUT_SEC, TimeUnit.SECONDS);
        } catch (Throwable ignored) {
            return false;
        }
        return ok.get();
    }

    private static boolean downloadRewriter(Rewriter client) {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean ok = new AtomicBoolean(false);
        try {
            client.downloadFeature(new DownloadCallback() {
                @Override public void onDownloadStarted(long bytesToDownload) {}
                @Override public void onDownloadProgress(long totalBytesDownloaded) {}
                @Override public void onDownloadFailed(GenAiException e) {
                    latch.countDown();
                }
                @Override public void onDownloadCompleted() {
                    ok.set(true);
                    latch.countDown();
                }
            });
            latch.await(DOWNLOAD_TIMEOUT_SEC, TimeUnit.SECONDS);
        } catch (Throwable ignored) {
            return false;
        }
        return ok.get();
    }

    private static int mapOutputType(int action) {
        switch (action) {
            case WritingToolsEngine.ACTION_PROFESSIONAL:
                return RewriterOptions.OutputType.PROFESSIONAL;
            case WritingToolsEngine.ACTION_FRIENDLY:
                return RewriterOptions.OutputType.FRIENDLY;
            case WritingToolsEngine.ACTION_SHORTEN:
                return RewriterOptions.OutputType.SHORTEN;
            case WritingToolsEngine.ACTION_EMOJIFY:
                return RewriterOptions.OutputType.EMOJIFY;
            case WritingToolsEngine.ACTION_ELABORATE:
                return RewriterOptions.OutputType.ELABORATE;
            case WritingToolsEngine.ACTION_REPHRASE:
            default:
                return RewriterOptions.OutputType.REPHRASE;
        }
    }
}
