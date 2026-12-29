package com.example.soskhancap.model;

public class SosHistoryItem {

    private final int id;
    private final long timestampMs;
    private final String createdAt;
    private final double latitude;
    private final double longitude;
    private final String mapsLink;
    private final String resultStatus;
    private final String triggerSource;
    private final boolean synced;

    public SosHistoryItem(
            int id,
            long timestampMs,
            String createdAt,
            double latitude,
            double longitude,
            String mapsLink,
            String resultStatus,
            String triggerSource,
            boolean synced
    ) {
        this.id = id;
        this.timestampMs = timestampMs;
        this.createdAt = createdAt;
        this.latitude = latitude;
        this.longitude = longitude;
        this.mapsLink = mapsLink != null ? mapsLink : "";
        this.resultStatus = resultStatus != null ? resultStatus : "";
        this.triggerSource = triggerSource != null ? triggerSource : "Thủ công";
        this.synced = synced;
    }

    public int getId() {
        return id;
    }

    public long getTimestampMs() {
        return timestampMs;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public String getMapsLink() {
        return mapsLink;
    }

    public String getResultStatus() {
        return resultStatus;
    }

    public String getTriggerSource() {
        return triggerSource;
    }

    public boolean isSynced() {
        return synced;
    }
}
