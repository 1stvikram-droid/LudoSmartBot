package com.custom.ludobot;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

public class BotService extends AccessibilityService {
    private WindowManager wm;
    private View bubble;
    private View panel;
    private WindowManager.LayoutParams bubbleParams;
    private WindowManager.LayoutParams panelParams;
    private SharedPreferences prefs;
    private TextView progress;
    private TextView botToggle;
    private boolean botEnabled;
    private int touchSlop;
    private final Handler scanHandler = new Handler(Looper.getMainLooper());
    private TextRecognizer textRecognizer;
    private boolean scanActive = false;
    private boolean resultCounted = false;
    private long lastPlayAgainTap = 0L;
    private long lastResultCount = 0L;
    private long lastDiceTap = 0L;
    private boolean tokenTapPending = false;
    private long lastTokenTap = 0L;
    private long screenshotCount = 0L;
    private int stableDiceValue = 0;
    private int stableDiceFrames = 0;
    private int preRollDiceValue = 0;
    private boolean awaitingMoveVerification = false;
    private int lastTappedTokenX = -1;
    private int lastTappedTokenY = -1;
    private int lastTappedTokenColor = -1;
    private int tokenTapAttempts = 0;
    private long lastMoveVerify = 0L;

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        prefs = getSharedPreferences("bot_settings", MODE_PRIVATE);
        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        botEnabled = prefs.getBoolean("bot_enabled", false);
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        showBubble();
        scanActive = true;
        scheduleScreenshot();
    }

    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }

    private GradientDrawable bg(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), 0x66FFFFFF);
        return d;
    }

    private WindowManager.LayoutParams layoutParams(int width, int height) {
        int type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
            width, height, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = prefs.getInt("float_x", dp(8));
        p.y = prefs.getInt("float_y", dp(220));
        return p;
    }

    private TextView label(String text, int size, int color) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(7), dp(5), dp(7), dp(5));
        return v;
    }

    private void showBubble() {
        if (bubble != null) return;
        TextView b = label("LB", 13, 0xFFFFFFFF);
        b.setTypeface(null, android.graphics.Typeface.BOLD);
        b.setBackground(bg(0xEE123B60, 24));
        bubble = b;
        bubbleParams = layoutParams(dp(44), dp(44));
        try { wm.addView(bubble, bubbleParams); }
        catch (RuntimeException e) { bubble = null; return; }
        final int[] start = new int[2];
        final float[] raw = new float[2];
        final boolean[] moved = new boolean[1];
        b.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    start[0] = bubbleParams.x; start[1] = bubbleParams.y;
                    raw[0] = event.getRawX(); raw[1] = event.getRawY();
                    moved[0] = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    int dx = (int)(event.getRawX() - raw[0]);
                    int dy = (int)(event.getRawY() - raw[1]);
                    if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) moved[0] = true;
                    if (moved[0]) {
                        bubbleParams.x = Math.max(0, start[0] + dx);
                        bubbleParams.y = Math.max(0, start[1] + dy);
                        try { wm.updateViewLayout(bubble, bubbleParams); } catch (Exception ignored) {}
                        savePosition(bubbleParams.x, bubbleParams.y);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved[0]) expandPanel();
                    return true;
            }
            return true;
        });
    }

    private void expandPanel() {
        if (bubble != null) {
            try { wm.removeView(bubble); } catch (Exception ignored) {}
            bubble = null;
        }
        if (panel != null) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(6), dp(5), dp(6), dp(5));
        box.setBackground(bg(0xF0182635, 12));
        box.setElevation(dp(5));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("LUDO BOT", 12, 0xFFFFFFFF);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(title, new LinearLayout.LayoutParams(0, dp(30), 1));
        TextView collapse = label("−", 19, 0xFFFFFFFF);
        collapse.setBackground(bg(0xFF34495E, 8));
        head.addView(collapse, new LinearLayout.LayoutParams(dp(34), dp(30)));
        collapse.setOnClickListener(v -> collapsePanel());
        box.addView(head);

        progress = label("", 10, 0xFFEAF2F8);
        progress.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        progress.setPadding(dp(5), dp(3), dp(5), dp(5));
        box.addView(progress);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        botToggle = control(botEnabled ? "PAUSE" : "START", botEnabled ? 0xFF087F5B : 0xFF245A82);
        botToggle.setOnClickListener(v -> {
            botEnabled = !botEnabled;
            if (botEnabled && !prefs.getBoolean("sequence_active", false)) {
                botEnabled = false;
                setStatus("First press START clone sequence in the main app.");
                return;
            }
            prefs.edit().putBoolean("bot_enabled", botEnabled).apply();
            botToggle.setText(botEnabled ? "PAUSE" : "START");
            botToggle.setBackground(bg(botEnabled ? 0xFF087F5B : 0xFF245A82, 7));
            updateProgress();
        });
        row1.addView(botToggle, new LinearLayout.LayoutParams(0, dp(34), 1));
        TextView plus = control("GAME +1", 0xFF245A82);
        plus.setOnClickListener(v -> {
            int done = prefs.getInt("games_done", 0) + 1;
            prefs.edit().putInt("games_done", done).apply();
            updateProgress();
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(34), 1);
        p.leftMargin = dp(4);
        row1.addView(plus, p);
        box.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        TextView next = control("NEXT", 0xFF74531C);
        next.setOnClickListener(v -> nextClone());
        row2.addView(next, new LinearLayout.LayoutParams(0, dp(32), 1));
        TextView stop = control("STOP", 0xFF8B2635);
        stop.setOnClickListener(v -> {
            botEnabled = false;
            prefs.edit().putBoolean("bot_enabled", false).putBoolean("sequence_active", false).apply();
            botToggle.setText("START");
            botToggle.setBackground(bg(0xFF245A82, 7));
            updateProgress();
        });
        LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, dp(32), 1);
        q.leftMargin = dp(4);
        row2.addView(stop, q);
        box.addView(row2);

        panel = box;
        panelParams = layoutParams(dp(188), WindowManager.LayoutParams.WRAP_CONTENT);
        try {
            wm.addView(panel, panelParams);
            updateProgress();
        } catch (RuntimeException e) {
            panel = null;
            progress = null;
            botToggle = null;
            showBubble();
            return;
        }
        attachDrag(head, panelParams, panel);
    }

    private TextView control(String text, int color) {
        TextView v = label(text, 10, 0xFFFFFFFF);
        v.setTypeface(null, android.graphics.Typeface.BOLD);
        v.setBackground(bg(color, 7));
        return v;
    }

    private void attachDrag(View handle, WindowManager.LayoutParams p, View target) {
        final int[] start = new int[2];
        final float[] raw = new float[2];
        handle.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                start[0] = p.x; start[1] = p.y;
                raw[0] = e.getRawX(); raw[1] = e.getRawY();
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_MOVE) {
                p.x = Math.max(0, start[0] + (int)(e.getRawX() - raw[0]));
                p.y = Math.max(0, start[1] + (int)(e.getRawY() - raw[1]));
                try { wm.updateViewLayout(target, p); } catch (Exception ignored) {}
                savePosition(p.x, p.y);
                return true;
            }
            return e.getAction() == MotionEvent.ACTION_UP;
        });
    }

    private void collapsePanel() {
        if (panel != null) {
            try { wm.removeView(panel); } catch (Exception ignored) {}
            panel = null; progress = null; botToggle = null;
        }
        showBubble();
    }

    private void savePosition(int x, int y) {
        if (prefs != null) prefs.edit().putInt("float_x", x).putInt("float_y", y).apply();
    }

    private void setStatus(String message) {
        if (progress != null) progress.setText(message);
    }

    private void updateProgress() {
        if (progress == null || prefs == null) return;
        int index = prefs.getInt("queue_index", 0);
        int totalApps = prefs.getInt("clone_limit", 30);
        int games = prefs.getInt("games_per_clone", 13);
        int done = prefs.getInt("games_done", 0);
        progress.setText("App " + Math.min(index + 1, totalApps) + "/" + totalApps
            + "   Games " + done + "/" + games);
    }

    /** After each app, return Home and find the next visible Ludo icon by its
     * accessibility label and screen bounds. No package names or app launch intents. */
    private void nextClone() {
        int done = prefs.getInt("games_done", 0);
        int games = prefs.getInt("games_per_clone", 13);
        if (done < games) {
            if (progress != null) progress.setText("Games remaining: " + (games - done));
            return;
        }
        int next = prefs.getInt("queue_index", 0) + 1;
        int limit = prefs.getInt("clone_limit", 30);
        prefs.edit().putInt("queue_index", next).putInt("games_done", 0)
            .putBoolean("awaiting_home_icon", next < limit).apply();
        if (next >= limit) {
            prefs.edit().putBoolean("sequence_active", false).putBoolean("bot_enabled", false).apply();
            botEnabled = false;
            if (botToggle != null) {
                botToggle.setText("START");
                botToggle.setBackground(bg(0xFF245A82, 7));
            }
            if (progress != null) progress.setText("30-app limit reached. Sequence stopped.");
            performGlobalAction(GLOBAL_ACTION_HOME);
            return;
        }
        if (progress != null) progress.setText("App finished. Returning Home to find next Ludo icon...");
        performGlobalAction(GLOBAL_ACTION_HOME);
    }

    private void scanHomeForNextClone() {
        if (prefs == null || !prefs.getBoolean("sequence_active", false)
                || !prefs.getBoolean("awaiting_home_icon", false)) return;
        android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            setStatus("Home screen labels unavailable. Waiting for launcher accessibility tree...");
            return;
        }
        java.util.ArrayList<android.view.accessibility.AccessibilityNodeInfo> candidates = new java.util.ArrayList<>();
        collectLudoIcons(root, candidates);
        java.util.Collections.sort(candidates, (a, b) -> {
            android.graphics.Rect ra = new android.graphics.Rect();
            android.graphics.Rect rb = new android.graphics.Rect();
            a.getBoundsInScreen(ra); b.getBoundsInScreen(rb);
            if (Math.abs(ra.top - rb.top) > 18) return Integer.compare(ra.top, rb.top);
            return Integer.compare(ra.left, rb.left);
        });
        String visited = prefs.getString("visited_home_icons", "");
        for (android.view.accessibility.AccessibilityNodeInfo node : candidates) {
            android.view.accessibility.AccessibilityNodeInfo clickable = node;
            while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
            if (clickable == null) continue;
            android.graphics.Rect bounds = new android.graphics.Rect();
            clickable.getBoundsInScreen(bounds);
            String key = bounds.left + ":" + bounds.top + ":" + bounds.right + ":" + bounds.bottom;
            if (visited.contains("|" + key + "|")) continue;
            boolean clicked = clickable.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
            if (!clicked) continue;
            prefs.edit().putString("visited_home_icons", visited + "|" + key + "|")
                .putLong("home_app_launch_time", SystemClock.elapsedRealtime())
                .putBoolean("awaiting_home_icon", false).apply();
            tokenTapPending = false;
            awaitingMoveVerification = false;
            tokenTapAttempts = 0;
            lastTappedTokenX = lastTappedTokenY = lastTappedTokenColor = -1;
            resultCounted = false;
            if (progress != null) progress.setText("Opened visible Ludo icon " + (prefs.getInt("queue_index", 0) + 1)
                + ". Playing " + prefs.getInt("games_per_clone", 13) + " games.");
            return;
        }
        setStatus("No new visible Ludo icon label found. Keep clone icons on this Home page and check launcher labels.");
    }

    private void collectLudoIcons(android.view.accessibility.AccessibilityNodeInfo node,
            java.util.ArrayList<android.view.accessibility.AccessibilityNodeInfo> out) {
        if (node == null) return;
        CharSequence text = node.getText();
        CharSequence desc = node.getContentDescription();
        String label = ((text == null ? "" : text.toString()) + " "
            + (desc == null ? "" : desc.toString())).toLowerCase(java.util.Locale.ROOT);
        if (label.contains("ludo") && !label.contains("smart bot") && !label.contains("ludo bot")) {
            android.graphics.Rect r = new android.graphics.Rect();
            node.getBoundsInScreen(r);
            if (r.width() > 0 && r.height() > 0) out.add(node);
        }
        for (int i = 0; i < node.getChildCount(); i++) collectLudoIcons(node.getChild(i), out);
    }

    /** OCR fallback for result screens; uncertain screens are never acted on. */
    private void scheduleScreenshot() {
        scanHandler.postDelayed(() -> {
            if (!scanActive) return;
            try {
                if (prefs != null) {
                    botEnabled = prefs.getBoolean("bot_enabled", false);
                    if (botToggle != null) {
                        botToggle.setText(botEnabled ? "PAUSE" : "START");
                        botToggle.setBackground(bg(botEnabled ? 0xFF087F5B : 0xFF245A82, 7));
                    }
                }
                takeScreenshot(android.view.Display.DEFAULT_DISPLAY, getMainExecutor(),
                    new TakeScreenshotCallback() {
                        @Override public void onSuccess(ScreenshotResult result) {
                            Bitmap bitmap = null;
                            try {
                                HardwareBuffer buffer = result.getHardwareBuffer();
                                Bitmap hardware = Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
                                if (hardware != null) bitmap = hardware.copy(Bitmap.Config.ARGB_8888, false);
                                if (buffer != null) buffer.close();
                                if (bitmap != null) {
                                    screenshotCount++;
                                    if (prefs != null && prefs.getBoolean("awaiting_home_icon", false)) scanHomeForNextClone();
                                    if (botEnabled && prefs != null && prefs.getBoolean("sequence_active", false))
                                        setStatus("Screen OK #" + screenshotCount + ". Checking dice...");
                                    runOcr(bitmap);
                                } else {
                                    setStatus("Screenshot image conversion failed.");
                                }
                            } catch (Exception ignored) {
                                if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
                            } finally {
                                scheduleScreenshot();
                            }
                        }
                        @Override public void onFailure(int errorCode) {
                            setStatus("SCREENSHOT ERROR " + errorCode + ". Restart Accessibility service.");
                            scheduleScreenshot();
                        }
                    });
            } catch (Exception e) {
                setStatus("SCREENSHOT ERROR: " + e.getClass().getSimpleName());
                scheduleScreenshot();
            }
        }, 1800);
    }

    private void runOcr(Bitmap bitmap) {
        if (textRecognizer == null || bitmap == null) {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            return;
        }
        try {
            textRecognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener(result -> {
                    handleRecognizedText(result);
                    if (prefs != null) botEnabled = prefs.getBoolean("bot_enabled", false);
                    if (botEnabled && prefs != null
                            && prefs.getBoolean("sequence_active", false)
                            && !prefs.getBoolean("awaiting_home_icon", false)
                            && SystemClock.elapsedRealtime() - prefs.getLong("home_app_launch_time", 0L) > 7000L
                            && !hasPlayAgainText(result)) {
                        if (awaitingMoveVerification) {
                            verifyTokenMove(bitmap);
                        } else if (tokenTapPending) {
                            detectAndTapBottomToken(bitmap);
                        } else {
                            detectAndTapBottomDice(bitmap);
                        }
                    }
                })
                .addOnFailureListener(e -> setStatus("OCR ERROR: " + e.getClass().getSimpleName()))
                .addOnCompleteListener(task -> {
                    if (!bitmap.isRecycled()) bitmap.recycle();
                });
        } catch (Exception e) {
            if (!bitmap.isRecycled()) bitmap.recycle();
        }
    }

    private void handleRecognizedText(Text text) {
        StringBuilder all = new StringBuilder();
        android.graphics.Rect playBounds = null;
        boolean resultScreen = false;
        for (Text.TextBlock block : text.getTextBlocks()) {
            String normalized = (block.getText() == null ? "" : block.getText())
                .toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
            all.append(' ').append(normalized);
            if (normalized.contains("playagain")) {
                if (block.getBoundingBox() != null) playBounds = new android.graphics.Rect(block.getBoundingBox());
            }
            if (normalized.contains("victory") || normalized.contains("defeat")
                    || normalized.contains("youwin") || normalized.contains("youlose")
                    || normalized.contains("gameover")) resultScreen = true;
        }

        if ((resultScreen || playBounds != null) && !resultCounted) {
            prefs.edit().putInt("games_done", prefs.getInt("games_done", 0) + 1).apply();
            resultCounted = true;
            lastResultCount = SystemClock.elapsedRealtime();
            updateProgress();
        }
        if (!resultScreen && playBounds == null
                && SystemClock.elapsedRealtime() - lastResultCount > 2500) {
            resultCounted = false;
        }

        // Seeing "500" is not proof that the selected table is Classic 500.
        if (all.toString().contains("classic500") || all.toString().contains("500classic")) {
            prefs.edit().putBoolean("classic_500_text_seen", true).apply();
        }

        // Never perform game taps while the user has switched the bot OFF.
        // Only act on a clearly OCR-detected Play Again control while a sequence is active.
        long now = SystemClock.elapsedRealtime();
        boolean sequence = prefs.getBoolean("sequence_active", false);
        if (botEnabled && sequence && playBounds != null && now - lastPlayAgainTap > 5000) {
            lastPlayAgainTap = now;
            int completed = prefs.getInt("games_done", 0);
            int target = prefs.getInt("games_per_clone", 13);
            if (completed >= target) {
                // Finished the requested games for this clone: open the next selected clone.
                scanHandler.postDelayed(this::nextClone, 900);
            } else {
                tapScreen(playBounds.exactCenterX(), playBounds.exactCenterY());
            }
        }
    }


    private boolean hasPlayAgainText(Text text) {
        for (Text.TextBlock block : text.getTextBlocks()) {
            String s = block.getText() == null ? "" : block.getText().toLowerCase(java.util.Locale.ROOT)
                    .replaceAll("[^a-z0-9]", "");
            if (s.contains("playagain")) return true;
        }
        return false;
    }

    /**
     * Simple offline dice-button detector. Searches only the lower board area because
     * the user's seat is always at the bottom. It looks for a compact, nearly-square
     * bright die face containing several dark pip pixels, then taps its centre.
     * This deliberately does not try to choose a token after the roll.
     */
    private void detectAndTapBottomDice(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled() || !botEnabled || prefs == null
                || !prefs.getBoolean("sequence_active", false)) return;
        long now = SystemClock.elapsedRealtime();
        if (now - lastDiceTap < 4200L) return;

        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        float density = getResources().getDisplayMetrics().density;
        int minSize = Math.max(24, (int)(30 * density));
        int maxSize = Math.max(minSize + 8, (int)(68 * density));
        int step = Math.max(4, (int)(6 * density));
        int yStart = (int)(h * 0.52f);
        int yEnd = (int)(h * 0.94f);
        int xStart = (int)(w * 0.08f);
        int xEnd = (int)(w * 0.92f);

        double bestScore = 0.0;
        int bestX = -1, bestY = -1;
        for (int size = minSize; size <= maxSize; size += Math.max(4, (int)(8 * density))) {
            for (int cy = yStart + size / 2; cy <= yEnd - size / 2; cy += step) {
                for (int cx = xStart + size / 2; cx <= xEnd - size / 2; cx += step) {
                    int white = 0;
                    int dark = 0;
                    int samples = 0;
                    int inner = size / 7;
                    for (int yy = cy - size / 2 + inner; yy < cy + size / 2 - inner; yy += 2) {
                        for (int xx = cx - size / 2 + inner; xx < cx + size / 2 - inner; xx += 2) {
                            int color = bitmap.getPixel(xx, yy);
                            int red = android.graphics.Color.red(color);
                            int green = android.graphics.Color.green(color);
                            int blue = android.graphics.Color.blue(color);
                            int high = Math.max(red, Math.max(green, blue));
                            int low = Math.min(red, Math.min(green, blue));
                            if (red > 205 && green > 205 && blue > 205) white++;
                            if (high < 95 && low < 80) dark++;
                            samples++;
                        }
                    }
                    if (samples == 0) continue;
                    double whiteRatio = white / (double)samples;
                    double darkRatio = dark / (double)samples;
                    if (whiteRatio < 0.48 || darkRatio < 0.008 || darkRatio > 0.24) continue;

                    // A real die face usually has a bright body and a handful of dark pips.
                    double score = whiteRatio * 1.4 - Math.abs(darkRatio - 0.055) * 2.2;
                    if (score > bestScore && !isOverBotControls(cx, cy)) {
                        bestScore = score;
                        bestX = cx;
                        bestY = cy;
                    }
                }
            }
        }

        // Conservative threshold avoids tapping ordinary white board cells.
        if (bestX >= 0 && bestScore >= 0.48 && botEnabled
                && prefs.getBoolean("sequence_active", false)) {
            lastDiceTap = now;
            tokenTapPending = true;
            stableDiceValue = 0;
            stableDiceFrames = 0;
            LudoVision.Die before = LudoVision.readDie(bitmap);
            preRollDiceValue = before == null ? 0 : before.value;
            tapScreen(bestX, bestY);
            if (progress != null) progress.setText("Dice tapped. Looking for your token...");
        }
    }



    /**
     * Offline token picker: looks for a small, round, saturated token belonging to
     * the bottom seat. It does not assume a fixed player colour. Among candidates it
     * prefers the one nearest the board centre, which generally favours a token that
     * has already entered the track over tokens parked in the home yard.
     */
    private void detectAndTapBottomToken(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled() || !tokenTapPending
                || !botEnabled || prefs == null
                || !prefs.getBoolean("sequence_active", false)) return;
        long now = SystemClock.elapsedRealtime();
        if (now - lastTokenTap < 1800L) return;

        // Wait until the rolled die is stable in two consecutive screenshots.
        LudoVision.Die die = LudoVision.readDie(bitmap);
        if (die == null) {
            stableDiceValue = 0;
            stableDiceFrames = 0;
            if (progress != null) progress.setText("Dice result not clear yet. Reading screen again...");
            return;
        }
        if (die.value == stableDiceValue) stableDiceFrames++;
        else {
            stableDiceValue = die.value;
            stableDiceFrames = 1;
        }
        int requiredFrames = (preRollDiceValue != 0 && die.value == preRollDiceValue) ? 4 : 2;
        if (stableDiceFrames < requiredFrames) {
            if (progress != null) progress.setText("Dice detected: " + die.value + ". Confirming...");
            return;
        }

        LudoVision.Token token = LudoVision.findBottomToken(bitmap, die.value);
        if (token == null) {
            if (now - lastDiceTap > 11000L) {
                tokenTapPending = false;
                stableDiceFrames = 0;
                if (progress != null) progress.setText("No confident legal token found. Not tapping blindly.");
            }
            return;
        }

        lastTokenTap = now;
        tokenTapPending = false;
        stableDiceFrames = 0;
        preRollDiceValue = 0;
        lastTappedTokenX = token.x;
        lastTappedTokenY = token.y;
        lastTappedTokenColor = token.color;
        tokenTapAttempts = 1;
        awaitingMoveVerification = true;
        lastMoveVerify = now;
        tapScreen(token.x, token.y);
        if (progress != null) progress.setText("Dice " + die.value + ". Token tapped. Verifying movement...");
    }

    /** Verify that the tapped token actually left its previous square.
     * If it is still visibly there, retry the same token once; never cycle
     * blindly through other tokens after a successful move. */
    private void verifyTokenMove(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled() || !awaitingMoveVerification) return;
        long now = SystemClock.elapsedRealtime();
        if (now - lastMoveVerify < 2400L) return;
        lastMoveVerify = now;
        boolean stillThere = LudoVision.hasTokenColorNear(bitmap,
                lastTappedTokenX, lastTappedTokenY, lastTappedTokenColor);
        if (!stillThere) {
            awaitingMoveVerification = false;
            lastTappedTokenX = lastTappedTokenY = lastTappedTokenColor = -1;
            tokenTapAttempts = 0;
            if (progress != null) progress.setText("Token movement detected. Waiting for next turn...");
            return;
        }
        if (tokenTapAttempts < 2 && botEnabled && prefs != null
                && prefs.getBoolean("sequence_active", false)) {
            tokenTapAttempts++;
            tapScreen(lastTappedTokenX, lastTappedTokenY);
            if (progress != null) progress.setText("Token still in place. Retrying token tap (" + tokenTapAttempts + "/2)...");
        } else {
            awaitingMoveVerification = false;
            if (progress != null) progress.setText("Token did not move after retry. Waiting for next board state.");
        }
    }

    private int tokenColorGroup(float[] hsv, int color) {
        int r=android.graphics.Color.red(color);
        int g=android.graphics.Color.green(color);
        int b=android.graphics.Color.blue(color);
        if (hsv[1] < 0.48f || hsv[2] < 0.30f) return -1;
        float h=hsv[0];
        if (h < 18 || h >= 345) return 0;       // red
        if (h >= 35 && h < 78) return 1;        // yellow
        if (h >= 78 && h < 165) return 2;       // green
        if (h >= 185 && h < 260) return 3;      // blue
        return -1;
    }

    private boolean isOverBotControls(float x, float y) {
        if (bubble != null && bubbleParams != null
                && x >= bubbleParams.x && x <= bubbleParams.x + bubbleParams.width
                && y >= bubbleParams.y && y <= bubbleParams.y + bubbleParams.height) return true;
        if (panel != null && panelParams != null
                && x >= panelParams.x && x <= panelParams.x + panelParams.width
                && y >= panelParams.y && y <= panelParams.y + panelParams.height) return true;
        return false;
    }

    private void tapScreen(float x, float y) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription gesture = new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path, 0, 70))
            .build();
        dispatchGesture(gesture, null, null);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (bubble == null && panel == null && wm != null) showBubble();
    }

    @Override public void onInterrupt() { collapsePanel(); }

    @Override public void onDestroy() {
        scanActive = false;
        scanHandler.removeCallbacksAndMessages(null);
        if (textRecognizer != null) { textRecognizer.close(); textRecognizer = null; }
        if (bubble != null) { try { wm.removeView(bubble); } catch (Exception ignored) {} bubble = null; }
        if (panel != null) { try { wm.removeView(panel); } catch (Exception ignored) {} panel = null; }
        super.onDestroy();
    }
}
