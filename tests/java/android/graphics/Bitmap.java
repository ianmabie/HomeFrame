package android.graphics;
public class Bitmap {
    public enum Config {ALPHA_8,RGB_565,ARGB_4444,ARGB_8888}
    public final int width,height;
    public Bitmap(int w,int h){width=w;height=h;}
    public boolean isRecycled(){return false;} public int getWidth(){return width;} public int getHeight(){return height;}
}
