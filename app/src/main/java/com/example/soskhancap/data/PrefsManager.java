package com.example.soskhancap.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.soskhancap.model.MedicalProfile;

public class PrefsManager {

    public static final int SENSITIVITY_LOW = 1;
    public static final int SENSITIVITY_MEDIUM = 2;
    public static final int SENSITIVITY_HIGH = 3;

    public static final String DEFAULT_SOS_MESSAGE =
            "KHẨN CẤP! Tôi đang gặp nguy hiểm, hãy liên hệ hoặc đến hỗ trợ tôi ngay.";

    private static final String PREF_NAME = "sos_prefs";
    private static final String KEY_SOS_MESSAGE = "sos_message";
    private static final String KEY_SHAKE_SENSITIVITY = "shake_sensitivity";
    private static final String KEY_BACKGROUND_ENABLED = "background_enabled";
    private static final String KEY_SIREN_ENABLED = "siren_enabled";
    private static final String KEY_FLASH_ENABLED = "flash_enabled";

    private static final String KEY_MED_NAME = "med_full_name";
    private static final String KEY_MED_BLOOD = "med_blood_type";
    private static final String KEY_MED_ALLERGIES = "med_allergies";
    private static final String KEY_MED_CONDITIONS = "med_conditions";
    private static final String KEY_MED_ADDRESS = "med_address_note";
    private static final String KEY_MED_INCLUDE_SMS = "med_include_sms";

    private final SharedPreferences prefs;

    public PrefsManager(Context context) {
        // Dùng ApplicationContext để an toàn khi gọi từ cả Activity lẫn Foreground Service
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public String getSosMessage() {
        String saved = prefs.getString(KEY_SOS_MESSAGE, DEFAULT_SOS_MESSAGE);
        if (saved == null || saved.trim().isEmpty()) {
            return DEFAULT_SOS_MESSAGE;
        }
        return saved.trim();
    }

    public void setSosMessage(String message) {
        String clean = (message == null || message.trim().isEmpty())
                ? DEFAULT_SOS_MESSAGE
                : message.trim();
        prefs.edit().putString(KEY_SOS_MESSAGE, clean).apply();
    }

    public int getShakeSensitivity() {
        int level = prefs.getInt(KEY_SHAKE_SENSITIVITY, SENSITIVITY_MEDIUM);
        if (level < SENSITIVITY_LOW || level > SENSITIVITY_HIGH) {
            return SENSITIVITY_MEDIUM;
        }
        return level;
    }

    public void setShakeSensitivity(int level) {
        int clamped = Math.max(SENSITIVITY_LOW, Math.min(SENSITIVITY_HIGH, level));
        prefs.edit().putInt(KEY_SHAKE_SENSITIVITY, clamped).apply();
    }

    public boolean isBackgroundEnabled() {
        return prefs.getBoolean(KEY_BACKGROUND_ENABLED, false);
    }

    public void setBackgroundEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_BACKGROUND_ENABLED, enabled).apply();
    }

    public boolean isSirenEnabled() {
        return prefs.getBoolean(KEY_SIREN_ENABLED, true);
    }

    public void setSirenEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SIREN_ENABLED, enabled).apply();
    }

    public boolean isFlashEnabled() {
        return prefs.getBoolean(KEY_FLASH_ENABLED, true);
    }

    public void setFlashEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_FLASH_ENABLED, enabled).apply();
    }

    public MedicalProfile getMedicalProfile() {
        return new MedicalProfile(
                prefs.getString(KEY_MED_NAME, ""),
                prefs.getString(KEY_MED_BLOOD, MedicalProfile.BLOOD_UNKNOWN),
                prefs.getString(KEY_MED_ALLERGIES, ""),
                prefs.getString(KEY_MED_CONDITIONS, ""),
                prefs.getString(KEY_MED_ADDRESS, ""),
                prefs.getBoolean(KEY_MED_INCLUDE_SMS, true)
        );
    }

    public void saveMedicalProfile(MedicalProfile profile) {
        prefs.edit()
                .putString(KEY_MED_NAME, profile.getFullName())
                .putString(KEY_MED_BLOOD, profile.getBloodType())
                .putString(KEY_MED_ALLERGIES, profile.getAllergies())
                .putString(KEY_MED_CONDITIONS, profile.getConditions())
                .putString(KEY_MED_ADDRESS, profile.getAddressNote())
                .putBoolean(KEY_MED_INCLUDE_SMS, profile.isIncludeInSms())
                .apply();
    }
}
