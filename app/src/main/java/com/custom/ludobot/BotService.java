package com.custom.ludobot;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.accessibility.AccessibilityEvent;

public class BotService extends AccessibilityService {
    public static final String ACTION_SHOW = "com.custom.ludobot.SHOW_CONTROLS";
    private WindowManager wm;
    private View panel;
    private WindowManager.LayoutParams params;
    private SharedPreferences prefs;
    private TextView progress;

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        prefs = getSharedPreferences("bot_settings", MODE_PRIVATE);
        showControls();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (ACTION_SHOW.equals(intent == null ? null : intent.getAction())) showControls();
        return START_STICKY;
    }

    private void showControls() {
        if (panel != null || !Settings.canDrawOverlays(this)) return;
        wm = (WindowManager)getSystemService(WINDOW_SERVICE);
        int type = Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
        params = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 12; params.y = 180;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(12, 10, 12, 10);
        box.setBackgroundColor(0xEE202B3A);
        TextView header = new TextView(this);
        header.setText("LUDO BOT  ⋮ drag");
        header.setTextColor(0xFFFFFFFF);
        header.setTextSize(14);
        box.addView(header);
        progress = new TextView(this);
        progress.setTextColor(0xFFFFFFFF);
        progress.setTextSize(12);
        box.addView(progress);

        Button game = new Button(this);
        game.setText("GAME +1");
        game.setOnClickListener(v -> {
            int done = prefs.getInt("games_done",0)+1;
            prefs.edit().putInt("games_done",done).apply();
            updateProgress();
        });
        box.addView(game);

        Button next = new Button(this);
        next.setText("NEXT CLONE");
        next.setOnClickListener(v -> nextClone());
        box.addView(next);

        Button stop = new Button(this);
        stop.setText("STOP");
        stop.setOnClickListener(v -> {
            prefs.edit().putBoolean("sequence_active",false).apply();
            removeControls();
        });
        box.addView(stop);

        header.setOnTouchListener(new View.OnTouchListener() {
            int sx, sy; float tx, ty;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction()==MotionEvent.ACTION_DOWN) {
                    sx=params.x; sy=params.y; tx=e.getRawX(); ty=e.getRawY(); return true;
                }
                if (e.getAction()==MotionEvent.ACTION_MOVE) {
                    params.x=sx+(int)(e.getRawX()-tx);
                    params.y=sy+(int)(e.getRawY()-ty);
                    wm.updateViewLayout(panel,params); return true;
                }
                return e.getAction()==MotionEvent.ACTION_UP;
            }
        });
        panel=box;
        try { wm.addView(panel,params); updateProgress(); }
        catch (Exception e) { panel=null; }
    }

    private void updateProgress() {
        if (progress==null) return;
        String[] q=prefs.getString("queue","").split(",");
        int idx=prefs.getInt("queue_index",0);
        int total=prefs.getInt("games_per_clone",13);
        progress.setText("Clone " + Math.min(idx+1,q.length) + "/" + q.length
            + "   Games " + prefs.getInt("games_done",0) + "/" + total);
    }

    private void nextClone() {
        String[] q=prefs.getString("queue","").split(",");
        int idx=prefs.getInt("queue_index",0);
        int total=prefs.getInt("games_per_clone",13);
        if (prefs.getInt("games_done",0) < total) {
            if (progress!=null) progress.setText("Finish " + total + " games first.");
            return;
        }
        idx++;
        prefs.edit().putInt("queue_index",idx).putInt("games_done",0).apply();
        if (idx>=q.length || q.length==0 || q[0].isEmpty()) {
            prefs.edit().putBoolean("sequence_active",false).apply();
            if (progress!=null) progress.setText("All selected clones completed.");
            return;
        }
        Intent launch=getPackageManager().getLaunchIntentForPackage(q[idx]);
        if (launch!=null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        }
        updateProgress();
    }

    private void removeControls() {
        if (wm!=null && panel!=null) {
            try { wm.removeView(panel); } catch (Exception ignored) {}
        }
        panel=null; progress=null;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {\n        if (panel == null && Settings.canDrawOverlays(this)) showControls();\n    }
    @Override public void onInterrupt() { removeControls(); }
    @Override public void onDestroy() { removeControls(); super.onDestroy(); }
}