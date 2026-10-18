package com.ian.frame;

/** Photo overlay policy, independent of Android for deterministic lifecycle tests. */
final class PhotoControls {
    static final long HIDE_DELAY = 12000;
    boolean visible = false;
    long hideAt = Long.MAX_VALUE;
    void show(long now) { visible = true; hideAt = now + HIDE_DELAY; }
    void hide() { visible = false; hideAt = Long.MAX_VALUE; }
    void toggle(long now) { if (visible) hide(); else show(now); }
    void interact(long now) { if (visible) hideAt = now + HIDE_DELAY; }
    boolean expire(long now, boolean accessible) {
        if (visible && !accessible && now >= hideAt) { hide(); return true; }
        return false;
    }
}
