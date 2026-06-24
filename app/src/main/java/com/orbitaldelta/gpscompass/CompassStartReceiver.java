package com.orbitaldelta.gpscompass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class CompassStartReceiver extends BroadcastReceiver {
    public static final String ACTION_START_ALL = "com.orbitaldelta.gpscompass.START_ALL";
    public static final String ACTION_REFRESH = "com.orbitaldelta.gpscompass.REFRESH_WIDGET";

    @Override
    public void onReceive(Context context, Intent intent) {
        KeepAliveTools.startKeepAlive(context);
        CompassWidgetProvider.updateAllWidgets(context);
    }
}
