package com.ian.frame.updater;

import java.io.*;
import java.util.*;

/** Independent, fsynced install journal. A corrupt journal is a hold, never a reset. */
public final class Journal {
    public interface DirectorySync { void sync(File directory) throws IOException; }
    public static final DirectorySync ANDROID_SYNC=directory -> {
        java.io.FileDescriptor fd=null;
        try {
            fd=android.system.Os.open(directory.getAbsolutePath(),android.system.OsConstants.O_RDONLY,0);
            android.system.Os.fsync(fd);
        } catch(android.system.ErrnoException e) { throw new IOException("Journal directory sync failed",e); }
        finally { if(fd!=null) try { android.system.Os.close(fd); } catch(android.system.ErrnoException e) { throw new IOException("Journal close failed",e); } }
    };
    public interface Write { void run() throws IOException; }
    public interface Publication { void run(Write write) throws IOException; }
    private Publication publication=write -> write.run();
    void fence(Publication publication) { this.publication=publication; }
    private final File file;
    private final DirectorySync directorySync;
    public String phase="NEW", hash="";
    public int version=0, size=0, downloads=0, installs=0, launches=0, highwater=4;
    public long next=0;
    public Journal(File file, DirectorySync directorySync) throws IOException {
        this.file=file; this.directorySync=directorySync;
        if(!file.exists()) return;
        try(FileInputStream in=new FileInputStream(file)) {
            Properties p=new Properties(); p.load(in);
            phase=p.getProperty("phase"); hash=p.getProperty("hash");
            version=Integer.parseInt(p.getProperty("version")); size=Integer.parseInt(p.getProperty("size"));
            downloads=Integer.parseInt(p.getProperty("downloads")); installs=Integer.parseInt(p.getProperty("installs"));
            launches=Integer.parseInt(p.getProperty("launches")); highwater=Integer.parseInt(p.getProperty("highwater")); next=Long.parseLong(p.getProperty("next"));
            if(!Arrays.asList("NEW","FETCH","READY","INSTALLING","UNCERTAIN","INSTALLED","HEALTHY","HOLD").contains(phase)
               || downloads<0 || downloads>3 || installs<0 || installs>1 || launches<0 || launches>3 || next<0 || highwater<4
               || (version!=0 && (version!=highwater || new Release(version,size,hash)==null))
               || (version==0 && (!hash.equals("") || !phase.equals("NEW") || highwater!=4))) throw new IOException("Invalid journal");
        } catch(Exception e) { throw new IOException("Updater journal requires manual inspection"); }
    }
    public void save() throws IOException { publication.run(this::saveOwned); }
    private void saveOwned() throws IOException {
        Properties p=new Properties(); p.setProperty("phase",phase); p.setProperty("hash",hash);
        p.setProperty("version",""+version); p.setProperty("size",""+size); p.setProperty("downloads",""+downloads);
        p.setProperty("installs",""+installs); p.setProperty("launches",""+launches); p.setProperty("highwater",""+highwater); p.setProperty("next",""+next);
        File tmp=new File(file.getParentFile(),file.getName()+".tmp");
        try(FileOutputStream out=new FileOutputStream(tmp)) { p.store(out,"Restricted updater journal"); out.getFD().sync(); }
        if(!tmp.renameTo(file)) throw new IOException("Journal publication failed");
        directorySync.sync(file.getParentFile());
    }
}
