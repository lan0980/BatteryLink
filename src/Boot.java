package io.lan.batterylink;

import android.content.*;
public class Boot extends BroadcastReceiver {
    public void onReceive(Context c,Intent i) {
        boolean replaced=Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction());
        if(!replaced && !Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()))return;
        Updates.initialize(c,replaced);
        if(Monitor.prefs(c).getBoolean("on",false) && Devices.configured(Monitor.prefs(c))) {
            try { c.startForegroundService(new Intent(c,Monitor.class)); }
            catch(RuntimeException e) { Monitor.prefs(c).edit().putString("status","请打开应用恢复监测").apply(); }
        }
    }
}
