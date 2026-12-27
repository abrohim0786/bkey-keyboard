package com.bbgboard.keyboard;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;

/**
 * Translucent trampoline Activity (full flavor only) that opens the device camera via
 * {@link MediaStore#ACTION_IMAGE_CAPTURE} + {@link FileProvider}, runs on-device ML Kit OCR
 * on the captured photo, stores the recognized text for the IME, deletes the temporary photo,
 * and finishes immediately.
 */
public class BkeyCameraOcrActivity extends Activity {

    private static final int REQ_CAPTURE_IMAGE = 4107;
    private static final String STATE_TEMP_PHOTO_PATH = "ocr_temp_photo_path";
    private File tempPhotoFile;
    private Uri tempPhotoUri;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            String savedPath = savedInstanceState.getString(STATE_TEMP_PHOTO_PATH);
            if (savedPath != null && !savedPath.isEmpty()) {
                try {
                    tempPhotoFile = new File(savedPath);
                    tempPhotoUri = FileProvider.getUriForFile(
                            this,
                            getPackageName() + ".fileprovider",
                            tempPhotoFile);
                    return;
                } catch (Throwable t) {
                    AppLogger.log("BkeyCameraOcrActivity", "restoreState()", t);
                }
            }
            cleanupTempFile();
            finish();
            return;
        }
        launchCapture();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (tempPhotoFile != null) {
            outState.putString(STATE_TEMP_PHOTO_PATH, tempPhotoFile.getAbsolutePath());
        }
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) {
            cleanupTempFile();
        }
        super.onDestroy();
    }

    private void launchCapture() {
        try {
            File ocrDir = new File(getCacheDir(), "ocr");
            if (!ocrDir.exists() && !ocrDir.mkdirs()) {
                Toast.makeText(this, "Could not prepare camera capture", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            tempPhotoFile = new File(ocrDir, "scan_" + System.currentTimeMillis() + ".jpg");
            tempPhotoUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    tempPhotoFile);

            Intent captureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            captureIntent.putExtra(MediaStore.EXTRA_OUTPUT, tempPhotoUri);
            captureIntent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (captureIntent.resolveActivity(getPackageManager()) == null) {
                Toast.makeText(this, "No camera app found", Toast.LENGTH_SHORT).show();
                cleanupTempFile();
                finish();
                return;
            }
            startActivityForResult(captureIntent, REQ_CAPTURE_IMAGE);
        } catch (Throwable t) {
            AppLogger.log("BkeyCameraOcrActivity", "launchCapture()", t);
            Toast.makeText(this, "Camera capture unavailable", Toast.LENGTH_SHORT).show();
            cleanupTempFile();
            finish();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CAPTURE_IMAGE) {
            cleanupTempFile();
            finish();
            return;
        }
        if (resultCode != RESULT_OK || tempPhotoUri == null) {
            cleanupTempFile();
            finish();
            return;
        }

        BkeyCameraOcrHelper.recognizeFromUri(this, tempPhotoUri, new BkeyCameraOcrHelper.Callback() {
            @Override
            public void onTextRecognized(String text) {
                cleanupTempFile();
                BkeyCameraOcrHelper.deliverRecognizedText(text);
                Toast.makeText(BkeyCameraOcrActivity.this, "Text scanned — inserting", Toast.LENGTH_SHORT).show();
                finish();
            }

            @Override
            public void onError(String message) {
                cleanupTempFile();
                Toast.makeText(BkeyCameraOcrActivity.this,
                        message != null ? message : "No text found",
                        Toast.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    private void cleanupTempFile() {
        if (tempPhotoFile != null) {
            try {
                //noinspection ResultOfMethodCallIgnored
                tempPhotoFile.delete();
            } catch (Throwable ignored) {}
            tempPhotoFile = null;
        }
    }
}
