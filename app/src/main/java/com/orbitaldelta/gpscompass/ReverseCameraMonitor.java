package com.orbitaldelta.gpscompass;

import android.content.Context;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

public class ReverseCameraMonitor {
    public static final String REVERSE_CAMERA_ID = "1";

    private CameraManager cameraManager;
    private CameraManager.AvailabilityCallback callback;
    private volatile boolean reverseCameraActive = false;
    private boolean registered = false;

    public interface Listener {
        void onReverseCameraChanged(boolean active);
    }

    public boolean isReverseCameraActive() {
        return reverseCameraActive;
    }

    public void start(Context context, final Listener listener) {
        if (registered) return;

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            return;
        }

        cameraManager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        if (cameraManager == null) {
            return;
        }

        callback = new CameraManager.AvailabilityCallback() {
            @Override
            public void onCameraUnavailable(String cameraId) {
                if (REVERSE_CAMERA_ID.equals(cameraId)) {
                    reverseCameraActive = true;
                    if (listener != null) {
                        listener.onReverseCameraChanged(true);
                    }
                }
            }

            @Override
            public void onCameraAvailable(String cameraId) {
                if (REVERSE_CAMERA_ID.equals(cameraId)) {
                    reverseCameraActive = false;
                    if (listener != null) {
                        listener.onReverseCameraChanged(false);
                    }
                }
            }
        };

        try {
            cameraManager.registerAvailabilityCallback(callback, new Handler(Looper.getMainLooper()));
            registered = true;
        } catch (Exception ignored) {
            registered = false;
        }
    }

    public void stop() {
        if (!registered || cameraManager == null || callback == null) return;

        try {
            cameraManager.unregisterAvailabilityCallback(callback);
        } catch (Exception ignored) {
            // no-op
        }

        registered = false;
        cameraManager = null;
        callback = null;
        reverseCameraActive = false;
    }
}
