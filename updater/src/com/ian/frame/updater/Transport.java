package com.ian.frame.updater;

import javax.net.ssl.*;
import java.net.*;
import java.io.*;
import org.json.*;

/** HTTPS only, platform trust + hostname validation, no redirects/proxy/auth sharing. */
public final class Transport {
    private final String base, token;
    public Transport(String base, String token) throws Exception {
        URI uri=new URI(base);
        if(!"https".equals(uri.getScheme()) || uri.getHost()==null || uri.getRawUserInfo()!=null
           || uri.getRawQuery()!=null || uri.getRawFragment()!=null || !(uri.getRawPath()==null || uri.getRawPath().isEmpty())
           || token==null || !token.matches("[A-Za-z0-9_-]{32,256}")) throw new IOException("Dedicated HTTPS configuration required");
        this.base=base; this.token=token;
    }
    private HttpsURLConnection open(String path) throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)new URL(base+path).openConnection(Proxy.NO_PROXY);
        c.setInstanceFollowRedirects(false); c.setConnectTimeout(10000); c.setReadTimeout(10000);
        c.setRequestProperty("Authorization","Bearer "+token); c.setRequestProperty("Accept-Encoding","identity");
        return c;
    }
    private void check(HttpsURLConnection c) throws Exception {
        if(c.getResponseCode()!=200 || (c.getContentEncoding()!=null && !"identity".equals(c.getContentEncoding()))) throw new IOException("Update response rejected");
    }
    public Release poll() throws Exception {
        HttpsURLConnection c=open("/v1/release");
        try {
            check(c); long deadline=android.os.SystemClock.elapsedRealtime()+15000; ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()) { int b; while((b=in.read())!=-1) { if(android.os.SystemClock.elapsedRealtime()>deadline || out.size()>=2048) throw new IOException("Manifest limit"); out.write(b); } }
            String text=out.toString("UTF-8"); return text.equals("null")?null:Release.parse(text);
        } finally { c.disconnect(); }
    }
    public void download(Release r, File target, java.util.concurrent.Callable<Boolean> active) throws Exception {
        download(r,target,active,write -> write.run());
    }
    public void download(Release r, File target, java.util.concurrent.Callable<Boolean> active, Journal.Publication publication) throws Exception {
        if(!active.call()) throw new IOException("Download cancelled");
        File part=new File(target.getParentFile(),"download.part"); publication.run(() -> part.delete());
        if(target.getParentFile().getUsableSpace()<3L*Release.MAX_BYTES) throw new IOException("Insufficient staging space");
        HttpsURLConnection c=open("/v1/apk/"+r.hash+".apk");
        try {
            check(c);
            if(c.getContentLength()!=r.size || c.getHeaderField("Content-Range")!=null) throw new IOException("APK length/range rejected");
            long deadline=android.os.SystemClock.elapsedRealtime()+120000; int size=0;
            try(InputStream in=c.getInputStream(); FileOutputStream out=new FileOutputStream(part)) {
                byte[] b=new byte[65536]; int n;
                while((n=in.read(b))!=-1) {
                    if(!active.call() || android.os.SystemClock.elapsedRealtime()>deadline || (size+=n)>r.size) throw new IOException("Download cancelled/limited");
                    final int count=n; publication.run(() -> out.write(b,0,count));
                }
                if(size!=r.size) throw new IOException("Partial APK"); publication.run(() -> out.getFD().sync());
            }
            ApkVerifier.bytes(part,r);
            if(!active.call()) throw new IOException("Download cancelled");
            publication.run(() -> { if(!part.renameTo(target)) throw new IOException("Staging publication failed"); });
        } finally { c.disconnect(); part.delete(); }
    }
    public void ack(Release r, String phase) throws Exception {
        HttpsURLConnection c=open("/v1/ack");
        try {
            byte[] body=new JSONObject().put("sha256",r.hash).put("version",r.version).put("phase",phase).toString().getBytes("UTF-8");
            c.setRequestMethod("POST"); c.setDoOutput(true); c.setFixedLengthStreamingMode(body.length); c.setRequestProperty("Content-Type","application/json");
            try(OutputStream out=c.getOutputStream()) { out.write(body); } check(c);
        } finally { c.disconnect(); }
    }
}
