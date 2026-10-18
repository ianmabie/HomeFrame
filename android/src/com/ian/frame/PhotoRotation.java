package com.ian.frame;

import android.content.SharedPreferences;
import org.json.JSONObject;

/** Local presentation only. Content-addressed assets prevent inheriting a replaced photo's angle. */
final class PhotoRotation {
    static String key(JSONObject card) {
        if (card == null) return "";
        String id = card.optString("id"), path = card.optString("image_path");
        if (!id.matches("[a-zA-Z0-9_-]{1,64}") || !LibraryNavigation.photo(id, card.optString("type"))
                || !path.matches("/media/[a-f0-9]{64}\\.(png|jpg|webp)")) return "";
        // ID cannot contain ':'; path includes the immutable content SHA256 and format.
        return "photo.rotation." + id + ":" + path;
    }
    static int read(SharedPreferences prefs, JSONObject card) {
        String key = key(card);
        if (key.isEmpty()) return 0;
        int turns;
        try { turns = prefs.getInt(key, 0); }
        catch (ClassCastException e) { return 0; }
        return turns >= 0 && turns < 4 ? turns : 0;
    }
    static int rotate(SharedPreferences prefs, JSONObject card) {
        String key = key(card);
        if (key.isEmpty()) return 0;
        int turns = (read(prefs, card) + 1) % 4;
        prefs.edit().putInt(key, turns).apply();
        return turns;
    }
    /** Clockwise rotation then uncropped FIT_CENTER, using swapped bounds at odd quarter turns. */
    static float[] fit(int width, int height, int viewportWidth, int viewportHeight, int turns) {
        return fit(width, height, viewportWidth, viewportHeight, turns, false);
    }
    /** Uniform centered Fit or Fill after clockwise rotation; Fill crops equally on opposite edges. */
    static float[] fit(int width, int height, int viewportWidth, int viewportHeight, int turns, boolean fill) {
        if (width <= 0 || height <= 0 || viewportWidth <= 0 || viewportHeight <= 0)
            return new float[]{1,0,0,0,1,0,0,0,1};
        turns = ((turns % 4) + 4) % 4;
        boolean swap = turns % 2 != 0;
        float rotatedWidth = swap ? height : width, rotatedHeight = swap ? width : height;
        float scale = fill ? Math.max(viewportWidth / rotatedWidth, viewportHeight / rotatedHeight)
            : Math.min(viewportWidth / rotatedWidth, viewportHeight / rotatedHeight);
        float left = (viewportWidth - rotatedWidth * scale) / 2;
        float top = (viewportHeight - rotatedHeight * scale) / 2;
        switch (turns) {
            case 1: return new float[]{0,-scale,left+height*scale,scale,0,top,0,0,1};
            case 2: return new float[]{-scale,0,left+width*scale,0,-scale,top+height*scale,0,0,1};
            case 3: return new float[]{0,scale,left,-scale,0,top+width*scale,0,0,1};
            default: return new float[]{scale,0,left,0,scale,top,0,0,1};
        }
    }
}
