package com.ian.frame;

import java.util.Calendar;

/** Display policy only. No Android, I/O, sensor assumptions or wall-clock idle timers. */
final class FrameSettings {
    static final String[] ORIENTATIONS = {"Auto", "Landscape", "Portrait", "Reverse landscape", "Reverse portrait", "Lock current orientation"};
    static final int AUTO = 0, LANDSCAPE = 1, PORTRAIT = 2, REVERSE_LANDSCAPE = 3, REVERSE_PORTRAIT = 4, LOCK_CURRENT = 5;
    int orientation = LANDSCAPE;
    int lockRotation = -1, lockOrientation = LANDSCAPE;
    boolean light = false, idleEnabled = false, nightEnabled = false;
    float active = -1f, idleLevel = .10f, nightLevel = .10f;
    long idleTimeout = 120000, wakeDuration = 120000;
    int nightStart = 22 * 60, nightEnd = 7 * 60;

    static float level(float value) { return Float.isNaN(value) ? .10f : Math.max(.01f, Math.min(1f, value)); }
    // System brightness includes zero and sub-1% values; only manual sliders have a 1% floor.
    static float systemLevel(float value) { return Float.isNaN(value) ? .5f : Math.max(0f, Math.min(1f, value)); }
    static int orientationRequest(int choice, boolean accelerometer) {
        // ActivityInfo constants, including full-sensor (all four rotations) on API 23.
        switch (choice) {
            case AUTO: return accelerometer ? 10 : 0;
            case PORTRAIT: return 1;
            case REVERSE_LANDSCAPE: return 8;
            case REVERSE_PORTRAIT: return 9;
            default: return 0;
        }
    }
    int orientationRequest(boolean accelerometer) {
        return orientationRequest(orientation == LOCK_CURRENT ? lockOrientation : orientation, accelerometer);
    }
    String orientationLabel() {
        return orientation == LOCK_CURRENT ? "Locked · " + lockRotation * 90 + "° · " + ORIENTATIONS[lockOrientation] : ORIENTATIONS[orientation];
    }
    /** Surface rotation 0/1/2/3, relative to the display's natural orientation.
     * Android 6 PhoneWindowManager.setInitialDisplaySize also honors the framework
     * config_reverseDefaultRotation resource. Do not assume a portrait-natural panel.
     */
    static int detectedOrientation(int rotation, boolean portrait, boolean reverseDefaultRotation) {
        boolean naturalLandscape = (rotation % 2 == 0) != portrait;
        if (rotation == 0) return naturalLandscape ? LANDSCAPE : PORTRAIT;
        if (rotation == 2) return naturalLandscape ? REVERSE_LANDSCAPE : REVERSE_PORTRAIT;
        boolean quarter = (rotation == 1) != reverseDefaultRotation;
        return naturalLandscape ? (quarter ? REVERSE_PORTRAIT : PORTRAIT) : (quarter ? LANDSCAPE : REVERSE_LANDSCAPE);
    }
    void lockCurrent(int rotation, boolean portrait, boolean reverseDefaultRotation) {
        lockRotation = rotation;
        lockOrientation = detectedOrientation(rotation, portrait, reverseDefaultRotation);
        orientation = LOCK_CURRENT;
    }
    void rotateCurrent(int rotation, boolean portrait, boolean reverseDefaultRotation) {
        int current = orientation == AUTO || orientation == LOCK_CURRENT
            ? detectedOrientation(rotation, portrait, reverseDefaultRotation) : orientation;
        orientation = rotate(current);
    }
    static int rotate(int choice) {
        switch (choice) {
            case LANDSCAPE: return PORTRAIT;
            case PORTRAIT: return REVERSE_LANDSCAPE;
            case REVERSE_LANDSCAPE: return REVERSE_PORTRAIT;
            default: return LANDSCAPE;
        }
    }
    boolean night(int minute) {
        if (!nightEnabled || nightStart == nightEnd) return false;
        return nightStart < nightEnd ? minute >= nightStart && minute < nightEnd : minute >= nightStart || minute < nightEnd;
    }
    static int minute(Calendar local) { return local.get(Calendar.HOUR_OF_DAY) * 60 + local.get(Calendar.MINUTE); }
    /** Calendar arithmetic re-evaluates local boundaries across midnight, DST and timezone changes. */
    long nextNightDelay(Calendar local) {
        if (!nightEnabled || nightStart == nightEnd) return Long.MAX_VALUE;
        long best = Long.MAX_VALUE;
        for (int boundary : new int[]{nightStart, nightEnd}) {
            for (int day = 0; day <= 2; day++) {
                Calendar next = (Calendar) local.clone();
                next.add(Calendar.DATE, day);
                next.set(Calendar.HOUR_OF_DAY, boundary / 60); next.set(Calendar.MINUTE, boundary % 60);
                next.set(Calendar.SECOND, 0); next.set(Calendar.MILLISECOND, 0);
                long delay = next.getTimeInMillis() - local.getTimeInMillis();
                if (delay > 0) best = Math.min(best, delay);
            }
        }
        return best;
    }
    static final class Runtime {
        long lastTouch, wakeUntil;
        boolean foreground, consuming;
        Runtime(long now) { lastTouch = now; }
        void touch(long now, long duration) { lastTouch = now; wakeUntil = now + duration; }
        /** Android action values: DOWN=0, UP=1, MOVE=2, CANCEL=3. Consume the whole first wake gesture. */
        boolean input(int action, long now, long duration, boolean dimmed) {
            if (!foreground) return false;
            if (action == 0) consuming=dimmed;
            boolean consume=consuming;
            if (action == 0 || action == 1 || action == 2 || action == 5 || action == 6) touch(now, duration);
            if (action == 1 || action == 3) consuming=false;
            return consume;
        }
        void resume() { foreground = true; }
        void pause() { foreground = false; consuming = false; }
    }
    static final class Result {
        final float brightness;
        final boolean dimmed;
        final long nextDelay;
        Result(float brightness, boolean dimmed, long nextDelay) {
            this.brightness = brightness; this.dimmed = dimmed; this.nextDelay = nextDelay;
        }
    }
    Result evaluate(Runtime runtime, long elapsed, Calendar local, float systemBrightness) {
        float normal = active < 0 ? systemLevel(systemBrightness) : level(active);
        float value = normal;
        boolean waking = elapsed < runtime.wakeUntil;
        boolean nightCap = night(minute(local)) && !waking;
        if (nightCap) value = Math.min(value, level(nightLevel));
        long idleAt = runtime.lastTouch + idleTimeout;
        boolean idleCap = idleEnabled && elapsed >= idleAt;
        if (idleCap) value = Math.min(value, level(idleLevel));
        boolean dimmed = value < normal;
        float output = active < 0 && !dimmed ? -1f : value;
        long delay = nextNightDelay(local);
        // A wall minute checkpoint handles skipped/repeated local times at DST
        // transitions (a proposed 02:30 boundary may never occur). It never polls
        // content or touches the independent clock/slideshow/user deadlines.
        if (nightEnabled && nightStart != nightEnd)
            delay = Math.min(delay, 60000L - local.get(Calendar.SECOND) * 1000L - local.get(Calendar.MILLISECOND));
        if (idleEnabled && elapsed < idleAt) delay = Math.min(delay, idleAt - elapsed);
        if (waking) delay = Math.min(delay, runtime.wakeUntil - elapsed);
        return new Result(output, dimmed, runtime.foreground ? delay : Long.MAX_VALUE);
    }
}
