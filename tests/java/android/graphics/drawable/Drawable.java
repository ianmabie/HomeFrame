package android.graphics.drawable;
public class Drawable {
    private final int width,height;
    public Drawable(int w,int h){width=w;height=h;}
    public int getIntrinsicWidth(){return width;} public int getIntrinsicHeight(){return height;}
}
