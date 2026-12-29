package com.example.soskhancap.util;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

public class LocationHelper {

    public static class LocationResult {
        public final boolean available;
        public final double latitude;
        public final double longitude;
        public final String mapsLink;
        public final String note;

        public LocationResult(boolean available, double latitude, double longitude, String mapsLink, String note) {
            this.available = available;
            this.latitude = latitude;
            this.longitude = longitude;
            this.mapsLink = mapsLink;
            this.note = note;
        }
    }

    public interface LocationCallback {
        void onResult(LocationResult result);
    }

    // Giới hạn chờ GPS tối đa 3 giây để SOS không bị treo khi ở trong nhà hoặc tầng hầm
    private static final long TIMEOUT_MS = 3000L;

    private final Context context;

    public LocationHelper(Context context) {
        this.context = context.getApplicationContext();
    }

    public static String buildMapsLink(double latitude, double longitude) {
        // Bắt buộc dùng Locale.US để dấu thập phân luôn là dấu chấm, tránh hỏng link Google Maps
        return String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", latitude, longitude);
    }

    @SuppressLint("MissingPermission")
    public void fetchCurrentLocation(LocationCallback callback) {
        boolean hasFine = PermissionHelper.hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION);
        boolean hasCoarse = PermissionHelper.hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION);
        if (!hasFine && !hasCoarse) {
            callback.onResult(new LocationResult(false, 0, 0, "", "Chưa cấp quyền vị trí"));
            return;
        }

        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            callback.onResult(new LocationResult(false, 0, 0, "", "Thiết bị không hỗ trợ dịch vụ vị trí"));
            return;
        }

        boolean gpsEnabled = false;
        boolean networkEnabled = false;
        try {
            gpsEnabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
            networkEnabled = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Exception ignored) {
        }

        if (!gpsEnabled && !networkEnabled) {
            Location cached = getBestLastKnown(lm);
            if (cached != null) {
                callback.onResult(fromLocation(cached, "GPS đang tắt (dùng vị trí gần nhất)"));
            } else {
                callback.onResult(new LocationResult(false, 0, 0, "", "GPS đang tắt"));
            }
            return;
        }

        String provider = gpsEnabled ? LocationManager.GPS_PROVIDER : LocationManager.NETWORK_PROVIDER;
        AtomicBoolean delivered = new AtomicBoolean(false);
        Handler mainHandler = new Handler(Looper.getMainLooper());
        CancellationSignal cancelSignal = new CancellationSignal();

        Runnable timeoutTask = () -> {
            if (delivered.compareAndSet(false, true)) {
                cancelSignal.cancel();
                Location fallback = getBestLastKnown(lm);
                if (fallback != null) {
                    callback.onResult(fromLocation(fallback, "Vị trí gần nhất"));
                } else {
                    callback.onResult(new LocationResult(false, 0, 0, "", "Không bắt được tín hiệu GPS"));
                }
            }
        };
        mainHandler.postDelayed(timeoutTask, TIMEOUT_MS);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm.getCurrentLocation(provider, cancelSignal, context.getMainExecutor(), location -> {
                    if (delivered.compareAndSet(false, true)) {
                        mainHandler.removeCallbacks(timeoutTask);
                        if (location != null) {
                            callback.onResult(fromLocation(location, "GPS trực tiếp"));
                        } else {
                            Location fallback = getBestLastKnown(lm);
                            if (fallback != null) {
                                callback.onResult(fromLocation(fallback, "Vị trí gần nhất"));
                            } else {
                                callback.onResult(new LocationResult(false, 0, 0, "", "Không lấy được tọa độ"));
                            }
                        }
                    }
                });
            } else {
                lm.requestSingleUpdate(provider, new LocationListener() {
                    @Override
                    public void onLocationChanged(Location location) {
                        if (delivered.compareAndSet(false, true)) {
                            mainHandler.removeCallbacks(timeoutTask);
                            callback.onResult(fromLocation(location, "GPS trực tiếp"));
                        }
                    }

                    @Override
                    public void onStatusChanged(String p, int status, Bundle extras) {
                    }

                    @Override
                    public void onProviderEnabled(String p) {
                    }

                    @Override
                    public void onProviderDisabled(String p) {
                    }
                }, Looper.getMainLooper());
            }
        } catch (Exception e) {
            if (delivered.compareAndSet(false, true)) {
                mainHandler.removeCallbacks(timeoutTask);
                Location fallback = getBestLastKnown(lm);
                if (fallback != null) {
                    callback.onResult(fromLocation(fallback, "Vị trí gần nhất"));
                } else {
                    callback.onResult(new LocationResult(false, 0, 0, "", "Lỗi đọc vị trí"));
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private Location getBestLastKnown(LocationManager lm) {
        Location best = null;
        String[] providers = {LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER};
        for (String p : providers) {
            try {
                Location candidate = lm.getLastKnownLocation(p);
                if (candidate != null && (best == null || candidate.getTime() > best.getTime())) {
                    best = candidate;
                }
            } catch (Exception ignored) {
            }
        }
        return best;
    }

    private LocationResult fromLocation(Location loc, String note) {
        String link = buildMapsLink(loc.getLatitude(), loc.getLongitude());
        return new LocationResult(true, loc.getLatitude(), loc.getLongitude(), link, note);
    }
}
