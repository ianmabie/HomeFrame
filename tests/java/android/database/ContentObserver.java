package android.database;
/** Host observer shim; notifications are delivered explicitly by the test. */
public abstract class ContentObserver {
    public final android.os.Handler handler;
    public ContentObserver(android.os.Handler handler) { this.handler=handler; }
    public void onChange(boolean selfChange) {}
}
