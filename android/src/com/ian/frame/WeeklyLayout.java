package com.ian.frame;
import org.json.*; import java.util.*;
/** Complete partitions, content-addressed. No guessed crop or semantic extraction. */
public final class WeeklyLayout {
 public static final class Panel {public final float x,y,w,h,minText;public Panel(float x,float y,float w,float h,float minText){this.x=x;this.y=y;this.w=w;this.h=h;this.minText=minText;}}
 public static Panel[] resolve(String body,String hash,int width,int height){
  if(!hash.matches("[a-f0-9]{64}")||width!=1280||height!=800)return null;
  if(body!=null&&!body.isEmpty())try {
   if(body.length()>16000)return null;
   JSONObject envelope=new JSONObject(body);if(envelope.length()!=1)return null;
   JSONObject d=envelope.getJSONObject("frame_layout");
   if(d.length()!=5||!integer(d,"version")||!integer(d,"width")||!integer(d,"height")||!(d.get("sha256") instanceof String)||d.getDouble("version")!=1||!d.getString("sha256").equals(hash)||d.getDouble("width")!=width||d.getDouble("height")!=height)return null;
   JSONArray a=d.getJSONArray("panels");if(a.length()<1||a.length()>16)return null;Panel[] out=new Panel[a.length()];
   for(int i=0;i<out.length;i++){JSONObject p=a.getJSONObject(i);if(p.length()!=6)return null;for(String key:new String[]{"x","y","width","height"})if(!integer(p,key))return null;if(!(p.get("kind") instanceof String)||!(p.get("min_text_px") instanceof Number))return null;String kind=p.getString("kind");double minimum=p.getDouble("min_text_px");if(!(kind.equals("photo")&&minimum==0||kind.equals("text")&&minimum>=1&&minimum<=100))return null;float m=(float)minimum;
    out[i]=new Panel((float)p.getDouble("x"),(float)p.getDouble("y"),(float)p.getDouble("width"),(float)p.getDouble("height"),m);}
   return valid(out,width,height)?out:null;
  }catch(Exception invalid){return null;}
  if(hash.equals("7c7106dbc1ba43a1fd9b2270f51266b24a2f62e51b65cdd895bc39807f9bbaca"))return new Panel[]{new Panel(0,0,450,730,0),new Panel(0,730,450,70,15),new Panel(450,0,830,116,20),new Panel(450,116,830,138,20),new Panel(450,254,830,36,20),new Panel(450,290,830,100,20),new Panel(450,390,830,130,20),new Panel(450,520,830,130,20),new Panel(450,650,830,150,20)};
  if(hash.equals("d1605b34654b3786c645774e70e90d4237c7cde2700de6af0852a448e95a2a4e"))return new Panel[]{new Panel(0,0,450,730,0),new Panel(0,730,450,70,15),new Panel(450,0,830,116,20),new Panel(450,116,830,168,20),new Panel(450,284,830,35,20),new Panel(450,319,830,128,20),new Panel(450,447,830,132,20),new Panel(450,579,830,100,20),new Panel(450,679,830,121,20)};
  if(hash.equals("a46812d0c16220a10361126360ce253f56d5c305982c8db228bc274175763267"))return new Panel[]{new Panel(0,0,450,730,0),new Panel(0,730,450,70,15),new Panel(450,0,830,116,20),new Panel(450,116,830,168,20),new Panel(450,284,830,35,20),new Panel(450,319,830,130,20),new Panel(450,449,830,130,20),new Panel(450,579,830,100,20),new Panel(450,679,830,121,20)};
  if(hash.equals("ebd33c5e68cb73375999fce509966313d3ba6fc1dcb29f8132d9e843c252b100"))return new Panel[]{new Panel(0,0,450,730,0),new Panel(0,730,450,70,15),new Panel(450,0,830,116,20),new Panel(450,116,830,168,20),new Panel(450,284,830,35,20),new Panel(450,319,830,130,20),new Panel(450,449,830,130,20),new Panel(450,579,830,100,20),new Panel(450,679,830,121,20)};
  if(hash.equals("c5e66608f1c1b13f67f0420283d61589b02410153efd0de70881634a33abe5c1"))return new Panel[]{new Panel(0,0,450,260,0),new Panel(0,260,450,30,15),new Panel(450,0,830,117,21),new Panel(450,117,830,290,21),new Panel(450,407,830,91,21),new Panel(450,498,830,87,21),new Panel(450,585,830,215,21),new Panel(0,290,450,200,21),new Panel(0,490,450,310,21)};
  if(hash.equals("03795040d98be40519f47481e41f0d60ac0f60b2ec65cdd018a440e27bae5efb"))return new Panel[]{new Panel(0,0,450,730,0),new Panel(0,730,450,70,15),new Panel(450,0,830,116,20),new Panel(450,116,830,168,20),new Panel(450,284,830,35,20),new Panel(450,319,830,130,20),new Panel(450,449,830,100,20),new Panel(450,549,830,130,20),new Panel(450,679,830,121,20)};
  return null;
 }
 public static boolean valid(Panel[] panels,int width,int height){double area=0;
  for(int i=0;i<panels.length;i++){Panel p=panels[i];for(float n:new float[]{p.x,p.y,p.w,p.h,p.minText})if(Float.isNaN(n)||Float.isInfinite(n))return false;
   if(p.x<0||p.y<0||p.w<=0||p.h<=0||p.x+p.w>width||p.y+p.h>height)return false;
   for(int k=0;k<i;k++){Panel q=panels[k];if(p.x<q.x+q.w&&q.x<p.x+p.w&&p.y<q.y+q.h&&q.y<p.y+p.h)return false;}area+=p.w*p.h;
  }return area==(double)width*height;
 }
 public static final class Placement {
  public final Panel panel;public final float x,y,w,h,sourceX,sourceY,sourceW,sourceH;
  public final int page,row,column,rows,columns,panelIndex;public final boolean zoom;
  Placement(Panel p,float x,float y,float w,float h,int page){this(p,x,y,w,h,page,p.x,p.y,p.w,p.h,false,0,0,1,1,-1);}
  Placement(Panel p,float x,float y,float w,float h,int page,float sx,float sy,float sw,float sh,boolean zoom,int row,int column,int rows,int columns,int panelIndex){
   panel=p;this.x=x;this.y=y;this.w=w;this.h=h;this.page=page;sourceX=sx;sourceY=sy;sourceW=sw;sourceH=sh;this.zoom=zoom;this.row=row;this.column=column;this.rows=rows;this.columns=columns;this.panelIndex=panelIndex;
  }
 }
 /** Complete panels where possible; explicit overlapped large-print tiles otherwise. */
 public static List<Placement> flow(Panel[] panels,int w,int h,float font){
  if(panels==null||w<=0||h<=0||font<=0||Float.isNaN(font)||Float.isInfinite(font))return Collections.emptyList();
  List<Placement> fitted=wholePanels(panels,w,h,font);
  return fitted.isEmpty()?largePrint(panels,w,h,font):fitted;
 }
 /** Portrait stacks complete panels at their readable scale. A panel is never cut. */
 private static List<Placement> wholePanels(Panel[] panels,int w,int h,float font){
  List<Placement> out=new ArrayList<>();Panel photo=null;List<Panel> texts=new ArrayList<>();
  for(Panel p:panels){if(p.minText==0){if(photo!=null)return Collections.emptyList();photo=p;}else texts.add(p);}
  if(photo==null)return Collections.emptyList();
  boolean landscape=w>h;
  if(!landscape){
   List<Placement> compact=compactPortrait(photo,texts,w,h,font);
   if(!compact.isEmpty())return compact;
  }
  int columnWidth=landscape?Math.round(w*.65f):w;
  float minPhoto=landscape?0:Math.min(h*.36f,200*photo.h/photo.w);
  float room=h-minPhoto-8;
  List<List<Panel>> groups=new ArrayList<>();List<Panel> group=new ArrayList<>();float used=0;
  for(Panel p:texts){float scale=columnWidth/p.w;if(scale*p.minText<18*font||p.h*scale>room)return Collections.emptyList();
   if(used+p.h*scale+4>room&&!group.isEmpty()){groups.add(group);group=new ArrayList<>();used=0;}
   group.add(p);used+=p.h*scale+4;
  }if(!group.isEmpty())groups.add(group);
  for(int page=0;page<groups.size();page++){
   float textHeight=0;for(Panel p:groups.get(page))textHeight+=p.h*columnWidth/p.w+4;
   float pw=landscape?w-columnWidth-12:w;
   float scale=Math.min(pw/photo.w,(landscape?h:h-textHeight-8)/photo.h);float ph=photo.h*scale;
   out.add(new Placement(photo,(pw-photo.w*scale)/2,landscape?(h-ph)/2:0,photo.w*scale,ph,page));
   float y=landscape?0:ph+8;
   for(Panel p:groups.get(page)){float sh=p.h*columnWidth/p.w;out.add(new Placement(p,landscape?w-columnWidth:0,y,columnWidth,sh,page));y+=sh+4;}
  }return out;
 }

 /** Keep the complete credit beside the complete photo when both fit. Reserve
  * 20–28% for the header, then measure ALL text before deciding to paginate.
  * Geometry alone identifies the adjoining panel; no pixels or text are inferred.
  * Narrow windows / larger fonts retain the complete-original fallback policy. */
 private static List<Placement> compactPortrait(Panel photo,List<Panel> texts,int w,int h,float font){
  List<Placement> out=new ArrayList<>();if(w<=0||h<=0||font<=0||texts.isEmpty())return out;
  Panel credit=texts.get(0);
  if(credit.x!=photo.x||credit.w!=photo.w||credit.y!=photo.y+photo.h)return out;
  float creditScale=18*font/credit.minText, cw=credit.w*creditScale,ch=credit.h*creditScale;
  float minimum=Math.max(h*.20f,ch), maximum=h*.28f;
  if(minimum>maximum)return out;
  float total=0;
  for(int i=1;i<texts.size();i++){
   Panel p=texts.get(i);float scale=w/p.w;
   if(scale*p.minText<18*font)return out;
   total+=p.h*scale+4;
  }
  float header=Math.max(minimum,Math.min(h*.24f,h-total-8));
  float pw=header*photo.w/photo.h;
  if(pw+12+cw>w||header>maximum)return out;
  float room=h-header-8;if(room<=0)return out;
  List<List<Panel>> groups=new ArrayList<>();List<Panel> group=new ArrayList<>();float used=0;
  for(int i=1;i<texts.size();i++){
   Panel p=texts.get(i);float height=p.h*w/p.w;
   if(height>room)return Collections.emptyList();
   if(used+height>room&&!group.isEmpty()){groups.add(group);group=new ArrayList<>();used=0;}
   group.add(p);used+=height+4;
  }
  if(!group.isEmpty())groups.add(group);
  for(int page=0;page<groups.size();page++){
   float left=(w-pw-12-cw)/2;
   out.add(new Placement(photo,left,0,pw,header,page));
   out.add(new Placement(credit,left+pw+12,(header-ch)/2,cw,ch,page));
   float y=header+8;
   for(Panel p:groups.get(page)){float height=p.h*w/p.w;out.add(new Placement(p,0,y,w,height,page));y+=height+4;}
  }
  return out;
 }

 /** Row-major viewport tiles at >=18sp, overlapping by up to half a viewport.
  * Each page identifies its panel/row/column. Edges are intentionally revisitable
  * in adjacent tiles, never presented as complete cropped words or paragraphs. */
 private static List<Placement> largePrint(Panel[] panels,int w,int h,float font){
  List<Placement> out=new ArrayList<>();int page=0;
  for(int index=0;index<panels.length;index++){
   Panel p=panels[index];
   float scale=p.minText>0?Math.max(18*font/p.minText,Math.min((float)w/p.w,(float)h/p.h)):Math.min((float)w/p.w,(float)h/p.h);
   float sw=Math.min(p.w,w/scale),sh=Math.min(p.h,h/scale);
   float overlapX=Math.min(sw*.5f,96*font/scale),overlapY=Math.min(sh*.5f,96*font/scale);
   int columns=sw>=p.w?1:1+(int)Math.ceil((p.w-sw)/(sw-overlapX));
   int rows=sh>=p.h?1:1+(int)Math.ceil((p.h-sh)/(sh-overlapY));
   for(int row=0;row<rows;row++)for(int column=0;column<columns;column++){
    float sx=p.x+(columns==1?0:(p.w-sw)*column/(columns-1));
    float sy=p.y+(rows==1?0:(p.h-sh)*row/(rows-1));
    out.add(new Placement(p,(w-sw*scale)/2,(h-sh*scale)/2,sw*scale,sh*scale,page++,sx,sy,sw,sh,true,row,column,rows,columns,index));
   }
  }
  return out;
 }
 /** Stable source-location anchor, separate from native Cookbook pagination. */
 public static String anchor(List<Placement> layout,int page,Panel[] panels){
  Placement chosen=null;for(Placement p:layout)if(p.page==page){chosen=p;}
  if(chosen==null)return "";int index=0;while(index<panels.length&&panels[index]!=chosen.panel)index++;
  return index+":"+(chosen.sourceX+chosen.sourceW/2)+":"+(chosen.sourceY+chosen.sourceH/2);
 }
 public static int restore(List<Placement> layout,String anchor,Panel[] panels){
  try{String[] a=anchor.split(":");if(a.length!=3)return 0;int index=Integer.parseInt(a[0]);float x=Float.parseFloat(a[1]),y=Float.parseFloat(a[2]);
   if(index<0||index>=panels.length||Float.isNaN(x)||Float.isNaN(y)||Float.isInfinite(x)||Float.isInfinite(y))return 0;
   int nearest=0;float distance=Float.MAX_VALUE;
   for(Placement p:layout)if(p.panel==panels[index]){
    float dx=x-(p.sourceX+p.sourceW/2),dy=y-(p.sourceY+p.sourceH/2),d=dx*dx+dy*dy;
    if(!(x>=p.sourceX&&x<=p.sourceX+p.sourceW&&y>=p.sourceY&&y<=p.sourceY+p.sourceH))d+=1e12f;
    if(d<distance){nearest=p.page;distance=d;}
   }return nearest;
  }catch(RuntimeException invalid){return 0;}
 }

 public static String hash(java.io.File file)throws Exception {java.security.MessageDigest d=java.security.MessageDigest.getInstance("SHA-256");try(java.io.InputStream in=new java.io.FileInputStream(file)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}StringBuilder out=new StringBuilder();for(byte b:d.digest())out.append(String.format(java.util.Locale.US,"%02x",b&255));return out.toString();}
 private static boolean integer(JSONObject object,String key)throws Exception {Object value=object.get(key);return value instanceof Integer||value instanceof Long;}
 private WeeklyLayout(){}
}