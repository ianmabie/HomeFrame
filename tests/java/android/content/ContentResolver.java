package android.content;
/** Observable read-only settings source for production Activity host tests. */
public class ContentResolver {
    public int brightness=128, registrations, unregistrations;
    public boolean missing, denyObservation, descendants;
    public android.net.Uri observedUri;
    public android.database.ContentObserver observer;
    public void registerContentObserver(android.net.Uri uri,boolean descendants,android.database.ContentObserver observer) {
        if (denyObservation) throw new SecurityException("test registration denied");
        if (this.observer!=null) throw new AssertionError("duplicate observer registration");
        registrations++; observedUri=uri; this.descendants=descendants; this.observer=observer;
    }
    public void unregisterContentObserver(android.database.ContentObserver observer) {
        if (this.observer!=observer) throw new AssertionError("unregistering an inactive observer");
        unregistrations++; this.observer=null;
    }
    public void notifyBrightness() { if (observer!=null) observer.onChange(false); }
}
