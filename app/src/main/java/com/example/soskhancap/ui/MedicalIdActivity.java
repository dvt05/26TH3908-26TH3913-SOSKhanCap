package com.example.soskhancap.ui;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

import com.example.soskhancap.R;
import com.example.soskhancap.data.PrefsManager;
import com.example.soskhancap.model.MedicalProfile;
import com.example.soskhancap.util.InsetHelper;

public class MedicalIdActivity extends AppCompatActivity {

    private PrefsManager prefsManager;

    private TextView tvPreviewName;
    private TextView tvPreviewBlood;
    private TextView tvPreviewDetails;
    private EditText edtMedicalName;
    private Spinner spBloodType;
    private EditText edtAllergies;
    private EditText edtConditions;
    private EditText edtAddressNote;
    private SwitchCompat switchIncludeMedical;
    private Button btnSaveMedical;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_medical_id);
        InsetHelper.applySystemBarPadding(findViewById(R.id.rootMedical));

        prefsManager = new PrefsManager(this);
        bindViews();
        setupSpinner();
        loadProfile();
        bindEvents();
    }

    private void bindViews() {
        tvPreviewName = findViewById(R.id.tvPreviewName);
        tvPreviewBlood = findViewById(R.id.tvPreviewBlood);
        tvPreviewDetails = findViewById(R.id.tvPreviewDetails);
        edtMedicalName = findViewById(R.id.edtMedicalName);
        spBloodType = findViewById(R.id.spBloodType);
        edtAllergies = findViewById(R.id.edtAllergies);
        edtConditions = findViewById(R.id.edtConditions);
        edtAddressNote = findViewById(R.id.edtAddressNote);
        switchIncludeMedical = findViewById(R.id.switchIncludeMedical);
        btnSaveMedical = findViewById(R.id.btnSaveMedical);
    }

    private void setupSpinner() {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                MedicalProfile.BLOOD_TYPES
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spBloodType.setAdapter(adapter);
    }

    private void loadProfile() {
        MedicalProfile profile = prefsManager.getMedicalProfile();
        edtMedicalName.setText(profile.getFullName());
        edtAllergies.setText(profile.getAllergies());
        edtConditions.setText(profile.getConditions());
        edtAddressNote.setText(profile.getAddressNote());
        switchIncludeMedical.setChecked(profile.isIncludeInSms());

        for (int i = 0; i < MedicalProfile.BLOOD_TYPES.length; i++) {
            if (MedicalProfile.BLOOD_TYPES[i].equals(profile.getBloodType())) {
                spBloodType.setSelection(i);
                break;
            }
        }
        renderPreviewCard(profile);
    }

    private void bindEvents() {
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        btnSaveMedical.setOnClickListener(v -> saveProfile());
    }

    private void saveProfile() {
        String selectedBlood = spBloodType.getSelectedItem() != null
                ? spBloodType.getSelectedItem().toString()
                : MedicalProfile.BLOOD_UNKNOWN;

        MedicalProfile profile = new MedicalProfile(
                edtMedicalName.getText().toString(),
                selectedBlood,
                edtAllergies.getText().toString(),
                edtConditions.getText().toString(),
                edtAddressNote.getText().toString(),
                switchIncludeMedical.isChecked()
        );
        prefsManager.saveMedicalProfile(profile);
        renderPreviewCard(profile);
        Toast.makeText(this, "Đã lưu Thẻ Y tế Khẩn cấp.", Toast.LENGTH_SHORT).show();
    }

    private void renderPreviewCard(MedicalProfile profile) {
        tvPreviewName.setText(profile.getFullName().isEmpty() ? "Chưa cập nhật họ tên" : profile.getFullName());
        tvPreviewBlood.setText("Nhóm máu: " + profile.getBloodType());

        if (!profile.hasAnyInfo()) {
            tvPreviewDetails.setText("Nhập nhóm máu, dị ứng hoặc bệnh nền bên dưới để nhân viên y tế và người thân nắm nhanh khi khẩn cấp.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("• Dị ứng: ").append(profile.getAllergies().isEmpty() ? "Không ghi nhận" : profile.getAllergies());
        sb.append("\n• Bệnh nền: ").append(profile.getConditions().isEmpty() ? "Không ghi nhận" : profile.getConditions());
        if (!profile.getAddressNote().isEmpty()) {
            sb.append("\n• Địa chỉ / Ghi chú: ").append(profile.getAddressNote());
        }
        sb.append("\n• Đính kèm SMS SOS: ").append(profile.isIncludeInSms() ? "Đang bật" : "Đang tắt");
        tvPreviewDetails.setText(sb.toString());
    }
}
