package com.ian.frame.updater;

import java.io.*;
import java.util.*;
import java.util.jar.*;
import java.security.*;
import java.security.cert.Certificate;
import android.content.pm.*;

/** API23 v1/JAR cryptographic verification, followed by framework package parsing.
 * PackageManager archive signatures alone do NOT prove every entry was signed. */
public final class ApkVerifier {
    public static String hex(byte[] bytes) {
        StringBuilder out=new StringBuilder(); for(byte b:bytes) out.append(String.format(java.util.Locale.US,"%02x",b&255)); return out.toString();
    }
    public static void bytes(File file, Release release) throws Exception {
        if(file.length()!=release.size || (!file.getCanonicalFile().getParentFile().equals(file.getParentFile().getCanonicalFile()) || !file.getCanonicalFile().getName().equals(file.getName()))) throw new IOException("APK size/path rejected");
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(file)) { byte[] b=new byte[65536]; int n; while((n=in.read(b))!=-1) hash.update(b,0,n); }
        if(!hex(hash.digest()).equals(release.hash)) throw new IOException("APK hash rejected");
    }
    public static void signedEntries(File file, String pinned) throws Exception {
        long deadline=android.os.SystemClock.elapsedRealtime()+30000;
        Set<String> names=new HashSet<>(); long total=0; int count=0; boolean dex=false, manifest=false;
        try(JarFile jar=new JarFile(file,true)) {
            Enumeration<JarEntry> entries=jar.entries(); byte[] buffer=new byte[32768];
            while(entries.hasMoreElements()) {
                JarEntry entry=entries.nextElement(); String name=entry.getName();
                if(android.os.SystemClock.elapsedRealtime()>deadline || ++count>4096 || !names.add(name) || name.startsWith("/") || name.contains("\\") || Arrays.asList(name.split("/")).contains("..")) throw new SecurityException("ZIP rejected");
                if(entry.isDirectory()) continue;
                try(InputStream in=jar.getInputStream(entry)) {
                    int n; while((n=in.read(buffer))!=-1) { total+=n; if(android.os.SystemClock.elapsedRealtime()>deadline || total>128L*1024*1024) throw new SecurityException("Expanded APK limit"); }
                }
                // Only v1 signature metadata may be unsigned, never arbitrary META-INF payloads.
                if(name.equals("META-INF/MANIFEST.MF") || name.matches("META-INF/[A-Za-z0-9_-]+\\.(SF|RSA|DSA|EC)")) continue;
                Certificate[] chain=entry.getCertificates();
                if(chain==null || chain.length!=1 || !hex(MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded())).equals(pinned)) throw new SecurityException("Unsigned/wrong signer entry");
                if(name.equals("classes.dex")) dex=true; if(name.equals("AndroidManifest.xml")) manifest=true;
            }
        }
        if(!dex || !manifest) throw new SecurityException("APK missing required entries");
    }
    public static void verify(File file, Release r, PackageManager pm) throws Exception {
        bytes(file,r); signedEntries(file,Release.CERT);
        PackageInfo info=pm.getPackageArchiveInfo(file.getAbsolutePath(),PackageManager.GET_SIGNATURES);
        if(info==null || !Release.PACKAGE.equals(info.packageName) || info.versionCode!=r.version
           || info.signatures==null || info.signatures.length!=1
           || !hex(MessageDigest.getInstance("SHA-256").digest(info.signatures[0].toByteArray())).equals(Release.CERT)) throw new SecurityException("APK identity rejected");
    }
}
