package android.net;
/** Only the settings URI identity is needed by host lifecycle tests. */
public final class Uri {
    private final String value;
    private Uri(String value) { this.value=value; }
    public static Uri parse(String value) { return new Uri(value); }
    public String toString() { return value; }
}
