package com.example.soskhancap.util;

import com.example.soskhancap.data.PrefsManager;

public class ShakeDetector {

    public static final int REQUIRED_SHAKES = 3;
    public static final long MIN_SHAKE_GAP_MS = 300L;
    public static final long SHAKE_WINDOW_MS = 2500L;
    public static final long COOLDOWN_MS = 10000L;

    private static final float GRAVITY_EARTH = 9.80665f;

    private float gForceThreshold;
    private int shakeCount = 0;
    private long lastShakeTimeMs = 0L;
    private long lastTriggerTimeMs = 0L;

    public ShakeDetector(int sensitivityLevel) {
        setSensitivity(sensitivityLevel);
    }

    public static float thresholdForSensitivity(int level) {
        if (level == PrefsManager.SENSITIVITY_LOW) {
            return 2.7f;
        }
        if (level == PrefsManager.SENSITIVITY_HIGH) {
            return 1.75f;
        }
        return 2.2f;
    }

    public void setSensitivity(int level) {
        this.gForceThreshold = thresholdForSensitivity(level);
    }

    public void reset() {
        shakeCount = 0;
        lastShakeTimeMs = 0L;
    }

    // Trả về true khi phát hiện đủ 3 cú lắc mạnh hợp lệ liên tiếp trong cửa sổ 2.5 giây
    public boolean onAcceleration(float x, float y, float z, long nowMs) {
        // Chặn kích hoạt lặp lại liên tiếp trong 10 giây sau lần phát SOS gần nhất
        if (lastTriggerTimeMs > 0 && (nowMs - lastTriggerTimeMs) < COOLDOWN_MS) {
            return false;
        }

        double gForce = Math.sqrt(x * x + y * y + z * z) / GRAVITY_EARTH;
        if (gForce < gForceThreshold) {
            return false;
        }

        // Bỏ qua các mẫu cảm biến dội quá sát (< 300ms) để 1 cú vung tay không bị đếm thành 2-3 lần
        if (lastShakeTimeMs > 0 && (nowMs - lastShakeTimeMs) < MIN_SHAKE_GAP_MS) {
            return false;
        }

        // Nếu khoảng nghỉ quá 2.5 giây thì đếm lại từ đầu để tránh các rung động rời rạc cộng dồn
        if (lastShakeTimeMs > 0 && (nowMs - lastShakeTimeMs) > SHAKE_WINDOW_MS) {
            shakeCount = 0;
        }

        lastShakeTimeMs = nowMs;
        shakeCount++;

        if (shakeCount >= REQUIRED_SHAKES) {
            shakeCount = 0;
            lastTriggerTimeMs = nowMs;
            return true;
        }
        return false;
    }
}
