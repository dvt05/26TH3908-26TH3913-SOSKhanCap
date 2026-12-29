package com.example.soskhancap.ui;

import android.Manifest;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

import com.example.soskhancap.R;
import com.example.soskhancap.data.PrefsManager;
import com.example.soskhancap.service.ShakeMonitorService;
import com.example.soskhancap.util.InsetHelper;
import com.example.soskhancap.util.PermissionHelper;

public class SettingsActivity extends AppCompatActivity {

    private PrefsManager prefsManager;

    private EditText edtSosMessage;
    private Button btnSaveMessage;
    private Button btnResetMessage;
    private SwitchCompat switchSiren;
    private SwitchCompat switchFlash;
    private SeekBar seekSensitivity;
    private TextView tvSensitivityLabel;
    private SwitchCompat switchBackground;
    private TextView tvBackgroundState;

    private boolean suppressSwitchCallback = false;

    private final ActivityResultLauncher<String> requestNotificationPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    enableBackgroundMonitor();
                } else {
                    setSwitchQuietly(false);
                    PermissionHelper.showDeniedDialog(
                            this,
                            "Cần quyền thông báo",
                            "Chế độ lắc chạy nền dùng Foreground Service nên cần quyền Thông báo để hiển thị thông báo thường trực và nút Hủy SOS.",
                            this::tryEnableBackgroundMonitor
                    );
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        InsetHelper.applySystemBarPadding(findViewById(R.id.rootSettings));

        prefsManager = new PrefsManager(this);
        bindViews();
        loadSavedSettings();
        bindEvents();
    }

    private void bindViews() {
        edtSosMessage = findViewById(R.id.edtSosMessage);
        btnSaveMessage = findViewById(R.id.btnSaveMessage);
        btnResetMessage = findViewById(R.id.btnResetMessage);
        switchSiren = findViewById(R.id.switchSiren);
        switchFlash = findViewById(R.id.switchFlash);
        seekSensitivity = findViewById(R.id.seekSensitivity);
        tvSensitivityLabel = findViewById(R.id.tvSensitivityLabel);
        switchBackground = findViewById(R.id.switchBackground);
        tvBackgroundState = findViewById(R.id.tvBackgroundState);
    }

    private void loadSavedSettings() {
        edtSosMessage.setText(prefsManager.getSosMessage());
        switchSiren.setChecked(prefsManager.isSirenEnabled());
        switchFlash.setChecked(prefsManager.isFlashEnabled());

        int sensitivity = prefsManager.getShakeSensitivity();
        seekSensitivity.setProgress(sensitivity - 1);
        updateSensitivityLabel(sensitivity);

        boolean bgEnabled = prefsManager.isBackgroundEnabled();
        setSwitchQuietly(bgEnabled);
        updateBackgroundText(bgEnabled);
    }

    private void bindEvents() {
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        btnSaveMessage.setOnClickListener(v -> {
            String msg = edtSosMessage.getText().toString().trim();
            if (msg.isEmpty()) {
                Toast.makeText(this, "Nội dung tin nhắn không được để trống.", Toast.LENGTH_SHORT).show();
                return;
            }
            prefsManager.setSosMessage(msg);
            Toast.makeText(this, "Đã lưu nội dung tin nhắn SOS.", Toast.LENGTH_SHORT).show();
        });

        btnResetMessage.setOnClickListener(v -> {
            prefsManager.setSosMessage(PrefsManager.DEFAULT_SOS_MESSAGE);
            edtSosMessage.setText(PrefsManager.DEFAULT_SOS_MESSAGE);
            Toast.makeText(this, "Đã khôi phục nội dung mặc định.", Toast.LENGTH_SHORT).show();
        });

        switchSiren.setOnCheckedChangeListener((btn, checked) -> prefsManager.setSirenEnabled(checked));
        switchFlash.setOnCheckedChangeListener((btn, checked) -> prefsManager.setFlashEnabled(checked));

        seekSensitivity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int level = progress + 1;
                updateSensitivityLabel(level);
                if (fromUser) {
                    prefsManager.setShakeSensitivity(level);
                    ShakeMonitorService.notifySensitivityChanged(SettingsActivity.this);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        switchBackground.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSwitchCallback) {
                return;
            }
            if (isChecked) {
                tryEnableBackgroundMonitor();
            } else {
                disableBackgroundMonitor();
            }
        });
    }

    private void tryEnableBackgroundMonitor() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !PermissionHelper.hasPermission(this, Manifest.permission.POST_NOTIFICATIONS)) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
            return;
        }
        enableBackgroundMonitor();
    }

    private void enableBackgroundMonitor() {
        prefsManager.setBackgroundEnabled(true);
        ShakeMonitorService.start(this);
        setSwitchQuietly(true);
        updateBackgroundText(true);
        Toast.makeText(this, "Đã bật cảm biến lắc chạy nền.", Toast.LENGTH_SHORT).show();
    }

    private void disableBackgroundMonitor() {
        prefsManager.setBackgroundEnabled(false);
        ShakeMonitorService.stop(this);
        updateBackgroundText(false);
        Toast.makeText(this, "Đã tắt cảm biến lắc chạy nền.", Toast.LENGTH_SHORT).show();
    }

    private void setSwitchQuietly(boolean checked) {
        suppressSwitchCallback = true;
        switchBackground.setChecked(checked);
        suppressSwitchCallback = false;
    }

    private void updateBackgroundText(boolean enabled) {
        tvBackgroundState.setText(enabled
                ? "Đang chạy dịch vụ nền (lắc 3 lần để kích hoạt SOS)"
                : "Đang tắt");
    }

    private void updateSensitivityLabel(int level) {
        if (level == PrefsManager.SENSITIVITY_LOW) {
            tvSensitivityLabel.setText("Thấp (2.7G) — Cần lắc mạnh, tránh kích hoạt nhầm");
        } else if (level == PrefsManager.SENSITIVITY_HIGH) {
            tvSensitivityLabel.setText("Cao (1.75G) — Nhạy hơn, dễ kích hoạt nhanh");
        } else {
            tvSensitivityLabel.setText("Trung bình (2.2G) — Cân bằng (khuyên dùng)");
        }
    }
}
