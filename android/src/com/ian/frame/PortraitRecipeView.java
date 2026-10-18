package com.ian.frame;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** API 23 native portrait reader: full JSON text, one cached thumbnail, no scrolling. */
public final class PortraitRecipeView extends LinearLayout {
    public interface OnPageChanged { void changed(int page); }
    private final TextView title, previous, next, counter;
    private final RecipeText content;
    private final LinearLayout header, headerText;
    private final List<RecipePages.Section> sections;
    private final OnPageChanged listener;
    private final String recipeTitle;
    private final String metadata;
    private final ImageView thumbnail;
    private List<RecipePages.Page> pages = Collections.emptyList();
    private int page;

    public PortraitRecipeView(Context context, JSONObject recipe, ImageView thumbnail,
                              int foreground, int muted, int initialPage, OnPageChanged listener) {
        super(context);
        this.listener = listener; this.page = Math.max(0, initialPage);
        recipeTitle = recipe.optString("title");
        metadata = recipe.optInt("minutes") + " min · " + recipe.optInt("servings") + " servings";
        this.thumbnail = thumbnail;
        setOrientation(VERTICAL);
        sections = RecipePages.flow(strings(recipe.optJSONArray("ingredients")), strings(recipe.optJSONArray("steps")),
                recipe.optString("note"), recipe.optString("photo_credit"));

        header = new LinearLayout(context); header.setGravity(Gravity.CENTER_VERTICAL);
        if (thumbnail != null) {
            thumbnail.setScaleType(ImageView.ScaleType.FIT_CENTER);
            thumbnail.setContentDescription("Representative dish photo for " + recipe.optString("title"));
            header.addView(thumbnail, new LinearLayout.LayoutParams(dp(88), dp(68)));
        }
        headerText = new LinearLayout(context); headerText.setOrientation(VERTICAL);
        title = label(recipeTitle, 20, foreground);
        title.setContentDescription(recipeTitle + ", " + metadata);
        title.setMaxLines(3); title.setEllipsize(TextUtils.TruncateAt.END);
        headerText.addView(title, new LinearLayout.LayoutParams(-1, -2));
        headerText.addView(label(metadata, 16, muted), new LinearLayout.LayoutParams(-1, -2));
        headerText.setPadding(dp(10), 0, 0, 0);
        header.addView(headerText, new LinearLayout.LayoutParams(0, -2, 1));
        addView(header, new LinearLayout.LayoutParams(-1, -2));
        header.setPadding(0, 0, 0, dp(8));
        content = new RecipeText(context, foreground);
        addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout footer = new LinearLayout(context); footer.setGravity(Gravity.CENTER_VERTICAL);
        previous = control("‹", "Previous recipe text page", () -> move(-1));
        next = control("›", "Next recipe text page", () -> move(1));
        counter = label("", 16, muted); counter.setGravity(Gravity.CENTER);
        counter.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        footer.addView(previous, new LinearLayout.LayoutParams(dp(64), dp(48)));
        footer.addView(counter, new LinearLayout.LayoutParams(0, -2, 1));
        footer.addView(next, new LinearLayout.LayoutParams(dp(64), dp(48)));
        addView(footer, new LinearLayout.LayoutParams(-1, -2));
    }

    private static List<String> strings(JSONArray values) {
        List<String> result = new ArrayList<>();
        if (values != null) for (int i = 0; i < values.length(); i++) result.add(values.optString(i));
        return result;
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private TextView label(String value, int size, int color) {
        TextView view = new TextView(getContext()); view.setText(value); view.setTextSize(size); view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL)); return view;
    }
    private TextView control(String text, String description, Runnable action) {
        TextView view = label(text, 24, content.paint.getColor()); view.setGravity(Gravity.CENTER);
        view.setContentDescription(description); view.setFocusable(true); view.setClickable(true);
        view.setOnClickListener(v -> action.run()); return view;
    }
    public int getPage() { return page; }
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        // Keep the title visible even in a short viewport. Hide the decorative
        // thumbnail to leave room for ingredients, method and visible servings.
        float scaledDensity = getResources().getDisplayMetrics().scaledDensity;
        boolean compact = h < Math.max(dp(360), dp(150) + 120 * scaledDensity);
        if (thumbnail != null) thumbnail.setVisibility(compact ? View.GONE : View.VISIBLE);
        title.setMaxLines(compact ? 2 : 3);
        headerText.setPadding(compact ? 0 : dp(10), 0, 0, 0);
    }
    private void move(int offset) {
        int requested = RecipePages.clampPage(page + offset, pages.size());
        if (requested == page) return;
        page = requested; showPage();
        announceForAccessibility(recipeTitle + ", recipe page " + (page + 1) + " of " + pages.size());
    }
    private void paginate() {
        if (content.getWidth() <= 0 || content.getHeight() <= 0) return;
        if (content.getHeight() < content.layout("M", content.getWidth()).getHeight()) {
            content.setPage("More space is needed. Close the keyboard or rotate the frame.");
            content.setContentDescription("Close the keyboard or rotate the frame to read the recipe.");
            return;
        }
        pages = RecipePages.paginate(sections, content.getWidth(), content.getHeight(), content.paint.getTextSize(),
                (text, width, size) -> content.layout(text, width).getHeight());
        page = RecipePages.clampPage(page, pages.size()); showPage();
    }
    private void showPage() {
        if (pages.isEmpty()) return;
        RecipePages.Page value = pages.get(page);
        content.setPage(value.displayText());
        counter.setText((page + 1) + " / " + pages.size());
        counter.setContentDescription((pages.size() == 1 ? "Complete recipe. " : "") + "Recipe page " + (page + 1) + " of " + pages.size());
        previous.setEnabled(page > 0); previous.setAlpha(page > 0 ? 1f : .38f);
        next.setEnabled(page + 1 < pages.size()); next.setAlpha(page + 1 < pages.size() ? 1f : .38f);
        if (listener != null) listener.changed(page);
    }

    private final class RecipeText extends View {
        final TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        private StaticLayout layout;
        RecipeText(Context context, int color) {
            super(context); paint.setColor(color);
            // Respect font scale; never shrink ingredients or safety instructions.
            paint.setTextSize(18 * getResources().getDisplayMetrics().scaledDensity);
            paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            setFocusable(true); setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
        @SuppressWarnings("deprecation")
        StaticLayout layout(String text, int width) {
            return new StaticLayout(text, paint, Math.max(1, width), Layout.Alignment.ALIGN_NORMAL, 1.15f, 0, false);
        }
        void setPage(String text) { layout = layout(text, getWidth()); setContentDescription(text); invalidate(); }
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (w > 0 && h > 0) paginate();
        }
        protected void onDraw(Canvas canvas) { super.onDraw(canvas); if (layout != null) layout.draw(canvas); }
    }
}
