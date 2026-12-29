package com.example.soskhancap.ui;

import android.Manifest;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.soskhancap.R;
import com.example.soskhancap.data.AuthManager;
import com.example.soskhancap.data.CloudSyncManager;
import com.example.soskhancap.data.PrefsManager;
import com.example.soskhancap.data.SosDbHelper;
import com.example.soskhancap.model.ContactItem;
import com.example.soskhancap.model.MedicalProfile;
import com.example.soskhancap.service.ShakeMonitorService;
import com.example.soskhancap.util.AlarmFlashHelper;
import com.example.soskhancap.util.InsetHelper;
import com.example.soskhancap.util.PermissionHelper;
import com.example.soskhancap.util.SosDispatcher;

import java.util.ArrayList;

public class MainActivity extends AppCompatActivity {

    private static final long COUNTDOWN_MS = 5000L;
    private static final String[] SOS_PERMISSIONS = {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.SEND_SMS,
            Manifest.permission.CALL_PHONE
    };

    private AuthManager authManager;
    private SosDbHelper dbHelper;
    private PrefsManager prefsManager;
    private CloudSyncManager cloudSyncManager;
    private SosDispatcher sosDispatcher;
    private AlarmFlashHelper alarmFlashHelper;

    private TextView tvUserEmail;
    private TextView chipGps;
    private TextView chipSim;
    private TextView chipNet;
    private TextView chipShake;
    private View viewPulseOuter;
    private View viewPulseInner;
    private FrameLayout layoutSosButtonArea;
    private LinearLayout btnSos;
    private LinearLayout layoutCountdownCard;
    private TextView tvCountdownNumber;
    private ProgressBar progressCountdown;
    private TextView tvCountdownHint;
    private Button btnCancelSos;
    private LinearLayout btnToggleSiren;
    private LinearLayout btnToggleFlash;
    private TextView tvSirenLabel;
    private TextView tvFlashLabel;
    private Button btnStopAllAlerts;
    private TextView tvLastResult;
    private LinearLayout cardEmergencySummary;
    private TextView tvStatus;
    private TextView tvMedicalBadge;
    private TextView tvSubContacts;
    private TextView tvSubMedical;
    private TextView tvSubHistory;
    private ImageButton btnLogout;

    private CountDownTimer countdownTimer;
    private AnimatorSet pulseAnimator;
    private boolean isCountingDown = false;

    private final ActivityResultLauncher<String[]> requestSosPermissions =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                String[] stillMissing = PermissionHelper.getMissingPermissions(this, SOS_PERMISSIONS);
                if (stillMissing.length == 0) {
                    startSosCountdown();
                } else {
                    new AlertDialog.Builder(this)
                            .setTitle("Chưa đủ quyền khẩn cấp")
                            .setMessage("Một số quyền (Vị trí, Gửi SMS, Gọi điện) bị từ chối nên chức năng tương ứng sẽ bị hạn chế. Bạn muốn mở Cài đặt hay tiếp tục gửi SOS với quyền hiện có?")
                            .setNegativeButton("Hủy", null)
                            .setNeutralButton("Mở Cài đặt", (d, w) -> PermissionHelper.openAppSettings(this))
                            .setPositiveButton("Vẫn gửi SOS", (d, w) -> startSosCountdown())
                            .show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        authManager = new AuthManager();
        if (!authManager.isLoggedIn()) {
            backToLogin();
            return;
        }

        setContentView(R.layout.activity_main);
        InsetHelper.applySystemBarPadding(findViewById(R.id.rootMain));

        dbHelper = new SosDbHelper(this);
        prefsManager = new PrefsManager(this);
        cloudSyncManager = new CloudSyncManager(this);
        sosDispatcher = new SosDispatcher(this);
        alarmFlashHelper = new AlarmFlashHelper(this);

        bindViews();
        bindEvents();
        tvUserEmail.setText(authManager.getCurrentEmail());
        startPulseAnimation();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDashboard();
        if (prefsManager.isBackgroundEnabled()) {
            ShakeMonitorService.start(this);
        }
    }

    @Override
    protected void onDestroy() {
        cancelCountdownInternal();
        alarmFlashHelper.stopAll();
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
        }
        super.onDestroy();
    }

    private void bindViews() {
        tvUserEmail = findViewById(R.id.tvUserEmail);
        btnLogout = findViewById(R.id.btnLogout);
        chipGps = findViewById(R.id.chipGps);
        chipSim = findViewById(R.id.chipSim);
        chipNet = findViewById(R.id.chipNet);
        chipShake = findViewById(R.id.chipShake);
        viewPulseOuter = findViewById(R.id.viewPulseOuter);
        viewPulseInner = findViewById(R.id.viewPulseInner);
        layoutSosButtonArea = findViewById(R.id.layoutSosButtonArea);
        btnSos = findViewById(R.id.btnSos);
        layoutCountdownCard = findViewById(R.id.layoutCountdownCard);
        tvCountdownNumber = findViewById(R.id.tvCountdownNumber);
        progressCountdown = findViewById(R.id.progressCountdown);
        tvCountdownHint = findViewById(R.id.tvCountdownHint);
        btnCancelSos = findViewById(R.id.btnCancelSos);
        btnToggleSiren = findViewById(R.id.btnToggleSiren);
        btnToggleFlash = findViewById(R.id.btnToggleFlash);
        tvSirenLabel = findViewById(R.id.tvSirenLabel);
        tvFlashLabel = findViewById(R.id.tvFlashLabel);
        btnStopAllAlerts = findViewById(R.id.btnStopAllAlerts);
        tvLastResult = findViewById(R.id.tvLastResult);
        cardEmergencySummary = findViewById(R.id.cardEmergencySummary);
        tvStatus = findViewById(R.id.tvStatus);
        tvMedicalBadge = findViewById(R.id.tvMedicalBadge);
        tvSubContacts = findViewById(R.id.tvSubContacts);
        tvSubMedical = findViewById(R.id.tvSubMedical);
        tvSubHistory = findViewById(R.id.tvSubHistory);
    }

    private void bindEvents() {
        btnSos.setOnClickListener(v -> handleSosButtonClick());
        btnCancelSos.setOnClickListener(v -> cancelSosByUser());
        btnLogout.setOnClickListener(v -> confirmLogout());

        chipGps.setOnClickListener(v -> openLocationSettings());
        chipShake.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SettingsActivity.class)));

        btnToggleSiren.setOnClickListener(v -> toggleSirenManual());
        btnToggleFlash.setOnClickListener(v -> toggleFlashManual());
        btnStopAllAlerts.setOnClickListener(v -> {
            alarmFlashHelper.stopAll();
            updateHardwareButtons();
            Toast.makeText(this, "Đã tắt còi báo động và đèn Flash SOS.", Toast.LENGTH_SHORT).show();
        });

        cardEmergencySummary.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, ContactsActivity.class)));
        tvMedicalBadge.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, MedicalIdActivity.class)));

        // Chỉ mở bàn phím quay số (ACTION_DIAL), tuyệt đối không tự động gọi 113/114/115
        findViewById(R.id.btnDial113).setOnClickListener(v -> openManualDialer("113"));
        findViewById(R.id.btnDial114).setOnClickListener(v -> openManualDialer("114"));
        findViewById(R.id.btnDial115).setOnClickListener(v -> openManualDialer("115"));

        findViewById(R.id.cardContacts).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, ContactsActivity.class)));
        findViewById(R.id.cardMedical).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, MedicalIdActivity.class)));
        findViewById(R.id.cardHistory).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, HistoryActivity.class)));
        findViewById(R.id.cardSettings).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SettingsActivity.class)));
    }

    private void startPulseAnimation() {
        ObjectAnimator outerX = ObjectAnimator.ofFloat(viewPulseOuter, View.SCALE_X, 0.92f, 1.07f);
        ObjectAnimator outerY = ObjectAnimator.ofFloat(viewPulseOuter, View.SCALE_Y, 0.92f, 1.07f);
        ObjectAnimator outerAlpha = ObjectAnimator.ofFloat(viewPulseOuter, View.ALPHA, 0.75f, 0.25f);
        ObjectAnimator innerX = ObjectAnimator.ofFloat(viewPulseInner, View.SCALE_X, 0.95f, 1.04f);
        ObjectAnimator innerY = ObjectAnimator.ofFloat(viewPulseInner, View.SCALE_Y, 0.95f, 1.04f);

        ObjectAnimator[] anims = {outerX, outerY, outerAlpha, innerX, innerY};
        for (ObjectAnimator a : anims) {
            a.setDuration(1350L);
            a.setRepeatCount(ValueAnimator.INFINITE);
            a.setRepeatMode(ValueAnimator.REVERSE);
        }

        pulseAnimator = new AnimatorSet();
        pulseAnimator.playTogether(outerX, outerY, outerAlpha, innerX, innerY);
        pulseAnimator.start();
    }

    private void toggleSirenManual() {
        if (alarmFlashHelper.isSirenRunning()) {
            alarmFlashHelper.stopSiren();
        } else {
            alarmFlashHelper.startSiren();
        }
        updateHardwareButtons();
    }

    private void toggleFlashManual() {
        if (alarmFlashHelper.isFlashRunning()) {
            alarmFlashHelper.stopFlash();
        } else if (!alarmFlashHelper.startSosFlash()) {
            Toast.makeText(this, "Thiết bị này không có đèn Flash camera.", Toast.LENGTH_SHORT).show();
        }
        updateHardwareButtons();
    }

    private void updateHardwareButtons() {
        boolean sirenOn = alarmFlashHelper.isSirenRunning();
        boolean flashOn = alarmFlashHelper.isFlashRunning();

        btnToggleSiren.setBackgroundResource(sirenOn ? R.drawable.bg_toggle_active : R.drawable.bg_card);
        tvSirenLabel.setText(sirenOn ? "Còi hú: ĐANG KÊU" : "Còi hú: Tắt");
        tvSirenLabel.setTextColor(ContextCompat.getColor(this, sirenOn ? R.color.sos_red : R.color.text_primary));

        btnToggleFlash.setBackgroundResource(flashOn ? R.drawable.bg_toggle_active : R.drawable.bg_card);
        tvFlashLabel.setText(flashOn ? "Flash SOS: NHÁY" : "Flash SOS: Tắt");
        tvFlashLabel.setTextColor(ContextCompat.getColor(this, flashOn ? R.color.sos_red : R.color.text_primary));

        btnStopAllAlerts.setVisibility((sirenOn || flashOn) ? View.VISIBLE : View.GONE);
    }

    private void handleSosButtonClick() {
        if (isCountingDown) {
            return;
        }
        if (dbHelper.getContactCount() == 0) {
            new AlertDialog.Builder(this)
                    .setTitle("Chưa có người thân khẩn cấp")
                    .setMessage("Hãy thêm ít nhất 1 người thân trong mục Danh bạ trước khi kích hoạt SOS.")
                    .setNegativeButton("Để sau", null)
                    .setPositiveButton("Mở Danh bạ", (d, w) ->
                            startActivity(new Intent(MainActivity.this, ContactsActivity.class)))
                    .show();
            return;
        }

        String[] missing = PermissionHelper.getMissingPermissions(this, SOS_PERMISSIONS);
        if (missing.length > 0) {
            requestSosPermissions.launch(missing);
        } else {
            startSosCountdown();
        }
    }

    private void startSosCountdown() {
        isCountingDown = true;
        layoutSosButtonArea.setVisibility(View.GONE);
        layoutCountdownCard.setVisibility(View.VISIBLE);
        progressCountdown.setMax((int) COUNTDOWN_MS);
        progressCountdown.setProgress((int) COUNTDOWN_MS);
        tvCountdownHint.setText("Sẽ gửi SMS kèm link Google Maps và gọi Người chính");
        btnCancelSos.setEnabled(true);
        vibrateShort(150);

        if (prefsManager.isFlashEnabled()) {
            alarmFlashHelper.startSosFlash();
            updateHardwareButtons();
        }

        countdownTimer = new CountDownTimer(COUNTDOWN_MS, 100L) {
            @Override
            public void onTick(long millisUntilFinished) {
                long seconds = (millisUntilFinished + 999L) / 1000L;
                tvCountdownNumber.setText(String.valueOf(seconds));
                progressCountdown.setProgress((int) millisUntilFinished);
            }

            @Override
            public void onFinish() {
                tvCountdownNumber.setText("0");
                progressCountdown.setProgress(0);
                tvCountdownHint.setText("Đang lấy tọa độ GPS và gửi tín hiệu SOS...");
                btnCancelSos.setEnabled(false);
                executeManualSos();
            }
        };
        countdownTimer.start();
    }

    private void executeManualSos() {
        vibrateShort(350);
        sosDispatcher.dispatch(false, report -> {
            isCountingDown = false;
            layoutCountdownCard.setVisibility(View.GONE);
            layoutSosButtonArea.setVisibility(View.VISIBLE);

            // Chỉ bật còi hú khi không mở cuộc gọi trực tiếp để còi không át tiếng nói chuyện với người thân
            if (prefsManager.isSirenEnabled() && !report.callStarted) {
                alarmFlashHelper.startSiren();
            }
            updateHardwareButtons();
            refreshDashboard();

            String locText = report.location.available
                    ? report.location.mapsLink
                    : report.location.note;
            tvLastResult.setText("Kết quả SOS gần nhất:\n" + report.summary + "\nVị trí: " + locText);
            tvLastResult.setVisibility(View.VISIBLE);
            Toast.makeText(MainActivity.this, report.summary, Toast.LENGTH_LONG).show();
        });
    }

    private void cancelSosByUser() {
        cancelCountdownInternal();
        alarmFlashHelper.stopAll();
        updateHardwareButtons();
        layoutCountdownCard.setVisibility(View.GONE);
        layoutSosButtonArea.setVisibility(View.VISIBLE);
        Toast.makeText(this, "Đã hủy kích hoạt SOS.", Toast.LENGTH_SHORT).show();
    }

    private void cancelCountdownInternal() {
        if (countdownTimer != null) {
            countdownTimer.cancel();
            countdownTimer = null;
        }
        isCountingDown = false;
    }

    private void refreshDashboard() {
        refreshStatusChips();
        updateHardwareButtons();

        ArrayList<ContactItem> contacts = dbHelper.getAllContacts();
        tvSubContacts.setText(contacts.size() + "/2 người");
        if (contacts.isEmpty()) {
            tvStatus.setText("Chưa có người thân · Chạm thẻ này để chọn từ danh bạ");
        } else {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < contacts.size(); i++) {
                ContactItem c = contacts.get(i);
                if (i > 0) {
                    sb.append("\n");
                }
                sb.append(c.isPrimary() ? "• Chính: " : "• Phụ: ")
                        .append(c.getName())
                        .append(" (")
                        .append(c.getPhone())
                        .append(")");
            }
            tvStatus.setText(sb.toString());
        }

        MedicalProfile med = prefsManager.getMedicalProfile();
        if (med.hasAnyInfo()) {
            String bloodLabel = MedicalProfile.BLOOD_UNKNOWN.equals(med.getBloodType())
                    ? "Đã lưu Y tế"
                    : "Nhóm máu: " + med.getBloodType();
            tvMedicalBadge.setText(bloodLabel);
            tvSubMedical.setText(bloodLabel);
        } else {
            tvMedicalBadge.setText("Y tế: Chưa điền");
            tvSubMedical.setText("Chưa cập nhật");
        }

        int historyCount = dbHelper.getAllHistory().size();
        tvSubHistory.setText(historyCount + " lần gửi");
    }

    private void refreshStatusChips() {
        boolean gpsOn = isGpsEnabled();
        styleChip(chipGps, gpsOn ? "GPS: Bật" : "GPS: Tắt", gpsOn, false);

        boolean simOk = isSimReady();
        styleChip(chipSim, simOk ? "SIM: OK" : "SIM: Lỗi", simOk, false);

        boolean netOk = cloudSyncManager.isNetworkAvailable();
        styleChip(chipNet, netOk ? "Mạng: OK" : "Offline", netOk, !netOk);

        boolean bgOn = prefsManager.isBackgroundEnabled();
        if (bgOn) {
            styleChip(chipShake, "Lắc: BẬT", true, false);
        } else {
            chipShake.setText("Lắc: Tắt");
            chipShake.setBackgroundResource(R.drawable.bg_badge_secondary);
            chipShake.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void styleChip(TextView chip, String text, boolean ok, boolean warnOnly) {
        chip.setText(text);
        if (ok) {
            chip.setBackgroundResource(R.drawable.bg_pill_ready);
            chip.setTextColor(ContextCompat.getColor(this, R.color.status_green));
        } else if (warnOnly) {
            chip.setBackgroundResource(R.drawable.bg_icon_amber);
            chip.setTextColor(ContextCompat.getColor(this, R.color.accent_amber));
        } else {
            chip.setBackgroundResource(R.drawable.bg_badge_primary);
            chip.setTextColor(ContextCompat.getColor(this, R.color.sos_red));
        }
    }

    private boolean isGpsEnabled() {
        try {
            LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            return lm != null && (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER));
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isSimReady() {
        try {
            TelephonyManager tm = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            return tm != null && tm.getSimState() == TelephonyManager.SIM_STATE_READY;
        } catch (Exception e) {
            return false;
        }
    }

    private void openLocationSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        } catch (Exception ignored) {
        }
    }

    private void openManualDialer(String hotline) {
        try {
            Intent dialIntent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + hotline));
            startActivity(dialIntent);
        } catch (Exception e) {
            Toast.makeText(this, "Không mở được ứng dụng gọi điện.", Toast.LENGTH_SHORT).show();
        }
    }

    private void vibrateShort(long durationMs) {
        try {
            Vibrator vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignored) {
        }
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Đăng xuất")
                .setMessage("Bạn có chắc muốn đăng xuất khỏi tài khoản hiện tại?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Đăng xuất", (dialog, which) -> {
                    cancelCountdownInternal();
                    alarmFlashHelper.stopAll();
                    prefsManager.setBackgroundEnabled(false);
                    ShakeMonitorService.stop(this);
                    authManager.logout();
                    backToLogin();
                })
                .show();
    }

    private void backToLogin() {
        Intent intent = new Intent(MainActivity.this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
