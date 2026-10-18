package com.ian.frame.updater;
import android.content.*;

/** Boot/package-replaced trigger has no network payload or command dispatch. */
public final class AgentReceiver extends BroadcastReceiver {
    public void onReceive(Context c, Intent intent) {
        if((Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))
           && c.getSharedPreferences("updater",0).getBoolean("updater.enabled",false)) c.startService(new Intent(c,AgentService.class));
    }
}
