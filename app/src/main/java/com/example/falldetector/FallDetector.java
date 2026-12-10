package com.example.falldetector;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.util.Log;

import java.util.Locale;

public class FallDetector implements SensorEventListener {

    private static final double G = SensorManager.GRAVITY_EARTH; // about 9.81 m/s^2

    // Published values: Gimpel et al. 2015
    private static final double FREE_FALL_THRESHOLD = 0.75 * G; // magnitude must stay below this...
    private static final long MIN_FREE_FALL_MS = 30;            // ...for at least this long
    private static final double IMPACT_THRESHOLD = 2.0 * G;     // then rise above this...
    private static final long IMPACT_WINDOW_MS = 500;           // ...within this time
    private static final double STILL_BAND = 0.2 * G;           // then stay within +/- this of 1 g...
    private static final long QUIET_MS = 1000;                  // ...for this long...
    private static final long STABLE_WINDOW_MS = 3500;          // ...within this time after the impact
    private static final double ORIENTATION_ANGLE_DEG = 66.0;   // orientation must change by more than this

    // Rolling history of recent readings, used for the "before the fall" orientation
    private static final int HISTORY_SIZE = 100;
    private static final int MIN_HISTORY = 10;

    private enum State {
        NORMAL,
        FREE_FALL,
        STABLE
    }

    private State currentState = State.NORMAL;

    private long lowStart = -1;      // when the magnitude first dropped below the free-fall threshold
    private long freeFallTime = 0;   // when free-fall was confirmed
    private long impactTime = 0;     // when the impact happened
    private long quietStart = -1;    // when the phone last became still

    private final double[] hx = new double[HISTORY_SIZE];
    private final double[] hy = new double[HISTORY_SIZE];
    private final double[] hz = new double[HISTORY_SIZE];
    private int historyIndex = 0;
    private int historyCount = 0;

    private double[] beforeMean = null;   // average orientation before the fall began
    private double quietSumX, quietSumY, quietSumZ;
    private int quietCount = 0;

    private final SensorManager sensorManager;
    private final Sensor accelerometer;

    public interface FallListener {
        void onFall();
        void onMagnitudeUpdate(double magnitude);
    }

    private final FallListener fallListener;

    public FallDetector(SensorManager sensorManager, FallListener fallListener) {
        this.sensorManager = sensorManager;
        this.accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        this.fallListener = fallListener;
    }

    public boolean hasSensor() {
        return accelerometer != null;
    }

    public void start() {
        if (accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    public void stop() {
        sensorManager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {

        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) {
            return;
        }

        double x = event.values[0];
        double y = event.values[1];
        double z = event.values[2];

        long timestamp = event.timestamp / 1_000_000L;

        boolean fallDetected = processReading(x, y, z, timestamp);

        if (fallDetected && fallListener != null) {
            fallListener.onFall();
        }

        if (fallListener != null) {
            fallListener.onMagnitudeUpdate(Math.sqrt(x * x + y * y + z * z));
        }
    }

    public boolean processReading(double x, double y, double z, long timestamp) {
        double magnitude = Math.sqrt(x * x + y * y + z * z);
        boolean fall = runStateMachine(x, y, z, magnitude, timestamp);
        addHistory(x, y, z); // added after processing, so "before" excludes the current reading
        return fall;
    }

    private boolean runStateMachine(double x, double y, double z, double magnitude, long timestamp) {

        switch (currentState) {

            case NORMAL:
                if (magnitude < FREE_FALL_THRESHOLD) {
                    if (lowStart < 0) {
                        lowStart = timestamp;
                        beforeMean = meanHistory(); // orientation just before the dip began
                    }
                    // Free-fall must last long enough, one low sample is not enough
                    if (timestamp - lowStart >= MIN_FREE_FALL_MS) {
                        currentState = State.FREE_FALL;
                        freeFallTime = timestamp;
                    }
                } else {
                    lowStart = -1;
                }
                break;

            case FREE_FALL:
                if (timestamp - freeFallTime > IMPACT_WINDOW_MS) {
                    reset();
                }
                else if (magnitude >= IMPACT_THRESHOLD) {
                    currentState = State.STABLE;
                    impactTime = timestamp;
                    quietStart = -1;
                }
                break;

            case STABLE:
                if (timestamp - impactTime > STABLE_WINDOW_MS) {
                    reset();
                    break;
                }

                // "Still" means the magnitude is close to resting gravity (1 g)
                if (Math.abs(magnitude - G) <= STILL_BAND) {
                    if (quietStart < 0) {
                        quietStart = timestamp;
                        quietSumX = 0;
                        quietSumY = 0;
                        quietSumZ = 0;
                        quietCount = 0;
                    }
                    quietSumX += x;
                    quietSumY += y;
                    quietSumZ += z;
                    quietCount++;

                    if (timestamp - quietStart >= QUIET_MS) {
                        boolean verified = orientationChanged(
                                quietSumX / quietCount,
                                quietSumY / quietCount,
                                quietSumZ / quietCount);
                        reset();
                        return verified;
                    }
                } else {
                    quietStart = -1;
                }
                break;
        }

        return false;
    }

    // Angle between the orientation before the fall and the one while lying still
    private boolean orientationChanged(double ax, double ay, double az) {
        if (beforeMean == null) {
            return true; // not enough history to compare, so do not suppress the alert
        }

        double bx = beforeMean[0];
        double by = beforeMean[1];
        double bz = beforeMean[2];

        double normBefore = Math.sqrt(bx * bx + by * by + bz * bz);
        double normAfter = Math.sqrt(ax * ax + ay * ay + az * az);
        if (normBefore == 0 || normAfter == 0) {
            return true;
        }

        double cos = (bx * ax + by * ay + bz * az) / (normBefore * normAfter);
        cos = Math.max(-1.0, Math.min(1.0, cos));
        double angle = Math.toDegrees(Math.acos(cos));

        Log.d("FallDetector", String.format(Locale.US, "Orientation change: %.1f degrees", angle));
        return angle > ORIENTATION_ANGLE_DEG;
    }

    private void addHistory(double x, double y, double z) {
        hx[historyIndex] = x;
        hy[historyIndex] = y;
        hz[historyIndex] = z;
        historyIndex = (historyIndex + 1) % HISTORY_SIZE;
        if (historyCount < HISTORY_SIZE) {
            historyCount++;
        }
    }

    private double[] meanHistory() {
        if (historyCount < MIN_HISTORY) {
            return null;
        }
        double sx = 0, sy = 0, sz = 0;
        for (int i = 0; i < historyCount; i++) {
            sx += hx[i];
            sy += hy[i];
            sz += hz[i];
        }
        return new double[]{sx / historyCount, sy / historyCount, sz / historyCount};
    }

    private void reset() {
        currentState = State.NORMAL;
        lowStart = -1;
        freeFallTime = 0;
        impactTime = 0;
        quietStart = -1;
        quietCount = 0;
        beforeMean = null;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // Not required for this implementation.
    }
}