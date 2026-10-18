package android.view;
public class View {
 public static final int ACCESSIBILITY_LIVE_REGION_POLITE=1,IMPORTANT_FOR_ACCESSIBILITY_YES=1;
 public static final int VISIBLE=0,GONE=8,ACCESSIBILITY_LIVE_REGION_NONE=0,IMPORTANT_FOR_ACCESSIBILITY_NO=2;
 private int visibility;private boolean focused,clickable;private ViewGroup parent;private ViewGroup.LayoutParams params;private OnFocusChangeListener focusListener;
 private int width,height,mw,mh;private CharSequence description;private final android.content.Context context;private OnClickListener click;
 public View(android.content.Context c){context=c;}public android.content.Context getContext(){return context;}public android.content.res.Resources getResources(){return context.getResources();}
 public void layout(int l,int t,int r,int b){int ow=width,oh=height;width=r-l;height=b-t;if(ow!=width||oh!=height)onSizeChanged(width,height,ow,oh);onLayout(true,l,t,r,b);}
 protected void onLayout(boolean c,int l,int t,int r,int b){}protected void onSizeChanged(int w,int h,int ow,int oh){}
 public final void measure(int w,int h){onMeasure(w,h);}protected void onMeasure(int w,int h){setMeasuredDimension(MeasureSpec.getSize(w),MeasureSpec.getSize(h));}protected void setMeasuredDimension(int w,int h){mw=w;mh=h;}
 public int getMeasuredWidth(){return mw;}public int getMeasuredHeight(){return mh;}public int getWidth(){return width;}public int getHeight(){return height;}
 public int getPaddingLeft(){return 0;}public int getPaddingTop(){return 0;}public int getPaddingRight(){return 0;}public int getPaddingBottom(){return 0;}
 public void setContentDescription(CharSequence s){description=s;}public CharSequence getContentDescription(){return description;}
 public void setFocusable(boolean b){}public void setClickable(boolean b){clickable=b;}public boolean isClickable(){return clickable;}public void setImportantForAccessibility(int i){}public void setAccessibilityLiveRegion(int i){}public void setEnabled(boolean b){}public void setSelected(boolean b){}public void setAlpha(float f){}public void invalidate(){}public void announceForAccessibility(CharSequence c){}
 public interface OnClickListener {void onClick(View v);}public void setOnClickListener(OnClickListener c){click=c;}public boolean performClick(){if(click!=null)click.onClick(this);return true;}
 public void setVisibility(int v){visibility=v;}public int getVisibility(){return visibility;}
 public void setPadding(int a,int b,int c,int d){}public void setBackgroundColor(int c){}public void setBackground(android.graphics.drawable.Drawable d){}
 public void setMinWidth(int n){}public void setMinHeight(int n){}public void setMinimumHeight(int n){}public void setFocusableInTouchMode(boolean b){}
 public boolean hasFocus(){return focused;}public boolean requestFocus(){focused=true;if(focusListener!=null)focusListener.onFocusChange(this,true);return true;}public void clearFocus(){focused=false;if(focusListener!=null)focusListener.onFocusChange(this,false);}
 public interface OnFocusChangeListener{void onFocusChange(View v,boolean focus);}public void setOnFocusChangeListener(OnFocusChangeListener l){focusListener=l;}
 public interface OnLongClickListener{boolean onLongClick(View v);}public void setOnLongClickListener(OnLongClickListener l){}
 public ViewParent getParent(){return parent;}void parent(ViewGroup p){parent=p;}public void setLayoutParams(ViewGroup.LayoutParams p){params=p;}public ViewGroup.LayoutParams getLayoutParams(){return params;}
 public Object getWindowToken(){return null;}
 protected void onDraw(android.graphics.Canvas c){}public void draw(android.graphics.Canvas c){onDraw(c);}
 public static class MeasureSpec {public static final int EXACTLY=1073741824;public static int getSize(int n){return n&0x3fffffff;}public static int makeMeasureSpec(int n,int mode){return n|mode;}}
}