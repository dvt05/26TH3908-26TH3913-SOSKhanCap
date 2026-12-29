package com.example.soskhancap.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.soskhancap.R;
import com.example.soskhancap.model.SosHistoryItem;

import java.util.ArrayList;
import java.util.Locale;

public class HistoryAdapter extends BaseAdapter {

    public interface HistoryActionListener {
        void onOpenMaps(SosHistoryItem item);
        void onDelete(SosHistoryItem item);
    }

    private final Context context;
    private final ArrayList<SosHistoryItem> items;
    private final HistoryActionListener listener;

    public HistoryAdapter(Context context, ArrayList<SosHistoryItem> items, HistoryActionListener listener) {
        this.context = context;
        this.items = items;
        this.listener = listener;
    }

    public void updateData(ArrayList<SosHistoryItem> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public SosHistoryItem getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).getId();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(R.layout.item_history, parent, false);
            holder = new ViewHolder(convertView);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        SosHistoryItem item = getItem(position);
        holder.tvSource.setText(item.getTriggerSource());
        holder.tvTime.setText(item.getCreatedAt());
        holder.tvResult.setText(item.getResultStatus());

        if (item.isSynced()) {
            holder.tvSync.setText("Đã đồng bộ Cloud");
            holder.tvSync.setBackgroundResource(R.drawable.bg_pill_ready);
            holder.tvSync.setTextColor(ContextCompat.getColor(context, R.color.status_green));
        } else {
            holder.tvSync.setText("Chờ đồng bộ");
            holder.tvSync.setBackgroundResource(R.drawable.bg_icon_amber);
            holder.tvSync.setTextColor(ContextCompat.getColor(context, R.color.accent_amber));
        }

        if (!item.getMapsLink().isEmpty()) {
            String coords = String.format(Locale.US, "Tọa độ: %.5f, %.5f", item.getLatitude(), item.getLongitude());
            holder.tvLocation.setText(coords);
            holder.btnOpenMaps.setVisibility(View.VISIBLE);
            holder.btnOpenMaps.setOnClickListener(v -> listener.onOpenMaps(item));
        } else {
            holder.tvLocation.setText("Vị trí: Không có tọa độ GPS lúc gửi");
            holder.btnOpenMaps.setVisibility(View.GONE);
        }

        holder.btnDelete.setOnClickListener(v -> listener.onDelete(item));
        return convertView;
    }

    private static class ViewHolder {
        final TextView tvSource;
        final TextView tvSync;
        final TextView tvTime;
        final TextView tvResult;
        final TextView tvLocation;
        final Button btnOpenMaps;
        final ImageButton btnDelete;

        ViewHolder(View view) {
            tvSource = view.findViewById(R.id.tvHistorySource);
            tvSync = view.findViewById(R.id.tvHistorySync);
            tvTime = view.findViewById(R.id.tvHistoryTime);
            tvResult = view.findViewById(R.id.tvHistoryResult);
            tvLocation = view.findViewById(R.id.tvHistoryLocation);
            btnOpenMaps = view.findViewById(R.id.btnOpenMaps);
            btnDelete = view.findViewById(R.id.btnDeleteHistory);
        }
    }
}
