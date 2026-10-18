package com.ian.frame.updater;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.security.*;
import java.util.jar.*;
import org.json.*;

public final class UpdaterTest {
    static int assertions;
    static File root;
    static final String HASH=String.join("",Collections.nCopies(64,"a"));
    static final Release R=new Release(6,4,HASH);
    interface Attempt { void run() throws Exception; }
    static void check(boolean yes,String label) { assertions++; if(!yes)throw new AssertionError(label); }
    static void rejects(Attempt action,String label) throws Exception { boolean failed=false;try {action.run();}catch(Exception e){failed=true;}check(failed,label); }
    static Journal readJournal(File file) throws Exception { return new Journal(file,d -> {}); }
    static Journal journal(String name) throws Exception { File d=new File(root,name);d.mkdirs();return readJournal(new File(d,"journal")); }
    static JSONObject manifest() throws Exception { return new JSONObject().put("schema",1).put("package",Release.PACKAGE).put("certificate",Release.CERT).put("sha256",HASH).put("version",6).put("size",4); }
    static final class Ports implements Engine.Ports {
        int current=5,downloads,verifies,installs,launches,acks;
        boolean enabled=true,idle=true,healthy=false,failDownload=false,failVerify=false,failInstall=false,failAck=false,cancelDownload=false,cancelGrant=false;
        List<String> phases=new ArrayList<>(); RootInstaller installer;
        public int installed(){return current;}
        public boolean enabled(){return enabled;}
        public void download(Release r)throws Exception { downloads++;if(cancelDownload)enabled=false;if(failDownload)throw new IOException(); }
        public void verify(Release r)throws Exception {verifies++;if(failVerify)throw new SecurityException();}
        public boolean approved(Release r){return true;}
        public boolean idleGrant(Release r){if(cancelGrant)enabled=false;return idle;}
        public void install()throws Exception {installs++;if(installer!=null)installer.install();if(failInstall)throw new IOException();}
        public void launch()throws Exception {launches++;if(installer!=null)installer.launch();}
        public boolean healthy(Release r){return healthy;}
        public void ack(Release r,String phase)throws Exception {acks++;if(failAck)throw new IOException();phases.add(phase);}
    }
    static void stateMachine() throws Exception {
        Journal j=journal("success");Ports p=new Ports();p.enabled=false;
        new Engine(j,p).tick(R,0);check(p.downloads==0 && j.phase.equals("NEW"),"OFF defaults no work");
        p.enabled=true;p.idle=false;new Engine(j,p).tick(R,0);
        check(j.phase.equals("READY") && p.downloads==1 && p.installs==0,"download does not mean installed; active cookbook defers");
        j=readJournal(new File(root,"success/journal"));check(j.phase.equals("READY"),"ready survives restart");
        p.idle=true;
        final File journalFile=new File(root,"success/journal");
        List<List<String>> exec=new ArrayList<>();
        p.installer=new RootInstaller((argv,timeout)-> {
            Journal disk=readJournal(journalFile);check(disk.phase.equals(argv[2].contains("pm install")?"INSTALLING":"INSTALLED"),"journal fsynced before fixed exec");
            check(timeout<=60000,"bounded root timeout");exec.add(Arrays.asList(argv));return "Success";
        });
        new Engine(j,p).tick(R,1000);check(j.phase.equals("UNCERTAIN") && p.installs==1,"exit zero still requires version readback");
        j=readJournal(journalFile);new Engine(j,p).tick(R,2000);check(p.installs==1 && p.launches==0,"uncertain never blindly replayed");
        new Engine(j,p).tick(new Release(7,4,HASH),3000);check(j.version==6 && p.installs==1,"new offer cannot bypass unresolved install");
        p.current=-1;new Engine(j,p).tick(R,4000);check(j.phase.equals("UNCERTAIN"),"unknown readback retains uncertainty");
        p.current=6;new Engine(j,p).tick(R,5000);check(p.launches==1 && p.phases.contains("installed") && !p.phases.contains("healthy"),"installed separate from health; deterministic relaunch");
        j=readJournal(journalFile);new Engine(j,p).tick(R,5001);check(p.launches==1,"relaunch backoff survives process restart");
        p.healthy=true;new Engine(j,p).tick(R,65000);check(j.phase.equals("HEALTHY") && p.phases.contains("healthy"),"readiness ack required");
        new Engine(j,p).tick(R,130000);check(p.installs==1 && p.launches==1,"healthy release never reinstalled");
        check(exec.size()==2 && exec.get(0).equals(Arrays.asList("/system/xbin/su","-c","/system/bin/pm install -r /data/user/0/com.ian.frame.updater/files/staged.apk")),"actual production fixed install argv recorded; no root executed");
        check(exec.get(1).get(2).equals("/system/bin/am start -W -n com.ian.frame/.MainActivity --ez updater.home true"),"fixed HOME target, no interpolation");
        new Engine(j,p).tick(new Release(5,4,HASH),140000);check(j.version==6,"downgrade ignored");
        new Engine(j,p).tick(new Release(6,4,String.join("",Collections.nCopies(64,"b"))),140000);check(j.phase.equals("HOLD"),"same version different hash held");
        Ports newer=new Ports();newer.current=6;new Engine(j,newer).tick(new Release(7,4,HASH),150000);check(j.version==7 && newer.installs==1,"explicit later approval accepted only after readback");
    }
    static void failures() throws Exception {
        Journal j=journal("backoff"); Ports p=new Ports();p.failDownload=true;Engine e=new Engine(j,p);
        e.tick(R,0);check(j.downloads==1 && j.next==60000,"first bounded backoff");
        e.tick(R,59999);check(p.downloads==1,"no tight retry");
        j=readJournal(new File(root,"backoff/journal"));e=new Engine(j,p);e.tick(R,60000);check(j.downloads==2 && j.next==180000,"restart preserves retry budget");
        e.tick(R,180000);e.tick(R,9999999);check(j.phase.equals("HOLD") && p.downloads==3 && p.installs==0,"three attempts then manual hold");
        check(Engine.backoff(100)==3600000,"maximum backoff bounded");
        for(String mode:Arrays.asList("verify","cancelDownload","cancelGrant","ack","install")) {
            j=journal(mode);p=new Ports();
            p.failVerify=mode.equals("verify");p.cancelDownload=mode.equals("cancelDownload");p.cancelGrant=mode.equals("cancelGrant");p.failAck=mode.equals("ack");p.failInstall=mode.equals("install");
            try{new Engine(j,p).tick(R,0);}catch(Exception expected){}
            if(mode.equals("install")) {check(j.phase.equals("UNCERTAIN") && p.installs==1,"nonzero installer held");p.failInstall=false;new Engine(j,p).tick(R,1000000);check(p.installs==1,"no nonzero replay");}
            else check(p.installs==0,"fail closed at "+mode);
        }
        j=journal("revoked");p=new Ports();new Engine(j,p).tick(null,0);check(p.downloads==0,"revoked index no work");
        j=journal("parse-corrupt");Files.write(new File(root,"parse-corrupt/journal").toPath(),"broken".getBytes("UTF-8"));
        rejects(()->readJournal(new File(root,"parse-corrupt/journal")),"corrupt journal not reset");
        File syncFile=new File(root,"sync-failure");
        Journal syncJournal=new Journal(syncFile,d -> {
            Properties disk=new Properties();try(InputStream in=new FileInputStream(syncFile)){disk.load(in);}
            if("INSTALLING".equals(disk.getProperty("phase"))) throw new IOException("directory fsync unavailable");
        });
        Ports syncPorts=new Ports();rejects(()->new Engine(syncJournal,syncPorts).tick(R,0),"failed install-journal directory sync aborts root");
        check(syncPorts.installs==0,"no root exec before durable journal");
        Journal syncedRestart=readJournal(syncFile);new Engine(syncedRestart,syncPorts).tick(R,999999);
        check(syncPorts.installs==0 && syncedRestart.phase.equals("UNCERTAIN"),"uncertain durable boundary holds even if root never began");
        RootInstaller noRoot=new RootInstaller((argv,timeout)->"2000");check(!noRoot.check(),"no root means no silent path");
        RootInstaller yesRoot=new RootInstaller((argv,timeout)-> {check(Arrays.equals(argv,new String[]{"/system/xbin/su","-c","/system/bin/id -u"}),"fixed bootstrap probe");return "0";});check(yesRoot.check(),"probe only exact uid 0");
    }
    static void recoveryAndGate() throws Exception {
        Journal j=journal("offline-recovery");Ports p=new Ports();new Engine(j,p).tick(R,0);
        j=readJournal(new File(root,"offline-recovery/journal"));p.current=6;p.failAck=true;
        new Engine(j,p).recover(1);check(p.launches==1 && p.installs==1 && j.phase.equals("INSTALLED"),"cold process readback relaunches even with network unavailable");
        new Engine(j,p).recover(60001);new Engine(j,p).recover(120001);new Engine(j,p).recover(180001);
        check(p.launches==3 && p.installs==1,"relaunch bounded independently of one install attempt");
        p.healthy=true;p.failAck=false;new Engine(j,p).recover(180002);check(j.phase.equals("HEALTHY"),"separate health eventually acknowledged");
        p.enabled=false;new Engine(j,p).recover(999999);check(p.launches==3,"disabled reconciliation has no root effects");
        for(String tab:Arrays.asList("Cookbook","Meal Plan","Photos")) for(boolean foreground:new boolean[]{false,true})
            for(boolean dialogs:new boolean[]{false,true}) for(boolean editing:new boolean[]{false,true}) {
                boolean expected=tab.equals("Photos")&&foreground&&!dialogs&&!editing;
                check(com.ian.frame.FrameUpdateGate.idle(foreground,tab,dialogs,editing,300001,1)==expected,"actual production interaction gate");
            }
        check(!com.ian.frame.FrameUpdateGate.idle(true,"Photos",false,false,300000,1),"five full idle minutes required");
        check(!com.ian.frame.FrameUpdateGate.idle(true,"Photos",false,false,0,1),"clock reset no idle grant");
        check(com.ian.frame.FrameUpdateGate.reserved(90001,1),"reservation survives recreation");
        check(!com.ian.frame.FrameUpdateGate.reserved(90002,1),"stale/reboot reservation bounded");
        check(!com.ian.frame.FrameUpdateGate.reserved(1,1),"reservation expiry deterministic");
    }
    static void manifests() throws Exception {
        check(Release.parse(manifest().toString()).version==6,"exact approved schema");
        Object[][] mutations={{"version",5.5},{"version","6"},{"version",true},{"version",4},{"version",2147483648L},{"size",0},{"size",Release.MAX_BYTES+1},{"certificate",HASH},{"package","evil"},{"schema",2},{"sha256","../evil"},{"url","https://evil"},{"command","id"}};
        for(Object[] m:mutations)rejects(()->Release.parse(manifest().put((String)m[0],m[1]).toString()),"manifest reject "+m[0]+"="+m[1]);
        check(Release.parse(manifest().put("version",5.0).toString()).version==5,"Android normalizes integral double on serialization");
        rejects(()->Release.parse(manifest().toString().replace("\"version\":6","\"version\":5.0")),"raw decimal must remain rejected");
        rejects(()->Release.parse(manifest().toString()+"{}"),"trailing JSON");
        rejects(()->Release.parse(String.join("",Collections.nCopies(2049," "))),"manifest size limit");
    }
    static void crypto(String unsigned) throws Exception {
        File apk=new File(unsigned);Release real=new Release(5,(int)apk.length(),ApkVerifier.hex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(apk.toPath()))));
        ApkVerifier.bytes(apk,real);check(true,"real APK hash/size verified");
        rejects(()->ApkVerifier.signedEntries(apk,Release.CERT),"unsigned real API23 APK cryptographically rejected");
        rejects(()->ApkVerifier.bytes(apk,new Release(5,real.size,HASH)),"wrong hash rejected");
        File bad=new File(root,"bad-entry.apk");
        try(JarOutputStream out=new JarOutputStream(new FileOutputStream(bad))) { out.putNextEntry(new JarEntry("../classes.dex"));out.write(1);out.closeEntry(); }
        rejects(()->ApkVerifier.signedEntries(bad,Release.CERT),"APK traversal rejected");
        File partial=new File(root,"partial.apk");Files.write(partial.toPath(),new byte[]{1});rejects(()->ApkVerifier.bytes(partial,real),"partial APK rejected");
    }
    public static void main(String[] args)throws Exception {
        root=new File(args[0]);root.mkdirs();manifests();stateMachine();failures();recoveryAndGate();crypto(args[1]);TransportTest.run(root);
        System.out.println("PASS updater: "+assertions+" assertions; production core/journal/crypto/transport; root exec RECORD ONLY");
    }
}
