package android.app;
import java.io.File;
/** Host framework shim: no UI is exercised by the cache regressions. */
public class Activity extends android.content.Context {
    public File getFilesDir() { throw new UnsupportedOperationException(); }
    private int requestedOrientation=-1;
    public void setRequestedOrientation(int value) { requestedOrientation=value; }
    public int getRequestedOrientation() { return requestedOrientation; }
    public void onCreate(android.os.Bundle saved) {}
 public void onUserInteraction(){}public boolean dispatchKeyEvent(android.view.KeyEvent e){return false;}public boolean dispatchGenericMotionEvent(android.view.MotionEvent e){return false;}public android.view.View getCurrentFocus(){return null;}public Object getSystemService(String s){return null;}
    protected void onDestroy() {}
    protected void onPause() {}
    protected void onResume() {}
    protected void onSaveInstanceState(android.os.Bundle saved) {}
    private final android.content.ContentResolver resolver=new android.content.ContentResolver();
    private final android.view.Window window=new android.view.Window();
    public android.content.ContentResolver getContentResolver() { return resolver; }
    public android.content.Intent registerReceiver(android.content.BroadcastReceiver receiver,android.content.IntentFilter filter) { return null; }
    public void unregisterReceiver(android.content.BroadcastReceiver receiver) {}
    public void onBackPressed() {}
    public boolean dispatchTouchEvent(android.view.MotionEvent event) { return false; }
    public android.view.Window getWindow() { return window; }
    public android.content.SharedPreferences getPreferences(int mode) { throw new UnsupportedOperationException(); }
    public android.content.res.Resources getResources() { throw new UnsupportedOperationException(); }
    public android.content.pm.PackageManager getPackageManager() { throw new UnsupportedOperationException(); }
    public void startActivity(android.content.Intent intent) { throw new UnsupportedOperationException(); }
    public void setContentView(android.view.View view) { throw new UnsupportedOperationException(); }
}
