package com.ian.frame;

/** UI reservation policy, independent of display preferences and content state. */
public final class FrameUpdateGate {
    // Main-app companion integration stays off until an owner-present release enables it.
    public static final boolean ENABLED = false;
    private FrameUpdateGate() {}
    public static boolean idle(boolean foreground, String tab, boolean dialogs, boolean editing, long now, long lastTouch) {
        return foreground && "Photos".equals(tab) && !dialogs && !editing && now>=lastTouch && now-lastTouch>=300000;
    }
    public static boolean reserved(long until,long now) { return until>now && until-now<=90000; }
}
