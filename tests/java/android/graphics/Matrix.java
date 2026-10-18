package android.graphics;
public class Matrix {
    private final float[] values={1,0,0,0,1,0,0,0,1};
    public Matrix(){}
    public void setValues(float[] v){System.arraycopy(v,0,values,0,9);}
    public void getValues(float[] v){System.arraycopy(values,0,v,0,9);}
}
