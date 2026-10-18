package com.ian.frame;

import android.content.SharedPreferences;

/** Namespaced display preferences: never touches server/read_token or cached content. */
final class FrameSettingsStore {
    static FrameSettings read(SharedPreferences p) {
        FrameSettings s = new FrameSettings();
        s.orientation = p.getInt("display.orientation", s.orientation);
        if (s.orientation < 0 || s.orientation >= FrameSettings.ORIENTATIONS.length) s.orientation = FrameSettings.LANDSCAPE;
        s.lockRotation = p.getInt("display.lockRotation", -1);
        s.lockOrientation = p.getInt("display.lockOrientation", FrameSettings.LANDSCAPE);
        if (s.orientation == FrameSettings.LOCK_CURRENT && (s.lockRotation < 0 || s.lockRotation > 3
                || s.lockOrientation < FrameSettings.LANDSCAPE || s.lockOrientation > FrameSettings.REVERSE_PORTRAIT))
            s.orientation = FrameSettings.LANDSCAPE;
        s.light = p.getBoolean("display.light", false);
        s.active = p.getFloat("display.active", -1f);
        s.active = s.active < 0 ? -1f : FrameSettings.level(s.active);
        s.idleEnabled = p.getBoolean("display.idle", false);
        s.idleTimeout = Math.max(60000, Math.min(3600000, p.getLong("display.idleTimeout", s.idleTimeout)));
        s.idleLevel = FrameSettings.level(p.getFloat("display.idleLevel", s.idleLevel));
        s.nightEnabled = p.getBoolean("display.night", false);
        s.nightStart = Math.max(0, Math.min(1439, p.getInt("display.nightStart", s.nightStart)));
        s.nightEnd = Math.max(0, Math.min(1439, p.getInt("display.nightEnd", s.nightEnd)));
        s.nightLevel = FrameSettings.level(p.getFloat("display.nightLevel", s.nightLevel));
        return s;
    }
    static void write(SharedPreferences p, FrameSettings s) {
        p.edit().putInt("display.orientation", s.orientation)
            .putInt("display.lockRotation", s.lockRotation).putInt("display.lockOrientation", s.lockOrientation)
            .putBoolean("display.light", s.light)
            .putFloat("display.active", s.active).putBoolean("display.idle", s.idleEnabled)
            .putLong("display.idleTimeout", s.idleTimeout).putFloat("display.idleLevel", s.idleLevel)
            .putBoolean("display.night", s.nightEnabled).putInt("display.nightStart", s.nightStart)
            .putInt("display.nightEnd", s.nightEnd).putFloat("display.nightLevel", s.nightLevel).apply();
    }
}
