package com.ian.frame;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

/** Same bounded cached bitmap; matrix rotation needs no copied or recycled bitmap. */
final class PhotoImageView extends ImageView {
    private int turns;
    private boolean fill;
    PhotoImageView(Context context) { super(context); setScaleType(ScaleType.MATRIX); }
    void setTurns(int value) { turns = value; fit(); }
    void setFill(boolean value) { fill = value; fit(); }
    @Override public void setImageDrawable(Drawable drawable) { super.setImageDrawable(drawable); fit(); }
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh); fit();
    }
    private void fit() {
        Drawable drawable = getDrawable();
        if (drawable == null) return;
        float[] values = PhotoRotation.fit(drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight(),
            getWidth()-getPaddingLeft()-getPaddingRight(), getHeight()-getPaddingTop()-getPaddingBottom(), turns, fill);
        Matrix matrix = new Matrix(); matrix.setValues(values); setImageMatrix(matrix);
    }
}
