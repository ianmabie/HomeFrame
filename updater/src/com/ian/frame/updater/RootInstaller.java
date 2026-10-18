package com.ian.frame.updater;

import java.io.*;
import java.util.concurrent.*;

/** No network strings, filenames, versions or shell fragments enter these argv.
 * The record-only test seam implements Exec; production always uses ProcessBuilder. */
public final class RootInstaller {
    public static final String STAGE="/data/user/0/com.ian.frame.updater/files/staged.apk";
    static final String[] CHECK={"/system/xbin/su","-c","/system/bin/id -u"};
    static final String[] INSTALL={"/system/xbin/su","-c","/system/bin/pm install -r "+STAGE};
    static final String[] LAUNCH={"/system/xbin/su","-c","/system/bin/am start -W -n com.ian.frame/.MainActivity --ez updater.home true"};
    public interface Exec { String run(String[] argv, long timeoutMs) throws Exception; }
    public interface Start { Process run() throws IOException; }
    public interface Submission { Process start(Start start) throws IOException; }
    public static final class ProductionExec implements Exec {
        private final Submission submission;
        public ProductionExec() { this(start -> start.run()); }
        public ProductionExec(Submission submission) { this.submission=submission; }
        public String run(String[] argv, long timeoutMs) throws Exception {
            final Process process=submission.start(() -> new ProcessBuilder(argv).redirectErrorStream(true).start());
            ExecutorService reader=Executors.newSingleThreadExecutor();
            Future<String> result=reader.submit(() -> {
                ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] b=new byte[1024]; int n;
                try(InputStream in=process.getInputStream()) { while((n=in.read(b))!=-1) { if(out.size()+n>8192) throw new IOException("Root output limit"); out.write(b,0,n); } }
                if(process.waitFor()!=0) throw new IOException("Root operation rejected"); return out.toString("UTF-8").trim();
            });
            try { return result.get(timeoutMs,TimeUnit.MILLISECONDS); }
            finally { process.destroy(); result.cancel(true); reader.shutdownNow(); }
        }
    }
    private final Exec exec;
    public RootInstaller(Exec exec) { this.exec=exec; }
    public boolean check() throws Exception { return "0".equals(exec.run(CHECK.clone(),15000)); }
    public void install() throws Exception { exec.run(INSTALL.clone(),60000); }
    public void launch() throws Exception { exec.run(LAUNCH.clone(),15000); }
}
