package com.ian.frame.updater;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;

/** Separate UID/process survives com.ian.frame replacement. No network listener. */
public class AgentService extends Service {
    static final String PERMISSION="com.ian.frame.permission.UPDATER", PREFIX="com.ian.frame.updater.";
    private static final java.util.concurrent.locks.ReentrantLock CYCLE=new java.util.concurrent.locks.ReentrantLock();
    private static final Object GENERATION_LOCK=new Object();
    private static volatile long latestGeneration;
    private long generation;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile boolean running, destroyed;
    private long pollDelay=60000;
    private static final class Challenge {
        final String nonce=java.util.UUID.randomUUID().toString();
        final Release release;
        volatile boolean answered;
        Challenge(Release release) { this.release=release; }
        boolean matches(Intent i) {
            return nonce.equals(i.getStringExtra("nonce")) && release.version==i.getIntExtra("version",-1)
                && release.hash.equals(i.getStringExtra("sha256"));
        }
    }
    private volatile Challenge preparation, health;
    private SharedPreferences prefs;
    private final BroadcastReceiver bridge=new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            if(!enabled()) return;
            Challenge prepared=preparation, probe=health;
            if((PREFIX+"PREPARED").equals(i.getAction()) && prepared!=null && prepared.matches(i)) prepared.answered=true;
            if((PREFIX+"HEALTH").equals(i.getAction()) && probe!=null && probe.matches(i)) probe.answered=true;
        }
    };
    public void onCreate() {
        super.onCreate(); synchronized(GENERATION_LOCK) { generation=++latestGeneration; } prefs=getSharedPreferences("updater",0);
        IntentFilter f=new IntentFilter(); f.addAction(PREFIX+"PREPARED"); f.addAction(PREFIX+"HEALTH");
        registerReceiver(bridge,f,PERMISSION,null);
    }
    private boolean enabled() { return !destroyed && generation==latestGeneration && !Thread.currentThread().isInterrupted() && prefs.getBoolean("updater.enabled",false) && prefs.getBoolean("updater.rootVerified",false) && trusted(); }
    private void active() throws IOException { if(!enabled()) throw new IOException("Cycle cancelled"); }
    private void persist(Journal.Write write) throws IOException {
        synchronized(GENERATION_LOCK) { active(); write.run(); }
    }
    public int onStartCommand(Intent intent,int flags,int id) {
        if(!enabled()) { stopSelf(); return START_NOT_STICKY; }
        if(running) return START_STICKY;
        running=true;
        Notification n=new Notification.Builder(this).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Frame updater").setContentText("Approved updates only · tap for status / disable")
            .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,BootstrapActivity.class),0)).build();
        startForeground(14,n);
        worker.execute(() -> {
            boolean acquired=false;
            PowerManager.WakeLock wake=null;
            try {
                // Waiting happens only on a worker. A replacement cannot read the
                // journal/stage until the cancelled predecessor actually exits.
                CYCLE.lockInterruptibly(); acquired=true; active();
                wake=((PowerManager)getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"FrameUpdater:bounded-cycle");
                wake.acquire(240000); cycle();
                persist(() -> prefs.edit().putInt("updater.failures",0).commit()); pollDelay=60000;
            } catch(Exception e) {
                if(enabled()) {
                    try {
                        int failures=Math.min(7,prefs.getInt("updater.failures",0)+1);
                        persist(() -> prefs.edit().putInt("updater.failures",failures).commit()); pollDelay=Engine.backoff(failures);
                        status("Unavailable or held; no install retry without journal readback");
                    } catch(IOException cancelled) { /* A replacement owns all future writes. */ }
                }
            } finally {
                if(wake!=null && wake.isHeld()) wake.release();
                if(acquired) CYCLE.unlock();
                running=false;
                synchronized(GENERATION_LOCK) {
                    if(enabled()) {
                        AlarmManager alarms=(AlarmManager)getSystemService(ALARM_SERVICE);
                        alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,SystemClock.elapsedRealtime()+pollDelay,
                            PendingIntent.getService(this,0,new Intent(this,AgentService.class),PendingIntent.FLAG_UPDATE_CURRENT));
                    }
                }
                stopSelf();
            }
        });
        return START_STICKY;
    }
    private void status(String text) throws IOException { persist(() -> prefs.edit().putString("updater.status",text).commit()); }
    private void message(String action, Challenge challenge) {
        Release r=challenge.release;
        Intent i=new Intent(PREFIX+action).setPackage(Release.PACKAGE).putExtra("nonce",challenge.nonce).putExtra("version",r.version).putExtra("sha256",r.hash);
        sendBroadcast(i,PERMISSION);
    }
    // Package-private ports keep lifecycle tests on the real Service wiring.
    // The framework constructs only the public no-argument production Service.
    long now() { return System.currentTimeMillis(); }
    boolean trusted() { return Trust.ready(this); }
    File stageFile() throws Exception {
        File stage=new File(getFilesDir(),"staged.apk");
        if(!stage.getCanonicalFile().equals(new File(RootInstaller.STAGE).getCanonicalFile())) throw new IOException("Unsupported private storage path");
        return stage;
    }
    Journal journal() throws Exception { return new Journal(new File(getFilesDir(),"journal.properties"),Journal.ANDROID_SYNC); }
    RootInstaller rootInstaller() { return new RootInstaller(new RootInstaller.ProductionExec(start -> {
        // Fence process creation only; cancellation on the UI thread never waits
        // for pm/su completion. An already started install remains unresolved.
        synchronized(GENERATION_LOCK) { active(); return start.run(); }
    })); }
    void verify(File stage,Release r) throws Exception { ApkVerifier.verify(stage,r,getPackageManager()); }
    void download(Transport transport,Release r,File stage) throws Exception { transport.download(r,stage,() -> enabled(),this::persist); }
    void cycle() throws Exception {
        final Transport transport=new Transport(prefs.getString("updater.endpoint",""),prefs.getString("updater.token",""));
        active();
        final Journal journal=journal();
        journal.fence(this::persist);
        final RootInstaller root=rootInstaller();
        final File stage=stageFile();
        preparation=null; health=null;
        Engine.Ports ports=new Engine.Ports() {
            public boolean enabled() { return AgentService.this.enabled(); }
            public int installed() throws Exception {
                if(!trusted()) return -1;
                return getPackageManager().getPackageInfo(Release.PACKAGE,0).versionCode;
            }
            public void download(Release r) throws Exception {
                status("Downloading approved release "+r.version);
                AgentService.this.download(transport,r,stage);
            }
            public void verify(Release r) throws Exception { AgentService.this.verify(stage,r); }
            public boolean idleGrant(Release r) throws Exception {
                // Recheck approval immediately before requesting the local UI freeze.
                Release fresh=transport.poll();
                if(!r.sameAs(fresh) || !enabled()) return false;
                Challenge challenge=new Challenge(r); preparation=challenge;
                message("PREPARE",challenge);
                long until=SystemClock.elapsedRealtime()+5000;
                while(enabled() && SystemClock.elapsedRealtime()<until && !challenge.answered) Thread.sleep(50);
                return enabled() && challenge.answered;
            }
            public boolean approved(Release r) throws Exception { return r.sameAs(transport.poll()) && enabled(); }
            public void install() throws Exception {
                if(!enabled()) throw new IOException("Disabled");
                status("Installing; outcome requires installed version readback"); root.install();
            }
            public void launch() throws Exception { active(); root.launch(); }
            public boolean healthy(Release r) throws Exception {
                Challenge challenge=new Challenge(r); health=challenge;
                message("PROBE",challenge); long until=SystemClock.elapsedRealtime()+3000;
                while(enabled() && SystemClock.elapsedRealtime()<until && !challenge.answered) Thread.sleep(50);
                return enabled() && challenge.answered;
            }
            public void ack(Release r,String phase) throws Exception { active(); transport.ack(r,phase); active(); }
        };
        Engine engine=new Engine(journal,ports);
        engine.recover(now());
        final Release release=transport.poll();
        if(release==null) { status("No approved release · "+journal.phase); return; }
        try { engine.tick(release,now()); }
        finally { engine.recover(now()); }
        // Readback follows on next poll even if pm timed out or the service restarted.
        status("Release "+release.version+" · "+journal.phase+" · downloads "+journal.downloads+" / installs "+journal.installs);
    }
    public IBinder onBind(Intent intent) { return null; }
    public void onDestroy() {
        synchronized(GENERATION_LOCK) { destroyed=true; preparation=null; health=null; } unregisterReceiver(bridge); worker.shutdownNow(); super.onDestroy();
    }
}
