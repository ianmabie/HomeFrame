package android.view;
/** Host brightness attributes only; no UI is simulated. */
public class Window {
    public View getDecorView(){return new View(new android.content.Context());}
    private WindowManager.LayoutParams attributes=new WindowManager.LayoutParams();
    public WindowManager.LayoutParams getAttributes() { return attributes; }
    public void setAttributes(WindowManager.LayoutParams value) { attributes=value; }
}
