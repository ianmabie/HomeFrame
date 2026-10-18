package com.ian.frame;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import org.json.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/** Production preference policy, matrix geometry and real Activity decode/action path. */
public final class PhotoRotationTest {
    static int checks;
    static void check(boolean ok,String why) { checks++; if(!ok) throw new AssertionError(why); }
    static void near(float a,float b,String why) { check(Math.abs(a-b)<.002f,why+": "+a+" expected "+b); }
    static final String A="/media/"+String.join("",Collections.nCopies(64,"a"))+".jpg";
    static final String B="/media/"+String.join("",Collections.nCopies(64,"b"))+".jpg";
    static JSONObject card(String id,String path) { return new JSONObject().put("id",id).put("type","image").put("image_path",path); }
    static final class Prefs implements InvocationHandler {
        final Map<String,Object> values=new HashMap<>(); final Set<String> writes=new HashSet<>();
        final SharedPreferences prefs=(SharedPreferences)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{SharedPreferences.class},this);
        final SharedPreferences.Editor editor=(SharedPreferences.Editor)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{SharedPreferences.Editor.class},this);
        public Object invoke(Object p,Method m,Object[] a) {
            String n=m.getName();
            if(n.equals("edit")) return editor;
            if(n.startsWith("get")) return values.containsKey(a[0])?values.get(a[0]):a[1];
            if(n.startsWith("put")) { values.put((String)a[0],a[1]);writes.add((String)a[0]);return editor; }
            if(n.equals("commit")) return true;
            return null;
        }
        Prefs reload() { Prefs p=new Prefs();p.values.putAll(values);return p; }
    }
    static Object call(MainActivity a,String name,Class<?>[] types,Object...args)throws Exception {
        Method m=MainActivity.class.getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(a,args);
    }
    static Field field(String n)throws Exception { Field f=MainActivity.class.getDeclaredField(n);f.setAccessible(true);return f; }
    static void policy() {
        Prefs p=new Prefs();
        p.values.put("display.night",true);p.values.put("display.nightStart",1320);p.values.put("display.nightEnd",420);
        p.values.put("display.nightLevel",.1f);p.values.put("display.idle",true);p.values.put("display.idleTimeout",300000L);p.values.put("display.idleLevel",.4f);
        p.values.put("display.orientation",0);p.values.put("server","source");p.values.put("read_token","sentinel");p.values.put("photo_id","family-one");
        Map<String,Object> before=new HashMap<>(p.values);
        JSONObject a=card("family-one",A), other=card("family-two",A), replacement=card("family-one",B);
        check(PhotoRotation.read(p.prefs,a)==0,"new photo upright");
        for(int expected:new int[]{1,2,3,0}) {
            check(PhotoRotation.rotate(p.prefs,a)==expected,"four clockwise quarter turns");
            p=p.reload();check(PhotoRotation.read(p.prefs,a)==expected,"fresh preferences reload persists angle");
            check(PhotoRotation.read(p.prefs,other)==0,"same asset on different card isolated");
            check(PhotoRotation.read(p.prefs,replacement)==0,"replacement asset under same card starts upright");
            check(PhotoRotation.read(p.prefs,card("family-one",A).put("title","metadata edit").put("revision",45))==expected,"non-image metadata update retains angle");
        }
        PhotoRotation.rotate(p.prefs,a);
        check(PhotoRotation.read(p.reload().prefs,a)==1,"old asset keeps own angle if returned later");
        for(JSONObject excluded:new JSONObject[]{card("recipe-mon",A),card("sample-recipe-1",A),card("cookbook-one",A),card("clock",A).put("type","clock"),card("family-one","/media/mutable.jpg"),card("family-one","/cookbook/assets/"+A.substring(7,71)+".png")}) {
            int size=p.values.size();check(PhotoRotation.key(excluded).isEmpty(),"no identity for recipe or mutable path");
            check(PhotoRotation.rotate(p.prefs,excluded)==0 && p.values.size()==size,"excluded card never written");
        }
        for(Map.Entry<String,Object> e:before.entrySet()) check(e.getValue().equals(p.values.get(e.getKey())),"display/source/selection untouched "+e.getKey());
        for(String key:p.writes) check(key.startsWith("photo.rotation."),"separate local preference namespace");
        p.values.put(PhotoRotation.key(a),90);check(PhotoRotation.read(p.prefs,a)==0,"invalid stored degrees rejected; values are quarter turns");
        p.values.put(PhotoRotation.key(a),-1);check(PhotoRotation.read(p.prefs,a)==0,"negative corruption upright");
    }
    static void geometry(float[] m,int w,int h,int vw,int vh,int turn) {
        float minX=Float.MAX_VALUE,minY=minX,maxX=-minX,maxY=-minX;
        for(int x:new int[]{0,w}) for(int y:new int[]{0,h}) {
            float px=m[0]*x+m[1]*y+m[2],py=m[3]*x+m[4]*y+m[5];
            minX=Math.min(minX,px);maxX=Math.max(maxX,px);minY=Math.min(minY,py);maxY=Math.max(maxY,py);
            check(px>=-.002f && px<=vw+.002f && py>=-.002f && py<=vh+.002f,"all rotated corners inside viewport");
        }
        float rw=turn%2==0?w:h,rh=turn%2==0?h:w,scale=Math.min(vw/rw,vh/rh);
        near(maxX-minX,rw*scale,"quarter-turn width swap and fit");near(maxY-minY,rh*scale,"quarter-turn height swap and fit");
        near(minX+maxX,vw,"horizontally centered");near(minY+maxY,vh,"vertically centered");
        near((float)Math.hypot(m[0],m[3]),scale,"uniform x scale");near((float)Math.hypot(m[1],m[4]),scale,"uniform y scale");
        check(Math.abs(maxX-minX-vw)<.002 || Math.abs(maxY-minY-vh)<.002,"FIT_CENTER fills limiting axis");
    }
    static void matrices() {
        for(int[] img:new int[][]{{1200,800},{800,1200},{640,640},{4000,1000},{1,100}})
            for(int[] view:new int[][]{{1280,800},{800,1280},{360,640},{640,360}})
                for(int turn=0;turn<4;turn++) geometry(PhotoRotation.fit(img[0],img[1],view[0],view[1],turn),img[0],img[1],view[0],view[1],turn);
        float[] clockwise=PhotoRotation.fit(1200,800,800,1200,1);
        check(clockwise[1]<0 && clockwise[3]>0,"90 degrees clockwise in screen coordinates");
    }
    static final class Host extends MainActivity {
        final Path dir;final Prefs prefs;
        Host(Path d,Prefs p) {dir=d;prefs=p;}
        public java.io.File getFilesDir() {return dir.toFile();}
        public SharedPreferences getPreferences(int mode) {return prefs.prefs;}
    }
    @SuppressWarnings("unchecked") static void rendering(Path root)throws Exception {
        Prefs p=new Prefs();JSONObject card=card("family-one",A),other=card("family-two",B);
        Host a=new Host(Files.createTempDirectory(root,"photo-render-"),p);
        try {
            java.io.File file=(java.io.File)call(a,"imageFile",new Class[]{String.class},A);
            BufferedImage pixels=new BufferedImage(3000,2000,BufferedImage.TYPE_INT_RGB);ImageIO.write(pixels,"png",file);
            byte[] original=Files.readAllBytes(file.toPath());
            field("cards").set(a,new JSONArray().put(card).put(other));field("photoId").set(a,"family-one");
            field("index").setInt(a,0);
            FrameSettings.Runtime runtime=(FrameSettings.Runtime)field("displayRuntime").get(a);runtime.lastTouch=123;runtime.wakeUntil=456;
            PhotoControls controls=(PhotoControls)field("photoControls").get(a);controls.show(500);
            int decodes=BitmapFactory.pixelDecodes;
            PhotoImageView view=(PhotoImageView)call(a,"photoImage",new Class[]{JSONObject.class},card);
            view.layout(0,0,800,1280);
            check(view.getScaleType()==ImageView.ScaleType.MATRIX,"actual Photos view uses rotation-aware fit matrix");
            check(BitmapFactory.pixelDecodes==decodes+1,"existing cached sampled decode used once");
            check(view.getDrawable().getIntrinsicWidth()==750 && view.getDrawable().getIntrinsicHeight()==500,"3000x2000 sampled to bounded 750x500");
            check(BitmapFactory.lastSample==4 && BitmapFactory.lastConfig==Bitmap.Config.RGB_565 && !BitmapFactory.lastScaled,"bounded RGB565 density-independent decode retained");
            Object bitmap=((List<?>)field("bitmaps").get(a)).get(0);
            for(int turn:new int[]{1,2,3,0}) {
                call(a,"rotateSelectedPhoto",new Class[0]);
                check(PhotoRotation.read(p.prefs,card)==turn && PhotoRotation.read(p.prefs,other)==0,"real action rotates only selected identity");
                float[] m=new float[9];view.getImageMatrix().getValues(m);geometry(m,750,500,800,1280,turn);
                check(((List<?>)field("bitmaps").get(a)).size()==1 && ((List<?>)field("bitmaps").get(a)).get(0)==bitmap,"no rotation bitmap copies or retained decode growth");
            }
            check(BitmapFactory.pixelDecodes==decodes+1,"quarter turns never decode again");
            check(runtime.lastTouch==123 && runtime.wakeUntil==456,"rotation/render does not fabricate touch or reset idle/wake");
            check(controls.visible && controls.hideAt==12500,"rotation preserves controls session/deadline");
            check(field("photoId").get(a).equals("family-one") && field("index").getInt(a)==0,"selected photo unchanged");
            check(a.getRequestedOrientation()==-1,"photo action never rotates screen");
            check(Arrays.equals(original,Files.readAllBytes(file.toPath())),"source cached bytes unchanged");
            call(a,"rotateSelectedPhoto",new Class[0]);
            PhotoImageView fresh=(PhotoImageView)call(a,"photoImage",new Class[]{JSONObject.class},card);fresh.layout(0,0,1280,800);
            float[] m=new float[9];fresh.getImageMatrix().getValues(m);geometry(m,750,500,1280,800,1);
            field("tab").set(a,"Meal Plan");call(a,"rotateSelectedPhoto",new Class[0]);check(PhotoRotation.read(p.prefs,card)==1,"Meal Plan cannot invoke action");
            field("tab").set(a,"Cookbook");call(a,"rotateSelectedPhoto",new Class[0]);check(PhotoRotation.read(p.prefs,card)==1,"Cookbook cannot invoke action");
            ImageView plain=(ImageView)call(a,"image",new Class[]{String.class,boolean.class},A,false);
            check(!(plain instanceof PhotoImageView) && plain.getScaleType()==ImageView.ScaleType.FIT_CENTER,"ordinary recipe/Meal Plan path remains unrotated FIT_CENTER");
            call(a,"releaseImages",new Class[0]);
            check(view.getDrawable()==null && fresh.getDrawable()==null && plain.getDrawable()==null,"existing detach path clears all image references");
            check(((List<?>)field("bitmaps").get(a)).isEmpty() && ((List<?>)field("imageViews").get(a)).isEmpty(),"release lists empty");
        } finally { ((ExecutorService)field("worker").get(a)).shutdownNow(); }
        Host cold=new Host(Files.createTempDirectory(root,"photo-cold-"),p.reload());
        try { check(PhotoRotation.read(cold.getPreferences(0),card)==1,"new Activity private prefs recover rotation"); }
        finally { ((ExecutorService)field("worker").get(cold)).shutdownNow(); }
    }
    public static void main(String[] args)throws Exception { policy();matrices();rendering(Paths.get(args[0]));System.out.println("Photo rotation: "+checks+" assertions passed"); }
}
