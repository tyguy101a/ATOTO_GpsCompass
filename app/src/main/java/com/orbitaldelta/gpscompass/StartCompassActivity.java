package com.orbitaldelta.gpscompass;

import android.app.Activity;
import android.os.Bundle;

public class StartCompassActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        KeepAliveTools.startKeepAlive(this);
        CompassWidgetProvider.updateAllWidgets(this);
        finish();
        overridePendingTransition(0, 0);
    }
}
