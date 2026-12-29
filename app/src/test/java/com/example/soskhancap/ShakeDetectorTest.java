package com.example.soskhancap;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.soskhancap.data.PrefsManager;
import com.example.soskhancap.util.ShakeDetector;

import org.junit.Test;

public class ShakeDetectorTest {

    @Test
    public void triggersExactlyOnThirdValidShake() {
        ShakeDetector detector = new ShakeDetector(PrefsManager.SENSITIVITY_MEDIUM);
        assertFalse(detector.onAcceleration(25f, 0f, 0f, 1000L));
        assertFalse(detector.onAcceleration(25f, 0f, 0f, 1400L));
        assertTrue(detector.onAcceleration(25f, 0f, 0f, 1800L));
    }

    @Test
    public void ignoresBouncesCloserThanMinGapAndResetsAfterWindow() {
        ShakeDetector detector = new ShakeDetector(PrefsManager.SENSITIVITY_MEDIUM);
        assertFalse(detector.onAcceleration(25f, 0f, 0f, 1000L));
        // Quá sát (< 300ms) nên không được tính là lần lắc thứ 2
        assertFalse(detector.onAcceleration(25f, 0f, 0f, 1150L));
        assertFalse(detector.onAcceleration(25f, 0f, 0f, 1500L));
        // Nghỉ quá 2.5 giây nên bộ đếm reset về 1
        assertFalse(detector.onAcceleration(25f, 0f, 0f, 5000L));
    }

    @Test
    public void respectsCooldownAndSensitivityThresholds() {
        ShakeDetector high = new ShakeDetector(PrefsManager.SENSITIVITY_HIGH);
        assertFalse(high.onAcceleration(18f, 0f, 0f, 1000L));
        assertFalse(high.onAcceleration(18f, 0f, 0f, 1400L));
        assertTrue(high.onAcceleration(18f, 0f, 0f, 1800L));
        // Đang trong thời gian nghỉ 10 giây nên bỏ qua
        assertFalse(high.onAcceleration(30f, 0f, 0f, 3000L));

        ShakeDetector low = new ShakeDetector(PrefsManager.SENSITIVITY_LOW);
        // 18 m/s^2 (~1.83G) nhỏ hơn ngưỡng Thấp (2.7G) nên không kích hoạt
        assertFalse(low.onAcceleration(18f, 0f, 0f, 1000L));
        assertFalse(low.onAcceleration(18f, 0f, 0f, 1400L));
        assertFalse(low.onAcceleration(18f, 0f, 0f, 1800L));
    }
}
