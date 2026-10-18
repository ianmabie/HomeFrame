package com.ian.frame;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Lossless, non-scrolling recipe pagination. Dimensions and text size are pixels. */
public final class RecipePages {
    private RecipePages() {}

    public interface Measure { int height(String text, int width, float textSize); }

    public static final class Section {
        public final String title, text;
        public Section(String title, String text) { this.title = title; this.text = text; }
    }

    public static final class Page {
        public final String section, text;
        public final int sectionIndex, start, end;
        Page(Section section, int sectionIndex, int start, int end) {
            this.section = section.title; this.sectionIndex = sectionIndex;
            this.start = start; this.end = end; text = section.text.substring(start, end);
        }
        // Whitespace stays in the source ranges for lossless reconstruction, but a
        // trailing newline must not create an extra empty line on the next screen.
        public String displayText() { return text.trim(); }
    }

    public static List<Section> sections(List<String> ingredients, List<String> steps, String note, String photoCredit) {
        List<Section> result = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        for (String ingredient : ingredients) text.append("• ").append(ingredient).append('\n');
        if (text.length() > 0) result.add(new Section("Ingredients", text.toString()));
        text.setLength(0);
        for (int i = 0; i < steps.size(); i++) text.append(i + 1).append(". ").append(steps.get(i)).append("\n\n");
        if (text.length() > 0) result.add(new Section("Method", text.toString()));
        if (!note.trim().isEmpty()) result.add(new Section("Notes", note));
        if (!photoCredit.trim().isEmpty()) result.add(new Section("Photo", photoCredit));
        if (result.isEmpty()) result.add(new Section("Recipe", "Recipe text is unavailable. Return to the library and try again after the next update."));
        return Collections.unmodifiableList(result);
    }

    /** Keep a whole recipe together when it fits; overflow alone creates pages. */
    public static List<Section> flow(List<String> ingredients, List<String> steps, String note, String photoCredit) {
        StringBuilder document = new StringBuilder();
        for (Section section : sections(ingredients, steps, note, photoCredit)) {
            if (document.length() > 0) document.append("\n\n");
            document.append(section.title.equals("Photo") ? "PHOTO CREDIT" : section.title.toUpperCase(java.util.Locale.ROOT));
            document.append('\n').append(section.text.trim());
        }
        return Collections.singletonList(new Section("Recipe", document.toString()));
    }

    public static int clampPage(int requested, int count) { return Math.max(0, Math.min(requested, Math.max(0, count - 1))); }

    public static List<Page> paginate(List<Section> sections, int width, int height, float textSize, Measure measure) {
        if (width <= 0 || height < measure.height("M", width, textSize))
            throw new IllegalArgumentException("Recipe viewport must fit at least one readable line");
        List<Page> pages = new ArrayList<>();
        for (int s = 0; s < sections.size(); s++) {
            Section section = sections.get(s);
            int start = 0;
            while (start < section.text.length()) {
                int low = 1, high = section.text.length() - start, best = 0;
                // Ask the real platform text layout, rather than estimating a
                // character count or shrinking a landscape bitmap.
                while (low <= high) {
                    int length = (low + high) >>> 1;
                    String candidate = section.text.substring(start, start + length).trim();
                    if (measure.height(candidate, width, textSize) <= height) { best = length; low = length + 1; }
                    else high = length - 1;
                }
                if (best == 0) throw new IllegalArgumentException("Recipe viewport cannot fit a character");
                int end = start + best;
                if (end < section.text.length()) {
                    // Prefer a word boundary, but still progress for unusually
                    // long unbroken words. Never split a UTF-16 surrogate pair.
                    int boundary = end;
                    while (boundary > start && !Character.isWhitespace(section.text.charAt(boundary - 1))) boundary--;
                    if (boundary > start + best / 2) end = boundary;
                    if (end > start && Character.isHighSurrogate(section.text.charAt(end - 1)) && Character.isLowSurrogate(section.text.charAt(end))) end--;
                }
                if (end == start) throw new IllegalArgumentException("Recipe viewport cannot fit a character");
                pages.add(new Page(section, s, start, end)); start = end;
            }
        }
        return Collections.unmodifiableList(pages);
    }
}
