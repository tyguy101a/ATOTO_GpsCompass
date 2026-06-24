package com.orbitaldelta.gpscompass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class KeepAliveReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        KeepAliveTools.startKeepAlive(context);
    }
}
