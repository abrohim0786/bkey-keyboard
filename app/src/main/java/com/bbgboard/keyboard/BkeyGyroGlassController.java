package com.bbgboard.keyboard;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;

/**
 * 3D Gyroscope Parallax & Liquid Glass tilt controller.
 *
 * <p>Uses {@link Sensor#TYPE_ROTATION_VECTOR} with automatic fallback to
 * {@link Sensor#TYPE_GRAVITY} or {@link Sensor#TYPE_ACCELEROMETER}. Applies a low-pass filter
 * ({@code alpha = 0.14f}) and clamps normalized tilt offsets to {@code [-1.0f, +1.0f]}.
 *
 * <p>Strict lifecycle safety: register ONLY while the keyboard window is visible AND the feature
 * is enabled; immediately unregister in {@link #stop()}.
 */
public final class BkeyGyroGlassController implements SensorEventListener {

    private static final float FILTER_ALPHA = 0.14f;
    private static final float NOTIFY_EPSILON = 0.008f;
    private static final long MIN_NOTIFY_INTERVAL_MS = 16L;

    public interface OnTiltChangedListener {
        void onTiltChanged(float tiltX, float tiltY);
    }

    private final SensorManager sensorManager;
    private final Sensor activeSensor;
    private final OnTiltChangedListener listener;

    private final float[] rotationMatrix = new float[9];
    private final float[] orientation = new float[3];

    private boolean registered = false;
    private boolean hasBaseline = false;
    private float basePitch = 0f;
    private float baseRoll = 0f;
    private float tiltX = 0f;
    private float tiltY = 0f;
    private float lastNotifiedX = 0f;
    private float lastNotifiedY = 0f;
    private long lastNotifyMs = 0L;

    public BkeyGyroGlassController(Context context, OnTiltChangedListener listener) {
        this.listener = listener;
        SensorManager sm = null;
        Sensor chosen = null;
        if (context != null) {
            try {
                sm = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
                if (sm != null) {
                    chosen = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
                    if (chosen == null) {
                        chosen = sm.getDefaultSensor(Sensor.TYPE_GRAVITY);
                    }
                    if (chosen == null) {
                        chosen = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                    }
                }
            } catch (Throwable ignored) {
                sm = null;
                chosen = null;
            }
        }
        this.sensorManager = sm;
        this.activeSensor = chosen;
    }

    public boolean isSensorAvailable() {
        return sensorManager != null && activeSensor != null;
    }

    public boolean isRegistered() {
        return registered;
    }

    /** Starts listening at {@link SensorManager#SENSOR_DELAY_GAME}. Safe to call repeatedly. */
    public void start() {
        if (registered || sensorManager == null || activeSensor == null) return;
        hasBaseline = false;
        try {
            registered = sensorManager.registerListener(this, activeSensor, SensorManager.SENSOR_DELAY_GAME);
        } catch (Throwable ignored) {
            registered = false;
        }
    }

    /** Immediately unregisters the sensor listener and zeroes drift offsets. */
    public void stop() {
        if (registered && sensorManager != null) {
            try {
                sensorManager.unregisterListener(this);
            } catch (Throwable ignored) {
            }
        }
        registered = false;
        hasBaseline = false;
        tiltX = 0f;
        tiltY = 0f;
        lastNotifiedX = 0f;
        lastNotifiedY = 0f;
    }

    /** Normalized horizontal tilt in [-1.0f, +1.0f]. */
    public float getTiltX() {
        return tiltX;
    }

    /** Normalized vertical tilt in [-1.0f, +1.0f]. */
    public float getTiltY() {
        return tiltY;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || event.values == null) return;
        float rawX = 0f;
        float rawY = 0f;
        int type = event.sensor != null ? event.sensor.getType() : Sensor.TYPE_ACCELEROMETER;

        if (type == Sensor.TYPE_ROTATION_VECTOR && event.values.length >= 3) {
            try {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values);
                SensorManager.getOrientation(rotationMatrix, orientation);
                float pitch = orientation[1];
                float roll = orientation[2];
                if (!hasBaseline) {
                    basePitch = pitch;
                    baseRoll = roll;
                    hasBaseline = true;
                }
                rawX = clampUnit((roll - baseRoll) / 0.42f);
                rawY = clampUnit((pitch - basePitch) / 0.38f);
            } catch (Throwable ignored) {
                return;
            }
        } else if (event.values.length >= 2) {
            // Gravity / Accelerometer fallback (m/s^2)
            float gx = event.values[0];
            float gy = event.values[1];
            if (!hasBaseline) {
                baseRoll = gx;
                basePitch = gy;
                hasBaseline = true;
            }
            rawX = clampUnit(-(gx - baseRoll) / 4.2f);
            rawY = clampUnit((gy - basePitch) / 4.2f);
        } else {
            return;
        }

        // Low-pass filter to eliminate sensor jitter.
        tiltX = clampUnit(tiltX + (rawX - tiltX) * FILTER_ALPHA);
        tiltY = clampUnit(tiltY + (rawY - tiltY) * FILTER_ALPHA);

        if (listener != null) {
            long now = SystemClock.uptimeMillis();
            if (now - lastNotifyMs >= MIN_NOTIFY_INTERVAL_MS) {
                float dx = Math.abs(tiltX - lastNotifiedX);
                float dy = Math.abs(tiltY - lastNotifiedY);
                if (dx >= NOTIFY_EPSILON || dy >= NOTIFY_EPSILON) {
                    lastNotifiedX = tiltX;
                    lastNotifiedY = tiltY;
                    lastNotifyMs = now;
                    listener.onTiltChanged(tiltX, tiltY);
                }
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No-op
    }

    private static float clampUnit(float v) {
        if (!Float.isFinite(v)) return 0f;
        if (v < -1f) return -1f;
        if (v > 1f) return 1f;
        return v;
    }
}
