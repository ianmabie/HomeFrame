package com.ian.frame;

import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;
import org.json.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ExecutorService;

/** Executable production policy, view matrix assignment and Activity action regression. */
public final class PhotoScaleTest {
    static int checks;
    static void check(boolean ok,String why) { checks++;if(!ok)throw new AssertionError(why); }
    static void near(float a,float b,String why) {check(Math.abs(a-b)<.01f,why+": "+a+" != "+b);}
    static JSONObject card(String id,String path) {return PhotoRotationTest.card(id,path);}
    static void policy() {
        PhotoRotationTest.Prefs p=new PhotoRotationTest.Prefs();
        JSONObject a=card("family-one",PhotoRotationTest.A),other=card("family-two",PhotoRotationTest.A),replacement=card("family-one",PhotoRotationTest.B);
        p.values.put("display.orientation",2);p.values.put("display.night",true);p.values.put("display.nightStart",1320);p.values.put("display.nightEnd",420);
        p.values.put("display.nightLevel",.1f);p.values.put("display.idle",true);p.values.put("display.idleTimeout",300000L);p.values.put("display.idleLevel",.4f);
        p.values.put("server","source");p.values.put("read_token","sentinel");p.values.put("photo_id","family-one");
        p.values.put(PhotoRotation.key(a),3);Map<String,Object> before=new HashMap<>(p.values);
        check(!PhotoScale.read(p.prefs,a),"default Fit");
        PhotoScale.write(p.prefs,a,true);p=p.reload();check(PhotoScale.read(p.prefs,a),"Fill persists through reload");
        check(!PhotoScale.read(p.prefs,other),"same content other card isolated");
        check(!PhotoScale.read(p.prefs,replacement),"replacement starts Fit");
        check(PhotoScale.read(p.prefs,card("family-one",PhotoRotationTest.A).put("title","changed").put("revision",100)),"metadata edits retain Fill");
        PhotoScale.write(p.prefs,other,true);PhotoScale.write(p.prefs,a,false);
        check(!PhotoScale.read(p.reload().prefs,a)&&PhotoScale.read(p.prefs,other),"Fit persists and other photo retains Fill");
        PhotoScale.write(p.prefs,a,true);check(PhotoScale.read(p.prefs,a),"returning original identity recovers its setting");
        for(Object bad:new Object[]{"true",1,0,-1,1L,1f,new Object()}) {
            p.values.put(PhotoScale.key(a),bad);check(!PhotoScale.read(p.prefs,a),"invalid preference type defaults Fit");
        }
        for(JSONObject excluded:new JSONObject[]{null,card("recipe-mon",PhotoRotationTest.A),card("sample-recipe-1",PhotoRotationTest.A),card("cookbook-one",PhotoRotationTest.A),card("clock",PhotoRotationTest.A).put("type","clock"),card("../bad",PhotoRotationTest.A),card("family-one","/media/mutable.jpg"),card("family-one","/cookbook/assets/a.png")}) {
            Map<String,Object> snapshot=new HashMap<>(p.values);
            check(PhotoScale.key(excluded).isEmpty()&&!PhotoScale.read(p.prefs,excluded),"non-photo/invalid identity Fit");
            PhotoScale.write(p.prefs,excluded,true);check(snapshot.equals(p.values),"excluded identity never written");
        }
        for(String k:p.writes)check(k.startsWith("photo.scale."),"only scale namespace written");
        for(String k:before.keySet())check(before.get(k).equals(p.values.get(k)),"rotation/display/source/selection preserved: "+k);
    }
    static void geometry(float[] m,int w,int h,int vw,int vh,int turn,boolean fill) {
        float minX=Float.MAX_VALUE,minY=minX,maxX=-minX,maxY=-minX;
        for(int x:new int[]{0,w})for(int y:new int[]{0,h}) {
            float px=m[0]*x+m[1]*y+m[2],py=m[3]*x+m[4]*y+m[5];
            minX=Math.min(minX,px);maxX=Math.max(maxX,px);minY=Math.min(minY,py);maxY=Math.max(maxY,py);
            if(!fill)check(px>=-.01f&&px<=vw+.01f&&py>=-.01f&&py<=vh+.01f,"Fit shows every source corner");
        }
        float rw=turn%2==0?w:h,rh=turn%2==0?h:w;
        float scale=fill?Math.max(vw/rw,vh/rh):Math.min(vw/rw,vh/rh);
        near(maxX-minX,rw*scale,"rotated width");near(maxY-minY,rh*scale,"rotated height");
        near(minX+maxX,vw,"symmetric horizontal crop/letterbox");near(minY+maxY,vh,"symmetric vertical crop/letterbox");
        near(m[0]*w/2+m[1]*h/2+m[2],vw/2f,"image center x maps to viewport center");
        near(m[3]*w/2+m[4]*h/2+m[5],vh/2f,"image center y maps to viewport center");
        near((float)Math.hypot(m[0],m[3]),scale,"uniform x scale");near((float)Math.hypot(m[1],m[4]),scale,"uniform y scale");
        near(m[0]*m[1]+m[3]*m[4],0,"no shear");
        if(fill) {
            check(minX<=.01f&&minY<=.01f&&maxX>=vw-.01f&&maxY>=vh-.01f,"Fill covers viewport, no letterbox");
            float det=m[0]*m[4]-m[1]*m[3];
            for(int x:new int[]{0,vw})for(int y:new int[]{0,vh}) {
                float sx=(m[4]*(x-m[2])-m[1]*(y-m[5]))/det,sy=(-m[3]*(x-m[2])+m[0]*(y-m[5]))/det;
                check(sx>=-.01f&&sx<=w+.01f&&sy>=-.01f&&sy<=h+.01f,"every viewport corner samples original image");
            }
        }
        check(Math.abs(maxX-minX-vw)<.01f||Math.abs(maxY-minY-vh)<.01f,"one axis exactly fills viewport");
    }
    static float[] matrix(PhotoImageView view) {float[] m=new float[9];view.getImageMatrix().getValues(m);return m;}
    static void views() {
        for(int[] img:new int[][]{{1200,800},{800,1200},{640,640},{4000,1000},{1,100}})
            for(int[] vp:new int[][]{{800,1280},{1280,800},{360,640},{640,360}})
                for(int turn=0;turn<4;turn++)for(boolean fill:new boolean[]{false,true}) {
                    PhotoImageView v=new PhotoImageView(new android.content.Context());
                    v.setTurns(turn);v.setFill(fill);v.layout(0,0,vp[0],vp[1]);v.setImageDrawable(new Drawable(img[0],img[1]));
                    check(v.getScaleType()==ImageView.ScaleType.MATRIX,"production matrix ScaleType");
                    geometry(matrix(v),img[0],img[1],vp[0],vp[1],turn,fill);
                    v.layout(0,0,vp[1],vp[0]);geometry(matrix(v),img[0],img[1],vp[1],vp[0],turn,fill);
                    v.setFill(!fill);geometry(matrix(v),img[0],img[1],vp[1],vp[0],turn,!fill);
                    v.setImageDrawable(null);check(v.getDrawable()==null,"detach safe");v.setFill(fill);
                }
    }
    static void activity(Path root)throws Exception {
        PhotoRotationTest.Prefs p=new PhotoRotationTest.Prefs();JSONObject card=card("family-one",PhotoRotationTest.A),other=card("family-two",PhotoRotationTest.B);
        PhotoRotationTest.Host a=new PhotoRotationTest.Host(Files.createTempDirectory(root,"photo-scale-"),p);
        try {
            java.io.File file=(java.io.File)PhotoRotationTest.call(a,"imageFile",new Class[]{String.class},PhotoRotationTest.A);
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(3000,2000,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",file);
            byte[] original=Files.readAllBytes(file.toPath());
            PhotoRotationTest.field("cards").set(a,new JSONArray().put(card).put(other));PhotoRotationTest.field("photoId").set(a,"family-one");
            FrameSettings.Runtime runtime=(FrameSettings.Runtime)PhotoRotationTest.field("displayRuntime").get(a);runtime.lastTouch=123;runtime.wakeUntil=456;
            PhotoControls controls=(PhotoControls)PhotoRotationTest.field("photoControls").get(a);controls.show(500);
            int decodes=BitmapFactory.pixelDecodes;
            PhotoImageView view=(PhotoImageView)PhotoRotationTest.call(a,"photoImage",new Class[]{JSONObject.class},card);view.layout(0,0,800,1280);
            Object bitmap=((List<?>)PhotoRotationTest.field("bitmaps").get(a)).get(0);
            geometry(matrix(view),750,500,800,1280,0,false);
            for(int turn=0;turn<4;turn++) {
                for(boolean fill:new boolean[]{true,true,false,true,false}) {
                    PhotoRotationTest.call(a,"sizeSelectedPhoto",new Class[]{boolean.class},fill);
                    check(PhotoScale.read(p.prefs,card)==fill&&!PhotoScale.read(p.prefs,other),"real Activity action persists selected photo only");
                    geometry(matrix(view),750,500,800,1280,turn,fill);
                    check(((List<?>)PhotoRotationTest.field("bitmaps").get(a)).size()==1
                        &&((List<?>)PhotoRotationTest.field("bitmaps").get(a)).get(0)==bitmap,"size actions never allocate or retain another bitmap");
                    view.layout(0,0,1280,800);geometry(matrix(view),750,500,1280,800,turn,fill);view.layout(0,0,800,1280);
                }
                PhotoRotationTest.call(a,"sizeSelectedPhoto",new Class[]{boolean.class},true);
                PhotoRotationTest.call(a,"rotateSelectedPhoto",new Class[0]);
                geometry(matrix(view),750,500,800,1280,(turn+1)%4,true);
                check(PhotoScale.read(p.prefs,card),"rotation retains Fill policy");
            }
            PhotoRotationTest.call(a,"sizeSelectedPhoto",new Class[]{boolean.class},true);
            PhotoImageView fresh=(PhotoImageView)PhotoRotationTest.call(a,"photoImage",new Class[]{JSONObject.class},card);fresh.layout(0,0,1280,800);
            geometry(matrix(fresh),750,500,1280,800,0,true);
            for(String tab:new String[]{"Meal Plan","Cookbook"}) {
                PhotoRotationTest.field("tab").set(a,tab);PhotoRotationTest.call(a,"sizeSelectedPhoto",new Class[]{boolean.class},false);
                check(PhotoScale.read(p.prefs,card),"other tabs cannot change photo size");
            }
            PhotoRotationTest.field("tab").set(a,"Photos");
            for(JSONObject excluded:new JSONObject[]{other,card("family-one",PhotoRotationTest.B),card("recipe-mon",PhotoRotationTest.A)}) {
                PhotoRotationTest.field("cards").set(a,new JSONArray().put(excluded));
                PhotoRotationTest.call(a,"sizeSelectedPhoto",new Class[]{boolean.class},true);
                check(PhotoScale.read(p.prefs,card),"changing selected identity cannot reset original Fill");
                if(PhotoScale.key(excluded).isEmpty())check(!PhotoScale.read(p.prefs,excluded),"Activity rejects recipe identity");
            }
            check(PhotoScale.read(p.prefs,other),"selecting another family photo has its own policy");
            check(BitmapFactory.pixelDecodes==decodes+2,"actions never decode; explicit fresh photo uses existing load path");
            check(((List<?>)PhotoRotationTest.field("bitmaps").get(a)).get(0)==bitmap,"actions retain original bitmap");
            check(runtime.lastTouch==123&&runtime.wakeUntil==456&&controls.hideAt==12500&&controls.visible,"actions preserve idle/wake and overlay timers");
            check(a.getRequestedOrientation()==-1&&PhotoRotationTest.field("photoId").get(a).equals("family-one")&&PhotoRotationTest.field("index").getInt(a)==0,"screen orientation and photo/session selection unchanged");
            check(Arrays.equals(original,Files.readAllBytes(file.toPath())),"cached original bytes preserved");
            ImageView plain=(ImageView)PhotoRotationTest.call(a,"image",new Class[]{String.class,boolean.class},PhotoRotationTest.A,false);
            check(!(plain instanceof PhotoImageView)&&plain.getScaleType()==ImageView.ScaleType.FIT_CENTER,"recipe path unaffected");
            PhotoRotationTest.call(a,"releaseImages",new Class[0]);check(view.getDrawable()==null&&fresh.getDrawable()==null&&plain.getDrawable()==null,"existing release detaches views");
            check(((List<?>)PhotoRotationTest.field("bitmaps").get(a)).isEmpty()&&((List<?>)PhotoRotationTest.field("imageViews").get(a)).isEmpty(),"no retained bitmap/view list growth");
        }finally{((ExecutorService)PhotoRotationTest.field("worker").get(a)).shutdownNow();}
    }
    public static void main(String[] args)throws Exception {policy();views();activity(Paths.get(args[0]));System.out.println("Photo scale: "+checks+" assertions passed");}
}
