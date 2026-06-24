package com.orbitaldelta.gpscompass;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

public class CompassWidgetProvider extends AppWidgetProvider {
    public static final String PREFS = "compass_state";
    public static final String KEY_DIRECTION = "direction";
    public static final String KEY_DEGREES = "degrees";
    public static final String KEY_STATUS = "status";
    public static final String KEY_BEARING = "bearing";
    public static final String KEY_HAS_BEARING = "has_bearing";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        KeepAliveTools.startKeepAlive(context);
        for (int appWidgetId : appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId);
        }
    }

    public static void updateAllWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        android.content.ComponentName componentName = new android.content.ComponentName(context, CompassWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(componentName);
        for (int id : ids) {
            updateWidget(context, manager, id);
        }
    }

    private static void updateWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String direction = prefs.getString(KEY_DIRECTION, "--");
        String degrees = prefs.getString(KEY_DEGREES, "--°");
        String status = prefs.getString(KEY_STATUS, "Open app for live GPS");

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_compass);
        views.setTextViewText(R.id.widget_direction, direction);
        views.setTextViewText(R.id.widget_degrees, degrees);
        views.setTextViewText(R.id.widget_status, status);

        Intent restartIntent = new Intent(context, CompassStartReceiver.class);
        restartIntent.setAction(CompassStartReceiver.ACTION_START_ALL);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId,
                restartIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent);

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }
}
