package com.orbitaldelta.gpscompass;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

public class CompassGpsService extends Service {
    public static final String ACTION_START = "com.orbitaldelta.gpscompass.START_GPS";
    public static final String ACTION_STOP = "com.orbitaldelta.gpscompass.STOP_GPS";

    private static final String CHANNEL_ID = "gps_compass_service";
    private static final int NOTIFICATION_ID = 3101;
    private static final float MIN_SPEED_MPS = 1.0f; // about 2.2 mph; reverse camera detection handles actual backing up
    private static final long GPS_UPDATE_MS = 1000L;
    private static final float GPS_UPDATE_METERS = 0f;

    private LocationManager locationManager;
    private PowerManager.WakeLock wakeLock;
    private ReverseCameraMonitor reverseCameraMonitor;
    private boolean reverseCameraActive = false;
    private float lastKnownBearing = 0f;
    private boolean hasLastKnownBearing = false;
    private String lastKnownDirection = "--";
    private String lastKnownDegreeString = "--°";

    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            handleLocation(location);
        }

        @Override
        public void onProviderEnabled(String provider) {
            saveState(lastKnownDirection, lastKnownDegreeString, "GPS enabled", hasLastKnownBearing, lastKnownBearing);
        }

        @Override
        public void onProviderDisabled(String provider) {
            saveNoBearing("GPS disabled");
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        loadLastKnownHeading();
        acquireWakeLock();

        reverseCameraMonitor = new ReverseCameraMonitor();
        reverseCameraMonitor.start(this, new ReverseCameraMonitor.Listener() {
            @Override
            public void onReverseCameraChanged(boolean active) {
                reverseCameraActive = active;
                if (active) {
                    saveNoBearing("Reverse camera active");
                } else {
                    saveNoBearing("Holding last heading");
                }
            }
        });

        KeepAliveTools.scheduleWatchdog(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        startForeground(NOTIFICATION_ID, buildNotification("GPS compass running"));
        acquireWakeLock();
        KeepAliveTools.scheduleWatchdog(this);
        startGpsUpdates();
        return START_STICKY;
    }

    private void startGpsUpdates() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            saveNoBearing("Location permission needed");
            KeepAliveTools.scheduleWatchdog(this);
            return;
        }

        if (locationManager == null) {
            saveNoBearing("Location service unavailable");
            KeepAliveTools.scheduleWatchdog(this);
            return;
        }

        if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            saveNoBearing("GPS disabled");
            KeepAliveTools.scheduleWatchdog(this);
            return;
        }

        try {
            KeepAliveTools.scheduleWatchdog(this);
            Location last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last != null) handleLocation(last);
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, GPS_UPDATE_MS, GPS_UPDATE_METERS, locationListener);
            saveNoBearing(hasLastKnownBearing ? "GPS service active" : "Acquiring GPS");
        } catch (SecurityException e) {
            saveNoBearing("Location permission error");
        }
    }

    private void handleLocation(Location location) {
        if (location == null) return;

        if (reverseCameraActive || (reverseCameraMonitor != null && reverseCameraMonitor.isReverseCameraActive())) {
            saveNoBearing("Reverse camera active");
            return;
        }

        float speed = location.hasSpeed() ? location.getSpeed() : 0f;
        float mph = speed * 2.23694f;

        if (!location.hasBearing()) {
            saveNoBearing("Holding last heading");
            return;
        }

        if (speed < MIN_SPEED_MPS) {
            saveNoBearing("Holding last heading");
            return;
        }

        float bearing = normalizeBearing(location.getBearing());
        String direction = degreesToCompassDirection(bearing);
        String degrees = Math.round(bearing) + "°";
        String status = String.format("GPS heading · %.1f mph", mph);

        lastKnownBearing = bearing;
        hasLastKnownBearing = true;
        lastKnownDirection = direction;
        lastKnownDegreeString = degrees;

        saveState(direction, degrees, status, true, bearing);
        updateNotification(status);
    }

    private void saveNoBearing(String status) {
        loadLastKnownHeading();
        if (hasLastKnownBearing) {
            saveState(lastKnownDirection, lastKnownDegreeString, status, true, lastKnownBearing);
        } else {
            saveState("--", "--°", status, false, 0f);
        }
        updateNotification(status);
    }

    private void loadLastKnownHeading() {
        SharedPreferences prefs = getSharedPreferences(CompassWidgetProvider.PREFS, Context.MODE_PRIVATE);
        hasLastKnownBearing = prefs.getBoolean(CompassWidgetProvider.KEY_HAS_BEARING, false);
        if (hasLastKnownBearing) {
            lastKnownBearing = prefs.getFloat(CompassWidgetProvider.KEY_BEARING, 0f);
            lastKnownDirection = prefs.getString(CompassWidgetProvider.KEY_DIRECTION, "--");
            lastKnownDegreeString = prefs.getString(CompassWidgetProvider.KEY_DEGREES, "--°");
        }
    }

    private void saveState(String direction, String degrees, String status, boolean hasBearing, float bearing) {
        SharedPreferences prefs = getSharedPreferences(CompassWidgetProvider.PREFS, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(CompassWidgetProvider.KEY_DIRECTION, direction)
                .putString(CompassWidgetProvider.KEY_DEGREES, degrees)
                .putString(CompassWidgetProvider.KEY_STATUS, status)
                .putFloat(CompassWidgetProvider.KEY_BEARING, bearing)
                .putBoolean(CompassWidgetProvider.KEY_HAS_BEARING, hasBearing)
                .apply();
        CompassWidgetProvider.updateAllWidgets(this);
    }

    private float normalizeBearing(float bearing) {
        float normalized = bearing % 360f;
        return normalized < 0 ? normalized + 360f : normalized;
    }

    private String degreesToCompassDirection(float degrees) {
        String[] directions = {
                "N", "NE", "E", "SE", "S", "SW", "W", "NW"
        };
        int index = Math.round(degrees / 45f) % 8;
        return directions[index];
    }

    private void acquireWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) return;
        PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (powerManager == null) return;
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GpsCompass:CompassGpsService");
        wakeLock.setReferenceCounted(false);
        wakeLock.acquire(10 * 60 * 1000L);
    }

    private Notification buildNotification(String status) {
        createNotificationChannel();

        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent openPendingIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent stopIntent = new Intent(this, CompassGpsService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPendingIntent = PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        builder.setContentTitle("GPS Compass")
                .setContentText(status)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentIntent(openPendingIntent)
                .setOngoing(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPendingIntent);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            builder.setCategory(Notification.CATEGORY_SERVICE);
        }

        return builder.build();
    }

    private void updateNotification(String status) {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification(status));
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "GPS Compass Service",
                NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription("Keeps GPS compass heading available for the widget");
        manager.createNotificationChannel(channel);
    }

    @Override
    public void onDestroy() {
        if (locationManager != null) {
            locationManager.removeUpdates(locationListener);
        }

        loadLastKnownHeading();
        if (hasLastKnownBearing) {
            saveState(lastKnownDirection, lastKnownDegreeString, "GPS service stopped", true, lastKnownBearing);
        } else {
            saveState("--", "--°", "GPS service stopped", false, 0f);
        }

        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }

        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(NOTIFICATION_ID);
        }
        KeepAliveTools.scheduleWatchdog(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
