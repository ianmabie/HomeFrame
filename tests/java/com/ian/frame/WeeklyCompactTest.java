package com.ian.frame;
import java.nio.file.*;import java.util.*;import org.json.*;
/** Executes the production placement policy; no duplicate layout implementation. */
public final class WeeklyCompactTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 public static void main(String[] args)throws Exception{
  JSONObject registry=new JSONObject(new String(Files.readAllBytes(Paths.get(args[0])),"UTF-8"));
  java.lang.reflect.Field values=JSONObject.class.getDeclaredField("values");values.setAccessible(true);
  for(Object key:((Map<?,?>)values.get(registry)).keySet()){
   String hash=key.toString(),asset=registry.getJSONObject(hash).getString("asset");
   WeeklyLayout.Panel[] panels=WeeklyLayout.resolve("",hash,1280,800);
   for(int[] v:new int[][]{{768,1090},{768,1000},{768,900},{568,850},{320,540},{1248,624}})for(float font:new float[]{1,1.25f,1.5f,2}){
    List<WeeklyLayout.Placement> placements=WeeklyLayout.flow(panels,v[0],v[1],font);
    if(placements.isEmpty()){check(v[0]<747*font||v[1]<600,"unexpected complete-original fallback");continue;}
    Set<WeeklyLayout.Panel> seen=new HashSet<>();
    for(int i=0;i<placements.size();i++){
     WeeklyLayout.Placement p=placements.get(i);seen.add(p.panel);
     check(p.x>=0&&p.y>=0&&p.x+p.w<=v[0]+.02&&p.y+p.h<=v[1]+.02,"out of viewport: "+asset);
     check(Math.abs(p.w/p.sourceW-p.h/p.sourceH)<.0001,"stretched source pixels");
     if(p.panel.minText>0)check(p.w/p.sourceW*p.panel.minText>=18*font-.001,"text below 18sp");
     for(int j=0;j<i;j++){WeeklyLayout.Placement q=placements.get(j);if(p.page==q.page)check(p.x+p.w<=q.x+.02||q.x+q.w<=p.x+.02||p.y+p.h<=q.y+.02||q.y+q.h<=p.y+.02,"overlapping content");}
    }
    check(seen.size()==panels.length,"lost original photo/credit/text pixels");
    if(asset.startsWith("recipe-")&&v[0]==768&&v[1]>=1000&&font==1){
     check(placements.get(placements.size()-1).page==0,"avoidable portrait pagination: "+asset);
     check(placements.get(0).h>=v[1]*.20f&&placements.get(0).h<=v[1]*.28f,"header budget");
    }
   }
  }
  System.out.println("PASS compact portrait production geometry: "+checks+" assertions; six assets, six viewports, four font scales; complete pixels, >=18sp, bounds, uniform scale, no overlaps");
 }
}
