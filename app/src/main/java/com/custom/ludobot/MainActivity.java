package com.custom.ludobot;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private static final String PREF = "bot_settings";
    private final List<AppEntry> ludoApps = new ArrayList<>();
    private final List<CheckBox> checks = new ArrayList<>();
    private LinearLayout root;
    private EditText gamesInput;
    private EditText cloneCountInput;
    private TextView status;
    private SharedPreferences prefs;

    static class AppEntry {
        String label, packageName;
        AppEntry(String l, String p) { label=l; packageName=p; }
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREF, MODE_PRIVATE);
        buildUi();
        loadLauncherApps();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 28, 28, 36);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("LUDO SMART BOT");
        title.setTextSize(26);
        title.setPadding(0, 8, 0, 8);
        root.addView(title);

        TextView desc = new TextView(this);
        desc.setText("Choose the Ludo Royal clones you want to manage. Set the number of games per clone, then start the sequence.");
        desc.setTextSize(15);
        root.addView(desc);

        TextView gamesLabel = new TextView(this);
        gamesLabel.setText("Games per selected clone");
        gamesLabel.setTextSize(16);
        gamesLabel.setPadding(0, 22, 0, 4);
        root.addView(gamesLabel);

        gamesInput = new EditText(this);
        gamesInput.setInputType(2);
        gamesInput.setSingleLine(true);
        gamesInput.setText(String.valueOf(prefs.getInt("games_per_clone", 13)));
        gamesInput.setHint("Example: 13");
        root.addView(gamesInput);

        TextView cloneCountLabel = new TextView(this);
        cloneCountLabel.setText("Maximum number of clones to process");
        cloneCountLabel.setTextSize(16);
        cloneCountLabel.setPadding(0, 18, 0, 4);
        root.addView(cloneCountLabel);

        cloneCountInput = new EditText(this);
        cloneCountInput.setInputType(2);
        cloneCountInput.setSingleLine(true);
        cloneCountInput.setText(String.valueOf(prefs.getInt("clone_limit", 30)));
        cloneCountInput.setHint("Example: 30");
        root.addView(cloneCountInput);

        TextView mode = new TextView(this);
        mode.setText("Game mode: Classic 500 (selection is manual inside the game)");
        mode.setTextSize(14);
        mode.setPadding(0, 8, 0, 12);
        root.addView(mode);

        Button refresh = new Button(this);
        refresh.setText("Refresh installed apps");
        refresh.setOnClickListener(v -> loadLauncherApps());
        root.addView(refresh);

        TextView appsTitle = new TextView(this);
        appsTitle.setText("Ludo Royal clones");
        appsTitle.setTextSize(19);
        appsTitle.setPadding(0, 18, 0, 6);
        root.addView(appsTitle);

        Button all = new Button(this);
        all.setText("Select all shown clones");
        all.setOnClickListener(v -> checks.forEach(c -> c.setChecked(true)));
        root.addView(all);

        Button none = new Button(this);
        none.setText("Clear selection");
        none.setOnClickListener(v -> checks.forEach(c -> c.setChecked(false)));
        root.addView(none);

        status = new TextView(this);
        status.setTextSize(14);
        status.setPadding(0, 12, 0, 12);
        root.addView(status);

        Button accessibility = new Button(this);
        accessibility.setText("1. Enable Accessibility service");
        accessibility.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(accessibility);

        Button overlay = new Button(this);
        overlay.setText("2. Floating controls use Accessibility permission");
        overlay.setOnClickListener(v -> {
            if (isAccessibilityEnabled()) status.setText("Accessibility is ON. Floating controls should appear.");
            else startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        root.addView(overlay);

        Button save = new Button(this);
        save.setText("Save selected clones");
        save.setOnClickListener(v -> saveSelection());
        root.addView(save);

        Button start = new Button(this);
        start.setText("START clone sequence");
        start.setOnClickListener(v -> startSequence());
        root.addView(start);

        TextView note = new TextView(this);
        note.setText("\nCurrent status: clone selection, per-clone game target, floating Start/Pause/Stop controls and OCR-based Play Again handling are included. Live board reading (dice, token positions and legal move taps) is still experimental/not connected, so this build must not be treated as a fully playing bot yet. Choose Classic 500 manually in each clone.");
        note.setTextSize(13);
        note.setPadding(0, 14, 0, 0);
        root.addView(note);
        setContentView(scroll);
    }

    private void loadLauncherApps() {
        checks.clear();
        ludoApps.clear();
        int firstDynamic = Math.max(0, root.getChildCount() - 1);
        for (int i = root.getChildCount() - 1; i >= 0; i--) {
            if (root.getChildAt(i) instanceof CheckBox) root.removeViewAt(i);
        }
        Intent launcher = new Intent(Intent.ACTION_MAIN, null);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = getPackageManager();
        List<ResolveInfo> list = pm.queryIntentActivities(launcher, PackageManager.MATCH_ALL);
        for (ResolveInfo ri : list) {
            String label = ri.loadLabel(pm).toString();
            String pkg = ri.activityInfo.packageName;
            String hay = (label + " " + pkg).toLowerCase();
            if (hay.contains("ludo") && (hay.contains("royal") || label.toLowerCase().contains("ludo"))) {
                ludoApps.add(new AppEntry(label, pkg));
            }
        }
        Collections.sort(ludoApps, (a,b) -> a.label.compareToIgnoreCase(b.label));
        for (AppEntry app : ludoApps) {
            CheckBox cb = new CheckBox(this);
            cb.setText(app.label + "  (" + app.packageName + ")");
            cb.setTextSize(13);
            cb.setTag(app.packageName);
            cb.setChecked(prefs.getBoolean("selected_" + app.packageName, false));
            checks.add(cb);
            root.addView(cb, root.getChildCount()-1);
        }
        status.setText(ludoApps.size() + " Ludo launcher apps found. Tick only the clones you want. The clone limit caps the selected list.");
    }

    private boolean saveSelection() {
        int games = 13;
        try { games = Integer.parseInt(gamesInput.getText().toString().trim()); }
        catch (Exception ignored) {}
        if (games < 1 || games > 500) {
            gamesInput.setError("Enter a number from 1 to 500");
            return false;
        }
        int limit = 30;
        try { limit = Integer.parseInt(cloneCountInput.getText().toString().trim()); }
        catch (Exception ignored) {}
        if (limit < 1 || limit > 1000) {
            cloneCountInput.setError("Enter a number from 1 to 1000");
            return false;
        }
        SharedPreferences.Editor ed = prefs.edit().putInt("games_per_clone", games).putInt("clone_limit", limit);
        for (CheckBox cb : checks) {
            Object tag = cb.getTag();
            if (tag instanceof String) ed.putBoolean("selected_" + tag, cb.isChecked());
        }
        ed.apply();
        status.setText("Saved. Games per clone: " + games + ". Clone limit: " + limit + ".");
        return true;
    }

    private void startSequence() {
        if (!saveSelection()) return;
        ArrayList<String> selected = new ArrayList<>();
        for (CheckBox cb : checks) {
            if (cb.isChecked()) {
                Object tag = cb.getTag();
                if (tag instanceof String) selected.add((String) tag);
            }
        }
        if (selected.isEmpty()) {
            status.setText("Select at least one clone first.");
            return;
        }
        int cloneLimit = prefs.getInt("clone_limit", 30);
        if (selected.size() > cloneLimit) {
            selected = new ArrayList<>(selected.subList(0, cloneLimit));
        }
        prefs.edit().putString("queue", android.text.TextUtils.join(",", selected))
            .putInt("queue_index", 0).putInt("games_done", 0)
            .putBoolean("sequence_active", true).putBoolean("bot_enabled", false).apply();
        if (!isAccessibilityEnabled()) {
            status.setText("Enable Ludo Smart Bot in Accessibility settings first.");
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            return;
        }
        prefs.edit().putBoolean("bot_enabled", true).apply();
        launchCurrent();
    }

    private boolean isAccessibilityEnabled() {
        String expected = getPackageName() + "/" + BotService.class.getName();
        try {
            int enabled = Settings.Secure.getInt(getContentResolver(),
                Settings.Secure.ACCESSIBILITY_ENABLED, 0);
            if (enabled != 1) return false;
            String services = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return services != null && services.toLowerCase().contains(expected.toLowerCase());
        } catch (Exception e) {
            return false;
        }
    }

    private void launchCurrent() {
        String[] queue = prefs.getString("queue", "").split(",");
        int index = prefs.getInt("queue_index", 0);
        if (index >= queue.length || queue.length == 0 || queue[0].isEmpty()) {
            prefs.edit().putBoolean("sequence_active", false).apply();
            status.setText("All selected clones completed.");
            return;
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(queue[index]);
        if (launch == null) {
            status.setText("Cannot launch: " + queue[index]);
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(launch);
        status.setText("Opened clone " + (index+1) + " of " + queue.length
            + ". Complete " + prefs.getInt("games_per_clone",13) + " games, then use floating controls.");
    }
}