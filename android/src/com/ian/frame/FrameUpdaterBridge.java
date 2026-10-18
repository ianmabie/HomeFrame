package com.ian.frame;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import java.security.MessageDigest;

/** Separate from display/content preferences and polling. No credential is shared. */
class FrameUpdaterBridge {
    static final String AGENT="com.ian.frame.updater", PREFIX=AGENT+".", PERMISSION="com.ian.frame.permission.UPDATER";
    private static final String CERT="6de5177b13e1778b915c3a43860f86b643165b7f50ca453761d6d2af91e70f9e";
    interface Host {
        boolean idle(); boolean ready(); boolean touch(android.view.MotionEvent event);
        void opened(AlertDialog dialog); void closed(AlertDialog dialog);
    }
    private final Activity activity;
    private final Host host;
    private final Handler handler=new Handler();
    private boolean registered;
    private final SharedPreferences lease;
    private AlertDialog updating;
    private final Runnable release=this::releaseReservation;
    private void releaseReservation() {
        lease.edit().putLong("updater.until",0).commit();
        if(updating!=null) { updating.dismiss(); updating=null; }
    }
    private final BroadcastReceiver receiver=new BroadcastReceiver() {
        public void onReceive(Context c,Intent i) {
            if(!trusted()) return;
            String nonce=i.getStringExtra("nonce"), hash=i.getStringExtra("sha256"); int version=i.getIntExtra("version",-1);
            if(nonce==null || !nonce.matches("[a-f0-9-]{36}") || hash==null || !hash.matches("[a-f0-9]{64}") || version<5) return;
            if((PREFIX+"PREPARE").equals(i.getAction()) && updating==null && host.idle()) {
                if(!lease.edit().putLong("updater.until",SystemClock.elapsedRealtime()+90000).putInt("updater.target",version).commit()) return;
                showReservation();
                reply("PREPARED",nonce,version,hash);
            } else if((PREFIX+"PROBE").equals(i.getAction()) && host.ready()) {
                try { if(activity.getPackageManager().getPackageInfo("com.ian.frame",0).versionCode==version) reply("HEALTH",nonce,version,hash); }
                catch(Exception e) { /* Readiness is never inferred from an unparsed version. */ }
            }
        }
    };
    FrameUpdaterBridge(Activity activity,Host host) {
        this.activity=activity; this.host=host; lease=activity.getSharedPreferences("updater.activity",0);
        try {
            int target=lease.getInt("updater.target",0);
            if(target>0 && activity.getPackageManager().getPackageInfo("com.ian.frame",0).versionCode>=target)
                lease.edit().putLong("updater.until",0).commit();
        } catch(Exception e) { /* An unverified version cannot clear a reservation. */ }
    }
    private void showReservation() {
        if(updating!=null) return;
        final AlertDialog dialog=new AlertDialog(activity) {
            public boolean dispatchTouchEvent(android.view.MotionEvent event) { return host.touch(event) || super.dispatchTouchEvent(event); }
        };
        updating=dialog; dialog.setTitle("Updating Frame");
        dialog.setMessage("An explicitly approved update is ready. Frame will return to Photos after installation.");
        dialog.setCancelable(false); dialog.setButton(-2,"Disable updater",(d,w)-> {
            activity.sendBroadcast(new Intent(PREFIX+"DISABLE").setPackage(AGENT),PERMISSION);
            release.run();
        });
        dialog.setOnDismissListener(d -> host.closed(dialog));
        dialog.show(); host.opened(dialog);
        handler.postDelayed(release,Math.max(1,lease.getLong("updater.until",0)-SystemClock.elapsedRealtime()));
    }
    private void reply(String action,String nonce,int version,String hash) {
        activity.sendBroadcast(new Intent(PREFIX+action).setPackage(AGENT).putExtra("nonce",nonce).putExtra("version",version).putExtra("sha256",hash),PERMISSION);
    }
    boolean trusted() {
        try {
            PackageInfo info=activity.getPackageManager().getPackageInfo(AGENT,PackageManager.GET_SIGNATURES);
            if(info.signatures==null || info.signatures.length!=1) return false;
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest(info.signatures[0].toByteArray());
            StringBuilder hex=new StringBuilder(); for(byte b:bytes) hex.append(String.format(java.util.Locale.US,"%02x",b&255));
            return CERT.equals(hex.toString());
        } catch(Exception e) { return false; }
    }
    void resume() {
        if(registered || !trusted()) return;
        IntentFilter f=new IntentFilter(); f.addAction(PREFIX+"PREPARE"); f.addAction(PREFIX+"PROBE");
        activity.registerReceiver(receiver,f,PERMISSION,null); registered=true;
        if(FrameUpdateGate.reserved(lease.getLong("updater.until",0),SystemClock.elapsedRealtime())) showReservation();
    }
    void pause() {
        if(registered) { activity.unregisterReceiver(receiver); registered=false; }
        handler.removeCallbacks(release);
        if(updating!=null) { updating.dismiss(); updating=null; }
    }
    void menu() {
        if(trusted()) {
            try { activity.startActivity(new Intent().setClassName(AGENT,AGENT+".BootstrapActivity")); return; }
            catch(Exception e) { /* Missing/inaccessible agent remains off. */ }
        }
        new AlertDialog.Builder(activity).setTitle("Updater OFF · bootstrap required")
            .setMessage("The restricted companion is not activated. It needs separate package-signing approval, owner-present installation, trusted HTTPS and an actual root check. Until then, updates require confirmed manual installation.")
            .setPositiveButton("Close",null).show();
    }
}
