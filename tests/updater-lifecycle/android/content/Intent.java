package android.content;
import java.util.*;
public class Intent {
 String action; public String pkg; Map<String,Object> extras=new HashMap<>();
 public Intent(){} public Intent(String a){action=a;} public Intent(Context c,Class<?> cls){}
 public String getAction(){return action;} public Intent setPackage(String p){pkg=p;return this;}
 public Intent setClassName(String p,String c){pkg=p;return this;}
 public Intent putExtra(String k,String v){extras.put(k,v);return this;}
 public Intent putExtra(String k,int v){extras.put(k,v);return this;}
 public String getStringExtra(String k){return (String)extras.get(k);}
 public int getIntExtra(String k,int v){Object n=extras.get(k);return n instanceof Integer?(Integer)n:v;}
}
