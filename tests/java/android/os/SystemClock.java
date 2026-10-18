package android.os;
/** Deterministic monotonic clock for production brightness lifecycle tests. */
public final class SystemClock {
    public static long now=200000;
    public static long elapsedRealtime() { return now; }
    public static long uptimeMillis() { return now; }
}
