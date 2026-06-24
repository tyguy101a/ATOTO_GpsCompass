package com.orbitaldelta.gpscompass;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;

public class KeepAliveTools {
    public static final String ACTION_WATCHDOG = "com.orbitaldelta.gpscompass.WATCHDOG";
    public static final long WATCHDOG_INTERVAL_MS = 60_000L;

    private KeepAliveTools() {}

    public static void startKeepAlive(Context context) {
        Intent keepAlive = new Intent(context, AtotoKeepAliveService.class);
        keepAlive.setAction(AtotoKeepAliveService.ACTION_START);
        startServiceCompat(context, keepAlive);

        Intent gps = new Intent(context, CompassGpsService.class);
        gps.setAction(CompassGpsService.ACTION_START);
        startServiceCompat(context, gps);

        scheduleWatchdog(context);
    }

    public static void startServiceCompat(Context context, Intent intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void scheduleWatchdog(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;

        PendingIntent pendingIntent = watchdogPendingIntent(context);
        long triggerAt = SystemClock.elapsedRealtime() + WATCHDOG_INTERVAL_MS;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            alarmManager.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent);
        } else {
            alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent);
        }
    }

    public static void cancelWatchdog(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            alarmManager.cancel(watchdogPendingIntent(context));
        }
    }

    private static PendingIntent watchdogPendingIntent(Context context) {
        Intent intent = new Intent(context, KeepAliveReceiver.class);
        intent.setAction(ACTION_WATCHDOG);
        return PendingIntent.getBroadcast(
                context,
                4101,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}
