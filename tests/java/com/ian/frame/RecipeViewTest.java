package com.ian.frame;
import android.content.*;import android.graphics.*;import android.view.*;import android.widget.*;import org.json.*;import java.nio.file.*;import java.util.*;
public final class RecipeViewTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static Object field(Object o,String n)throws Exception{java.lang.reflect.Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
 public static void main(String[] args)throws Exception{
  JSONObject catalog=new JSONObject(new String(Files.readAllBytes(Paths.get(args[0])),"UTF-8"));JSONArray recipes=catalog.getJSONArray("recipes");
  for(int i=0;i<recipes.length();i++)for(int[] v:new int[][]{{768,1100},{568,850},{320,540}})for(float font:new float[]{1,1.5f,2})for(int turn=0;turn<2;turn++){
   Context c=new Context();c.getResources().getDisplayMetrics().scaledDensity=font;ImageView image=new ImageView(c);image.setImageBitmap(new Bitmap(384,200));JSONObject r=recipes.getJSONObject(i);
   int[] callback={-1};ResponsiveRecipeView view=new ResponsiveRecipeView(c,r,image,0xffeeeeee,0xffbbbbbb,0,p->callback[0]=p);
   int w=v[turn],h=v[1-turn];view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));view.layout(0,0,w,h);
   ResponsiveRecipeLayout.Plan plan=(ResponsiveRecipeLayout.Plan)field(view,"plan");View text=(View)field(view,"text");TextView next=(TextView)field(view,"next");StringBuilder restored=new StringBuilder();
   for(int page=0;page<plan.pages.size();page++){Canvas canvas=new Canvas();text.draw(canvas);check(canvas.textDraws>0,"actual production onDraw did not draw text");check(text.getContentDescription().toString().contains(plan.pages.get(page).displayText()),"accessible text missing");restored.append(plan.pages.get(page).text);check(callback[0]==page,"actual page callback");if(page+1<plan.pages.size())next.performClick();}
   check(restored.toString().contains(r.getJSONArray("steps").optString(0)),"actual view loses method");check(image.getWidth()>=100||w<400,"actual photo width");
  }
  JSONObject geometry=new JSONObject(new String(Files.readAllBytes(Paths.get(args[1])),"UTF-8"));java.lang.reflect.Field values=JSONObject.class.getDeclaredField("values");values.setAccessible(true);
  for(Object key:((Map<?,?>)values.get(geometry)).keySet()){
   String hash=key.toString();WeeklyLayout.Panel[] panels=WeeklyLayout.resolve("",hash,1280,800);check(panels!=null&&WeeklyLayout.valid(panels,1280,800),"verified partition");
   List<WeeklyLayout.Placement> placements=WeeklyLayout.flow(panels,768,1090,1);check(!placements.isEmpty(),"current legacy must reflow");Set<WeeklyLayout.Panel> seen=new HashSet<>();for(WeeklyLayout.Placement p:placements){seen.add(p.panel);check(p.x>=0&&p.y>=0&&p.x+p.w<=768.01&&p.y+p.h<=1090.01,"panel clipping");if(p.panel.minText>0)check(p.w/p.panel.w*p.panel.minText>=18,"legacy readability");}check(seen.size()==panels.length,"omitted original pixels");
   Context c=new Context();ImageView source=new ImageView(c);source.setImageBitmap(new Bitmap(1280,800));WeeklyPanelView view=new WeeklyPanelView(c,source,panels,0xffffffff);View canvas=(View)field(view,"canvas");canvas.layout(0,0,768,1090);Canvas target=new Canvas();canvas.draw(target);check(target.bitmapDraws>1,"actual panel canvas not reflowed");
   TextView nextPage=(TextView)field(view,"next");TextView counter=(TextView)field(view,"counter");int pages=placements.get(placements.size()-1).page+1;
   for(int n=1;n<pages;n++){nextPage.performClick();target=new Canvas();canvas.draw(target);check(target.bitmapDraws>0,"legacy page draw missing");check(counter.getText().toString().equals((n+1)+" / "+pages),"legacy accessible page control");}
   canvas.layout(0,0,1200,650);target=new Canvas();canvas.draw(target);check(target.bitmapDraws>1,"landscape readable panel layout");
   JSONObject d=geometry.getJSONObject(hash);JSONObject descriptor=new JSONObject().put("version",1).put("sha256",hash).put("width",1280).put("height",800).put("panels",d.getJSONArray("panels"));String body=new JSONObject().put("frame_layout",descriptor).toString();check(WeeklyLayout.resolve(body,hash,1280,800)!=null,"future descriptor");check(WeeklyLayout.resolve(body,hash,1279,800)==null,"wrong dimensions accepted");check(WeeklyLayout.resolve(body,(hash.startsWith("0")?"1":"0")+hash.substring(1),1280,800)==null,"wrong hash accepted");descriptor.put("version","1");check(WeeklyLayout.resolve(new JSONObject().put("frame_layout",descriptor).toString(),hash,1280,800)==null,"string version accepted");descriptor.put("version",1);descriptor.put("url","file:///private");check(WeeklyLayout.resolve(new JSONObject().put("frame_layout",descriptor).toString(),hash,1280,800)==null,"unknown descriptor fields accepted");
  }
  check(WeeklyLayout.resolve("","0".repeat(64),1280,800)==null,"unknown legacy crop");
  System.out.println("PASS actual production recipe view measure/layout/draw/page callbacks and weekly panel Canvas: "+checks+" assertions; 50 recipes × 18 combinations, six complete legacy assets");
 }
}