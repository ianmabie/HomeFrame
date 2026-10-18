package com.ian.frame;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.widget.ImageView;
/** Photograph from the known cookbook renderer geometry; recipe text is native JSON. */
public final class RecipePhotoView extends ImageView {
 private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
 public RecipePhotoView(Context c){super(c);}
 protected void onDraw(Canvas canvas){
  if(!(getDrawable() instanceof BitmapDrawable))return;
  Bitmap bitmap=((BitmapDrawable)getDrawable()).getBitmap();
  if(bitmap==null||bitmap.isRecycled())return;
  float unitX=bitmap.getWidth()/1280f,unitY=bitmap.getHeight()/800f;
  float scale=Math.min(getWidth()/414f,getHeight()/700f);
  canvas.save();canvas.translate((getWidth()-414*scale)/2,(getHeight()-700*scale)/2);
  canvas.clipRect(0,0,414*scale,700*scale);canvas.scale(scale/unitX,scale/unitY);
  canvas.translate(-24*unitX,-24*unitY);canvas.drawBitmap(bitmap,0,0,paint);canvas.restore();
 }
}
