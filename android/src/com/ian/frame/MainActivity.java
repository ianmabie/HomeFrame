package com.ian.frame;

import android.app.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private static final String URL = BuildConfig.FRAME_URL;
    private String readToken = "";
    private final Handler handler = new Handler();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final LibraryNavigation library = new LibraryNavigation();
    private final PhotoControls photoControls = new PhotoControls();
    private final ArrayList<ImageView> imageViews = new ArrayList<>();
    private final ArrayList<Bitmap> bitmaps = new ArrayList<>();
    private JSONObject state;
    private volatile JSONObject cookbook;
    private JSONArray cards, recipes;
    private int index = 0;
    private long revision = -1, cookbookCheck = 0;
    // Private limits allow scaled host regressions; production always uses these defaults.
    private long cacheLimitBytes = OfflineAssets.MAX_CACHE_BYTES;
    private int deckAssetLimit = 8 * 1024 * 1024, cookbookAssetLimit = OfflineAssets.MAX_COOKBOOK_ASSET;
    private final Set<String> invalidCookbookImages = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private volatile boolean destroyed = false;
    private boolean busy = false, connected = false;
    private String tab = "Photos", base, photoId = "clock", weekId = "dinner-week";
    private float downX, downY;
    private LinearLayout screen, body, photoOverlay, libraryResults;
    private TextView librarySummary, photoHint;
    private PhotoImageView currentPhotoView;
    private Button photoRotateButton, photoFitButton, photoFillButton;
    private EditText searchField;
    private boolean hintShown = false, savedPreviews = false;
    private int savedPreviewIndex = 0, recipeTextPage = 0;
    private final Map<String,String> weeklyPages = new LinkedHashMap<>();
    private FrameUpdaterBridge updater;
    private FrameSettings display = new FrameSettings();
    private FrameSettings.Runtime displayRuntime = new FrameSettings.Runtime(0);
    private FrameAppearance appearance = new FrameAppearance(false);
    private final ArrayList<AlertDialog> displayDialogs = new ArrayList<>();
    private boolean receiverRegistered;
    private android.content.BroadcastReceiver timeReceiver;
    private boolean hasAccelerometer;
    private final Runnable displayTimer = new Runnable() { public void run() { applyDisplayBrightness(); }};
    private boolean brightnessObserverRegistered;
    private final android.database.ContentObserver brightnessObserver = new android.database.ContentObserver(handler) {
        public void onChange(boolean selfChange) { applyDisplayBrightness(); }
    };
    private TextView status, clock, date, photoClock;
    private static final long RECIPE_IDLE_TIMEOUT = 60 * 60 * 1000L;
    private long recipeLastInput = -1;
    private boolean recipeGestureInFlight;
    private final Runnable recipeReturnTimer = new Runnable() { public void run() { evaluateRecipeReturn(); }};
    private WebView web;
    private int color = Color.parseColor("#BBD7B2");
    private int background = appearance.background, white = appearance.foreground, muted = appearance.muted;

    private final Runnable timer = new Runnable() { public void run() {
        if (destroyed || !displayRuntime.foreground) return;
        refreshClocks();
    }};
    long wallTimeMillis() { return System.currentTimeMillis(); }
    private void setClockText(TextView view, String value) {
        if (view != null && !value.contentEquals(view.getText())) view.setText(value);
    }
    private void refreshClocks() {
        handler.removeCallbacks(timer);
        if (destroyed || !displayRuntime.foreground) return;
        long now = wallTimeMillis();
        Date local = new Date(now);
        if (clock != null) setClockText(clock, new SimpleDateFormat("h:mm", Locale.US).format(local));
        if (date != null) setClockText(date, new SimpleDateFormat("EEEE, MMMM d", Locale.US).format(local));
        boolean photoVisible = photoClock != null && photoClock.getVisibility() == View.VISIBLE;
        if (photoVisible) setClockText(photoClock, android.text.format.DateFormat.getTimeFormat(this).format(local));
        if (clock != null || date != null || photoVisible)
            handler.postDelayed(timer, 60000L - ((now % 60000L + 60000L) % 60000L));
    }
    private void detachPhotoClock() {
        if (photoClock != null && photoClock.getParent() instanceof ViewGroup)
            ((ViewGroup) photoClock.getParent()).removeView(photoClock);
        photoClock = null;
    }
    private void attachPhotoClock() {
        if (photoClock != null || destroyed || !displayRuntime.foreground || !tab.equals("Photos")
            || currentPhotoView == null || !(currentPhotoView.getParent() instanceof FrameLayout)) return;
        photoClock = text("", 19, Color.WHITE);
        photoClock.setPadding(dp(9), dp(4), dp(9), dp(4));
        photoClock.setBackground(rounded(0x99000000, 7));
        photoClock.setClickable(false); photoClock.setFocusable(false);
        photoClock.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
        photoClock.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        position.topMargin = dp(14); position.rightMargin = dp(14);
        ((FrameLayout) currentPhotoView.getParent()).addView(photoClock, position);
    }
    /** Only foreground input advances this monotonic deadline; model/render/timer work never does. */
    private void recipeUserInput() {
        if (destroyed || !displayRuntime.foreground) return;
        recipeLastInput = SystemClock.elapsedRealtime();
        scheduleRecipeReturn();
    }
    private boolean browsingRecipes() { return tab.equals("Cookbook") || tab.equals("Meal Plan"); }
    private boolean recipeReturnBlocked() {
        return !displayDialogs.isEmpty() || getCurrentFocus() instanceof EditText
            || recipeGestureInFlight || displayRuntime.consuming;
    }
    private void scheduleRecipeReturn() {
        handler.removeCallbacks(recipeReturnTimer);
        if (destroyed || !displayRuntime.foreground || !browsingRecipes() || recipeReturnBlocked()) return;
        long remaining = RECIPE_IDLE_TIMEOUT - (SystemClock.elapsedRealtime() - recipeLastInput);
        handler.postDelayed(recipeReturnTimer, Math.max(1L, Math.min(RECIPE_IDLE_TIMEOUT, remaining)));
    }
    private void evaluateRecipeReturn() {
        handler.removeCallbacks(recipeReturnTimer);
        if (destroyed || !displayRuntime.foreground || !browsingRecipes() || recipeReturnBlocked()) return;
        long now = SystemClock.elapsedRealtime();
        if (recipeLastInput < 0 || recipeLastInput > now) recipeLastInput = now;
        if (now - recipeLastInput >= RECIPE_IDLE_TIMEOUT) switchTab("Photos");
        else scheduleRecipeReturn();
    }
    public void onUserInteraction() { super.onUserInteraction(); recipeUserInput(); }
    public boolean dispatchKeyEvent(KeyEvent event) {
        recipeUserInput(); return super.dispatchKeyEvent(event);
    }
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        recipeUserInput(); return super.dispatchGenericMotionEvent(event);
    }
    private final Runnable poller = new Runnable() { public void run() {
        if (destroyed || !displayRuntime.foreground) return;
        poll(); handler.postDelayed(this, 3000);
    }};

    public void onCreate(Bundle saved) {
        display = FrameSettingsStore.read(getPreferences(0));
        setTheme(display.light ? android.R.style.Theme_Material_Light_NoActionBar : android.R.style.Theme_Material_NoActionBar);
        appearance = new FrameAppearance(display.light);
        background = appearance.background; white = appearance.foreground; muted = appearance.muted; color = appearance.accent;
        super.onCreate(saved);
        displayRuntime = new FrameSettings.Runtime(SystemClock.elapsedRealtime());
        recipeLastInput = SystemClock.elapsedRealtime();
        android.hardware.SensorManager sensors = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
        hasAccelerometer = sensors != null && sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER) != null;
        applyDisplayOrientation();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        base = getPreferences(0).getString("server", URL);
        readToken = getPreferences(0).getString("read_token", "");
        if (readToken.isEmpty() && !BuildConfig.READ_TOKEN.isEmpty()) {
            readToken = BuildConfig.READ_TOKEN;
            if (!getPreferences(0).edit().putString("read_token", readToken).commit())
                throw new IllegalStateException("Cannot preserve frame read configuration");
        }
        try {
            state = load("state.json");
            if (state.getJSONArray("cards").length() < 1 || state.getJSONArray("cards").length() > 20) throw new IOException("Invalid deck");
        } catch (Exception e) { state = defaults(); }
        revision = state.optLong("revision", 0);
        photoId = getPreferences(0).getString("photo_id", preferredPhoto());
        weekId = getPreferences(0).getString("week_id", "dinner-week");
        try { cookbook = load("cookbook.json"); validateCookbook(cookbook); }
        catch (Exception e) { cookbook = new JSONObject(); }
        recipes = cookbook.optJSONArray("recipes");
        if (recipes == null) recipes = new JSONArray();
        if (saved != null) restoreSession(FrameSession.decode(saved.getStringArray("frame.session")));
        if (FrameUpdateGate.ENABLED) updater = new FrameUpdaterBridge(this, new FrameUpdaterBridge.Host() {
            public boolean idle() {
                return !destroyed && FrameUpdateGate.idle(displayRuntime.foreground,tab,!displayDialogs.isEmpty(),
                    getCurrentFocus() instanceof EditText,SystemClock.elapsedRealtime(),displayRuntime.lastTouch);
            }
            public boolean ready() { return !destroyed && displayRuntime.foreground && screen!=null && cards!=null && cards.length()>0; }
            public boolean touch(MotionEvent event) { return displayTouch(event); }
            public void opened(AlertDialog dialog) { trackDialog(dialog); }
            public void closed(AlertDialog dialog) { untrackDialog(dialog); }
        });
        if (FrameUpdateGate.ENABLED && getIntent()!=null && getIntent().getBooleanExtra("updater.home",false)) tab="Photos";
        render();
    }
    private FrameSession session() {
        rememberCard();
        FrameSession s = new FrameSession();
        s.tab=tab; s.photo=photoId; s.week=weekId; s.category=library.category; s.query=library.query;
        s.recipe=library.selected == null ? "" : library.selected; s.page=library.page;
        s.previews=savedPreviews; s.previewIndex=savedPreviewIndex; s.recipePage=recipeTextPage;
        s.weeklyPages.putAll(weeklyPages);
        s.controls=photoControls.visible; s.hideAt=photoControls.hideAt;
        s.recipeLastInput=recipeLastInput;
        s.lastTouch=displayRuntime.lastTouch; s.wakeUntil=displayRuntime.wakeUntil; return s;
    }
    private void restoreSession(FrameSession s) {
        if (s == null) return;
        tab=s.tab; photoId=s.photo; weekId=s.week; library.category=s.category; library.query=s.query;
        library.page=s.page; library.selected=s.recipe.isEmpty()?null:s.recipe;
        savedPreviews=s.previews; savedPreviewIndex=s.previewIndex; recipeTextPage=s.recipePage;
        weeklyPages.clear(); weeklyPages.putAll(s.weeklyPages);
        photoControls.visible=s.controls; photoControls.hideAt=s.hideAt;
        recipeLastInput=s.recipeLastInput;
        displayRuntime.lastTouch=s.lastTouch; displayRuntime.wakeUntil=s.wakeUntil;
    }
    protected void onSaveInstanceState(Bundle out) {
        out.putStringArray("frame.session", session().encode()); super.onSaveInstanceState(out);
    }
    private JSONObject load(String name) throws Exception {
        return new JSONObject(read(new FileInputStream(new File(getFilesDir(), name))));
    }
    private JSONObject defaults() {
        try { return new JSONObject("{\"revision\":0,\"cards\":[{\"id\":\"clock\",\"type\":\"clock\",\"accent\":\"#BBD7B2\"},{\"id\":\"hermes\",\"type\":\"text\",\"eyebrow\":\"HERMES\",\"title\":\"Room for a new thought.\",\"body\":\"Your agent can send notes, images, and updates here. Swipe to explore.\",\"accent\":\"#D6C3A5\"}]}"); }
        catch (Exception e) { return new JSONObject(); }
    }
    private String preferredPhoto() {
        String focus = state.optString("focus_id");
        JSONArray all = state.optJSONArray("cards");
        for (int i = 0; all != null && i < all.length(); i++) {
            JSONObject c = all.optJSONObject(i);
            if (c != null && focus.equals(c.optString("id")) && LibraryNavigation.photo(focus, c.optString("type"))) return focus;
        }
        for (int i = 0; all != null && i < all.length(); i++) {
            JSONObject c = all.optJSONObject(i);
            if (c != null && LibraryNavigation.photo(c.optString("id"), c.optString("type"))) return c.optString("id");
        }
        return "";
    }
    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(String s, int size, int c) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(c);
        t.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL)); return t;
    }
    private TextView action(String label, Runnable run) {
        TextView t = text(label, 19, white); t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(5), dp(10), dp(5)); t.setMinWidth(dp(48)); t.setMinHeight(dp(48)); t.setFocusable(true); t.setContentDescription(label);
        t.setOnClickListener(v -> { recipeUserInput(); run.run(); }); return t;
    }
    private GradientDrawable rounded(int c, float radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(c); d.setCornerRadius(dp(radius)); return d;
    }
    private void releaseImages() {
        for (ImageView view : imageViews) view.setImageDrawable(null);
        imageViews.clear();
        // Drop references; Android's render thread may still hold the detached
        // screen for this frame. Explicit recycle can race its display list.
        bitmaps.clear();
    }
    private void rememberCard() {
        if (cards == null || tab.equals("Cookbook")) return;
        JSONObject c = cards.optJSONObject(index);
        if (c != null) {
            if (tab.equals("Meal Plan")) weekId = c.optString("id"); else photoId = c.optString("id");
            getPreferences(0).edit().putString("photo_id", photoId).putString("week_id", weekId).apply();
        }
    }
    private void switchTab(String next) {
        rememberCard(); tab = next;
        hideKeyboard();
        if (tab.equals("Photos")) photoControls.show(SystemClock.uptimeMillis());
        render();
    }
    private void hideKeyboard() {
        android.view.inputmethod.InputMethodManager keyboard = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(getWindow().getDecorView().getWindowToken(), 0);
        if (searchField != null) searchField.clearFocus();
        scheduleRecipeReturn();
    }
    private void selectDeck() {
        cards = new JSONArray();
        JSONArray all = state.optJSONArray("cards");
        String wanted = tab.equals("Meal Plan") ? weekId : photoId;
        index = 0;
        for (int i = 0; all != null && i < all.length(); i++) {
            JSONObject c = all.optJSONObject(i);
            if (c != null && (tab.equals("Meal Plan") ? LibraryNavigation.weekly(c.optString("id")) : LibraryNavigation.photo(c.optString("id"), c.optString("type")))) {
                if (c.optString("id").equals(wanted)) index = cards.length();
                cards.put(c);
            }
        }
    }
    private void render() {
        if (destroyed) return;
        handler.removeCallbacks(timer); detachPhotoClock(); scheduleRecipeReturn();
        handler.removeCallbacks(hidePhotoControls); handler.removeCallbacks(hidePhotoHint);
        if (web != null) { web.destroy(); web = null; }
        clock = null; date = null;
        LinearLayout previous = screen;
        screen = new LinearLayout(this); screen.setOrientation(1); screen.setBackgroundColor(background);
        screen.setPadding(dp(16), dp(8), dp(16), dp(8)); setContentView(screen);
        if (previous != null) previous.removeAllViews();
        releaseImages();
        photoOverlay = null; photoHint = null; searchField = null;
        currentPhotoView = null; photoRotateButton = null; photoFitButton = null; photoFillButton = null;
        if (tab.equals("Photos")) { renderPhotos(); return; }
        screen.addView(navigationBar());
        body = new LinearLayout(this); body.setOrientation(1); body.setGravity(Gravity.CENTER_VERTICAL);
        screen.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        if (tab.equals("Cookbook")) { renderLibrary(); return; }
        selectDeck();
        if (cards.length() == 0) {
            body.addView(text("No accepted meal plan is saved yet.", 28, white));
            body.addView(text("Your accepted weekly menu appears here. Browse every recipe in Cookbook.", 21, muted)); return;
        }
        JSONObject card = cards.optJSONObject(index);
        color = appearance.accent;
        renderCard(card);
        LinearLayout footer = new LinearLayout(this); footer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout dots = new LinearLayout(this);
        for (int i = 0; i < cards.length(); i++) {
            final int n = i;
            View dot = new View(this); dot.setBackground(rounded(i == index ? color : appearance.selected, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(i == index ? 28 : 8), dp(8)); lp.rightMargin = dp(12);
            dots.addView(dot, lp); dot.setOnClickListener(v -> { recipeUserInput(); index = n; rememberCard(); render(); });
        }
        footer.addView(dots, new LinearLayout.LayoutParams(0, dp(32), 1));
        footer.addView(action("‹", () -> swipe(-1)));
        footer.addView(text(String.format(Locale.US, "%02d / %02d", index + 1, cards.length()), 14, muted));
        footer.addView(action("›", () -> swipe(1))); screen.addView(footer);
    }
    private boolean portrait() { return getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT; }
    private LinearLayout navigationBar() {
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(4), dp(4), dp(4), dp(4)); top.setBackgroundColor(background);
        boolean compact = portrait() || getResources().getConfiguration().screenWidthDp < 760;
        float fontScale=getResources().getConfiguration().fontScale;
        int navHeight=dp(48 * Math.max(1f, fontScale));
        for (String name : new String[]{"Photos", "Meal Plan", "Cookbook"}) {
            TextView item = action(name, () -> switchTab(name));
            item.setTextSize(compact ? 14 : 19); item.setMaxLines(2);
            if (compact) item.setPadding(dp(4), dp(5), dp(4), dp(5));
            item.setBackground(rounded(tab.equals(name) ? appearance.selected : Color.TRANSPARENT, 6));
            top.addView(item, compact ? new LinearLayout.LayoutParams(0, navHeight, 1) : new LinearLayout.LayoutParams(dp(150), navHeight));
        }
        status = text(connected ? "● CONNECTED" : "OFFLINE · SAVED CONTENT", 12, muted);
        status.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        if (!compact) top.addView(status, new LinearLayout.LayoutParams(0, dp(48), 1));
        TextView rotate = action("↻", () -> { display.rotateCurrent(getWindowManager().getDefaultDisplay().getRotation(), portrait(), reverseDefaultRotation()); displayChanged(false); });
        rotate.setPadding(0, dp(5), 0, dp(5));
        rotate.setContentDescription("Rotate screen 90 degrees. Current setting: " + display.orientationLabel());
        top.addView(rotate, new LinearLayout.LayoutParams(dp(48), navHeight));
        TextView gear = action("⚙", () -> settings()); gear.setContentDescription("Frame settings: orientation, theme and brightness");
        gear.setPadding(0, dp(5), 0, dp(5));
        top.addView(gear, new LinearLayout.LayoutParams(dp(48), navHeight));
        return top;
    }
    private boolean accessiblePhotos() {
        android.view.accessibility.AccessibilityManager manager = (android.view.accessibility.AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        return manager != null && manager.isTouchExplorationEnabled();
    }
    private final Runnable hidePhotoControls = new Runnable() { public void run() {
        if (!destroyed && tab.equals("Photos") && photoControls.expire(SystemClock.uptimeMillis(), accessiblePhotos())) applyPhotoControls();
    }};
    private final Runnable hidePhotoHint = new Runnable() { public void run() {
        if (photoHint != null) photoHint.setVisibility(View.GONE);
    }};
    private void applyPhotoControls() {
        attachPhotoClock();
        if (photoClock != null) photoClock.setVisibility(photoControls.visible ? View.GONE : View.VISIBLE);
        refreshClocks();
        if (photoOverlay != null) photoOverlay.setVisibility(photoControls.visible ? View.VISIBLE : View.GONE);
        handler.removeCallbacks(hidePhotoControls);
        if (photoControls.visible && !accessiblePhotos() && displayRuntime.foreground && displayDialogs.isEmpty())
            handler.postDelayed(hidePhotoControls, Math.max(1, photoControls.hideAt-SystemClock.uptimeMillis()));
    }
    private void togglePhotoControls() {
        photoControls.toggle(SystemClock.uptimeMillis());
        if (accessiblePhotos()) photoControls.show(SystemClock.uptimeMillis());
        if (photoHint != null) photoHint.setVisibility(View.GONE);
        applyPhotoControls();
    }
    private void renderPhotos() {
        selectDeck();
        FrameLayout canvas = new FrameLayout(this); canvas.setBackgroundColor(Color.BLACK);
        canvas.setFocusable(true); canvas.setOnClickListener(v -> togglePhotoControls());
        canvas.setOnLongClickListener(v -> { settings(); return true; });
        canvas.setContentDescription("Photos. Tap to show or hide navigation and settings. Swipe left or right to change photo.");
        setContentView(canvas);
        if (cards.length() > 0) {
            JSONObject card = cards.optJSONObject(index);
            ImageView photo = photoImage(card);
            photo.setContentDescription("Photo " + (index + 1) + " of " + cards.length());
            canvas.addView(photo, new FrameLayout.LayoutParams(-1, -1));
        } else {
            TextView empty = text("Your photos will appear here. Tap for the menu.", 28, 0xfff1f0e7);
            empty.setGravity(Gravity.CENTER); canvas.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        }
        photoOverlay = screen; photoOverlay.setPadding(0, 0, 0, 0); photoOverlay.setBackgroundColor(Color.TRANSPARENT);
        photoOverlay.addView(navigationBar());
        photoOverlay.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1));
        if (cards.length() > 0 && !PhotoRotation.key(cards.optJSONObject(index)).isEmpty()) {
            LinearLayout photoActions = new LinearLayout(this); photoActions.setOrientation(1);
            photoActions.setPadding(dp(12), dp(6), dp(12), dp(6)); photoActions.setBackgroundColor(background);
            photoRotateButton = new Button(this); photoRotateButton.setTextSize(19); photoRotateButton.setTextColor(white);
            photoRotateButton.setMinHeight(dp(48)); photoRotateButton.setMinWidth(dp(48));
            photoRotateButton.setMaxLines(2); photoRotateButton.setFocusable(true);
            photoRotateButton.setBackground(rounded(appearance.selected, 8));
            photoRotateButton.setOnClickListener(v -> rotateSelectedPhoto());
            updatePhotoRotationLabel(PhotoRotation.read(getPreferences(0), cards.optJSONObject(index)));
            photoActions.addView(photoRotateButton, new LinearLayout.LayoutParams(-1, -2));
            TextView sizeLabel = text("Photo size", 16, white); sizeLabel.setGravity(Gravity.CENTER);
            photoActions.addView(sizeLabel);
            LinearLayout sizeRow = new LinearLayout(this);
            photoFitButton = photoSizeButton("Fit", false);
            photoFillButton = photoSizeButton("Fill (centered)", true);
            sizeRow.addView(photoFitButton, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams fillParams = new LinearLayout.LayoutParams(0, -2, 1); fillParams.leftMargin = dp(8);
            sizeRow.addView(photoFillButton, fillParams); photoActions.addView(sizeRow);
            updatePhotoSizeLabels(PhotoScale.read(getPreferences(0), cards.optJSONObject(index)));
            TextView cropExplanation = text("Fit shows the entire photo. Fill crops edges.", 14, muted);
            cropExplanation.setGravity(Gravity.CENTER); cropExplanation.setMaxLines(2); photoActions.addView(cropExplanation);
            TextView explanation = text("Only this photo · ↻ above rotates the screen", 14, muted);
            explanation.setGravity(Gravity.CENTER); photoActions.addView(explanation);
            photoOverlay.addView(photoActions);
        }
        LinearLayout footer = new LinearLayout(this); footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setBackgroundColor(background);
        TextView previous = action(portrait() ? "‹" : "‹ Previous photo", () -> swipe(-1)); previous.setContentDescription("Previous photo");
        footer.addView(previous, new LinearLayout.LayoutParams(0, dp(52), 1));
        TextView count = text(cards.length() == 0 ? "No photos yet" : "Photo " + (index + 1) + " / " + cards.length(), 18, white);
        footer.addView(count);
        TextView next = action(portrait() ? "›" : "Next photo ›", () -> swipe(1)); next.setContentDescription("Next photo");
        footer.addView(next, new LinearLayout.LayoutParams(0, dp(52), 1));
        photoOverlay.addView(footer); canvas.addView(photoOverlay, new FrameLayout.LayoutParams(-1, -1));
        photoHint = text("Tap for menu · Swipe to change photo", 16, white);
        photoHint.setPadding(dp(18), dp(10), dp(18), dp(10)); photoHint.setBackground(rounded(background, 12));
        photoHint.setOnClickListener(v -> togglePhotoControls());
        FrameLayout.LayoutParams hint = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); hint.bottomMargin = dp(22);
        canvas.addView(photoHint, hint);
        if (hintShown || photoControls.visible) photoHint.setVisibility(View.GONE);
        else { hintShown = true; handler.postDelayed(hidePhotoHint, 4500); }
        if (accessiblePhotos()) photoControls.show(SystemClock.uptimeMillis());
        applyPhotoControls();
    }
    private void renderCard(JSONObject card) {
        String type = card.optString("type", "text");
        if (type.equals("clock")) {
            body.setPadding(dp(40), 0, dp(40), 0);
            body.addView(text("MAKE ROOM FOR TODAY", 14, color)); clock = text("", 148, white);
            clock.setTypeface(Typeface.create("sans-serif-light", 0)); clock.setIncludeFontPadding(false); body.addView(clock);
            date = text("", 30, muted); body.addView(date);
            clock.setText(new SimpleDateFormat("h:mm", Locale.US).format(new Date()));
            date.setText(new SimpleDateFormat("EEEE, MMMM d", Locale.US).format(new Date()));
            refreshClocks();
        } else if (type.equals("image")) {
            if (!card.optString("title").isEmpty()) body.addView(text(card.optString("title"), 24, white));
            String path = card.optString("image_path");
            ImageView original = image(path, false);
            WeeklyLayout.Panel[] panels = null;
            if (LibraryNavigation.weekly(card.optString("id")) && path.matches("/media/[a-f0-9]{64}\\.(png|jpg|webp)")) {
                try {
                    File file = imageFile(path);
                    // Bind descriptors to actual cached bytes, not just a claimed filename.
                    String hash = WeeklyLayout.hash(file);
                    BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(file.getPath(), bounds);
                    panels = WeeklyLayout.resolve(card.optString("body"), hash, bounds.outWidth, bounds.outHeight);
                } catch (Exception invalid) { panels = null; }
            }
            body.addView(panels == null ? original : new WeeklyPanelView(this, original, panels, white,
                weeklyPages.get(card.optString("id")+":"+path), anchor -> {
                    String identity=card.optString("id")+":"+path;
                    if(!weeklyPages.containsKey(identity)&&weeklyPages.size()>=64)weeklyPages.remove(weeklyPages.keySet().iterator().next());
                    weeklyPages.put(identity,anchor);
                }), new LinearLayout.LayoutParams(-1, 0, 1));
        } else if (type.equals("html")) {
            web = new WebView(this); web.setBackgroundColor(background);
            web.getSettings().setJavaScriptEnabled(false); web.getSettings().setAllowFileAccess(false); web.getSettings().setAllowContentAccess(false);
            web.setWebViewClient(new WebViewClient() {
                public boolean shouldOverrideUrlLoading(WebView v, String u) { return true; }
                public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                    return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                }
            });
            web.loadDataWithBaseURL(null, "<html><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{background:" + String.format("#%06X",background & 0xffffff) + ";color:" + String.format("#%06X",white & 0xffffff) + ";font:24px sans-serif;margin:24px}</style>" + card.optString("html", "") + "</html>", "text/html", "UTF-8", null);
            body.addView(web, new LinearLayout.LayoutParams(-1, -1));
        } else {
            body.setPadding(dp(40), 0, dp(40), 0);
            body.addView(text(card.optString("eyebrow", "HERMES").toUpperCase(Locale.US), 14, color));
            TextView title = text(card.optString("title", ""), 52, white); title.setMaxLines(3); body.addView(title);
            ScrollView scroll = new ScrollView(this); TextView detail = text(card.optString("body", ""), 26, muted);
            detail.setLineSpacing(dp(5), 1); scroll.addView(detail); body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        }
    }
    private ImageView photoImage(JSONObject card) {
        currentPhotoView = new PhotoImageView(this);
        currentPhotoView.setTurns(PhotoRotation.read(getPreferences(0), card));
        currentPhotoView.setFill(PhotoScale.read(getPreferences(0), card));
        loadImage(currentPhotoView, card.optString("image_path"), false);
        return currentPhotoView;
    }
    private void rotateSelectedPhoto() {
        if (!tab.equals("Photos") || cards == null || currentPhotoView == null) return;
        JSONObject card = cards.optJSONObject(index);
        if (PhotoRotation.key(card).isEmpty()) return;
        int turns = PhotoRotation.rotate(getPreferences(0), card);
        currentPhotoView.setTurns(turns);
        updatePhotoRotationLabel(turns);
    }
    private void updatePhotoRotationLabel(int turns) {
        if (photoRotateButton == null) return;
        photoRotateButton.setText("Rotate photo 90° · " + (turns * 90) + "°");
        photoRotateButton.setContentDescription("Rotate only this photo clockwise 90 degrees. Current photo rotation: "
            + (turns * 90) + " degrees. Screen orientation stays the same.");
    }
    private Button photoSizeButton(String label, boolean fill) {
        Button button = new Button(this); button.setText(label); button.setTextSize(18); button.setTextColor(white);
        button.setMinHeight(dp(48)); button.setMinWidth(dp(48)); button.setMaxLines(2); button.setFocusable(true);
        button.setOnClickListener(v -> sizeSelectedPhoto(fill));
        return button;
    }
    private void sizeSelectedPhoto(boolean fill) {
        if (!tab.equals("Photos") || cards == null || currentPhotoView == null) return;
        JSONObject card = cards.optJSONObject(index);
        if (PhotoScale.key(card).isEmpty()) return;
        PhotoScale.write(getPreferences(0), card, fill);
        currentPhotoView.setFill(fill);
        updatePhotoSizeLabels(fill);
    }
    private void updatePhotoSizeLabels(boolean fill) {
        if (photoFitButton == null || photoFillButton == null) return;
        photoFitButton.setSelected(!fill); photoFillButton.setSelected(fill);
        photoFitButton.setText(fill ? "Fit" : "✓ Fit");
        photoFillButton.setText(fill ? "✓ Fill (centered)" : "Fill (centered)");
        photoFitButton.setContentDescription("Photo size: Fit. Shows the entire photo. "
            + (!fill ? "Selected. " : "") + "Only this photo; screen orientation stays the same.");
        photoFillButton.setContentDescription("Photo size: Fill, centered. Crops edges to fill the screen. "
            + (fill ? "Selected. " : "") + "Only this photo; screen orientation stays the same.");
        photoFitButton.setBackground(rounded(fill ? appearance.surface : appearance.selected, 8));
        photoFillButton.setBackground(rounded(fill ? appearance.selected : appearance.surface, 8));
    }
    private ImageView image(String path, boolean thumbnail) {
        ImageView image = new ImageView(this); image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        loadImage(image, path, thumbnail);
        return image;
    }
    private ImageView recipePhoto(JSONObject recipe) {
        if (portrait()) return image(recipe.optString("thumbnail_path"), true);
        ImageView photo = new RecipePhotoView(this);
        loadImage(photo, recipe.optString("detail_path"), false);
        return photo;
    }
    private void loadImage(ImageView image, String path, boolean thumbnail) {
        imageViews.add(image);
        File cached = imageFile(path);
        BitmapFactory.Options options = new BitmapFactory.Options(); options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(cached.getPath(), options);
        options.inSampleSize = 1;
        int w = thumbnail ? 384 : 1280, h = thumbnail ? 200 : 800;
        while (options.outWidth / options.inSampleSize > w || options.outHeight / options.inSampleSize > h) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false; options.inPreferredConfig = Bitmap.Config.RGB_565; options.inScaled = false;
        Bitmap bitmap = BitmapFactory.decodeFile(cached.getPath(), options);
        if (bitmap != null) { bitmaps.add(bitmap); image.setImageBitmap(bitmap); }
        else {
            if (OfflineAssets.cookbookPath(path)) invalidCookbookImages.add(path);
            image.setContentDescription("Waiting for cached image");
        }
    }
    private void updateLibrary() {
        ArrayList<String> ids = new ArrayList<>(), categories = new ArrayList<>(), titles = new ArrayList<>();
        for (int i = 0; i < recipes.length(); i++) {
            JSONObject r = recipes.optJSONObject(i);
            ids.add(r.optString("id")); categories.add(r.optString("category")); titles.add(r.optString("title"));
        }
        library.update(ids, categories, titles);
    }
    private JSONObject recipeById(String id) {
        for (int i = 0; i < recipes.length(); i++) if (recipes.optJSONObject(i).optString("id").equals(id)) return recipes.optJSONObject(i);
        return null;
    }
    private JSONArray savedRecipePreviews() {
        JSONArray result = new JSONArray(), all = state.optJSONArray("cards");
        for (int i = 0; all != null && i < all.length(); i++) {
            JSONObject card = all.optJSONObject(i);
            if (card != null && "image".equals(card.optString("type")) && LibraryNavigation.recipeCard(card.optString("id")) && !LibraryNavigation.weekly(card.optString("id"))) result.put(card);
        }
        return result;
    }
    private void renderSavedPreviews() {
        JSONArray previews = savedRecipePreviews();
        if (previews.length() == 0) { savedPreviews = false; renderLibrary(); return; }
        savedPreviewIndex = Math.max(0, Math.min(savedPreviewIndex, previews.length() - 1));
        TextView title = text("Saved recipe previews · " + (savedPreviewIndex + 1) + " / " + previews.length(), 20, muted);
        body.addView(title, new LinearLayout.LayoutParams(-1, dp(34)));
        JSONObject card = previews.optJSONObject(savedPreviewIndex);
        ImageView preview = image(card.optString("image_path"), false); preview.setContentDescription("Saved recipe preview " + (savedPreviewIndex + 1));
        body.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout footer = new LinearLayout(this);
        footer.addView(action("‹ Cookbook menu", () -> { savedPreviews = false; render(); }), new LinearLayout.LayoutParams(0, dp(48), 1));
        footer.addView(action("‹ Previous", () -> swipe(-1))); footer.addView(action("Next ›", () -> swipe(1))); screen.addView(footer);
    }
    private void renderLibrary() {
        updateLibrary();
        if (savedPreviews) { renderSavedPreviews(); return; }
        if (recipes.length() == 0) {
            body.addView(text("Cookbook is ready for your recipe library.", 28, white));
            body.addView(text("Once downloaded, the library and recipes stay available offline.", 21, muted)); return;
        }
        if (library.selected != null) {
            JSONObject r = recipeById(library.selected);
            body.addView(new ResponsiveRecipeView(this, r, recipePhoto(r), white, muted,
                recipeTextPage, page -> recipeTextPage=page), new LinearLayout.LayoutParams(-1, 0, 1));
            LinearLayout footer = new LinearLayout(this);
            footer.addView(action("‹ Library", () -> { library.back(); render(); }), new LinearLayout.LayoutParams(0, dp(48), 1));
            TextView previous = action(portrait() ? "‹" : "‹ Previous", () -> swipe(-1)); previous.setContentDescription("Previous recipe");
            TextView next = action(portrait() ? "›" : "Next ›", () -> swipe(1)); next.setContentDescription("Next recipe");
            footer.addView(previous); footer.addView(next); screen.addView(footer);
            return;
        }
        LinearLayout search = new LinearLayout(this); search.setGravity(Gravity.CENTER_VERTICAL);
        searchField = new RecipeSearchInput(this, () -> recipeUserInput()); searchField.setSingleLine(); searchField.setTextColor(white); searchField.setHintTextColor(muted);
        searchField.setOnFocusChangeListener((view, focused) -> {
            if (focused) handler.removeCallbacks(recipeReturnTimer);
            else handler.post(recipeReturnTimer);
        });
        searchField.setTextSize(21); searchField.setHint("Search recipes by name or category");
        searchField.setContentDescription("Search recipes by name or category"); searchField.setText(library.query);
        searchField.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchField.setOnEditorActionListener((v, action, event) -> { hideKeyboard(); return true; });
        search.addView(searchField, new LinearLayout.LayoutParams(0, dp(52), 1));
        search.addView(action("Clear", () -> { searchField.setText(""); hideKeyboard(); }));
        body.addView(search);
        LinearLayout catalog = new LinearLayout(this); catalog.setOrientation(portrait() ? 1 : 0);
        LinearLayout menu = new LinearLayout(this); menu.setOrientation(portrait() ? 0 : 1); menu.setPadding(dp(4), dp(10), dp(12), 0);
        if (!portrait()) menu.addView(text("CATEGORIES", 14, muted));
        TreeMap<String, Integer> counts = new TreeMap<>();
        for (int i = 0; i < recipes.length(); i++) { String c = recipes.optJSONObject(i).optString("category"); counts.put(c, counts.containsKey(c) ? counts.get(c) + 1 : 1); }
        ArrayList<String> categories = new ArrayList<>(); categories.add("All"); categories.addAll(counts.keySet());
        if (!categories.contains(library.category)) { library.filter("All"); updateLibrary(); }
        for (String category : categories) {
            int count = category.equals("All") ? recipes.length() : counts.get(category);
            TextView item = action(category + " (" + count + ")", () -> { library.filter(category); hideKeyboard(); render(); });
            item.setTextSize(17); item.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL); item.setMaxLines(2);
            item.setBackground(rounded(library.category.equals(category) ? appearance.selected : Color.TRANSPARENT, 6));
            menu.addView(item, new LinearLayout.LayoutParams(portrait() ? dp(150) : -1, dp(56 * Math.max(1f, getResources().getConfiguration().fontScale))));
        }
        int savedCount = savedRecipePreviews().length();
        if (savedCount > 0) {
            TextView previews = action("Saved previews (" + savedCount + ")", () -> { savedPreviews = true; savedPreviewIndex = 0; hideKeyboard(); render(); });
            previews.setTextSize(17); previews.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL); previews.setMaxLines(2);
            menu.addView(previews, new LinearLayout.LayoutParams(portrait() ? dp(150) : -1, dp(56 * Math.max(1f, getResources().getConfiguration().fontScale))));
        }
        if (portrait()) {
            TextView choose = action("Category: " + library.category + " ▾", () -> {
                String[] choices = categories.toArray(new String[0]);
                AlertDialog dialog = inputDialog(); dialog.setTitle("Recipe category");
                LinearLayout options = new LinearLayout(this); options.setOrientation(1);
                for (String choice : choices) options.addView(action(choice, () -> {
                    recipeUserInput(); library.filter(choice); hideKeyboard(); dialog.dismiss(); render();
                }));
                ScrollView scroll = new ScrollView(this); scroll.addView(options); dialog.setView(scroll);
                dialog.setButton(-2, "Cancel", (d,w) -> {});
                dialog.setOnDismissListener(d -> untrackDialog(dialog)); dialog.show(); trackDialog(dialog);
            });
            catalog.addView(choose, new LinearLayout.LayoutParams(-1, dp(56)));
            if (savedCount > 0) catalog.addView(action("Saved previews (" + savedCount + ")", () -> {savedPreviews=true; hideKeyboard(); render();}));
        } else {
            ScrollView menuScroll = new ScrollView(this); menuScroll.addView(menu); catalog.addView(menuScroll, new LinearLayout.LayoutParams(dp(190), -1));
        }
        LinearLayout resultColumn = new LinearLayout(this); resultColumn.setOrientation(1);
        librarySummary = text("", 16, muted); resultColumn.addView(librarySummary, new LinearLayout.LayoutParams(-1, dp(30)));
        librarySummary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        libraryResults = new LinearLayout(this); libraryResults.setOrientation(1); resultColumn.addView(libraryResults, new LinearLayout.LayoutParams(-1, 0, 1));
        catalog.addView(resultColumn, portrait() ? new LinearLayout.LayoutParams(-1, 0, 1) : new LinearLayout.LayoutParams(0, -1, 1)); body.addView(catalog, new LinearLayout.LayoutParams(-1, 0, 1));
        searchField.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            public void onTextChanged(CharSequence value, int start, int before, int count) { library.search(value.toString()); updateLibrary(); renderLibraryResults(); }
            public void afterTextChanged(android.text.Editable value) {}
        });
        // Keep the keyboard closed until the user explicitly selects Search.
        searchField.clearFocus(); body.setFocusableInTouchMode(true); body.requestFocus();
        renderLibraryResults();
    }
    private void renderLibraryResults() {
        releaseImages(); libraryResults.removeAllViews();
        librarySummary.setText(library.count() + (library.count() == 1 ? " recipe" : " recipes") + " · " + library.category);
        List<String> page = library.pageIds();
        if (page.isEmpty()) {
            TextView empty = text("No recipes match. Clear search or choose another category.", 24, muted);
            empty.setGravity(Gravity.CENTER); libraryResults.addView(empty, new LinearLayout.LayoutParams(-1, 0, 1));
        } else for (int row = 0; row < (portrait()?3:2); row++) {
            LinearLayout line = new LinearLayout(this);
            for (int column = 0; column < (portrait()?2:3); column++) {
                int n = row * (portrait()?2:3) + column;
                LinearLayout tile = new LinearLayout(this); tile.setOrientation(1); tile.setPadding(dp(6), dp(5), dp(6), dp(5));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1); lp.setMargins(dp(4), dp(4), dp(4), dp(4)); line.addView(tile, lp);
                if (n >= page.size()) continue;
                String id = page.get(n); JSONObject r = recipeById(id);
                tile.setBackground(rounded(appearance.surface, 6));
                tile.addView(image(r.optString("thumbnail_path"), true), new LinearLayout.LayoutParams(-1, 0, 1));
                TextView title = text(r.optString("title"), 19, white); title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tile.addView(title, new LinearLayout.LayoutParams(-1, dp(54 * Math.max(1f, getResources().getConfiguration().fontScale))));
                tile.addView(text("About " + r.optInt("minutes") + " min", 13, muted));
                tile.setFocusable(true); tile.setContentDescription("Open recipe: " + r.optString("title"));
                tile.setOnClickListener(v -> { recipeUserInput(); library.choose(id); recipeTextPage=0; hideKeyboard(); render(); });
            }
            libraryResults.addView(line, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        LinearLayout footer = new LinearLayout(this); footer.setGravity(Gravity.CENTER_VERTICAL);
        TextView previous = action(portrait() ? "‹" : "‹ Previous", () -> swipe(-1)); previous.setEnabled(library.pages() > 1); previous.setContentDescription("Previous library page");
        TextView next = action(portrait() ? "›" : "Next ›", () -> swipe(1)); next.setEnabled(library.pages() > 1); next.setContentDescription("Next library page");
        footer.addView(previous, new LinearLayout.LayoutParams(0, dp(48), 1));
        footer.addView(text("Page " + (library.page + 1) + " / " + library.pages(), 18, muted));
        footer.addView(next, new LinearLayout.LayoutParams(0, dp(48), 1)); libraryResults.addView(footer);
    }
    private void swipe(int delta) {
        if (tab.equals("Cookbook") && savedPreviews) {
            int count = savedRecipePreviews().length();
            if (count > 0) savedPreviewIndex = (savedPreviewIndex + delta + count) % count;
        } else if (tab.equals("Cookbook")) { library.swipe(delta); recipeTextPage=0; }
        else if (cards.length() > 0) { index = (index + delta + cards.length()) % cards.length(); rememberCard(); }
        render();
    }
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (displayTouch(e)) return true;
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            downX = e.getX(); downY = e.getY();
            if (tab.equals("Photos")) { photoControls.interact(SystemClock.uptimeMillis()); applyPhotoControls(); }
        }
        if (e.getAction() == MotionEvent.ACTION_UP) {
            float x = e.getX() - downX, y = e.getY() - downY;
            if (!(getCurrentFocus() instanceof EditText) && Math.abs(x) > dp(70) && Math.abs(x) > Math.abs(y) * 1.4) {
                // Cancel the original child touch so a swipe cannot also choose a tile.
                MotionEvent cancel = MotionEvent.obtain(e); cancel.setAction(MotionEvent.ACTION_CANCEL); super.dispatchTouchEvent(cancel); cancel.recycle();
                swipe(x < 0 ? 1 : -1); return true;
            }
        }
        return super.dispatchTouchEvent(e);
    }
    private float systemBrightness() {
        try { return android.provider.Settings.System.getInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS)/255f; }
        catch (android.provider.Settings.SettingNotFoundException e) { return .5f; }
    }
    private void applyDisplayBrightness() {
        handler.removeCallbacks(displayTimer);
        if (destroyed || !displayRuntime.foreground) return;
        FrameSettings.Result result=display.evaluate(displayRuntime, SystemClock.elapsedRealtime(), Calendar.getInstance(), systemBrightness());
        setWindowBrightness(getWindow(), result.brightness);
        for (AlertDialog dialog : displayDialogs) if (dialog.getWindow()!=null) setWindowBrightness(dialog.getWindow(), result.brightness);
        if (result.nextDelay != Long.MAX_VALUE) handler.postDelayed(displayTimer, Math.max(1, result.nextDelay));
    }
    private void setWindowBrightness(Window window, float brightness) {
        WindowManager.LayoutParams params=window.getAttributes();
        if (params.screenBrightness != brightness) { params.screenBrightness=brightness; window.setAttributes(params); }
    }
    private boolean displayTouch(MotionEvent event) {
        long now=SystemClock.elapsedRealtime();
        int action = event.getActionMasked();
        if (displayRuntime.foreground) {
            if (action == MotionEvent.ACTION_DOWN) recipeGestureInFlight = true;
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) recipeGestureInFlight = false;
            if (action == 0 || action == 1 || action == 2 || action == 5 || action == 6) recipeUserInput();
        }
        FrameSettings.Result before=display.evaluate(displayRuntime, now, Calendar.getInstance(), systemBrightness());
        boolean consume=displayRuntime.input(event.getActionMasked(), now, display.wakeDuration, before.dimmed);
        applyDisplayBrightness();
        scheduleRecipeReturn();
        return consume;
    }
    private boolean reverseDefaultRotation() {
        int id=getResources().getIdentifier("config_reverseDefaultRotation", "bool", "android");
        return id!=0 && getResources().getBoolean(id);
    }
    private void applyDisplayOrientation() {
        setRequestedOrientation(display.orientationRequest(hasAccelerometer));
    }
    private void lockCurrentOrientation() {
        display.lockCurrent(getWindowManager().getDefaultDisplay().getRotation(), portrait(), reverseDefaultRotation());
        displayChanged(false);
    }
    private void displayChanged(boolean themeChanged) {
        FrameSettingsStore.write(getPreferences(0), display);
        if (themeChanged) { recreate(); return; }
        applyDisplayOrientation();
        applyDisplayBrightness();
        render();
    }
    private void trackDialog(AlertDialog dialog) {
        displayDialogs.add(dialog); handler.removeCallbacks(hidePhotoControls); handler.removeCallbacks(recipeReturnTimer); applyDisplayBrightness();
    }
    private void untrackDialog(AlertDialog dialog) {
        displayDialogs.remove(dialog);
        evaluateRecipeReturn();
        if (!destroyed && displayDialogs.isEmpty() && tab.equals("Photos")) { photoControls.show(SystemClock.uptimeMillis()); applyPhotoControls(); }
    }
    protected void onResume() {
        super.onResume();
        displayRuntime.resume();
        if (recipeLastInput < 0) recipeLastInput = SystemClock.elapsedRealtime();
        evaluateRecipeReturn();
        if (updater!=null) updater.resume();
        if (timeReceiver == null) timeReceiver = new android.content.BroadcastReceiver() {
            public void onReceive(android.content.Context context, android.content.Intent intent) { applyDisplayBrightness(); refreshClocks(); }
        };
        android.content.IntentFilter filter=new android.content.IntentFilter();
        filter.addAction(android.content.Intent.ACTION_TIME_CHANGED); filter.addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED); filter.addAction(android.content.Intent.ACTION_DATE_CHANGED);
        registerReceiver(timeReceiver, filter); receiverRegistered=true;
        if (!brightnessObserverRegistered) {
            try {
                getContentResolver().registerContentObserver(android.provider.Settings.System.getUriFor(android.provider.Settings.System.SCREEN_BRIGHTNESS), false, brightnessObserver);
                brightnessObserverRegistered=true;
            } catch (SecurityException e) { /* Still re-evaluate on resume/touch if observation is unavailable. */ }
        }
        handler.removeCallbacks(timer); handler.removeCallbacks(poller);
        handler.post(timer); handler.post(poller); applyDisplayBrightness();
        if (tab.equals("Photos")) {
            photoControls.expire(SystemClock.uptimeMillis(), accessiblePhotos()); applyPhotoControls();
        }
    }
    protected void onPause() {
        if (updater!=null) updater.pause();
        displayRuntime.pause(); recipeGestureInFlight = false; detachPhotoClock();
        handler.removeCallbacks(recipeReturnTimer);
        handler.removeCallbacks(displayTimer); handler.removeCallbacks(timer); handler.removeCallbacks(poller);
        handler.removeCallbacks(hidePhotoControls); handler.removeCallbacks(hidePhotoHint);
        if (receiverRegistered) { unregisterReceiver(timeReceiver); receiverRegistered=false; }
        if (brightnessObserverRegistered) { getContentResolver().unregisterContentObserver(brightnessObserver); brightnessObserverRegistered=false; }
        super.onPause();
    }
    private void settings() {
        new FrameDisplayControls(this, display, new FrameDisplayControls.Host() {
            public void changed(boolean recreate) { displayChanged(recreate); }
            public void lockCurrent() { lockCurrentOrientation(); }
            public void advanced() { advancedSettings(); }
            public void updater() { if (updater!=null) updater.menu(); }
            public boolean touch(MotionEvent e) { return displayTouch(e); }
            public void input() { recipeUserInput(); }
            public void opened(AlertDialog dialog) { trackDialog(dialog); }
            public void closed(AlertDialog dialog) { untrackDialog(dialog); }
        }, hasAccelerometer).menu();
    }
    private AlertDialog inputDialog() {
        return new AlertDialog(this) {
            public boolean dispatchTouchEvent(MotionEvent event) { return displayTouch(event) || super.dispatchTouchEvent(event); }
            public boolean dispatchKeyEvent(KeyEvent event) { recipeUserInput(); return super.dispatchKeyEvent(event); }
            public boolean dispatchGenericMotionEvent(MotionEvent event) { recipeUserInput(); return super.dispatchGenericMotionEvent(event); }
        };
    }
    private void advancedSettings() {
        handler.removeCallbacks(hidePhotoControls);
        EditText field = new RecipeSearchInput(this, () -> recipeUserInput()); field.setText(base); field.setSingleLine();
        AlertDialog dialog = inputDialog();
        dialog.setTitle("Advanced · Content source");
        dialog.setMessage("The address of your frame gateway. Changes take effect immediately."); dialog.setView(field);
        dialog.setButton(-1,"Save", (d,w) -> {
            String next = field.getText().toString().replaceAll("/$", "");
            if (next.matches("http://[a-zA-Z0-9.:-]+")) {
                base = next; cookbookCheck = 0; getPreferences(0).edit().putString("server", base).apply(); poll();
            } else Toast.makeText(this, "Enter an http:// address", 0).show();
        });
        dialog.setButton(-3,"Original photos", (d,w) -> restorePhotos()); dialog.setButton(-2,"Cancel", (d,w)->{});
        dialog.setOnDismissListener(d -> untrackDialog(dialog)); dialog.show(); trackDialog(dialog);
    }
    private void restorePhotos() {
        worker.execute(() -> {
            try {
                java.lang.Process proc = Runtime.getRuntime().exec("/system/xbin/su");
                try (OutputStream stream = proc.getOutputStream()) { stream.write("pm enable com.efercro.os.aimor\npm enable com.yhk.qeota\nexit\n".getBytes("UTF-8")); }
                if (proc.waitFor() != 0) throw new IOException("Unable to restore original app");
                handler.post(() -> {
                    android.content.Intent intent = getPackageManager().getLaunchIntentForPackage("com.efercro.os.aimor");
                    if (intent != null) startActivity(intent); else Toast.makeText(this, "Original app enabled. Restart the frame to open it.", 1).show();
                });
            } catch (Exception e) { handler.post(() -> Toast.makeText(this, "Could not open the original app.", 1).show()); }
        });
    }
    private void checkActive() throws IOException {
        if (destroyed || Thread.currentThread().isInterrupted()) throw new IOException("Cache sync cancelled");
    }
    private String read(InputStream in) throws IOException {
        try (InputStream stream = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192]; int n;
            while ((n = stream.read(b)) != -1) { checkActive(); out.write(b, 0, n); if (out.size() > 2 * 1024 * 1024) throw new IOException("Response too large"); }
            return new String(out.toByteArray(), "UTF-8");
        }
    }
    private HttpURLConnection connection(String path) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        c.setConnectTimeout(4000); c.setReadTimeout(6000); c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Authorization", "Bearer " + readToken); return c;
    }
    private File imageFile(String path) { return new File(getFilesDir(), "img-" + path.replaceAll("[^a-zA-Z0-9.-]", "_")); }
    private void cacheImage(String path, boolean libraryAsset, boolean thumbnail) throws Exception {
        if (!(libraryAsset ? OfflineAssets.cookbookPath(path) : path.matches("/media/[a-f0-9]{64}\\.(png|jpg|webp)"))) throw new IOException("Invalid image path");
        // Serialize cache admission, writes and trim, including across Activity instances.
        synchronized (OfflineAssets.class) {
            checkActive();
            File target = imageFile(path);
            if (target.isFile() && !(libraryAsset && invalidCookbookImages.contains(path))) {
                try { if (libraryAsset) verifyImage(target, path, thumbnail); return; }
                catch (Exception e) { /* Keep the existing file until a verified replacement is ready. */ }
            }
            final int limit = libraryAsset ? cookbookAssetLimit : deckAssetLimit;
            OfflineAssets.stage(target, limit, cacheLimitBytes, tmp -> {
                // Budget admission occurs before opening the connection or writing any bytes.
                HttpURLConnection conn = connection(path);
                try {
                    try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                        byte[] b = new byte[8192]; int n, total = 0;
                        while ((n = in.read(b)) != -1) {
                            checkActive();
                            if (n > limit - total) throw new IOException("Image too large");
                            total += n; out.write(b, 0, n);
                        }
                        out.getFD().sync();
                    }
                } finally { conn.disconnect(); }
            }, libraryAsset ? tmp -> verifyImage(tmp, path, thumbnail) : null);
            if (libraryAsset) invalidCookbookImages.remove(path);
        }
    }
    private void verifyImage(File file, String path, boolean thumbnail) throws Exception {
        OfflineAssets.verify(file, path);
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(file.getPath(), o);
        if (o.outWidth != (thumbnail ? 384 : 1280) || o.outHeight != (thumbnail ? 200 : 800)) throw new IOException("Invalid cookbook dimensions");
    }
    private boolean cacheDeck(JSONArray arr) throws Exception {
        boolean repaired = false;
        for (int i = 0; i < arr.length(); i++) {
            checkActive();
            JSONObject c = arr.getJSONObject(i);
            if (c.optString("type").equals("image")) {
                String path = c.getString("image_path");
                if (!imageFile(path).isFile()) repaired = true;
                cacheImage(path, false, false);
            }
        }
        return repaired;
    }
    private boolean syncDeck(JSONObject incoming) throws Exception {
        JSONArray next = incoming.getJSONArray("cards");
        if (next.length() < 1 || next.length() > 20) throw new IOException("Invalid cards");
        incoming.getLong("revision");
        // Retain incoming assets until the authoritative index is durable. Activity
        // recreation can leave an old worker running alongside a new one's trim.
        synchronized (OfflineAssets.class) {
            checkActive();
            boolean repaired = cacheDeck(next);
            save("state.json", incoming);
            return repaired;
        }
    }
    private void save(String name, JSONObject data) throws Exception {
        File target = new File(getFilesDir(), name);
        checkActive();
        String encoded = data.toString();
        try { if (target.isFile() && encoded.equals(read(new FileInputStream(target)))) return; }
        catch (IOException e) { /* Replace a truncated/oversized saved index on recovery. */ }
        byte[] bytes = encoded.getBytes("UTF-8");
        checkActive();
        OfflineAssets.stage(target, bytes.length, cacheLimitBytes, tmp -> {
            try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(bytes); out.getFD().sync(); }
        }, null);
    }
    private void validateCookbook(JSONObject incoming) throws Exception {
        JSONArray arr = incoming.getJSONArray("recipes");
        if (incoming.getInt("version") != 1 || arr.length() > 50 || incoming.toString().length() > 512 * 1024) throw new IOException("Invalid cookbook");
        if (!incoming.getString("revision").matches("empty|[a-f0-9]{64}")) throw new IOException("Invalid cookbook revision");
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject r = arr.getJSONObject(i);
            if (!r.getString("id").matches("[a-zA-Z0-9_-]{1,64}") || !ids.add(r.getString("id")) || r.getString("title").length() > 90 || r.getString("category").length() > 32 || !r.getBoolean("photo_representative")) throw new IOException("Invalid recipe");
            if (!OfflineAssets.cookbookPath(r.getString("detail_path")) || !OfflineAssets.cookbookPath(r.getString("thumbnail_path"))) throw new IOException("Invalid recipe images");
        }
    }
    private void syncCookbook() throws Exception {
        HttpURLConnection conn = connection("/cookbook"); JSONObject incoming;
        try { incoming = new JSONObject(read(conn.getInputStream())); } finally { conn.disconnect(); }
        validateCookbook(incoming);
        JSONArray arr = incoming.getJSONArray("recipes");
        final boolean repaired;
        // Verification, downloads and index publication are one trim-free transaction.
        synchronized (OfflineAssets.class) {
            checkActive();
            boolean complete = new File(getFilesDir(), "cookbook.json").isFile();
            for (int i = 0; complete && i < arr.length(); i++) {
                checkActive();
                JSONObject r = arr.getJSONObject(i);
                for (String key : new String[]{"thumbnail_path", "detail_path"}) {
                    String path = r.getString(key);
                    if (invalidCookbookImages.contains(path)) { complete = false; break; }
                    // Recheck bytes and decoded bounds every sync, including process startup
                    // and same-length changes made after a previous successful verification.
                    try { verifyImage(imageFile(path), path, key.equals("thumbnail_path")); }
                    catch (Exception e) { complete = false; break; }
                }
            }
            if (complete && incoming.optString("revision").equals(cookbook.optString("revision"))) return;
            repaired = !complete;
            for (int i = 0; i < arr.length(); i++) {
                checkActive();
                JSONObject r = arr.getJSONObject(i);
                cacheImage(r.getString("thumbnail_path"), true, true); cacheImage(r.getString("detail_path"), true, false);
            }
            // Keep the old offline index until ALL assets are verified and durable.
            save("cookbook.json", incoming);
        }
        handler.post(() -> {
            if (destroyed) return;
            boolean changed = !incoming.optString("revision").equals(cookbook.optString("revision"));
            cookbook = incoming; recipes = arr;
            if ((changed || repaired) && tab.equals("Cookbook")) render();
        });
    }
    private void trimCache() throws Exception {
        synchronized (OfflineAssets.class) {
            checkActive();
            Set<String> keep = new HashSet<>();
            try { JSONArray all = load("state.json").getJSONArray("cards");
                for (int i = 0; i < all.length(); i++) { String p = all.getJSONObject(i).optString("image_path"); if (!p.isEmpty()) keep.add(imageFile(p).getName()); }
            } catch (Exception e) { /* Corrupt/missing index must not prevent a recovery poll. */ }
            try { JSONArray all = load("cookbook.json").getJSONArray("recipes");
                for (int i = 0; i < all.length(); i++) for (String key : new String[]{"thumbnail_path", "detail_path"}) keep.add(imageFile(all.getJSONObject(i).getString(key)).getName());
            } catch (Exception e) { /* The other complete collection remains independently usable. */ }
            // Cancellation during index reads must never turn a partial keep set
            // into permission to delete an authoritative collection's assets.
            checkActive();
            OfflineAssets.trim(getFilesDir(), keep);
        }
    }
    private void poll() {
        if (busy || destroyed) return; busy = true;
        worker.execute(() -> {
            try {
                trimCache();
                HttpURLConnection conn = connection("/state"); JSONObject incoming;
                try { incoming = new JSONObject(read(conn.getInputStream())); } finally { conn.disconnect(); }
                boolean repaired = syncDeck(incoming); long rev = incoming.getLong("revision");
                handler.post(() -> {
                    if (destroyed) return; connected = true;
                    if (rev != revision) {
                        rememberCard(); state = incoming; revision = rev;
                        String wanted = incoming.optString("focus_id");
                        if (!wanted.isEmpty()) {
                            if (LibraryNavigation.weekly(wanted)) { weekId = wanted; tab = "Meal Plan"; }
                            else if (LibraryNavigation.recipeCard(wanted)) { tab = "Cookbook"; }
                            else { photoId = wanted; tab = "Photos"; }
                        }
                        render();
                    } else if (repaired && !tab.equals("Cookbook")) render();
                    status.setText("● CONNECTED"); status.setTextColor(color);
                });
                // Independent cookbook failure never discards the working deck/cache.
                if (System.currentTimeMillis() - cookbookCheck > 30000) {
                    cookbookCheck = System.currentTimeMillis();
                    try { syncCookbook(); }
                    catch (Exception e) { handler.post(() -> { if (!destroyed && tab.equals("Cookbook")) status.setText("SAVED COOKBOOK · SYNC PENDING"); }); }
                }
            } catch (Exception e) {
                handler.post(() -> { if (!destroyed) { connected = false; status.setText("OFFLINE · SAVED CONTENT"); status.setTextColor(muted); } });
            } finally {
                // Defer deletion until queued UI updates have detached the previous screen.
                handler.post(() -> {
                    if (destroyed) return;
                    worker.execute(() -> { try { trimCache(); } catch (Exception e) {} handler.post(() -> busy = false); });
                });
            }
        });
    }
    protected void onDestroy() {
        if (updater!=null) updater.pause();
        destroyed = true; detachPhotoClock(); clock = null; date = null;
        displayRuntime.pause();
        if (receiverRegistered) { unregisterReceiver(timeReceiver); receiverRegistered=false; }
        if (brightnessObserverRegistered) { getContentResolver().unregisterContentObserver(brightnessObserver); brightnessObserverRegistered=false; }
        for (AlertDialog dialog : new ArrayList<>(displayDialogs)) dialog.dismiss();
        displayDialogs.clear(); handler.removeCallbacksAndMessages(null); worker.shutdownNow();
        if (web != null) web.destroy(); if (screen != null) screen.removeAllViews(); releaseImages(); super.onDestroy();
    }
    public void onBackPressed() {
        if (tab.equals("Cookbook") && savedPreviews) { savedPreviews = false; render(); }
        else if (tab.equals("Cookbook") && library.selected != null) { library.back(); render(); }
        else if (tab.equals("Photos")) togglePhotoControls();
        else switchTab("Photos");
    }
}
