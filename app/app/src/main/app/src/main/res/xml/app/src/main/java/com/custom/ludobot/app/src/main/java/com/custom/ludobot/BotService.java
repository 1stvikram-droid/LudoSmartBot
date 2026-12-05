package com.custom.ludobot;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BotService extends AccessibilityService {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean isRunning = false;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        isRunning = true;
        startLoop();
    }

    private void startLoop() {
        handler.postDelayed(() -> {
            if (!isRunning) return;
            takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
                @Override
                public void onSuccess(ScreenshotResult res) {
                    try {
                        Bitmap hw = Bitmap.wrapHardwareBuffer(res.getHardwareBuffer(), res.getColorSpace());
                        Bitmap bmp = hw.copy(Bitmap.Config.ARGB_8888, false);
                        res.getHardwareBuffer().close();
                        processFrame(bmp);
                    } catch (Exception ignored) {}
                    startLoop();
                }
                @Override
                public void onFailure(int errorCode) { startLoop(); }
            });
        }, 1200);
    }

    private void processFrame(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        boolean myTurn = false;
        for (int y = (int)(h * 0.735); y < (int)(h * 0.775); y += 5) {
            for (int x = (int)(w * 0.30); x < (int)(w * 0.36); x += 5) {
                if ("YELLOW".equals(getColorName(bmp.getPixel(x, y)))) { myTurn = true; break; }
            }
        }
        if (!myTurn) return;

        tap(w * 0.33f, h * 0.822f);
        String myColor = getColorName(bmp.getPixel((int)(w * 0.08), (int)(h * 0.65)));

        handler.postDelayed(() -> {
            List<int[]> tokens = new ArrayList<>();
            for (int y = (int)(h * 0.325); y < (int)(h * 0.73); y += 12) {
                for (int x = (int)(w * 0.03); x < (int)(w * 0.97); x += 12) {
                    boolean inBase = (x < w * 0.38 && (y > h * 0.56 || y < h * 0.49)) ||
                                     (x > w * 0.62 && (y > h * 0.56 || y < h * 0.49));
                    if (!inBase && myColor.equals(getColorName(bmp.getPixel(x, y)))) {
                        tokens.add(new int[]{x, y});
                    }
                }
            }
            if (!tokens.isEmpty()) {
                Collections.sort(tokens, (a, b) -> Integer.compare(a[1], b[1]));
                tap(tokens.get(0)[0], tokens.get(0)[1]);
            }
            float[][] base = {{0.16f, 0.618f}, {0.278f, 0.618f}, {0.16f, 0.672f}, {0.278f, 0.672f}};
            for (int i = 0; i < base.length; i++) {
                final float bx = w * base[i][0], by = h * base[i][1];
                handler.postDelayed(() -> tap(bx, by), (i + 1) * 250L);
            }
        }, 1600);
    }

    private String getColorName(int pixel) {
        float[] hsv = new float[3];
        Color.colorToHSV(pixel, hsv);
        if (hsv[1] < 0.35f || hsv[2] < 0.30f) return "NONE";
        float deg = hsv[0];
        if (deg < 20 || deg > 340) return "RED";
        if (deg >= 18 && deg <= 68) return "YELLOW";
        if (deg >= 75 && deg <= 165) return "GREEN";
        if (deg >= 180 && deg <= 265) return "BLUE";
        return "NONE";
    }

    private void tap(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 50)).build(), null, null);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() { isRunning = false; }
}
