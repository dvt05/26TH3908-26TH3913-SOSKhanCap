package com.example.soskhancap.data;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import com.example.soskhancap.model.SosHistoryItem;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class CloudSyncManager {

    public interface SyncCallback {
        void onFinished(boolean onlineSuccess, String message);
    }

    private static final String COLLECTION_USERS = "users";
    private static final String COLLECTION_HISTORY = "sos_history";

    private final Context context;
    private final AuthManager authManager;
    private final SosDbHelper dbHelper;
    private final FirebaseFirestore firestore;

    public CloudSyncManager(Context context) {
        this.context = context.getApplicationContext();
        this.authManager = new AuthManager();
        this.dbHelper = new SosDbHelper(this.context);
        this.firestore = FirebaseFirestore.getInstance();
    }

    public boolean isNetworkAvailable() {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            Network active = cm.getActiveNetwork();
            if (active == null) {
                return false;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) {
            return false;
        }
    }

    // Đẩy ngay 1 bản ghi vừa tạo lên Firestore (nếu mất mạng thì giữ synced=0 trong SQLite để đồng bộ sau)
    public void uploadSingleAsync(SosHistoryItem item) {
        String uid = authManager.getCurrentUid();
        if (uid.isEmpty() || !isNetworkAvailable()) {
            return;
        }
        String docId = buildDocId(item.getTimestampMs());
        firestore.collection(COLLECTION_USERS)
                .document(uid)
                .collection(COLLECTION_HISTORY)
                .document(docId)
                .set(toMap(item))
                .addOnSuccessListener(unused -> dbHelper.markHistorySynced(item.getId()));
    }

    // Đồng bộ hai chiều: đẩy các bản ghi chờ đồng bộ lên Cloud, rồi tải về bản ghi thiếu từ Cloud
    public void syncAll(SyncCallback callback) {
        String uid = authManager.getCurrentUid();
        if (uid.isEmpty()) {
            callback.onFinished(false, "Chưa đăng nhập tài khoản để đồng bộ Cloud.");
            return;
        }
        if (!isNetworkAvailable()) {
            callback.onFinished(false, "Đang ngoại tuyến — hiển thị lịch sử cục bộ từ SQLite.");
            return;
        }

        ArrayList<SosHistoryItem> pending = dbHelper.getUnsyncedHistory();
        if (pending.isEmpty()) {
            pullMissingFromCloud(uid, 0, callback);
            return;
        }

        AtomicInteger remaining = new AtomicInteger(pending.size());
        AtomicInteger uploaded = new AtomicInteger(0);

        for (SosHistoryItem item : pending) {
            String docId = buildDocId(item.getTimestampMs());
            firestore.collection(COLLECTION_USERS)
                    .document(uid)
                    .collection(COLLECTION_HISTORY)
                    .document(docId)
                    .set(toMap(item))
                    .addOnSuccessListener(unused -> {
                        dbHelper.markHistorySynced(item.getId());
                        uploaded.incrementAndGet();
                        if (remaining.decrementAndGet() == 0) {
                            pullMissingFromCloud(uid, uploaded.get(), callback);
                        }
                    })
                    .addOnFailureListener(e -> {
                        if (remaining.decrementAndGet() == 0) {
                            pullMissingFromCloud(uid, uploaded.get(), callback);
                        }
                    });
        }
    }

    private void pullMissingFromCloud(String uid, int uploadedCount, SyncCallback callback) {
        firestore.collection(COLLECTION_USERS)
                .document(uid)
                .collection(COLLECTION_HISTORY)
                .orderBy("timestampMs", Query.Direction.DESCENDING)
                .limit(50)
                .get()
                .addOnSuccessListener(snapshots -> {
                    int pulledCount = 0;
                    for (DocumentSnapshot doc : snapshots.getDocuments()) {
                        Long ts = doc.getLong("timestampMs");
                        String createdAt = doc.getString("createdAt");
                        if (ts == null || createdAt == null) {
                            continue;
                        }
                        if (!dbHelper.existsHistoryByTimestamp(ts)) {
                            Double lat = doc.getDouble("latitude");
                            Double lng = doc.getDouble("longitude");
                            String mapsLink = doc.getString("mapsLink");
                            String resultStatus = doc.getString("resultStatus");
                            String triggerSource = doc.getString("triggerSource");

                            dbHelper.insertHistory(new SosHistoryItem(
                                    0,
                                    ts,
                                    createdAt,
                                    lat != null ? lat : 0.0,
                                    lng != null ? lng : 0.0,
                                    mapsLink,
                                    resultStatus,
                                    triggerSource,
                                    true
                            ));
                            pulledCount++;
                        }
                    }
                    String msg = "Đồng bộ Firestore xong (đẩy " + uploadedCount + ", tải " + pulledCount + ").";
                    callback.onFinished(true, msg);
                })
                .addOnFailureListener(e -> callback.onFinished(
                        false,
                        "Không thể kết nối Cloud Firestore lúc này (dữ liệu SQLite vẫn an toàn)."
                ));
    }

    public void deleteFromCloudAsync(long timestampMs) {
        String uid = authManager.getCurrentUid();
        if (uid.isEmpty() || !isNetworkAvailable()) {
            return;
        }
        firestore.collection(COLLECTION_USERS)
                .document(uid)
                .collection(COLLECTION_HISTORY)
                .document(buildDocId(timestampMs))
                .delete();
    }

    // Đặt docId theo timestampMs giúp đẩy lại nhiều lần cũng không bị trùng bản ghi trên Firestore
    private String buildDocId(long timestampMs) {
        return "sos_" + timestampMs;
    }

    private Map<String, Object> toMap(SosHistoryItem item) {
        Map<String, Object> map = new HashMap<>();
        map.put("timestampMs", item.getTimestampMs());
        map.put("createdAt", item.getCreatedAt());
        map.put("latitude", item.getLatitude());
        map.put("longitude", item.getLongitude());
        map.put("mapsLink", item.getMapsLink());
        map.put("resultStatus", item.getResultStatus());
        map.put("triggerSource", item.getTriggerSource());
        return map;
    }
}
