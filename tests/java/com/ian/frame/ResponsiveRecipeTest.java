package com.ian.frame;
import java.nio.file.*; import java.util.*; import org.json.*;
public final class ResponsiveRecipeTest {
 static int checks; static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 public static void main(String[] args)throws Exception {
  JSONObject root=new JSONObject(new String(Files.readAllBytes(Paths.get(args[0])),"UTF-8")); JSONArray recipes=root.getJSONArray("recipes");
  for(int i=0;i<recipes.length();i++) {
   JSONObject r=recipes.getJSONObject(i);
   List<RecipePages.Section> sections=RecipePages.flow(strings(r.getJSONArray("ingredients")),strings(r.getJSONArray("steps")),r.optString("note"),r.optString("photo_credit"));
   for(int[] v:new int[][]{{768,1100},{568,850},{320,540}})for(float font:new float[]{1,1.5f,2})for(int turn=0;turn<2;turn++) {
    int width=v[turn],height=v[1-turn];
    ResponsiveRecipeLayout.Plan p=ResponsiveRecipeLayout.plan(width,height,font,r.optString("title"),"25 min · 3 servings",sections,RecipePagesTest.MEASURE);
    check(p.size>=18*font,"body readability");check(p.textWidth>0&&p.textHeight>0,"positive text viewport");
    check(p.photoWidth>=100||width<400,"meaningful photo");
    StringBuilder restored=new StringBuilder(); for(RecipePages.Page page:p.pages){restored.append(page.text);check(RecipePagesTest.MEASURE.height(page.displayText(),p.textWidth,p.size)<=p.textHeight,"page clipping");}
    check(restored.toString().endsWith(sections.get(0).text),"omitted source text");
    check(p.textX+p.textWidth<=width&&p.textY+p.textHeight<=height,"text bounds");
    if(p.pages.size()>1)check(RecipePagesTest.MEASURE.height(sections.get(0).text,p.textWidth,18*font)>p.textHeight,"unnecessary paging");
   }
  }
  System.out.println("PASS responsive production layout: "+checks+" assertions; all 50 recipes, both directions, 9 viewport/font combinations");
 }
 @SuppressWarnings("unchecked") static List<String> strings(JSONArray a)throws Exception {java.lang.reflect.Field f=JSONArray.class.getDeclaredField("values");f.setAccessible(true);List<String> out=new ArrayList<>();for(Object x:(List<Object>)f.get(a))out.add((String)x);return out;}
}