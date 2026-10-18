package com.ian.frame;
import android.content.Context; import android.graphics.*; import android.graphics.drawable.BitmapDrawable; import android.view.*; import android.widget.*; import java.util.*;
/** Draws source rectangles from ONE cache-owned sampled bitmap; never copies/recycles it. */
public final class WeeklyPanelView extends LinearLayout {
 private final PanelCanvas canvas; private final TextView previous,next,counter;private final WeeklyLayout.Panel[] panels;private List<WeeklyLayout.Placement> layout=Collections.emptyList();private int page;private String anchor;private final PageListener listener;
 public interface PageListener {void changed(String anchor);}
 public WeeklyPanelView(Context c,ImageView source,WeeklyLayout.Panel[] panels,int color){this(c,source,panels,color,"",null);}
 public WeeklyPanelView(Context c,ImageView source,WeeklyLayout.Panel[] panels,int color,String initialAnchor,PageListener listener){super(c);this.panels=panels;anchor=initialAnchor;this.listener=listener;setOrientation(VERTICAL);canvas=new PanelCanvas(c,source);addView(canvas,new LinearLayout.LayoutParams(-1,0,1));LinearLayout footer=new LinearLayout(c);previous=button(c,"‹","Previous meal panel page",color,()->move(-1));next=button(c,"›","Next meal panel page",color,()->move(1));counter=button(c,"","Meal panel page",color,()->{});counter.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);int footerHeight=Math.max(dp(48),Math.round(48*getResources().getDisplayMetrics().scaledDensity));footer.addView(previous,new LinearLayout.LayoutParams(dp(64),footerHeight));footer.addView(counter,new LinearLayout.LayoutParams(0,footerHeight,1));footer.addView(next,new LinearLayout.LayoutParams(dp(64),footerHeight));addView(footer);}
 private TextView button(Context c,String s,String desc,int color,Runnable action){TextView t=new TextView(c);t.setText(s);t.setTextSize(18);t.setTextColor(color);t.setGravity(Gravity.CENTER);t.setContentDescription(desc);t.setFocusable(true);t.setOnClickListener(v->{if(c instanceof MainActivity)((MainActivity)c).onUserInteraction();action.run();});return t;}
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private int count(){return layout.isEmpty()?1:layout.get(layout.size()-1).page+1;}
 private void move(int d){page=RecipePages.clampPage(page+d,count());anchor=WeeklyLayout.anchor(layout,page,panels);if(listener!=null)listener.changed(anchor);show();announceForAccessibility(counter.getContentDescription());}
 private void show(){
  String label=layout.isEmpty()?"Complete original · layout unavailable":(page+1)+" / "+count();
  String description="Meal panel page "+label;
  for(WeeklyLayout.Placement p:layout)if(p.page==page&&p.zoom){
   label=(canvas.getWidth()<480*getResources().getDisplayMetrics().scaledDensity?"Zoom ":"Large print ")+(page+1)+"/"+count();
   description="Large print "+(page+1)+" / "+count()+" · panel "+(p.panelIndex+1)+" · row "+(p.row+1)+"/"+p.rows+" · column "+(p.column+1)+"/"+p.columns+". Overlapping tiles. Use previous and next to read text at edges.";break;
  }
  counter.setText(label);counter.setContentDescription(description);
  canvas.setContentDescription(description+". Complete accepted image pixels; large-print tiles preserve the original typography.");
  previous.setEnabled(page>0);next.setEnabled(page+1<count());canvas.invalidate();
 }
 private final class PanelCanvas extends View {final ImageView source;final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);PanelCanvas(Context c,ImageView source){super(c);this.source=source;setContentDescription("Complete accepted meal image. Use meal panel page controls when available.");}
  protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);layout=WeeklyLayout.flow(panels,w,h,getResources().getDisplayMetrics().scaledDensity);page=WeeklyLayout.restore(layout,anchor,panels);if(anchor==null||anchor.isEmpty())anchor=WeeklyLayout.anchor(layout,page,panels);if(listener!=null)listener.changed(anchor);show();}
  protected void onDraw(Canvas c){super.onDraw(c);if(!(source.getDrawable() instanceof BitmapDrawable))return;Bitmap b=((BitmapDrawable)source.getDrawable()).getBitmap();if(b==null||b.isRecycled())return;
   if(layout.isEmpty()){float scale=Math.min((float)getWidth()/b.getWidth(),(float)getHeight()/b.getHeight());c.save();c.translate((getWidth()-b.getWidth()*scale)/2,(getHeight()-b.getHeight()*scale)/2);c.scale(scale,scale);c.drawBitmap(b,0,0,paint);c.restore();return;}
   for(WeeklyLayout.Placement p:layout)if(p.page==page){c.save();c.clipRect(p.x,p.y,p.x+p.w,p.y+p.h);c.translate(p.x,p.y);c.scale(p.w/p.sourceW*1280/b.getWidth(),p.h/p.sourceH*800/b.getHeight());c.translate(-p.sourceX*b.getWidth()/1280,-p.sourceY*b.getHeight()/800);c.drawBitmap(b,0,0,paint);c.restore();}
  }
 }
}