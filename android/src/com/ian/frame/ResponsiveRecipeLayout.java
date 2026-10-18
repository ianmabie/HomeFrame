package com.ian.frame;
import java.util.*;
/** Shared production geometry and readable text policy, in physical pixels. */
public final class ResponsiveRecipeLayout {
 public static final class Plan {
  public int photoX,photoY,photoWidth,photoHeight,titleX,titleY,titleWidth,titleHeight,textX,textY,textWidth,textHeight;
  public float size; public List<RecipePages.Page> pages;
 }
 public static Plan plan(int w,int h,float font,String title,String metadata,List<RecipePages.Section> sections,RecipePages.Measure measure) {
  Plan p=new Plan(); int gap=12; boolean landscape=w>h;
  p.photoWidth=landscape?Math.max(100,w/3):w;
  p.textWidth=landscape?w-p.photoWidth-gap:w;
  p.titleWidth=p.textWidth; p.titleX=p.textX=landscape?p.photoWidth+gap:0;
  p.titleHeight=measure.height(title,p.titleWidth,24*font)+measure.height(metadata,p.titleWidth,16*font)+gap;
  if(p.titleHeight>h/4) {
   StringBuilder full=new StringBuilder(title+"\n"+metadata+"\n\n");
   for(RecipePages.Section section:sections)full.append(section.text);
   sections=Collections.singletonList(new RecipePages.Section("Recipe",full.toString()));p.titleHeight=0;
  }
  int minPhoto=landscape?0:Math.min(h/4,Math.max(80,Math.round(150*font)));
  int available=h-p.titleHeight-gap-minPhoto;
  // Only overflow at the minimum readable size creates additional pages.
  p.size=18*font;
  String document=sections.get(0).text;
  for(float size=19*font;size<=26*font+.01;size+=font) {
   if(measure.height(document,p.textWidth,size)>available)break;p.size=size;
  }
  int measured=measure.height(document,p.textWidth,p.size);
  p.photoHeight=landscape?h:Math.max(minPhoto,Math.min(Math.round(h*.38f),h-p.titleHeight-gap-measured));
  p.titleY=landscape?0:p.photoHeight+gap;
  p.textY=p.titleY+p.titleHeight;
  p.textHeight=Math.max(1,h-p.textY);
  p.pages=RecipePages.paginate(sections,p.textWidth,p.textHeight,p.size,measure);
  return p;
 }
 private ResponsiveRecipeLayout(){}
}