package com.ian.frame.updater;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.widget.*;

/** Owner-present opt-in only. No root request occurs on launch, boot, or status. */
public final class BootstrapActivity extends Activity {
    public void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences p=getSharedPreferences("updater",0);
        LinearLayout panel=new LinearLayout(this); panel.setOrientation(1); panel.setPadding(24,24,24,24);
        TextView status=new TextView(this);
        status.setText("Frame restricted updater · "+(p.getBoolean("updater.enabled",false)?"ON":"OFF")+"\n"+p.getString("updater.status","Not activated")+
            "\nRequires owner-present bootstrap, approved companion signing, trusted HTTPS and verified ordinary su. Without root, use a confirmed manual install. No silent path is assumed."); panel.addView(status);
        Button disable=new Button(this); disable.setText("Disable updater"); panel.addView(disable);
        disable.setOnClickListener(v -> {
            p.edit().putBoolean("updater.enabled",false).putLong("updater.generation",p.getLong("updater.generation",0)+1).commit(); stopService(new Intent(this,AgentService.class));
            android.app.AlarmManager alarms=(android.app.AlarmManager)getSystemService(ALARM_SERVICE);
            alarms.cancel(PendingIntent.getService(this,0,new Intent(this,AgentService.class),PendingIntent.FLAG_UPDATE_CURRENT));
            status.setText("Updater OFF. An install already submitted to pm may still complete; inspect installed version before manual recovery.");
        });
        EditText endpoint=new EditText(this); endpoint.setSingleLine(); endpoint.setHint("Dedicated https://update-host:port (no path)"); panel.addView(endpoint);
        EditText token=new EditText(this); token.setSingleLine(); token.setHint("Dedicated updater device credential; never content read token");
        token.setInputType(129); token.setSaveEnabled(false); panel.addView(token);
        endpoint.setSaveEnabled(false);
        Button activate=new Button(this); activate.setText("Owner present: check root and enable"); panel.addView(activate);
        activate.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("One-time bootstrap")
            .setMessage("Proceed only after independent review, signing approval and physical owner confirmation at home. This invokes the existing su authorization and stores a separate update credential. No firmware, SELinux, ADB or system partition changes.")
            .setNegativeButton("Cancel",null).setPositiveButton("Verify and enable",(d,w) -> {
                final String url=endpoint.getText().toString(), secret=token.getText().toString(); token.setText("");
                final long generation=p.getLong("updater.generation",0)+1;
                if(!p.edit().putBoolean("updater.enabled",false).putLong("updater.generation",generation).commit()) return;
                stopService(new Intent(this,AgentService.class)); activate.setEnabled(false);
                new Thread(() -> {
                    boolean ok=false;
                    try {
                        if(!Trust.ready(this)) throw new IllegalStateException("Signing gate");
                        new Transport(url,secret).poll();
                        ok=new RootInstaller(new RootInstaller.ProductionExec()).check();
                    }
                    catch(Exception e) { /* No command output or credential is logged. */ }
                    final boolean verified=ok;
                    runOnUiThread(() -> {
                        activate.setEnabled(true);
                        if(p.getLong("updater.generation",0)!=generation) { status.setText("Updater remains OFF; bootstrap cancelled"); return; }
                        if(verified && p.edit().putString("updater.endpoint",url).putString("updater.token",secret)
                            .putBoolean("updater.rootVerified",true).putBoolean("updater.enabled",true).putString("updater.status","Root verified; awaiting an explicitly approved release").commit()) {
                            startService(new Intent(this,AgentService.class)); status.setText("Updater ON · root check passed. Each release still requires exact operator approval.");
                        } else {
                            p.edit().putBoolean("updater.enabled",false).putBoolean("updater.rootVerified",false).commit();
                            status.setText("Updater OFF · signing, HTTPS or root check unavailable. Manual install confirmation required.");
                        }
                    });
                }).start();
            }).show());
        setContentView(panel);
    }
}
