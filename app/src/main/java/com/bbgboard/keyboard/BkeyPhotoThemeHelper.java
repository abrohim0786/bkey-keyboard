package com.bbgboard.keyboard;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Helper for Custom Photo Background (Feature 5):
 * - Picks an image via system Photo Picker / ACTION_OPEN_DOCUMENT (zero broad storage permissions).
 * - Decodes with EXIF orientation, center-downscales to <= 1080px, and stores atomically in app-private storage.
 * - Produces a cropped, blurred (0..25px fast 2-pass box blur), and dimmed (0..85%) cached Bitmap
 *   for smooth zero-jank rendering behind keyboard keys.
 */
public final class BkeyPhotoThemeHelper {

    public static final String PHOTO_FILE_NAME = "bkey_custom_bg.jpg";
    private static final int MAX_STORED_DIM_PX = 1080;

    private BkeyPhotoThemeHelper() {}

    public static File getPhotoFile(Context ctx) {
        return new File(ctx.getFilesDir(), PHOTO_FILE_NAME);
    }

    public static boolean hasSavedPhoto(Context ctx) {
        if (ctx == null) return false;
        File f = getPhotoFile(ctx);
        return f.exists() && f.isFile() && f.length() > 0L;
    }

    public static boolean deleteSavedPhoto(Context ctx, KeyboardPreferences prefs) {
        boolean deleted = false;
        if (ctx != null) {
            File f = getPhotoFile(ctx);
            if (f.exists()) {
                deleted = f.delete();
            }
        }
        if (prefs != null) {
            prefs.setCustomBgEnabled(false);
            prefs.bumpCustomBgVersion();
        }
        return deleted;
    }

    /**
     * Returns an Intent for Android's system Photo Picker (API 33+) or ACTION_OPEN_DOCUMENT,
     * requiring zero storage permissions.
     */
    public static Intent createPickPhotoIntent(Context ctx) {
        if (Build.VERSION.SDK_INT >= 33 && ctx != null) {
            Intent pickImages = new Intent(MediaStore.ACTION_PICK_IMAGES);
            pickImages.setType("image/*");
            PackageManager pm = ctx.getPackageManager();
            if (pm != null && pickImages.resolveActivity(pm) != null) {
                return pickImages;
            }
        }
        Intent doc = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        doc.addCategory(Intent.CATEGORY_OPENABLE);
        doc.setType("image/*");
        doc.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        return doc;
    }

    /**
     * Imports a user-picked image URI into app-private storage ({@code filesDir/bkey_custom_bg.jpg}),
     * respecting EXIF orientation and capping max dimension at 1080px.
     */
    public static boolean importFromUri(Context ctx, Uri uri, KeyboardPreferences prefs) {
        if (ctx == null || uri == null) return false;
        Bitmap decoded = null;
        Bitmap rotated = null;
        Bitmap scaled = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                if (is == null) return false;
                BitmapFactory.decodeStream(is, null, bounds);
            }
            int rawW = bounds.outWidth;
            int rawH = bounds.outHeight;
            if (rawW <= 0 || rawH <= 0) return false;

            int inSample = 1;
            int maxDim = Math.max(rawW, rawH);
            while ((maxDim / inSample) > MAX_STORED_DIM_PX * 2) {
                inSample *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = inSample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                if (is == null) return false;
                decoded = BitmapFactory.decodeStream(is, null, opts);
            }
            if (decoded == null) return false;

            int rotDeg = readExifRotationDegrees(ctx, uri);
            if (rotDeg != 0) {
                Matrix m = new Matrix();
                m.postRotate(rotDeg);
                rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), m, true);
                if (rotated != decoded) {
                    decoded.recycle();
                    decoded = null;
                }
            } else {
                rotated = decoded;
                decoded = null;
            }

            int w = rotated.getWidth();
            int h = rotated.getHeight();
            if (w > MAX_STORED_DIM_PX || h > MAX_STORED_DIM_PX) {
                float factor = Math.min(MAX_STORED_DIM_PX / (float) w, MAX_STORED_DIM_PX / (float) h);
                int nw = Math.max(1, Math.round(w * factor));
                int nh = Math.max(1, Math.round(h * factor));
                scaled = Bitmap.createScaledBitmap(rotated, nw, nh, true);
                if (scaled != rotated) {
                    rotated.recycle();
                    rotated = null;
                }
            } else {
                scaled = rotated;
                rotated = null;
            }

            File outFile = getPhotoFile(ctx);
            File tmpFile = new File(ctx.getFilesDir(), PHOTO_FILE_NAME + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmpFile)) {
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)) {
                    return false;
                }
                fos.flush();
            }
            if (outFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                outFile.delete();
            }
            if (!tmpFile.renameTo(outFile)) {
                // Fallback copy if rename fails across mounts
                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos);
                }
                //noinspection ResultOfMethodCallIgnored
                tmpFile.delete();
            }

            if (prefs != null) {
                prefs.setCustomBgEnabled(true);
                prefs.bumpCustomBgVersion();
            }
            return true;
        } catch (Throwable t) {
            AppLogger.log("BkeyPhotoThemeHelper", "importFromUri()", t);
            return false;
        } finally {
            if (decoded != null && !decoded.isRecycled()) decoded.recycle();
            if (rotated != null && !rotated.isRecycled()) rotated.recycle();
            if (scaled != null && !scaled.isRecycled()) scaled.recycle();
        }
    }

    private static int readExifRotationDegrees(Context ctx, Uri uri) {
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) return 0;
            ExifInterface exif = new ExifInterface(is);
            int ori = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            switch (ori) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /**
     * Loads the stored photo center-cropped to {@code targetW x targetH}, applies fast separable
     * box blur ({@code blurPx} 0..25), and bakes in the dark overlay ({@code dimPct} 0..85%).
     */
    public static Bitmap loadProcessedBitmap(Context ctx, int targetW, int targetH, int dimPct, int blurPx) {
        if (ctx == null || targetW <= 0 || targetH <= 0 || !hasSavedPhoto(ctx)) return null;
        File f = getPhotoFile(ctx);
        Bitmap raw = null;
        Bitmap cropped = null;
        Bitmap blurSmall = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            int sample = 1;
            while ((bounds.outWidth / (sample * 2)) >= targetW && (bounds.outHeight / (sample * 2)) >= targetH) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            raw = BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
            if (raw == null) return null;

            // Center-crop raw onto targetW x targetH
            cropped = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(cropped);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

            float srcW = raw.getWidth();
            float srcH = raw.getHeight();
            float scale = Math.max(targetW / srcW, targetH / srcH);
            float drawW = srcW * scale;
            float drawH = srcH * scale;
            float left = (targetW - drawW) * 0.5f;
            float top = (targetH - drawH) * 0.5f;
            Rect srcRect = new Rect(0, 0, raw.getWidth(), raw.getHeight());
            android.graphics.RectF dstRect = new android.graphics.RectF(left, top, left + drawW, top + drawH);
            c.drawBitmap(raw, srcRect, dstRect, paint);

            raw.recycle();
            raw = null;

            int clampedBlur = Math.max(0, Math.min(25, blurPx));
            if (clampedBlur > 0) {
                // Downscale by 3x for fast silky 2-pass box blur, then upscale cleanly.
                int bw = Math.max(16, targetW / 3);
                int bh = Math.max(16, targetH / 3);
                blurSmall = Bitmap.createScaledBitmap(cropped, bw, bh, true);
                int radiusSmall = Math.max(1, Math.round(clampedBlur / 2.2f));
                fastBoxBlurInPlace(blurSmall, radiusSmall);
                fastBoxBlurInPlace(blurSmall, Math.max(1, radiusSmall / 2));
                c.drawBitmap(blurSmall, new Rect(0, 0, bw, bh), new Rect(0, 0, targetW, targetH), paint);
                blurSmall.recycle();
                blurSmall = null;
            }

            int clampedDim = Math.max(0, Math.min(85, dimPct));
            if (clampedDim > 0) {
                int alpha = Math.round(clampedDim * 255f / 100f);
                c.drawColor((alpha << 24));
            }
            Bitmap result = cropped;
            cropped = null;
            return result;
        } catch (Throwable t) {
            AppLogger.log("BkeyPhotoThemeHelper", "loadProcessedBitmap()", t);
            return null;
        } finally {
            if (raw != null && !raw.isRecycled()) raw.recycle();
            if (cropped != null && !cropped.isRecycled()) cropped.recycle();
            if (blurSmall != null && !blurSmall.isRecycled()) blurSmall.recycle();
        }
    }

    /** Loads a small thumbnail for Settings preview. */
    public static Bitmap loadPreviewThumbnail(Context ctx, int maxW, int maxH, int dimPct, int blurPx) {
        return loadProcessedBitmap(ctx, Math.max(48, maxW), Math.max(48, maxH), dimPct, blurPx);
    }

    /** O(W*H) separable horizontal + vertical sliding box blur. */
    private static void fastBoxBlurInPlace(Bitmap bmp, int radius) {
        if (bmp == null || radius < 1) return;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w <= 1 || h <= 1) return;
        int r = Math.min(radius, Math.max(1, Math.min(w, h) / 2 - 1));
        if (r < 1) return;

        int[] pix = new int[w * h];
        int[] tmp = new int[w * h];
        bmp.getPixels(pix, 0, w, 0, 0, w, h);

        int div = 2 * r + 1;
        // Horizontal pass
        for (int y = 0; y < h; y++) {
            int rowOff = y * w;
            int sumR = 0, sumG = 0, sumB = 0;
            for (int k = -r; k <= r; k++) {
                int sx = Math.max(0, Math.min(w - 1, k));
                int c = pix[rowOff + sx];
                sumR += (c >> 16) & 0xFF;
                sumG += (c >> 8) & 0xFF;
                sumB += c & 0xFF;
            }
            for (int x = 0; x < w; x++) {
                tmp[rowOff + x] = 0xFF000000
                        | ((sumR / div) << 16)
                        | ((sumG / div) << 8)
                        | (sumB / div);
                int addX = Math.min(w - 1, x + r + 1);
                int remX = Math.max(0, x - r);
                int cAdd = pix[rowOff + addX];
                int cRem = pix[rowOff + remX];
                sumR += ((cAdd >> 16) & 0xFF) - ((cRem >> 16) & 0xFF);
                sumG += ((cAdd >> 8) & 0xFF) - ((cRem >> 8) & 0xFF);
                sumB += (cAdd & 0xFF) - (cRem & 0xFF);
            }
        }
        // Vertical pass
        for (int x = 0; x < w; x++) {
            int sumR = 0, sumG = 0, sumB = 0;
            for (int k = -r; k <= r; k++) {
                int sy = Math.max(0, Math.min(h - 1, k));
                int c = tmp[sy * w + x];
                sumR += (c >> 16) & 0xFF;
                sumG += (c >> 8) & 0xFF;
                sumB += c & 0xFF;
            }
            for (int y = 0; y < h; y++) {
                pix[y * w + x] = 0xFF000000
                        | ((sumR / div) << 16)
                        | ((sumG / div) << 8)
                        | (sumB / div);
                int addY = Math.min(h - 1, y + r + 1);
                int remY = Math.max(0, y - r);
                int cAdd = tmp[addY * w + x];
                int cRem = tmp[remY * w + x];
                sumR += ((cAdd >> 16) & 0xFF) - ((cRem >> 16) & 0xFF);
                sumG += ((cAdd >> 8) & 0xFF) - ((cRem >> 8) & 0xFF);
                sumB += (cAdd & 0xFF) - (cRem & 0xFF);
            }
        }
        bmp.setPixels(pix, 0, w, 0, 0, w, h);
    }
}
