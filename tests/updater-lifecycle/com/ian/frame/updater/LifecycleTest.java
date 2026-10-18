package com.ian.frame.updater;
import android.content.*;import java.io.*;import java.net.*;import javax.net.ssl.*;import java.security.cert.Certificate;import java.util.*;import java.util.concurrent.*;import com.ian.frame.BridgeHarness;
/** Production Service + Engine + Journal + Bridge. Framework/transport/verification ports
 * are deterministic host shims; installer is record only. No TLS/crypto success claim. */
public class LifecycleTest {
 static File dir;static int checks;static volatile Release offer=new Release(6,4,String.join("",Collections.nCopies(64,"a")));
 static final List<String> acks=new CopyOnWriteArrayList<>();static volatile int installs;static volatile boolean failPoll;static long clock=System.currentTimeMillis();
 static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 static String json(Release r){return r==null?"null":"{\"schema\":1,\"package\":\"com.ian.frame\",\"certificate\":\""+Release.CERT+"\",\"version\":"+r.version+",\"size\":"+r.size+",\"sha256\":\""+r.hash+"\"}";}
 static class Connection extends HttpsURLConnection {
  ByteArrayOutputStream body=new ByteArrayOutputStream();Connection(URL u){super(u);}public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public String getCipherSuite(){return "host-port";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}
  public int getResponseCode(){if(url.getPath().equals("/v1/release")&&failPoll)return 503;if(url.getPath().equals("/v1/ack"))acks.add(body.toString());return 200;}
  public InputStream getInputStream()throws IOException{return new ByteArrayInputStream((url.getPath().equals("/v1/release")?json(offer):"test").getBytes("UTF-8"));}public int getContentLength(){return 4;}public OutputStream getOutputStream(){return body;}
 }
 static class Agent extends AgentService {
  volatile CountDownLatch entered,exit;volatile int verifies;
  long now(){return clock;}
  boolean trusted(){return true;}
  File stageFile(){return new File(dir,"staged.apk");}
  Journal journal()throws Exception{return new Journal(new File(dir,"journal.properties"),d->{});}
  void download(Transport t,Release r,File f){}
  void verify(File f,Release r)throws Exception{verifies++;if(entered!=null){entered.countDown();boolean done=false;while(!done){try{exit.await();done=true;}catch(InterruptedException ignored){}}}}
  RootInstaller rootInstaller(){return new RootInstaller((argv,timeout)->{if(argv[2].contains("pm install")){check(journal().phase.equals("INSTALLING"),"durable before submission");installs++;}return "Success";});}
 }
 static Agent agent(){Agent a=new Agent();a.onCreate();return a;}
 static void waitDone(Agent a)throws Exception{java.lang.reflect.Field f=AgentService.class.getDeclaredField("running");f.setAccessible(true);long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);while(f.getBoolean(a)&&System.nanoTime()<end)Thread.sleep(10);check(!f.getBoolean(a),"worker exited");}
 static void reset(String name)throws Exception{dir=new File(dir.getParentFile(),name);dir.mkdirs();Context.prefs.clear();Context.sent.clear();acks.clear();installs=0;failPoll=false;offer=new Release(6,4,String.join("",Collections.nCopies(64,"a")));android.content.pm.PackageManager.installed=5;new Context().getSharedPreferences("updater",0).edit().putBoolean("updater.enabled",true).putBoolean("updater.rootVerified",true).putString("updater.endpoint","https://updates.example").putString("updater.token",String.join("",Collections.nCopies(32,"t"))).commit();Context.delivery=Context::deliver;}
 static void overlap()throws Exception {
  reset("overlap");BridgeHarness b=new BridgeHarness();b.resume();Agent old=agent();old.entered=new CountDownLatch(1);old.exit=new CountDownLatch(1);old.onStartCommand(null,0,1);check(old.entered.await(2,TimeUnit.SECONDS),"old verify blocked");long start=System.nanoTime();old.onDestroy();check(System.nanoTime()-start<TimeUnit.MILLISECONDS.toNanos(200),"destroy does not join UI");clock+=60001;Agent next=agent();next.onStartCommand(null,0,2);Thread.sleep(200);
  boolean overlapped=next.verifies!=0;old.exit.countDown();waitDone(old);waitDone(next);next.onDestroy();b.pause();check(!overlapped,"replacement must wait for old noninterruptible verification");Journal j=next.journal();check(j.installs==1&&j.phase.equals("UNCERTAIN"),"cancelled old worker cannot overwrite unresolved install");check(installs==1,"single recorded install across Service instances");
 }
 static void cancelSubmittedInstall()throws Exception {
  reset("submitted");BridgeHarness b=new BridgeHarness();b.resume();CountDownLatch started=new CountDownLatch(1),exit=new CountDownLatch(1);
  Agent old=new Agent(){RootInstaller rootInstaller(){return new RootInstaller((argv,t)->{if(argv[2].contains("pm install")){installs++;started.countDown();boolean done=false;while(!done){try{exit.await();done=true;}catch(InterruptedException ignored){}}}return "Success";});}};
  old.onCreate();old.onStartCommand(null,0,1);check(started.await(2,TimeUnit.SECONDS),"recorded submission blocked");
  Agent next=agent();next.onStartCommand(null,0,2);Thread.sleep(100);check(next.verifies==0,"new generation waits even before old destroy");
  long start=System.nanoTime();old.onDestroy();check(System.nanoTime()-start<TimeUnit.MILLISECONDS.toNanos(200),"cancel does not join submitted installer");exit.countDown();waitDone(old);waitDone(next);
  check(next.journal().installs==1&&next.journal().phase.equals("UNCERTAIN"),"new generation retains unresolved submission");check(installs==1,"cancelled submitted install never replayed");next.onDestroy();b.pause();
 }
 static void revokeDuringGrant()throws Exception {
  for(String change:Arrays.asList("revoke","hash","size","version","unavailable")){
   reset("revoke-"+change);BridgeHarness b=new BridgeHarness();b.resume();Agent a=agent();CountDownLatch prepared=new CountDownLatch(1);final Intent[] pending={null};Context.delivery=i->{if(i.getAction().endsWith("PREPARED")){pending[0]=i;prepared.countDown();}else Context.deliver(i);};a.onStartCommand(null,0,1);check(prepared.await(2,TimeUnit.SECONDS),"PREPARED delayed in real bridge wiring");
   if(change.equals("revoke"))offer=null;if(change.equals("hash"))offer=new Release(6,4,String.join("",Collections.nCopies(64,"b")));if(change.equals("size"))offer=new Release(6,5,offer.hash);if(change.equals("version"))offer=new Release(7,4,offer.hash);if(change.equals("unavailable"))failPoll=true;
   Context.deliver(pending[0]);waitDone(a);a.onDestroy();b.pause();check(installs==0,"postgrant policy "+change+" prevents submission");check(a.journal().installs==0,"no durable install attempt for "+change);
  }
 }
 static void healthFreshness()throws Exception {
  reset("health");BridgeHarness b=new BridgeHarness();b.resume();Agent a=agent();Journal j=a.journal();j.version=6;j.highwater=6;j.size=4;j.hash=offer.hash;j.installs=1;j.phase="UNCERTAIN";j.save();android.content.pm.PackageManager.installed=6;offer=new Release(7,4,offer.hash);
  final Intent[] old={null},prepared={null};final List<Intent> probes=new CopyOnWriteArrayList<>();Context.delivery=i->{if(i.getAction().endsWith("PROBE")){probes.add(i);if(i.getIntExtra("version",0)==7){if(old[0]!=null)Context.deliver(old[0]);
   Context.deliver(new Intent(AgentService.PREFIX+"HEALTH").putExtra("nonce",i.getStringExtra("nonce")).putExtra("version",6).putExtra("sha256",i.getStringExtra("sha256")));
   Context.deliver(new Intent(AgentService.PREFIX+"HEALTH").putExtra("nonce",i.getStringExtra("nonce")).putExtra("version",7).putExtra("sha256",String.join("",Collections.nCopies(64,"b"))));
   if(prepared[0]!=null)Context.deliver(new Intent(AgentService.PREFIX+"HEALTH").putExtra("nonce",prepared[0].getStringExtra("nonce")).putExtra("version",7).putExtra("sha256",i.getStringExtra("sha256")));
   return;}}if(i.getAction().endsWith("PREPARED"))prepared[0]=i;if(i.getAction().endsWith("HEALTH"))old[0]=i;Context.deliver(i);};
  // Installer models readback at N+1 without executing any process.
  Agent installing=new Agent(){RootInstaller rootInstaller(){return new RootInstaller((argv,t)->{if(argv[2].contains("pm install")){installs++;android.content.pm.PackageManager.installed=offer.version;}return "Success";});}};a.onDestroy();a=installing;a.onCreate();a.cycle();
  check(probes.size()>=2,"recover N then tick/recover N+1");check(!probes.get(0).getStringExtra("nonce").equals(probes.get(1).getStringExtra("nonce")),"fresh perprobe challenge");check(!acks.stream().anyMatch(s->s.contains("7")&&s.contains("healthy")),"delayed N health never acknowledges N+1");check(!a.journal().phase.equals("HEALTHY"),"N+1 requires its own response");
  Context.delivery=Context::deliver;a.cycle();check(a.journal().phase.equals("HEALTHY"),"new N+1 response succeeds");
  b.pause();offer=new Release(8,4,offer.hash);b=new BridgeHarness();b.resume();b.ready=false;
  a.cycle();check(!a.journal().phase.equals("HEALTHY"),"unready consecutive release must wait");
  b.ready=true;b.pause();int before=Context.sent.size();Context.deliver(new Intent(AgentService.PREFIX+"PROBE").putExtra("nonce",java.util.UUID.randomUUID().toString()).putExtra("version",8).putExtra("sha256",offer.hash));check(Context.sent.size()==before,"paused bridge cannot answer health");
  b.resume();a.cycle();check(a.journal().phase.equals("HEALTHY")&&installs==2,"consecutive release needs fresh resumed reply without reinstall");a.onDestroy();b.pause();
 }
 static void gatewayRevoke(String endpoint,String operator,String certificate)throws Exception {
  reset("real-gateway-revoke");
  // Isolated process trusts only the existing public CPython test certificate.
  // Production Transport still enforces TLS certificate/hostname checks.
  java.security.KeyStore trust=java.security.KeyStore.getInstance(java.security.KeyStore.getDefaultType());trust.load(null,null);
  try(InputStream in=new FileInputStream(certificate)){trust.setCertificateEntry("public-test-fixture",java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(in));}
  TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tm.init(trust);
  SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(null,tm.getTrustManagers(),null);HttpsURLConnection.setDefaultSSLSocketFactory(ssl.getSocketFactory());
  new Context().getSharedPreferences("updater",0).edit().putString("updater.endpoint",endpoint).putString("updater.token",String.join("",Collections.nCopies(32,"d"))).commit();
  BridgeHarness b=new BridgeHarness();b.resume();Agent a=agent();CountDownLatch ready=new CountDownLatch(1);final Intent[] pending={null};
  Context.delivery=i->{if(i.getAction().endsWith("PREPARED")){pending[0]=i;ready.countDown();}else Context.deliver(i);};
  a.onStartCommand(null,0,1);check(ready.await(3,TimeUnit.SECONDS),"real HTTPS approval reached delayed PREPARED");
  HttpURLConnection revoke=(HttpURLConnection)new URL(operator+"/v1/revoke").openConnection(Proxy.NO_PROXY);revoke.setConnectTimeout(1000);revoke.setReadTimeout(1000);revoke.setRequestMethod("POST");revoke.setDoOutput(true);revoke.setRequestProperty("Authorization","Bearer "+String.join("",Collections.nCopies(32,"o")));revoke.setFixedLengthStreamingMode(2);
  try(OutputStream out=revoke.getOutputStream()){out.write("{}".getBytes("UTF-8"));}check(revoke.getResponseCode()==200,"actual concurrent loopback operator revoke");revoke.disconnect();
  Context.deliver(pending[0]);waitDone(a);a.onDestroy();b.pause();check(installs==0&&a.journal().installs==0,"real gateway revoke prevents durable/new root submission");
 }
 public static void main(String[] args)throws Exception {
  dir=new File(args[0],"initial");dir.mkdirs();
  if(args[1].equals("gateway")){gatewayRevoke(args[2],args[3],args[4]);}
  else {
   URL.setURLStreamHandlerFactory(p->p.equals("https")?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Connection(u);}protected URLConnection openConnection(URL u,Proxy p){return new Connection(u);}}:null);
   if(args[1].equals("overlap")){overlap();cancelSubmittedInstall();}
   if(args[1].equals("revoke"))revokeDuringGrant();
   if(args[1].equals("health"))healthFreshness();
  }
  System.out.println("PASS production Service/Bridge "+args[1]+": "+checks+" assertions; host trust/verification seams; root RECORD ONLY");
 }
}
