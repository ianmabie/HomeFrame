package android.widget;
import android.graphics.*;
import android.graphics.drawable.Drawable;
/** Observable view/matrix assignment; Android performs actual pixel rendering on device. */
public class ImageView extends android.view.View {
    public enum ScaleType {MATRIX,FIT_XY,FIT_START,FIT_CENTER,FIT_END,CENTER,CENTER_CROP,CENTER_INSIDE}
    private ScaleType scale;private Drawable drawable;private Matrix matrix=new Matrix();
    public ImageView(android.content.Context c){super(c);}
    public void setScaleType(ScaleType s){scale=s;} public ScaleType getScaleType(){return scale;}
    public void setImageBitmap(Bitmap b){setImageDrawable(b==null?null:new android.graphics.drawable.BitmapDrawable(b));}
    public void setImageDrawable(Drawable d){drawable=d;} public Drawable getDrawable(){return drawable;}
    public void setImageMatrix(Matrix m){matrix=m;} public Matrix getImageMatrix(){return matrix;}
}
