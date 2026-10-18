package android.view;
public class ViewGroup extends View implements ViewParent {
 private final java.util.List<View> children=new java.util.ArrayList<>();public ViewGroup(android.content.Context c){super(c);}
 public void addView(View v){addView(v,new LayoutParams(-2,-2));}public void addView(View v,LayoutParams p){children.add(v);v.parent(this);v.setLayoutParams(p);}public void removeView(View v){children.remove(v);v.parent(null);}public void removeAllViews(){for(View v:children)v.parent(null);children.clear();}public int getChildCount(){return children.size();}public View getChildAt(int n){return children.get(n);}
 public static class LayoutParams {public int width,height;public LayoutParams(int w,int h){width=w;height=h;}}
 public static class MarginLayoutParams extends LayoutParams {public int leftMargin,rightMargin,topMargin,bottomMargin;public MarginLayoutParams(int w,int h){super(w,h);}public void setMargins(int l,int t,int r,int b){leftMargin=l;topMargin=t;rightMargin=r;bottomMargin=b;}}
}
