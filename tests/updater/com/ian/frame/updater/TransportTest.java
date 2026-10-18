package com.ian.frame.updater;

import java.io.*;
import java.net.*;
import java.security.cert.Certificate;
import java.util.*;
import javax.net.ssl.*;
import org.json.JSONObject;

final class TransportTest {
    static int status=200, length; static byte[] body=new byte[0];static String range,encoding;static long readDelay;static Fake last;
    static void response(String value,int code) throws Exception {body=value.getBytes("UTF-8");length=body.length;status=code;range=null;encoding=null;readDelay=0;}
    static final class Fake extends HttpsURLConnection {
        final ByteArrayOutputStream sent=new ByteArrayOutputStream();
        Fake(URL url){super(url);last=this;}
        public void disconnect(){} public boolean usingProxy(){return false;} public void connect(){}
        public String getCipherSuite(){return "test";}public Certificate[] getLocalCertificates(){return null;} public Certificate[] getServerCertificates(){return null;}
        public int getResponseCode(){return status;}public int getContentLength(){return length;}
        public String getHeaderField(String name){return name.equals("Content-Range")?range:null;}
        public String getContentEncoding(){return encoding;}
        public InputStream getInputStream(){return new ByteArrayInputStream(body){
            public synchronized int read(){android.os.SystemClock.now+=readDelay;return super.read();}
            public synchronized int read(byte[] b,int off,int len){android.os.SystemClock.now+=readDelay;return super.read(b,off,len);}
        };}public OutputStream getOutputStream(){return sent;}
    }
    static void run(File root) throws Exception {
        URL.setURLStreamHandlerFactory(protocol -> !protocol.equals("https")?null:new URLStreamHandler(){
            protected URLConnection openConnection(URL u){return new Fake(u);}
            protected URLConnection openConnection(URL u,Proxy p){UpdaterTest.check(p==Proxy.NO_PROXY,"no ambient proxy credentials");return new Fake(u);}
        });
        String token=String.join("",Collections.nCopies(32,"t"));
        for(String url:Arrays.asList("http://example.org","https://user@example.org","https://example.org/../x","https://example.org?x","https://example.org/#x","file:///tmp/x","https://example.org/"))
            UpdaterTest.rejects(()->new Transport(url,token),"strict endpoint "+url);
        UpdaterTest.rejects(()->new Transport("https://updates.example", "read"),"no content token fallback");
        Transport t=new Transport("https://updates.example",token);
        response(UpdaterTest.manifest().toString(),200);UpdaterTest.check(t.poll().version==6,"manifest parsed through transport");
        UpdaterTest.check(!last.getInstanceFollowRedirects() && last.getReadTimeout()==10000 && last.getConnectTimeout()==10000,"timeouts and redirects fixed");
        UpdaterTest.check(last.getRequestProperty("Authorization").equals("Bearer "+token),"dedicated auth header only");
        for(int code:new int[]{301,302,307,308,401,403,404,206,500}){response("null",code);UpdaterTest.rejects(()->t.poll(),"response rejects "+code);}
        response("null",200);UpdaterTest.check(t.poll()==null,"no approved release");
        response(String.join("",Collections.nCopies(2049,"x")),200);UpdaterTest.rejects(()->t.poll(),"bounded manifest transfer");
        response("null",200);readDelay=16000;UpdaterTest.rejects(()->t.poll(),"manifest wall duration limit");
        response("test",200);
        Release r=new Release(6,4,ApkVerifier.hex(java.security.MessageDigest.getInstance("SHA-256").digest(body)));
        File target=new File(root,"transport/staged.apk");target.getParentFile().mkdirs();
        t.download(r,target,()->true);UpdaterTest.check(target.length()==4,"complete staged download");
        for(String mode:Arrays.asList("partial","extra","length","range","encoded","cancel","hash")) {
            response("test",200);
            if(mode.equals("partial"))body=new byte[]{1};if(mode.equals("extra"))body=new byte[5];if(mode.equals("length"))length=5;
            if(mode.equals("range"))range="bytes 0-3/4";if(mode.equals("encoded"))encoding="gzip";
            Release offer=mode.equals("hash")?new Release(6,4,UpdaterTest.HASH):r;
            UpdaterTest.rejects(()->t.download(offer,target,()->!mode.equals("cancel")),"download fail closed "+mode);
            UpdaterTest.check(!new File(target.getParentFile(),"download.part").exists(),"partial removed "+mode);
            UpdaterTest.check(new String(java.nio.file.Files.readAllBytes(target.toPath()),"UTF-8").equals("test"),"previous stage preserved "+mode);
        }
        response("test",200);readDelay=121000;UpdaterTest.rejects(()->t.download(r,target,()->true),"download total duration limit");
        File lowSpace=new File(root,"transport/staged.apk") { public File getParentFile() {return new File(root,"transport") {public long getUsableSpace(){return 0;}};} };
        response("test",200);UpdaterTest.rejects(()->t.download(r,lowSpace,()->true),"free space reserve enforced");
        response("{}",200);t.ack(r,"downloaded");JSONObject ack=new JSONObject(last.sent.toString("UTF-8"));UpdaterTest.check(ack.getString("phase").equals("downloaded"),"authenticated phase ack");
    }
}
