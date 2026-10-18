package android.provider;
/** Host read stub; deliberately exposes no system-setting write API. */
public final class Settings {
    public static class SettingNotFoundException extends Exception {
        public SettingNotFoundException(String name) { super(name); }
    }
    public static final class System {
        public static final String SCREEN_BRIGHTNESS="screen_brightness";
        public static int getInt(android.content.ContentResolver resolver,String name) throws SettingNotFoundException {
            if (!SCREEN_BRIGHTNESS.equals(name)) throw new AssertionError("unexpected settings read");
            if (resolver.missing) throw new SettingNotFoundException(name);
            return resolver.brightness;
        }
        public static android.net.Uri getUriFor(String name) {
            return android.net.Uri.parse("content://settings/system/"+name);
        }
    }
}
