package com.ian.frame;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.text.AttributedString;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Host layout contract tests; Android production uses its exact StaticLayout metrics. */
public final class RecipePagesTest {
    private static int assertions;
    private static void check(boolean value, String message) {
        assertions++; if (!value) throw new AssertionError(message);
    }
    public static final RecipePages.Measure MEASURE = (text, width, size) -> {
        Font font = new Font("SansSerif", Font.PLAIN, 18).deriveFont(size);
        FontRenderContext context = new FontRenderContext(null, true, true);
        float height = 0;
        for (String paragraph : text.split("\n", -1)) {
            if (paragraph.isEmpty()) { height += size * 1.15f; continue; }
            AttributedString attributed = new AttributedString(paragraph);
            attributed.addAttribute(TextAttribute.FONT, font);
            LineBreakMeasurer breaker = new LineBreakMeasurer(attributed.getIterator(), context);
            while (breaker.getPosition() < paragraph.length()) {
                TextLayout line = breaker.nextLayout(Math.max(1, width));
                height += (line.getAscent() + line.getDescent() + line.getLeading()) * 1.15f;
            }
        }
        return (int) Math.ceil(height);
    };

    @SuppressWarnings("unchecked")
    private static List<String> strings(JSONArray array) throws Exception {
        // The existing minimal host JSON shim intentionally exposes only object
        // access. This is test-fixture extraction, never a production dependency.
        java.lang.reflect.Field field = JSONArray.class.getDeclaredField("values"); field.setAccessible(true);
        List<Object> raw = (List<Object>) field.get(array);
        List<String> values = new ArrayList<>(); for (Object value : raw) values.add((String) value);
        return values;
    }
    private static List<RecipePages.Page> verify(List<RecipePages.Section> sections, int width, int height, float size) {
        List<RecipePages.Page> pages = RecipePages.paginate(sections, width, height, size, MEASURE);
        check(!pages.isEmpty(), "recipe must be readable");
        for (int s = 0; s < sections.size(); s++) {
            StringBuilder restored = new StringBuilder(); int end = 0;
            for (RecipePages.Page page : pages) if (page.sectionIndex == s) {
                check(page.start == end && page.end > page.start, "contiguous progressing page ranges");
                check(MEASURE.height(page.displayText(), width, size) <= height, "readable page exceeds viewport");
                check(page.section.equals(sections.get(s).title), "continued page keeps its section name");
                check(!Character.isLowSurrogate(page.text.charAt(0)), "surrogate split across pages");
                restored.append(page.text); end = page.end;
            }
            check(restored.toString().equals(sections.get(s).text), "lost ingredient, method, note or credit text");
        }
        check(RecipePages.clampPage(9999, pages.size()) == pages.size() - 1, "recreated page clamps to new viewport");
        check(RecipePages.clampPage(-1, pages.size()) == 0, "previous page boundary");
        return pages;
    }
    public static void main(String[] args) throws Exception {
        JSONObject catalog = new JSONObject(new String(Files.readAllBytes(Paths.get(args[0])), "UTF-8"));
        JSONArray recipes = catalog.getJSONArray("recipes");
        check(recipes.length() == 50, "must exercise all actual fifty recipes");
        int densest = 0; String densestId = ""; int maximumPages = 0; int actualFrameMaxHeight = 0;
        for (int i = 0; i < recipes.length(); i++) {
            JSONObject recipe = recipes.getJSONObject(i);
            List<String> ingredients = strings(recipe.getJSONArray("ingredients")), steps = strings(recipe.getJSONArray("steps"));
            List<RecipePages.Section> sections = RecipePages.flow(ingredients,
                    steps, recipe.optString("note"), recipe.optString("photo_credit"));
            String document = sections.get(0).text;
            for (String ingredient : ingredients) check(document.contains(ingredient), "merged flow lost ingredient");
            for (String step : steps) check(document.contains(step), "merged flow lost instruction");
            check(document.contains(recipe.optString("note")), "merged flow lost safety note");
            check(document.contains(recipe.optString("photo_credit")), "merged flow lost photo credit");
            check(document.contains("INGREDIENTS\n") && document.contains("METHOD\n") && document.contains("NOTES\n") && document.contains("PHOTO CREDIT\n"), "merged flow retains all visible headings");
            check(verify(sections, 736, 960, 18).size() == 1, "actual frame recipe should fit one readable page: " + recipe.getString("id"));
            actualFrameMaxHeight = Math.max(actualFrameMaxHeight, MEASURE.height(document, 736, 18));
            int chars = 0; for (RecipePages.Section section : sections) chars += section.text.length();
            if (chars > densest) { densest = chars; densestId = recipe.getString("id"); }
            // Actual frame 800x1280 portrait, compact 320dp viewport, and
            // accessibility font scaling. 18sp is fixed; content is paginated.
            for (int[] viewport : new int[][]{{736, 900}, {328, 390}, {272, 210}}) {
                for (float fontScale : new float[]{1f, 1.5f, 2f}) {
                    List<RecipePages.Page> pages = verify(sections, viewport[0], viewport[1], 18f * fontScale);
                    maximumPages = Math.max(maximumPages, pages.size());
                    List<RecipePages.Page> again = RecipePages.paginate(sections, viewport[0], viewport[1], 18f * fontScale, MEASURE);
                    check(again.size() == pages.size(), "recreation is deterministic");
                    for (int p = 0; p < pages.size(); p++) check(pages.get(p).text.equals(again.get(p).text), "recreation preserves text page");
                }
            }
        }
        List<RecipePages.Section> unusual = new ArrayList<>();
        unusual.add(new RecipePages.Section("Unicode", "😀" + new String(new char[500]).replace('\0', 'W') + "\nSafety note stays complete."));
        verify(unusual, 90, 64, 18);
        check(RecipePages.sections(new ArrayList<>(), new ArrayList<>(), "", "").size() == 1, "missing recipe text has an explanation");
        boolean rejected = false;
        try { RecipePages.paginate(unusual, 100, 1, 18, MEASURE); } catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected, "unreadable viewport never silently clips instructions");
        System.out.println("PASS portrait pagination: " + assertions + " assertions; all 50 actual recipes fit one merged page at 736×960/18px (maximum measured height " + actualFrameMaxHeight
                + "px), plus 9 view/font combinations each; densest " + densestId + " (" + densest + " chars), max " + maximumPages
                + " overflow pages at 18sp × 2 in 272×210 content viewport. Android StaticLayout device render remains a hardware check.");
    }
}
