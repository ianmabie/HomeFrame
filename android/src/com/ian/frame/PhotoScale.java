package com.ian.frame;

import android.content.SharedPreferences;
import org.json.JSONObject;

/** Per-photo local presentation; default Fit preserves the entire original image. */
final class PhotoScale {
    static String key(JSONObject card) {
        // Share rotation's validated card + immutable content identity, but no stored values.
        String identity = PhotoRotation.key(card);
        return identity.isEmpty() ? "" : "photo.scale." + identity.substring("photo.rotation.".length());
    }
    static boolean read(SharedPreferences prefs, JSONObject card) {
        String key = key(card);
        if (key.isEmpty()) return false;
        try { return prefs.getBoolean(key, false); }
        catch (ClassCastException e) { return false; }
    }
    static void write(SharedPreferences prefs, JSONObject card, boolean fill) {
        String key = key(card);
        if (!key.isEmpty()) prefs.edit().putBoolean(key, fill).apply();
    }
}
