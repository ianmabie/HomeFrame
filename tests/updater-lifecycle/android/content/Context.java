package android.content;
import java.util.*;import java.lang.reflect.*;
public class Context {
 public static final String POWER_SERVICE="power",ALARM_SERVICE="alarm";
 public static final Map<String,Map<String,Object>> prefs=new HashMap<>();
 static final Map<BroadcastReceiver,IntentFilter> receivers=new LinkedHashMap<>();
 public static java.util.function.Consumer<Intent> delivery=i->deliver(i);
 public static final List<Intent> sent=new ArrayList<>();
 public static void deliver(Intent i){Map<BroadcastReceiver,IntentFilter> copy; synchronized(receivers){copy=new LinkedHashMap<>(receivers);}for(Map.Entry<BroadcastReceiver,IntentFilter> e:copy.entrySet())if(e.getValue().actions.contains(i.getAction()))e.getKey().onReceive(new Context(),i);}
 public SharedPreferences getSharedPreferences(String name,int mode){
  Map<String,Object> values; synchronized(prefs){values=prefs.computeIfAbsent(name,k->new java.util.concurrent.ConcurrentHashMap<>());}
  final Map<String,Object> v=values; final Object[] editor={null};
  editor[0]=Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{SharedPreferences.Editor.class},(o,m,a)->{String n=m.getName();if(n.startsWith("put")){v.put((String)a[0],a[1]);return editor[0];}if(n.equals("commit"))return true;if(n.equals("apply"))return null;throw new UnsupportedOperationException(n);});
  return (SharedPreferences)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{SharedPreferences.class},(o,m,a)->{String n=m.getName();if(n.equals("edit"))return editor[0];if(n.startsWith("get"))return v.getOrDefault(a[0],a[1]);throw new UnsupportedOperationException(n);});
 }
 public Object getSystemService(String n){return n.equals(POWER_SERVICE)?new android.os.PowerManager():new android.app.AlarmManager();}
 public Intent registerReceiver(BroadcastReceiver r,IntentFilter f,String permission,android.os.Handler h){if(!"com.ian.frame.permission.UPDATER".equals(permission))throw new AssertionError("signature permission");synchronized(receivers){receivers.put(r,f);}return null;}
 public void unregisterReceiver(BroadcastReceiver r){synchronized(receivers){receivers.remove(r);}}
 public void sendBroadcast(Intent i,String permission){if(!"com.ian.frame.permission.UPDATER".equals(permission))throw new AssertionError("permission");synchronized(sent){sent.add(i);}delivery.accept(i);}
 public android.content.pm.PackageManager getPackageManager(){return new android.content.pm.PackageManager();}
 public void startActivity(Intent i){}
 public java.io.File getFilesDir(){throw new UnsupportedOperationException();}
}
