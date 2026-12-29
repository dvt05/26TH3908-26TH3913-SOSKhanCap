package com.example.soskhancap.service;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.example.soskhancap.R;
import com.example.soskhancap.data.PrefsManager;
import com.example.soskhancap.ui.MainActivity;
import com.example.soskhancap.util.AlarmFlashHelper;
import com.example.soskhancap.util.PermissionHelper;
import com.example.soskhancap.util.ShakeDetector;
import com.example.soskhancap.util.SosDispatcher;

public class ShakeMonitorService extends Service implements SensorEventListener {

    public static final String ACTION_START = "com.example.soskhancap.action.START_MONITOR";
    public static final String ACTION_STOP = "com.example.soskhancap.action.STOP_MONITOR";
    public static final String ACTION_UPDATE_SENSITIVITY = "com.example.soskhancap.action.UPDATE_SENSITIVITY";
    public static final String ACTION_CANCEL_SOS = "com.example.soskhancap.action.CANCEL_SHAKE_SOS";
    public static final String ACTION_STOP_ALARM = "com.example.soskhancap.action.STOP_SHAKE_ALARM";

    private static final String CHANNEL_MONITOR = "sos_monitor_channel";
    private static final String CHANNEL_COUNTDOWN = "sos_countdown_channel";
    private static final int NOTIF_ID_MONITOR = 1001;
    private static final int NOTIF_ID_COUNTDOWN = 1002;
    private static final int NOTIF_ID_RESULT = 1003;
    private static final long SHAKE_COUNTDOWN_MS = 5000L;

    private PrefsManager prefsManager;
    private SosDispatcher sosDispatcher;
    private ShakeDetector shakeDetector;
    private AlarmFlashHelper alarmFlashHelper;
    private SensorManager sensorManager;
    private Sensor accelerometer;
    private PowerManager.WakeLock wakeLock;
    private NotificationManager notificationManager;
    private Handler mainHandler;

    private CountDownTimer countdownTimer;
    private boolean isCountingDown = false;
    private boolean sensorRegistered = false;

    public static void start(Context context) {
        Intent intent = new Intent(context, ShakeMonitorService.class);
        intent.setAction(ACTION_START);
        ContextCompat.startForegroundService(context, intent);
    }

    public static void stop(Context context) {
        Intent intent = new Intent(context, ShakeMonitorService.class);
        intent.setAction(ACTION_STOP);
        context.stopService(intent);
    }

    public static void notifySensitivityChanged(Context context) {
        PrefsManager prefs = new PrefsManager(context);
        if (!prefs.isBackgroundEnabled()) {
            return;
        }
        Intent intent = new Intent(context, ShakeMonitorService.class);
        intent.setAction(ACTION_UPDATE_SENSITIVITY);
        ContextCompat.startForegroundService(context, intent);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        prefsManager = new PrefsManager(this);
        sosDispatcher = new SosDispatcher(this);
        shakeDetector = new ShakeDetector(prefsManager.getShakeSensitivity());
        alarmFlashHelper = new AlarmFlashHelper(this);
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        mainHandler = new Handler(Looper.getMainLooper());

        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
        createChannels();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = (intent != null && intent.getAction() != null)
                ? intent.getAction()
                : ACTION_START;

        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_CANCEL_SOS.equals(action)) {
            cancelShakeCountdown();
            return START_STICKY;
        }

        if (ACTION_STOP_ALARM.equals(action)) {
            alarmFlashHelper.stopAll();
            if (notificationManager != null) {
                notificationManager.cancel(NOTIF_ID_RESULT);
            }
            return START_STICKY;
        }

        if (!startForegroundCompat()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_UPDATE_SENSITIVITY.equals(action)) {
            shakeDetector.setSensitivity(prefsManager.getShakeSensitivity());
            return START_STICKY;
        }

        acquireWakeLock();
        registerShakeSensor();
        return START_STICKY;
    }

    private boolean startForegroundCompat() {
        Notification notification = buildMonitorNotification();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                boolean hasLocation = PermissionHelper.hasPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                        || PermissionHelper.hasPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION);
                int fgsType = hasLocation
                        ? (ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE | ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
                        : ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
                startForeground(NOTIF_ID_MONITOR, notification, fgsType);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                boolean hasLocation = PermissionHelper.hasPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                        || PermissionHelper.hasPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION);
                if (hasLocation) {
                    startForeground(NOTIF_ID_MONITOR, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
                } else {
                    startForeground(NOTIF_ID_MONITOR, notification);
                }
            } else {
                startForeground(NOTIF_ID_MONITOR, notification);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void acquireWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            return;
        }
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SOSKhanCap:ShakeWakeLock");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire();
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
    }

    private void registerShakeSensor() {
        if (sensorRegistered || sensorManager == null || accelerometer == null) {
            return;
        }
        sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
        sensorRegistered = true;
    }

    private void unregisterShakeSensor() {
        if (sensorRegistered && sensorManager != null) {
            sensorManager.unregisterListener(this);
            sensorRegistered = false;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER || isCountingDown) {
            return;
        }
        boolean triggered = shakeDetector.onAcceleration(
                event.values[0],
                event.values[1],
                event.values[2],
                SystemClock.elapsedRealtime()
        );
        if (triggered) {
            mainHandler.post(this::startShakeCountdown);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private void startShakeCountdown() {
        if (isCountingDown) {
            return;
        }
        isCountingDown = true;
        vibrate(250);
        if (prefsManager.isFlashEnabled()) {
            alarmFlashHelper.startSosFlash();
        }

        countdownTimer = new CountDownTimer(SHAKE_COUNTDOWN_MS, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                long sec = (millisUntilFinished + 999L) / 1000L;
                showCountdownNotification(sec);
            }

            @Override
            public void onFinish() {
                cancelCountdownNotification();
                vibrate(400);
                if (prefsManager.isSirenEnabled()) {
                    alarmFlashHelper.startSiren();
                }
                sosDispatcher.dispatch(true, report -> {
                    isCountingDown = false;
                    showResultNotification(report.summary);
                });
            }
        };
        countdownTimer.start();
    }

    private void cancelShakeCountdown() {
        if (countdownTimer != null) {
            countdownTimer.cancel();
            countdownTimer = null;
        }
        isCountingDown = false;
        shakeDetector.reset();
        alarmFlashHelper.stopAll();
        cancelCountdownNotification();
        vibrate(100);
    }

    private Notification buildMonitorNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent openPending = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_MONITOR)
                .setSmallIcon(R.drawable.ic_sos_shield)
                .setContentTitle("SOS Khẩn Cấp đang bảo vệ nền")
                .setContentText("Lắc mạnh 3 lần để kích hoạt SOS (hoạt động cả khi tắt màn hình)")
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(openPending)
                .build();
    }

    private void showCountdownNotification(long secondsLeft) {
        if (notificationManager == null) {
            return;
        }
        Intent cancelIntent = new Intent(this, ShakeMonitorService.class);
        cancelIntent.setAction(ACTION_CANCEL_SOS);
        PendingIntent cancelPending = PendingIntent.getService(
                this,
                NOTIF_ID_COUNTDOWN,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification notif = new NotificationCompat.Builder(this, CHANNEL_COUNTDOWN)
                .setSmallIcon(R.drawable.ic_sos_shield)
                .setContentTitle("Phát hiện lắc 3 lần — Gửi SOS sau " + secondsLeft + " giây")
                .setContentText("Bấm HỦY SOS ngay nếu bạn lỡ tay làm rung máy.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOngoing(true)
                .addAction(R.drawable.ic_sos_shield, "HỦY SOS", cancelPending)
                .build();

        try {
            notificationManager.notify(NOTIF_ID_COUNTDOWN, notif);
        } catch (SecurityException ignored) {
        }
    }

    private void showResultNotification(String summary) {
        if (notificationManager == null) {
            return;
        }
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_COUNTDOWN)
                .setSmallIcon(R.drawable.ic_sos_shield)
                .setContentTitle("Đã kích hoạt SOS từ cảm biến lắc")
                .setContentText(summary)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(summary))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true);

        if (alarmFlashHelper.isAnyRunning()) {
            Intent stopAlarmIntent = new Intent(this, ShakeMonitorService.class);
            stopAlarmIntent.setAction(ACTION_STOP_ALARM);
            PendingIntent stopPending = PendingIntent.getService(
                    this,
                    NOTIF_ID_RESULT,
                    stopAlarmIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            builder.addAction(R.drawable.ic_siren, "Tắt còi & đèn", stopPending);
        }

        try {
            notificationManager.notify(NOTIF_ID_RESULT, builder.build());
        } catch (SecurityException ignored) {
        }
    }

    private void cancelCountdownNotification() {
        if (notificationManager != null) {
            notificationManager.cancel(NOTIF_ID_COUNTDOWN);
        }
    }

    private void createChannels() {
        if (notificationManager == null) {
            return;
        }
        NotificationChannel monitorChannel = new NotificationChannel(
                CHANNEL_MONITOR,
                "Bảo vệ nền (Cảm biến lắc)",
                NotificationManager.IMPORTANCE_LOW
        );
        monitorChannel.setDescription("Thông báo thường trực để cảm biến lắc SOS hoạt động khi tắt màn hình");
        notificationManager.createNotificationChannel(monitorChannel);

        NotificationChannel alertChannel = new NotificationChannel(
                CHANNEL_COUNTDOWN,
                "Đếm ngược & kết quả SOS",
                NotificationManager.IMPORTANCE_HIGH
        );
        alertChannel.setDescription("Hiển thị đếm ngược 5 giây và nút Hủy SOS khi phát hiện lắc máy");
        notificationManager.createNotificationChannel(alertChannel);
    }

    private void vibrate(long ms) {
        try {
            Vibrator vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onDestroy() {
        cancelShakeCountdown();
        alarmFlashHelper.stopAll();
        unregisterShakeSensor();
        releaseWakeLock();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
