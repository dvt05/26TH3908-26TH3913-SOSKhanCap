package com.example.soskhancap.util;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.telephony.SmsManager;
import android.telephony.TelephonyManager;

import androidx.core.app.NotificationCompat;

import com.example.soskhancap.R;
import com.example.soskhancap.data.CloudSyncManager;
import com.example.soskhancap.data.PrefsManager;
import com.example.soskhancap.data.SosDbHelper;
import com.example.soskhancap.model.ContactItem;
import com.example.soskhancap.model.MedicalProfile;
import com.example.soskhancap.model.SosHistoryItem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class SosDispatcher {

    public static class DispatchReport {
        public final int smsSentCount;
        public final int totalContacts;
        public final boolean callStarted;
        public final boolean callNotificationShown;
        public final String summary;
        public final LocationHelper.LocationResult location;

        public DispatchReport(
                int smsSentCount,
                int totalContacts,
                boolean callStarted,
                boolean callNotificationShown,
                String summary,
                LocationHelper.LocationResult location
        ) {
            this.smsSentCount = smsSentCount;
            this.totalContacts = totalContacts;
            this.callStarted = callStarted;
            this.callNotificationShown = callNotificationShown;
            this.summary = summary;
            this.location = location;
        }
    }

    public interface DispatchCallback {
        void onComplete(DispatchReport report);
    }

    private static final String CHANNEL_SOS_ALERT = "sos_alert_channel";
    private static final int CALL_NOTIFICATION_ID = 2002;

    private final Context context;
    private final SosDbHelper dbHelper;
    private final PrefsManager prefsManager;
    private final LocationHelper locationHelper;
    private final CloudSyncManager cloudSyncManager;

    public SosDispatcher(Context context) {
        this.context = context.getApplicationContext();
        this.dbHelper = new SosDbHelper(this.context);
        this.prefsManager = new PrefsManager(this.context);
        this.locationHelper = new LocationHelper(this.context);
        this.cloudSyncManager = new CloudSyncManager(this.context);
    }

    // Chặn tuyệt đối các số khẩn cấp quốc gia để ứng dụng không tự động gọi 113/114/115
    public static boolean isBlockedEmergencyHotline(String rawPhone) {
        String normalized = SosDbHelper.normalizePhone(rawPhone);
        return "113".equals(normalized)
                || "114".equals(normalized)
                || "115".equals(normalized)
                || "112".equals(normalized)
                || "911".equals(normalized);
    }

    public static String buildSosSmsText(String customMessage, String mapsLink) {
        return buildSosSmsText(customMessage, mapsLink, "");
    }

    public static String buildSosSmsText(String customMessage, String mapsLink, String medicalSummary) {
        String base = (customMessage == null || customMessage.trim().isEmpty())
                ? PrefsManager.DEFAULT_SOS_MESSAGE
                : customMessage.trim();
        StringBuilder sb = new StringBuilder(base);
        if (mapsLink != null && !mapsLink.trim().isEmpty()) {
            sb.append("\nVị trí của tôi: ").append(mapsLink.trim());
        } else {
            sb.append("\n(Chưa lấy được tọa độ GPS)");
        }
        if (medicalSummary != null && !medicalSummary.trim().isEmpty()) {
            sb.append("\n").append(medicalSummary.trim());
        }
        return sb.toString();
    }

    public void dispatch(boolean fromBackground, DispatchCallback callback) {
        ArrayList<ContactItem> contacts = dbHelper.getAllContacts();
        if (contacts.isEmpty()) {
            LocationHelper.LocationResult emptyLoc =
                    new LocationHelper.LocationResult(false, 0, 0, "", "Chưa có người thân");
            callback.onComplete(new DispatchReport(
                    0, 0, false, false,
                    "Chưa có người thân khẩn cấp để gửi SOS.",
                    emptyLoc
            ));
            return;
        }

        locationHelper.fetchCurrentLocation(locationResult -> {
            MedicalProfile medical = prefsManager.getMedicalProfile();
            String medicalSummary = medical.isIncludeInSms() ? medical.toSmsSummary() : "";
            String smsBody = buildSosSmsText(prefsManager.getSosMessage(), locationResult.mapsLink, medicalSummary);

            boolean airplaneOn = isAirplaneModeOn();
            boolean simReady = isSimReady();
            boolean canSendSms = PermissionHelper.hasPermission(context, Manifest.permission.SEND_SMS);

            int smsSent = 0;
            String smsNote;
            if (airplaneOn) {
                smsNote = "SMS lỗi: máy đang bật chế độ máy bay";
            } else if (!simReady) {
                smsNote = "SMS lỗi: không phát hiện SIM sẵn sàng";
            } else if (!canSendSms) {
                smsNote = "SMS lỗi: chưa cấp quyền gửi SMS";
            } else {
                for (ContactItem contact : contacts) {
                    if (isBlockedEmergencyHotline(contact.getPhone())) {
                        continue;
                    }
                    if (sendMultipartSms(contact.getPhone(), smsBody)) {
                        smsSent++;
                    }
                }
                smsNote = "Đã gửi SMS " + smsSent + "/" + contacts.size() + " người";
            }

            ContactItem primary = findPrimary(contacts);
            boolean callStarted = false;
            boolean callNotifShown = false;
            String callNote;

            if (primary == null || isBlockedEmergencyHotline(primary.getPhone())) {
                callNote = "không có số Người chính hợp lệ";
            } else if (airplaneOn || !simReady) {
                callNote = "không thể gọi (không có SIM/mạng di động)";
            } else if (fromBackground) {
                showTapToCallNotification(primary);
                callNotifShown = true;
                callNote = "đã hiện thông báo bấm gọi " + primary.getName();
            } else if (PermissionHelper.hasPermission(context, Manifest.permission.CALL_PHONE)) {
                callStarted = placeDirectCall(primary.getPhone());
                if (callStarted) {
                    callNote = "đang gọi " + primary.getName();
                } else {
                    showTapToCallNotification(primary);
                    callNotifShown = true;
                    callNote = "đã hiện thông báo bấm gọi " + primary.getName();
                }
            } else {
                openDialerFallback(primary.getPhone());
                callNote = "chưa có quyền tự gọi, đã mở bàn phím quay số";
            }

            String summary = smsNote + " · " + callNote;
            saveHistoryAndSync(fromBackground, locationResult, summary);

            callback.onComplete(new DispatchReport(
                    smsSent,
                    contacts.size(),
                    callStarted,
                    callNotifShown,
                    summary,
                    locationResult
            ));
        });
    }

    private void saveHistoryAndSync(
            boolean fromBackground,
            LocationHelper.LocationResult location,
            String summary
    ) {
        long nowMs = System.currentTimeMillis();
        String createdAt = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
                .format(new Date(nowMs));
        String source = fromBackground ? "Lắc máy" : "Thủ công";

        SosHistoryItem draft = new SosHistoryItem(
                0,
                nowMs,
                createdAt,
                location.latitude,
                location.longitude,
                location.mapsLink,
                summary,
                source,
                false
        );

        long rowId = dbHelper.insertHistory(draft);
        if (rowId > 0) {
            SosHistoryItem saved = new SosHistoryItem(
                    (int) rowId,
                    nowMs,
                    createdAt,
                    location.latitude,
                    location.longitude,
                    location.mapsLink,
                    summary,
                    source,
                    false
            );
            cloudSyncManager.uploadSingleAsync(saved);
        }
    }

    private ContactItem findPrimary(ArrayList<ContactItem> contacts) {
        for (ContactItem c : contacts) {
            if (c.isPrimary()) {
                return c;
            }
        }
        return contacts.isEmpty() ? null : contacts.get(0);
    }

    private boolean isAirplaneModeOn() {
        return Settings.Global.getInt(context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
    }

    private boolean isSimReady() {
        try {
            TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            return tm != null && tm.getSimState() == TelephonyManager.SIM_STATE_READY;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean sendMultipartSms(String phone, String body) {
        try {
            SmsManager smsManager = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    ? context.getSystemService(SmsManager.class)
                    : SmsManager.getDefault();
            if (smsManager == null) {
                return false;
            }
            ArrayList<String> parts = smsManager.divideMessage(body);
            smsManager.sendMultipartTextMessage(phone, null, parts, null, null);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean placeDirectCall(String phone) {
        try {
            Intent callIntent = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + phone));
            callIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(callIntent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void openDialerFallback(String phone) {
        try {
            Intent dialIntent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone));
            dialIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(dialIntent);
        } catch (Exception ignored) {
        }
    }

    private void showTapToCallNotification(ContactItem primary) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        ensureAlertChannel(nm);

        boolean canDirectCall = PermissionHelper.hasPermission(context, Manifest.permission.CALL_PHONE);
        Intent callIntent = new Intent(
                canDirectCall ? Intent.ACTION_CALL : Intent.ACTION_DIAL,
                Uri.parse("tel:" + primary.getPhone())
        );
        callIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        PendingIntent pendingCall = PendingIntent.getActivity(
                context,
                CALL_NOTIFICATION_ID,
                callIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_SOS_ALERT)
                .setSmallIcon(R.drawable.ic_sos_shield)
                .setContentTitle("SOS: Chạm để gọi " + primary.getName())
                .setContentText("Số điện thoại: " + primary.getPhone() + " — Bấm để thực hiện cuộc gọi khẩn cấp.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setAutoCancel(true)
                .setContentIntent(pendingCall)
                .addAction(R.drawable.ic_sos_shield, "Gọi ngay", pendingCall);

        try {
            nm.notify(CALL_NOTIFICATION_ID, builder.build());
        } catch (SecurityException ignored) {
        }
    }

    private void ensureAlertChannel(NotificationManager nm) {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_SOS_ALERT,
                "Cảnh báo khẩn cấp SOS",
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription("Thông báo ưu tiên cao để bấm gọi người thân khi kích hoạt SOS từ nền");
        nm.createNotificationChannel(channel);
    }
}
