package com.example.soskhancap.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.soskhancap.R;
import com.example.soskhancap.data.CloudSyncManager;
import com.example.soskhancap.data.SosDbHelper;
import com.example.soskhancap.model.SosHistoryItem;
import com.example.soskhancap.util.InsetHelper;

import java.util.ArrayList;

public class HistoryActivity extends AppCompatActivity {

    private SosDbHelper dbHelper;
    private CloudSyncManager cloudSyncManager;
    private HistoryAdapter adapter;

    private Button btnSyncCloud;
    private TextView tvHistorySummary;
    private ListView lvHistory;
    private LinearLayout layoutEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);
        InsetHelper.applySystemBarPadding(findViewById(R.id.rootHistory));

        dbHelper = new SosDbHelper(this);
        cloudSyncManager = new CloudSyncManager(this);

        bindViews();
        setupList();
        bindEvents();
        refreshHistory();

        // Tự động đồng bộ Firestore nhẹ nhàng khi mở màn hình nếu có mạng
        runCloudSync(false);
    }

    private void bindViews() {
        btnSyncCloud = findViewById(R.id.btnSyncCloud);
        tvHistorySummary = findViewById(R.id.tvHistorySummary);
        lvHistory = findViewById(R.id.lvHistory);
        layoutEmpty = findViewById(R.id.layoutEmptyHistory);
    }

    private void setupList() {
        adapter = new HistoryAdapter(this, new ArrayList<>(), new HistoryAdapter.HistoryActionListener() {
            @Override
            public void onOpenMaps(SosHistoryItem item) {
                openMapsLink(item.getMapsLink());
            }

            @Override
            public void onDelete(SosHistoryItem item) {
                confirmDelete(item);
            }
        });
        lvHistory.setAdapter(adapter);
    }

    private void bindEvents() {
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        btnSyncCloud.setOnClickListener(v -> runCloudSync(true));
    }

    private void runCloudSync(boolean showToast) {
        btnSyncCloud.setEnabled(false);
        btnSyncCloud.setText("Đang đồng bộ...");
        cloudSyncManager.syncAll((success, message) -> {
            btnSyncCloud.setEnabled(true);
            btnSyncCloud.setText("Đồng bộ");
            refreshHistory();
            if (showToast) {
                Toast.makeText(HistoryActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void openMapsLink(String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Không tìm thấy ứng dụng bản đồ hoặc trình duyệt để mở link.", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmDelete(SosHistoryItem item) {
        new AlertDialog.Builder(this)
                .setTitle("Xóa bản ghi lịch sử?")
                .setMessage("Xóa lần gửi SOS lúc " + item.getCreatedAt() + " khỏi máy và Cloud?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa", (dialog, which) -> {
                    dbHelper.deleteHistory(item.getId());
                    cloudSyncManager.deleteFromCloudAsync(item.getTimestampMs());
                    refreshHistory();
                    Toast.makeText(this, "Đã xóa bản ghi lịch sử.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void refreshHistory() {
        ArrayList<SosHistoryItem> list = dbHelper.getAllHistory();
        adapter.updateData(list);

        int synced = 0;
        for (SosHistoryItem item : list) {
            if (item.isSynced()) {
                synced++;
            }
        }
        int pending = list.size() - synced;
        tvHistorySummary.setText("Tổng: " + list.size() + " lần · Đã đồng bộ: " + synced + " · Chờ đồng bộ: " + pending);

        boolean empty = list.isEmpty();
        lvHistory.setVisibility(empty ? View.GONE : View.VISIBLE);
        layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
    }
}
