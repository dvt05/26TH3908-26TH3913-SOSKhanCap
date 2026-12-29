package com.example.soskhancap.model;

import java.util.ArrayList;

public class MedicalProfile {

    public static final String BLOOD_UNKNOWN = "Chưa rõ";
    public static final String[] BLOOD_TYPES = {
            BLOOD_UNKNOWN, "O+", "O-", "A+", "A-", "B+", "B-", "AB+", "AB-"
    };

    private final String fullName;
    private final String bloodType;
    private final String allergies;
    private final String conditions;
    private final String addressNote;
    private final boolean includeInSms;

    public MedicalProfile(
            String fullName,
            String bloodType,
            String allergies,
            String conditions,
            String addressNote,
            boolean includeInSms
    ) {
        this.fullName = safeTrim(fullName);
        this.bloodType = (bloodType == null || bloodType.trim().isEmpty()) ? BLOOD_UNKNOWN : bloodType.trim();
        this.allergies = safeTrim(allergies);
        this.conditions = safeTrim(conditions);
        this.addressNote = safeTrim(addressNote);
        this.includeInSms = includeInSms;
    }

    public String getFullName() {
        return fullName;
    }

    public String getBloodType() {
        return bloodType;
    }

    public String getAllergies() {
        return allergies;
    }

    public String getConditions() {
        return conditions;
    }

    public String getAddressNote() {
        return addressNote;
    }

    public boolean isIncludeInSms() {
        return includeInSms;
    }

    public boolean hasAnyInfo() {
        return !fullName.isEmpty()
                || !BLOOD_UNKNOWN.equals(bloodType)
                || !allergies.isEmpty()
                || !conditions.isEmpty()
                || !addressNote.isEmpty();
    }

    // Ghép chuỗi tóm tắt ngắn gọn để đính kèm cuối tin nhắn SMS khẩn cấp khi cần cấp cứu
    public String toSmsSummary() {
        ArrayList<String> parts = new ArrayList<>();
        if (!fullName.isEmpty()) {
            parts.add(fullName);
        }
        if (!BLOOD_UNKNOWN.equals(bloodType)) {
            parts.add("Nhóm máu " + bloodType);
        }
        if (!allergies.isEmpty()) {
            parts.add("Dị ứng: " + allergies);
        }
        if (!conditions.isEmpty()) {
            parts.add("Bệnh nền: " + conditions);
        }
        if (parts.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("Thông tin y tế: ");
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                sb.append(" | ");
            }
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    private static String safeTrim(String text) {
        return text == null ? "" : text.trim();
    }
}
