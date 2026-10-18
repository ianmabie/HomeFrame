package com.ian.frame;
import java.nio.file.*;import java.util.*;import org.json.*;import android.content.*;import android.graphics.*;import android.view.*;import android.widget.*;
public final class WeeklyLargePrintTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static Object field(Object o,String n)throws Exception{java.lang.reflect.Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
 static int[][] views={{768,1090},{768,1000},{768,900},{568,850},{320,540},{1248,624},{1200,650},{736,960},{272,210}};
 static void coverage(WeeklyLayout.Panel panel,List<WeeklyLayout.Placement> flow){
  TreeSet<Float> edges=new TreeSet<>();edges.add(panel.x);edges.add(panel.x+panel.w);
  for(WeeklyLayout.Placement p:flow)if(p.panel==panel){edges.add(p.sourceX);edges.add(p.sourceX+p.sourceW);}
  Float previous=null;
  for(float edge:edges){if(previous!=null&&edge-previous>.01){float x=(previous+edge)/2;List<float[]> intervals=new ArrayList<>();
   for(WeeklyLayout.Placement p:flow)if(p.panel==panel&&p.sourceX<=x&&p.sourceX+p.sourceW>=x)intervals.add(new float[]{p.sourceY,p.sourceY+p.sourceH});
   intervals.sort((a,b)->Float.compare(a[0],b[0]));float end=panel.y;
   for(float[] interval:intervals){check(interval[0]<=end+.02,"gap in source pixels");end=Math.max(end,interval[1]);}check(end>=panel.y+panel.h-.02,"incomplete source height");
  }previous=edge;}
 }
 public static void main(String[] args)throws Exception{
  JSONObject registry=new JSONObject(new String(Files.readAllBytes(Paths.get(args[0])),"UTF-8"));java.lang.reflect.Field values=JSONObject.class.getDeclaredField("values");values.setAccessible(true);
  for(Object key:((Map<?,?>)values.get(registry)).keySet()){
   WeeklyLayout.Panel[] panels=WeeklyLayout.resolve("",key.toString(),1280,800);
   for(int[] viewport:views)for(float font:new float[]{1,1.25f,1.5f,2}){
    int w=viewport[0],h=viewport[1];List<WeeklyLayout.Placement> flow=WeeklyLayout.flow(panels,w,h,font);check(!flow.isEmpty(),"recognized image shrank to FIT fallback");
    for(WeeklyLayout.Panel panel:panels)coverage(panel,flow);
    for(WeeklyLayout.Placement p:flow){
     check(p.x>=-.02&&p.y>=-.02&&p.x+p.w<=w+.02&&p.y+p.h<=h+.02,"destination tile out of bounds");
     check(p.sourceX>=p.panel.x-.02&&p.sourceY>=p.panel.y-.02&&p.sourceX+p.sourceW<=p.panel.x+p.panel.w+.02&&p.sourceY+p.sourceH<=p.panel.y+p.panel.h+.02,"source tile out of bounds");
     float scale=p.w/p.sourceW;check(Math.abs(scale-p.h/p.sourceH)<.001,"nonuniform tile scaling");
     if(p.panel.minText>0)check(scale*p.panel.minText>=18*font-.001,"large print below 18sp");
     if(p.zoom){
      check(p.panelIndex>=0,"missing panel identity");
      for(WeeklyLayout.Placement q:flow)if(q.panel==p.panel&&q.zoom&&q.row==p.row&&q.column==p.column+1){float overlap=p.sourceX+p.sourceW-q.sourceX;check(overlap>=Math.min(p.sourceW*.5f,96*font/scale)-.03,"insufficient horizontal reading overlap");}
      for(WeeklyLayout.Placement q:flow)if(q.panel==p.panel&&q.zoom&&q.column==p.column&&q.row==p.row+1){float overlap=p.sourceY+p.sourceH-q.sourceY;check(overlap>=Math.min(p.sourceH*.5f,96*font/scale)-.03,"insufficient vertical reading overlap");}
     }
    }
    Context c=new Context();c.getResources().getDisplayMetrics().scaledDensity=font;ImageView image=new ImageView(c);image.setImageBitmap(new Bitmap(1280,800));String[] state={""};
    WeeklyPanelView view=new WeeklyPanelView(c,image,panels,0xffffffff,state[0],a->state[0]=a);View canvas=(View)field(view,"canvas");canvas.layout(0,0,w,h);
    TextView next=(TextView)field(view,"next"),previous=(TextView)field(view,"previous"),counter=(TextView)field(view,"counter");int pages=flow.get(flow.size()-1).page+1;
    for(int page=0;page<pages;page++){
     check((Integer)field(view,"page")==page,"next control skipped content");Canvas target=new Canvas();canvas.draw(target);check(target.bitmapDraws>0,"actual canvas omitted page");
     if(flow.get(0).zoom){check((counter.getText().toString().contains("Large print")||counter.getText().toString().contains("Zoom")),"large-print label missing");check(counter.getContentDescription().toString().contains("read text at edges"),"overlap instructions missing");}
     check(WeeklyLayout.restore(flow,state[0],panels)==page,"callback source anchor does not restore page");
     if(page+1<pages)next.performClick();
    }
    for(int page=pages-2;page>=0;page--){previous.performClick();check((Integer)field(view,"page")==page,"previous control skipped content");}
   }
   // Actual page1 -> Activity session roundtrip -> recreated orientation preserves
   // the exact logical source point, even when grouping/tile counts change.
   Context c=new Context();c.getResources().getDisplayMetrics().scaledDensity=1.5f;ImageView image=new ImageView(c);image.setImageBitmap(new Bitmap(1280,800));String[] state={""};
   WeeklyPanelView view=new WeeklyPanelView(c,image,panels,-1,"",a->state[0]=a);((View)field(view,"canvas")).layout(0,0,768,1090);((TextView)field(view,"next")).performClick();check((Integer)field(view,"page")==1,"page1 setup");String anchor=state[0];
   String identity="recipe-card:/media/"+key+".png";MainActivity activity=new MainActivity();@SuppressWarnings("unchecked") Map<String,String> saved=(Map<String,String>)field(activity,"weeklyPages");saved.put(identity,anchor);saved.put("different-content","4:900:500");
   java.lang.reflect.Method capture=MainActivity.class.getDeclaredMethod("session");capture.setAccessible(true);FrameSession session=(FrameSession)capture.invoke(activity);session.recipePage=7;
   FrameSession decoded=FrameSession.decode(session.encode());check(decoded!=null&&decoded.weeklyPages.get(identity).equals(anchor)&&decoded.recipePage==7,"weekly/Cookbook state isolation");
   MainActivity recreatedActivity=new MainActivity();java.lang.reflect.Method restore=MainActivity.class.getDeclaredMethod("restoreSession",FrameSession.class);restore.setAccessible(true);restore.invoke(recreatedActivity,decoded);
   @SuppressWarnings("unchecked") Map<String,String> restored=(Map<String,String>)field(recreatedActivity,"weeklyPages");check(restored.get(identity).equals(anchor)&&restored.size()==2,"Activity weekly identity restoration");
   WeeklyPanelView rotated=new WeeklyPanelView(c,image,panels,-1,restored.get(identity),a->state[0]=a);((View)field(rotated,"canvas")).layout(0,0,1200,650);
   List<WeeklyLayout.Placement> rotatedFlow=WeeklyLayout.flow(panels,1200,650,1.5f);check((Integer)field(rotated,"page")==WeeklyLayout.restore(rotatedFlow,anchor,panels),"rotation reset logical content");check(state[0].equals(anchor),"reflow replaced source anchor");
   ((View)field(rotated,"canvas")).layout(0,0,768,1090);check((Integer)field(rotated,"page")==1,"rotation back lost original page1");
   check(WeeklyLayout.restore(rotatedFlow,"999:NaN:Infinity",panels)==0,"invalid anchor not clamped");
   String[] old=Arrays.copyOf(session.encode(),14);FrameSession legacy=FrameSession.decode(old);check(legacy!=null&&legacy.weeklyPages.isEmpty()&&legacy.recipePage==7,"old session decoder broken");
  }
  // Future descriptor with measured 17px eyebrow must zoom at portrait width.
  WeeklyLayout.Panel[] future={new WeeklyLayout.Panel(0,0,450,730,0),new WeeklyLayout.Panel(0,730,450,70,15),new WeeklyLayout.Panel(450,0,830,800,17)};
  List<WeeklyLayout.Placement> futureFlow=WeeklyLayout.flow(future,768,1090,1);check(!futureFlow.isEmpty()&&futureFlow.get(0).zoom,"17px future eyebrow falsely fitted");for(WeeklyLayout.Placement p:futureFlow)if(p.panel.minText>0)check(p.w/p.sourceW*p.panel.minText>=17.999,"future typography shrank");
  System.out.println("PASS weekly large print, controls, full pixel coverage and session restoration: "+checks+" assertions; six assets × nine viewports × fonts 1/1.25/1.5/2; future 17px typography");
 }
}
