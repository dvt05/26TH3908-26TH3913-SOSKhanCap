package com.example.soskhancap.util;

import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;

public class AlarmFlashHelper {

    // Chuỗi thời gian chớp tắt mã Morse SOS quốc tế: 3 ngắn (...), 3 dài (---), 3 ngắn (...)
    // Các phần tử chẵn (0,2,4...) là thời gian BẬT đèn, phần tử lẻ là thời gian TẮT đèn (ms)
    private static final long[] SOS_MORSE_PATTERN_MS = {
            180, 150, 180, 150, 180, 320,
            500, 150, 500, 150, 500, 320,
            180, 150, 180, 150, 180, 750
    };

    private final CameraManager cameraManager;
    private final String flashCameraId;
    private final Handler handler;

    private ToneGenerator toneGenerator;
    private boolean sirenRunning = false;
    private boolean flashRunning = false;
    private int morseStepIndex = 0;

    private final Runnable sirenLoop = new Runnable() {
        @Override
        public void run() {
            if (!sirenRunning || toneGenerator == null) {
                return;
            }
            try {
                // Phát âm báo động theo kênh STREAM_ALARM để vẫn vang ngay cả khi điện thoại tắt chuông
                toneGenerator.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 420);
            } catch (Exception ignored) {
            }
            handler.postDelayed(this, 620L);
        }
    };

    private final Runnable flashLoop = new Runnable() {
        @Override
        public void run() {
            if (!flashRunning || flashCameraId == null) {
                return;
            }
            boolean turnOn = (morseStepIndex % 2 == 0);
            setTorchSafely(turnOn);
            long delay = SOS_MORSE_PATTERN_MS[morseStepIndex];
            morseStepIndex = (morseStepIndex + 1) % SOS_MORSE_PATTERN_MS.length;
            handler.postDelayed(this, delay);
        }
    };

    public AlarmFlashHelper(Context context) {
        Context appContext = context.getApplicationContext();
        this.cameraManager = (CameraManager) appContext.getSystemService(Context.CAMERA_SERVICE);
        this.flashCameraId = findFlashCameraId();
        this.handler = new Handler(Looper.getMainLooper());
    }

    public static long[] getSosMorsePatternMs() {
        return SOS_MORSE_PATTERN_MS.clone();
    }

    public boolean hasFlashHardware() {
        return flashCameraId != null;
    }

    public boolean isSirenRunning() {
        return sirenRunning;
    }

    public boolean isFlashRunning() {
        return flashRunning;
    }

    public boolean isAnyRunning() {
        return sirenRunning || flashRunning;
    }

    public void startSiren() {
        if (sirenRunning) {
            return;
        }
        try {
            toneGenerator = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
            sirenRunning = true;
            handler.removeCallbacks(sirenLoop);
            handler.post(sirenLoop);
        } catch (Exception e) {
            sirenRunning = false;
        }
    }

    public void stopSiren() {
        sirenRunning = false;
        handler.removeCallbacks(sirenLoop);
        if (toneGenerator != null) {
            try {
                toneGenerator.stopTone();
                toneGenerator.release();
            } catch (Exception ignored) {
            }
            toneGenerator = null;
        }
    }

    public boolean startSosFlash() {
        if (flashCameraId == null) {
            return false;
        }
        if (flashRunning) {
            return true;
        }
        flashRunning = true;
        morseStepIndex = 0;
        handler.removeCallbacks(flashLoop);
        handler.post(flashLoop);
        return true;
    }

    public void stopFlash() {
        flashRunning = false;
        handler.removeCallbacks(flashLoop);
        setTorchSafely(false);
    }

    public void stopAll() {
        stopSiren();
        stopFlash();
    }

    private String findFlashCameraId() {
        if (cameraManager == null) {
            return null;
        }
        try {
            for (String id : cameraManager.getCameraIdList()) {
                CameraCharacteristics chars = cameraManager.getCameraCharacteristics(id);
                Boolean hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer lensFacing = chars.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(hasFlash)
                        && (lensFacing == null || lensFacing == CameraCharacteristics.LENS_FACING_BACK)) {
                    return id;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void setTorchSafely(boolean enabled) {
        if (cameraManager == null || flashCameraId == null) {
            return;
        }
        try {
            cameraManager.setTorchMode(flashCameraId, enabled);
        } catch (Exception ignored) {
        }
    }
}
