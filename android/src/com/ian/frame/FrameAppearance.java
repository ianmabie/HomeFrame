package com.ian.frame;

/** Opaque UI surfaces and WCAG-tested text pairs; independent of bitmap artwork. */
final class FrameAppearance {
    final int background, foreground, muted, surface, selected, accent;
    FrameAppearance(boolean light) {
        background = light ? 0xfff6f5ee : 0xff161b19;
        foreground = light ? 0xff1b2520 : 0xfff1f0e7;
        muted = light ? 0xff46564c : 0xffa8b5ac;
        surface = light ? 0xffe9ede6 : 0xff26302b;
        selected = light ? 0xffd3dfd3 : 0xff3a443f;
        accent = light ? 0xff285c37 : 0xffbbd7b2;
    }
}
