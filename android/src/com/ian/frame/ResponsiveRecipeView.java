package com.ian.frame;
import android.content.Context; import android.graphics.*; import android.text.*; import android.view.*; import android.widget.*; import org.json.*; import java.util.*;
/** Native complete recipe reader in either orientation. No scroll or bitmap text. */
public final class ResponsiveRecipeView extends android.view.ViewGroup {
 public interface OnPageChanged {void changed(int page);}
 private final ImageView photo; private final TextCanvas text; private final LinearLayout footer; private final TextView previous,next,counter;
 private final String title,metadata; private final List<RecipePages.Section> sections; private final OnPageChanged listener; private int page; private ResponsiveRecipeLayout.Plan plan;
 public ResponsiveRecipeView(Context c,JSONObject recipe,ImageView image,int foreground,int muted,int initial,OnPageChanged listener){
  super(c);this.listener=listener;page=initial;photo=image;title=recipe.optString("title");metadata=recipe.optInt("minutes")+" min · "+recipe.optInt("servings")+" servings";
  sections=RecipePages.flow(strings(recipe.optJSONArray("ingredients")),strings(recipe.optJSONArray("steps")),recipe.optString("note"),recipe.optString("photo_credit"));
  photo.setScaleType(ImageView.ScaleType.FIT_CENTER);photo.setContentDescription("Representative dish photo for "+title);addView(photo);
  text=new TextCanvas(c,foreground);addView(text);footer=new LinearLayout(c);footer.setGravity(Gravity.CENTER_VERTICAL);
  previous=control(c,"‹","Previous recipe text page",foreground,()->move(-1));next=control(c,"›","Next recipe text page",foreground,()->move(1));
  counter=control(c,"","Recipe text page",muted,()->{});counter.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  footer.addView(previous,new LinearLayout.LayoutParams(dp(64),-1));footer.addView(counter,new LinearLayout.LayoutParams(0,-1,1));footer.addView(next,new LinearLayout.LayoutParams(dp(64),-1));addView(footer);
 }
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private static List<String> strings(JSONArray a){List<String> out=new ArrayList<>();if(a!=null)for(int i=0;i<a.length();i++)out.add(a.optString(i));return out;}
 private TextView control(Context c,String value,String description,int color,Runnable action){TextView t=new TextView(c);t.setText(value);t.setTextSize(20);t.setTextColor(color);t.setGravity(Gravity.CENTER);t.setContentDescription(description);t.setFocusable(true);t.setClickable(true);t.setOnClickListener(v->{if(c instanceof MainActivity)((MainActivity)c).onUserInteraction();action.run();});return t;}
 protected void onMeasure(int ws,int hs){int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);setMeasuredDimension(w,h);int fh=dp(48);
  plan=ResponsiveRecipeLayout.plan(w,Math.max(1,h-fh),getResources().getDisplayMetrics().scaledDensity,title,metadata,sections,(s,width,size)->text.layout(s,width,size).getHeight());
  photo.measure(MeasureSpec.makeMeasureSpec(plan.photoWidth,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(plan.photoHeight,MeasureSpec.EXACTLY));text.measure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(h-fh,MeasureSpec.EXACTLY));footer.measure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(fh,MeasureSpec.EXACTLY));show();
 }
 protected void onLayout(boolean changed,int l,int t,int r,int b){if(plan==null)return;photo.layout(0,0,plan.photoWidth,plan.photoHeight);text.layout(0,0,r-l,b-t-dp(48));footer.layout(0,b-t-dp(48),r-l,b-t);}
 private void move(int d){int n=RecipePages.clampPage(page+d,plan.pages.size());if(n==page)return;page=n;show();announceForAccessibility(title+", recipe page "+(page+1)+" of "+plan.pages.size());}
 private void show(){page=RecipePages.clampPage(page,plan.pages.size());text.setContentDescription(title+", "+metadata+". "+plan.pages.get(page).displayText());counter.setText((page+1)+" / "+plan.pages.size());counter.setContentDescription("Recipe page "+(page+1)+" of "+plan.pages.size());previous.setEnabled(page>0);next.setEnabled(page+1<plan.pages.size());previous.setAlpha(page>0?1:.38f);next.setAlpha(page+1<plan.pages.size()?1:.38f);text.invalidate();if(listener!=null)listener.changed(page);}
 private final class TextCanvas extends View {
  final TextPaint paint=new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
  TextCanvas(Context c,int color){super(c);paint.setColor(color);paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));setFocusable(true);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);}
  @SuppressWarnings("deprecation") StaticLayout layout(String s,int width,float size){paint.setTextSize(size);return new StaticLayout(s,paint,Math.max(1,width),Layout.Alignment.ALIGN_NORMAL,1.15f,0,false);}
  void drawText(Canvas c,String s,int x,int y,int width,float size){c.save();c.translate(x,y);layout(s,width,size).draw(c);c.restore();}
  protected void onDraw(Canvas c){super.onDraw(c);if(plan==null)return;float f=getResources().getDisplayMetrics().scaledDensity;if(plan.titleHeight>0){StaticLayout heading=layout(title,plan.titleWidth,24*f);drawText(c,title,plan.titleX,plan.titleY,plan.titleWidth,24*f);drawText(c,metadata,plan.titleX,plan.titleY+heading.getHeight(),plan.titleWidth,16*f);}drawText(c,plan.pages.get(page).displayText(),plan.textX,plan.textY,plan.textWidth,plan.size);}
 }
}