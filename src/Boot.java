package io.lan.batterylink;

import android.content.*;
public class Boot extends BroadcastReceiver {
    public void onReceive(Context c,Intent i) {
        if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) && Monitor.prefs(c).getBoolean("on",false)) {
            try { c.startForegroundService(new Intent(c,Monitor.class)); }
            catch(RuntimeException e) { Monitor.prefs(c).edit().putString("status","请打开应用恢复监测").apply(); }
        }
    }
}
