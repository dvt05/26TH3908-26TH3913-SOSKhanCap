package com.example.soskhancap.ui;

import android.Manifest;
import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.soskhancap.R;
import com.example.soskhancap.data.AuthManager;
import com.example.soskhancap.data.SosDbHelper;
import com.example.soskhancap.model.ContactItem;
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
    private SosDispatcher sosDispatcher;

    private TextView tvUserEmail;
    private TextView tvStatus;
    private TextView tvCountdownNumber;
    private TextView tvCountdownHint;
    private TextView tvLastResult;
    private ImageButton btnLogout;
    private FrameLayout layoutSosButtonArea;
    private LinearLayout btnSos;
    private LinearLayout layoutCountdownCard;
    private Button btnCancelSos;
    private LinearLayout cardContacts;
    private LinearLayout cardHistory;
    private LinearLayout cardSettings;

    private CountDownTimer countdownTimer;
    private boolean isCountingDown = false;

    private final ActivityResultLauncher<String[]> requestSosPermissions =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                String[] stillMissing = PermissionHelper.getMissingPermissions(this, SOS_PERMISSIONS);
                if (stillMissing.length == 0) {
                    startSosCountdown();
                } else {
                    // Dù thiếu một vài quyền vẫn cho phép tiếp tục chế độ an toàn hoặc mở Cài đặt, tuyệt đối không crash
                    new AlertDialog.Builder(this)
                            .setTitle("Chưa đủ quyền khẩn cấp")
                            .setMessage("Một số quyền (Vị trí, Gửi SMS, Gọi điện) bị từ chối nên chức năng tương ứng sẽ bị hạn chế. Bạn muốn cấp lại quyền hay tiếp tục gửi SOS với quyền hiện có?")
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
        // Bảo vệ màn hình chính: nếu phiên đăng nhập không còn thì quay về LoginActivity
        if (!authManager.isLoggedIn()) {
            backToLogin();
            return;
        }

        setContentView(R.layout.activity_main);
        InsetHelper.applySystemBarPadding(findViewById(R.id.rootMain));

        dbHelper = new SosDbHelper(this);
        sosDispatcher = new SosDispatcher(this);

        bindViews();
        bindEvents();
        tvUserEmail.setText(authManager.getCurrentEmail());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshContactStatus();
    }

    @Override
    protected void onDestroy() {
        cancelCountdownInternal();
        super.onDestroy();
    }

    private void bindViews() {
        tvUserEmail = findViewById(R.id.tvUserEmail);
        tvStatus = findViewById(R.id.tvStatus);
        tvCountdownNumber = findViewById(R.id.tvCountdownNumber);
        tvCountdownHint = findViewById(R.id.tvCountdownHint);
        tvLastResult = findViewById(R.id.tvLastResult);
        btnLogout = findViewById(R.id.btnLogout);
        layoutSosButtonArea = findViewById(R.id.layoutSosButtonArea);
        btnSos = findViewById(R.id.btnSos);
        layoutCountdownCard = findViewById(R.id.layoutCountdownCard);
        btnCancelSos = findViewById(R.id.btnCancelSos);
        cardContacts = findViewById(R.id.cardContacts);
        cardHistory = findViewById(R.id.cardHistory);
        cardSettings = findViewById(R.id.cardSettings);
    }

    private void bindEvents() {
        btnSos.setOnClickListener(v -> handleSosButtonClick());
        btnCancelSos.setOnClickListener(v -> cancelSosByUser());

        cardContacts.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, ContactsActivity.class)));

        cardHistory.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, HistoryActivity.class)));

        cardSettings.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SettingsActivity.class)));

        btnLogout.setOnClickListener(v -> confirmLogout());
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
        tvCountdownHint.setText("Sẽ gửi SMS kèm link Google Maps và gọi Người chính");
        btnCancelSos.setEnabled(true);
        vibrateShort(150);

        // Đếm ngược 5 giây để người dùng kịp hủy nếu lỡ tay bấm nhầm
        countdownTimer = new CountDownTimer(COUNTDOWN_MS, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                long seconds = (millisUntilFinished + 999L) / 1000L;
                tvCountdownNumber.setText(String.valueOf(seconds));
            }

            @Override
            public void onFinish() {
                tvCountdownNumber.setText("0");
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

    private void vibrateShort(long durationMs) {
        try {
            Vibrator vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignored) {
        }
    }

    private void refreshContactStatus() {
        ArrayList<ContactItem> contacts = dbHelper.getAllContacts();
        if (contacts.isEmpty()) {
            tvStatus.setText("Chưa chọn người thân · Bấm Danh bạ để thêm");
        } else {
            ContactItem primary = contacts.get(0);
            tvStatus.setText("Sẵn sàng · " + contacts.size() + "/2 người thân (Chính: " + primary.getName() + ")");
        }
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Đăng xuất")
                .setMessage("Bạn có chắc muốn đăng xuất khỏi tài khoản hiện tại?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Đăng xuất", (dialog, which) -> {
                    cancelCountdownInternal();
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
