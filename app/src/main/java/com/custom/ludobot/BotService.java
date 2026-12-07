package com.custom.ludobot;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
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

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        prefs = getSharedPreferences("bot_settings", MODE_PRIVATE);
        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        botEnabled = prefs.getBoolean("bot_enabled", false);
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        showBubble();
    }

    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }

    private GradientDrawable bg(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), 0x668FFFFFF);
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
        botToggle = control(botEnabled ? "BOT ON" : "BOT OFF", botEnabled ? 0xFF087F5B : 0xFF475569);
        botToggle.setOnClickListener(v -> {
            botEnabled = !botEnabled;
            prefs.edit().putBoolean("bot_enabled", botEnabled).apply();
            botToggle.setText(botEnabled ? "BOT ON" : "BOT OFF");
            botToggle.setBackground(bg(botEnabled ? 0xFF087F5B : 0xFF475569, 7));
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
            botToggle.setText("BOT OFF");
            botToggle.setBackground(bg(0xFF475569, 7));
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

    private void updateProgress() {
        if (progress == null || prefs == null) return;
        String q = prefs.getString("queue", "");
        String[] queue = q.isEmpty() ? new String[0] : q.split(",");
        int index = prefs.getInt("queue_index", 0);
        int total = prefs.getInt("games_per_clone", 13);
        int done = prefs.getInt("games_done", 0);
        progress.setText("Clone " + Math.min(index + 1, queue.length) + "/" + queue.length
            + "   Games " + done + "/" + total);
    }

    private void nextClone() {
        String q = prefs.getString("queue", "");
        String[] queue = q.isEmpty() ? new String[0] : q.split(",");
        int index = prefs.getInt("queue_index", 0);
        int total = prefs.getInt("games_per_clone", 13);
        if (prefs.getInt("games_done", 0) < total) {
            if (progress != null) progress.setText("Games remaining: " + (total - prefs.getInt("games_done", 0)));
            return;
        }
        index++;
        prefs.edit().putInt("queue_index", index).putInt("games_done", 0).apply();
        if (index >= queue.length) {
            prefs.edit().putBoolean("sequence_active", false).putBoolean("bot_enabled", false).apply();
            botEnabled = false;
            if (botToggle != null) {
                botToggle.setText("BOT OFF");
                botToggle.setBackground(bg(0xFF475569, 7));
            }
            if (progress != null) progress.setText("All selected clones completed.");
            return;
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(queue[index]);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(launch);
        } else if (progress != null) {
            progress.setText("Cannot open next clone.");
        }
        updateProgress();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (bubble == null && panel == null && wm != null) showBubble();
    }

    @Override public void onInterrupt() { collapsePanel(); }

    @Override public void onDestroy() {
        if (bubble != null) { try { wm.removeView(bubble); } catch (Exception ignored) {} bubble = null; }
        if (panel != null) { try { wm.removeView(panel); } catch (Exception ignored) {} panel = null; }
        super.onDestroy();
    }
}
