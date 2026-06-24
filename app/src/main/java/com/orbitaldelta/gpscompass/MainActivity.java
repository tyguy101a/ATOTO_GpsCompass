package com.orbitaldelta.gpscompass;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int LOCATION_PERMISSION_REQUEST = 1001;
    private static final float MIN_SPEED_MPS = 1.0f; // about 2.2 mph; reverse camera detection handles actual backing up
    private static final long GPS_UPDATE_MS = 1000L;
    private static final float GPS_UPDATE_METERS = 0f;

    private TextView directionText;
    private TextView degreeText;
    private TextView statusText;
    private TextView detailText;
    private CompassDisplayView compassView;
    private LocationManager locationManager;
    private ReverseCameraMonitor reverseCameraMonitor;
    private boolean reverseCameraActive = false;
    private float lastKnownBearing = 0f;
    private boolean hasLastKnownBearing = false;
    private String lastKnownDirection = "--";
    private String lastKnownDegreeString = "--°";

    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            updateCompass(location);
        }

        @Override
        public void onProviderEnabled(String provider) {
            statusText.setText("GPS enabled");
        }

        @Override
        public void onProviderDisabled(String provider) {
            showNoBearing("GPS disabled", "Enable location/GPS on the headunit");
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        buildUi();
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        checkLocationPermission();
    }

    private void buildUi() {
        int navy = Color.rgb(6, 20, 37);
        int muted = Color.rgb(170, 182, 196);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(36, 24, 36, 24);
        root.setBackgroundColor(navy);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER);
        left.setPadding(12, 12, 28, 12);

        directionText = new TextView(this);
        directionText.setText("--");
        directionText.setTextColor(Color.WHITE);
        directionText.setTextSize(82);
        directionText.setGravity(Gravity.CENTER);
        directionText.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);

        degreeText = new TextView(this);
        degreeText.setText("--°");
        degreeText.setTextColor(Color.WHITE);
        degreeText.setTextSize(42);
        degreeText.setGravity(Gravity.CENTER);
        degreeText.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);

        statusText = new TextView(this);
        statusText.setText("Waiting for GPS permission");
        statusText.setTextColor(Color.WHITE);
        statusText.setTextSize(22);
        statusText.setGravity(Gravity.CENTER);

        detailText = new TextView(this);
        detailText.setText("GPS-only heading works while moving");
        detailText.setTextColor(muted);
        detailText.setTextSize(18);
        detailText.setGravity(Gravity.CENTER);

        left.addView(directionText, new LinearLayout.LayoutParams(-1, -2));
        left.addView(degreeText, new LinearLayout.LayoutParams(-1, -2));
        left.addView(statusText, new LinearLayout.LayoutParams(-1, -2));
        left.addView(detailText, new LinearLayout.LayoutParams(-1, -2));

        compassView = new CompassDisplayView(this);

        root.addView(left, new LinearLayout.LayoutParams(0, -1, 1.0f));
        root.addView(compassView, new LinearLayout.LayoutParams(0, -1, 1.0f));

        setContentView(root);
    }

    private void checkLocationPermission() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, LOCATION_PERMISSION_REQUEST);
        } else {
            startCompassService();
            startGpsUpdates();
        }
    }

    private void startCompassService() {
        KeepAliveTools.startKeepAlive(this);
    }

    private void startGpsUpdates() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;

        if (locationManager == null) {
            showNoBearing("Location service unavailable", "LocationManager returned null");
            return;
        }

        boolean gpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
        if (!gpsEnabled) {
            showNoBearing("GPS disabled", "Enable location/GPS on the headunit");
            return;
        }

        statusText.setText("Acquiring GPS");
        detailText.setText("Start driving for heading data");

        try {
            Location last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last != null) updateCompass(last);
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, GPS_UPDATE_MS, GPS_UPDATE_METERS, locationListener);
        } catch (SecurityException e) {
            showNoBearing("Location permission error", e.getMessage());
        }
    }

    private void updateCompass(Location location) {
        if (location == null) return;

        if (reverseCameraActive || (reverseCameraMonitor != null && reverseCameraMonitor.isReverseCameraActive())) {
            showNoBearing("Reverse camera active", "Holding heading while backup camera is on");
            return;
        }

        float speed = location.hasSpeed() ? location.getSpeed() : 0f;
        float mph = speed * 2.23694f;

        if (!location.hasBearing()) {
            showNoBearing("Holding last heading", "GPS bearing unavailable");
            return;
        }

        if (speed < MIN_SPEED_MPS) {
            showNoBearing("Holding last heading", "Speed below 2.2 mph · holding last heading");
            return;
        }

        float bearing = normalizeBearing(location.getBearing());
        int roundedBearing = Math.round(bearing);
        String direction = degreesToCompassDirection(bearing);
        String degreeString = roundedBearing + "°";

        lastKnownBearing = bearing;
        hasLastKnownBearing = true;
        lastKnownDirection = direction;
        lastKnownDegreeString = degreeString;
        String status = String.format("GPS heading · %.1f mph", mph);
        String details = String.format("Accuracy %s · Provider %s", accuracyText(location), location.getProvider());

        directionText.setText(direction);
        degreeText.setText(degreeString);
        statusText.setText(status);
        detailText.setText(details);
        compassView.setBearing(bearing, true);
        saveWidgetState(direction, degreeString, status);
    }

    private void showNoBearing(String status, String detail) {
        loadLastKnownHeadingIfNeeded();

        if (hasLastKnownBearing) {
            directionText.setText(lastKnownDirection);
            degreeText.setText(lastKnownDegreeString);
            compassView.setBearing(lastKnownBearing, true);
            saveWidgetState(lastKnownDirection, lastKnownDegreeString, status);
        } else {
            directionText.setText("--");
            degreeText.setText("--°");
            compassView.setBearing(0f, false);
            saveWidgetState("--", "--°", status);
        }

        statusText.setText(status);
        detailText.setText(detail == null ? "" : detail);
    }

    private void loadLastKnownHeadingIfNeeded() {
        if (hasLastKnownBearing) return;

        SharedPreferences prefs = getSharedPreferences(CompassWidgetProvider.PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(CompassWidgetProvider.KEY_HAS_BEARING, false)) return;

        lastKnownBearing = prefs.getFloat(CompassWidgetProvider.KEY_BEARING, 0f);
        lastKnownDirection = prefs.getString(CompassWidgetProvider.KEY_DIRECTION, "--");
        lastKnownDegreeString = prefs.getString(CompassWidgetProvider.KEY_DEGREES, "--°");
        hasLastKnownBearing = true;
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

    private String accuracyText(Location location) {
        if (!location.hasAccuracy()) return "unknown accuracy";
        return Math.round(location.getAccuracy()) + "m";
    }

    private void saveWidgetState(String direction, String degrees, String status) {
        SharedPreferences prefs = getSharedPreferences(CompassWidgetProvider.PREFS, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(CompassWidgetProvider.KEY_DIRECTION, direction)
                .putString(CompassWidgetProvider.KEY_DEGREES, degrees)
                .putString(CompassWidgetProvider.KEY_STATUS, status)
                .putFloat(CompassWidgetProvider.KEY_BEARING, hasLastKnownBearing ? lastKnownBearing : 0f)
                .putBoolean(CompassWidgetProvider.KEY_HAS_BEARING, hasLastKnownBearing)
                .apply();
        CompassWidgetProvider.updateAllWidgets(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (locationManager != null) locationManager.removeUpdates(locationListener);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCompassService();
                startGpsUpdates();
            } else {
                showNoBearing("Location permission denied", "Grant location permission to use GPS heading");
            }
        }
    }
}
