package com.custom.ludobot;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class BotService extends AccessibilityService {
    private WindowManager wm;
    private View panel;
    private WindowManager.LayoutParams params;
    private SharedPreferences prefs;
    private TextView progress;
    private boolean botEnabled = false;

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        prefs = getSharedPreferences("bot_settings", MODE_PRIVATE);
        showControls();
    }

    private void showControls() {
        if (panel != null) return;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        params = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 12;
        params.y = 180;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(10, 8, 10, 8);
        box.setBackgroundColor(0xEE172536);

        TextView header = new TextView(this);
        header.setText("LUDO BOT  •  DRAG");
        header.setTextColor(0xFFFFFFFF);
        header.setTextSize(13);
        header.setPadding(8, 6, 8, 6);
        box.addView(header);

        progress = new TextView(this);
        progress.setTextColor(0xFFFFFFFF);
        progress.setTextSize(12);
        progress.setPadding(8, 4, 8, 6);
        box.addView(progress);

        Button toggle = new Button(this);
        toggle.setText("BOT: OFF");
        toggle.setOnClickListener(v -> {
            botEnabled = !botEnabled;
            toggle.setText(botEnabled ? "BOT: ON" : "BOT: OFF");
            prefs.edit().putBoolean("bot_enabled", botEnabled).apply();
            updateProgress();
        });
        box.addView(toggle);

        Button game = new Button(this);
        game.setText("GAME +1");
        game.setOnClickListener(v -> {
            int done = prefs.getInt("games_done", 0) + 1;
            prefs.edit().putInt("games_done", done).apply();
            updateProgress();
        });
        box.addView(game);

        Button next = new Button(this);
        next.setText("NEXT CLONE");
        next.setOnClickListener(v -> nextClone());
        box.addView(next);

        Button stop = new Button(this);
        stop.setText("STOP SEQUENCE");
        stop.setOnClickListener(v -> {
            botEnabled = false;
            prefs.edit().putBoolean("bot_enabled", false)
                .putBoolean("sequence_active", false).apply();
            toggle.setText("BOT: OFF");
            if (progress != null) progress.setText("Sequence stopped.");
        });
        box.addView(stop);

        header.setOnTouchListener(new View.OnTouchListener() {
            int startX, startY;
            float downX, downY;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    startX = params.x; startY = params.y;
                    downX = e.getRawX(); downY = e.getRawY();
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    params.x = startX + (int)(e.getRawX() - downX);
                    params.y = startY + (int)(e.getRawY() - downY);
                    try { wm.updateViewLayout(panel, params); } catch (Exception ignored) {}
                    return true;
                }
                return e.getAction() == MotionEvent.ACTION_UP;
            }
        });

        panel = box;
        try {
            wm.addView(panel, params);
            botEnabled = prefs.getBoolean("bot_enabled", false);
            toggle.setText(botEnabled ? "BOT: ON" : "BOT: OFF");
            updateProgress();
        } catch (RuntimeException e) {
            panel = null;
            progress = null;
        }
    }

    private void updateProgress() {
        if (progress == null || prefs == null) return;
        String[] queue = prefs.getString("queue", "").split(",");
        int index = prefs.getInt("queue_index", 0);
        int totalGames = prefs.getInt("games_per_clone", 13);
        int totalClones = queue.length == 1 && queue[0].isEmpty() ? 0 : queue.length;
        progress.setText("Clone " + Math.min(index + 1, totalClones) + "/" + totalClones
            + "  Games " + prefs.getInt("games_done", 0) + "/" + totalGames);
    }

    private void nextClone() {
        String[] queue = prefs.getString("queue", "").split(",");
        int index = prefs.getInt("queue_index", 0);
        int totalGames = prefs.getInt("games_per_clone", 13);
        if (prefs.getInt("games_done", 0) < totalGames) {
            if (progress != null) progress.setText("Finish " + totalGames + " games first.");
            return;
        }
        index++;
        prefs.edit().putInt("queue_index", index).putInt("games_done", 0).apply();
        if (index >= queue.length || queue.length == 0 || queue[0].isEmpty()) {
            prefs.edit().putBoolean("sequence_active", false).putBoolean("bot_enabled", false).apply();
            botEnabled = false;
            if (progress != null) progress.setText("All selected clones completed.");
            return;
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(queue[index]);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        }
        updateProgress();
    }

    private void removeControls() {
        if (wm != null && panel != null) {
            try { wm.removeView(panel); } catch (Exception ignored) {}
        }
        panel = null;
        progress = null;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (panel == null) showControls();
    }

    @Override public void onInterrupt() { removeControls(); }

    @Override public void onDestroy() {
        removeControls();
        super.onDestroy();
    }
}