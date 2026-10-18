package com.ian.frame.updater;
import android.content.*;
public final class DisableReceiver extends BroadcastReceiver {
    public void onReceive(Context c, Intent i) {
        if((AgentService.PREFIX+"DISABLE").equals(i.getAction()) && Trust.ready(c)) {
            SharedPreferences prefs=c.getSharedPreferences("updater",0);
            prefs.edit().putBoolean("updater.enabled",false).putLong("updater.generation",prefs.getLong("updater.generation",0)+1).commit();
            c.stopService(new Intent(c,AgentService.class));
            ((android.app.AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).cancel(android.app.PendingIntent.getService(c,0,new Intent(c,AgentService.class),android.app.PendingIntent.FLAG_UPDATE_CURRENT));
        }
    }
}
