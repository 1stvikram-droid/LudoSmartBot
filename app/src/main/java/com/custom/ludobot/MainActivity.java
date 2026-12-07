package com.custom.ludobot;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    private static final String PREF = "bot_settings";
    private EditText gamesInput;
    private TextView status;
    private SharedPreferences prefs;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREF, MODE_PRIVATE);
        buildUi();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 28, 28, 36);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("LUDO SMART BOT");
        title.setTextSize(26);
        title.setPadding(0, 8, 0, 8);
        root.addView(title);

        TextView desc = new TextView(this);
        desc.setText("Offline screen-based sequence. Keep all Ludo clone icons visible on one Home Screen page, arranged left-to-right and top-to-bottom in the order you want.");
        desc.setTextSize(15);
        root.addView(desc);

        TextView gamesLabel = new TextView(this);
        gamesLabel.setText("Games per app (default 13)");
        gamesLabel.setTextSize(16);
        gamesLabel.setPadding(0, 22, 0, 4);
        root.addView(gamesLabel);

        gamesInput = new EditText(this);
        gamesInput.setInputType(2);
        gamesInput.setSingleLine(true);
        gamesInput.setText(String.valueOf(prefs.getInt("games_per_clone", 13)));
        gamesInput.setHint("13");
        root.addView(gamesInput);

        TextView mode = new TextView(this);
        mode.setText("Mode: Classic 500. Select it manually inside the first game/app if needed.");
        mode.setTextSize(14);
        mode.setPadding(0, 8, 0, 12);
        root.addView(mode);

        Button accessibility = new Button(this);
        accessibility.setText("1. Enable Accessibility");
        accessibility.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(accessibility);

        status = new TextView(this);
        status.setTextSize(14);
        status.setPadding(0, 12, 0, 12);
        status.setText("No app picker. No package launching. Bot looks for visible Ludo-labelled Home Screen icons.");
        root.addView(status);

        Button start = new Button(this);
        start.setText("START FROM HOME SCREEN");
        start.setOnClickListener(v -> startSequence());
        root.addView(start);

        Button stop = new Button(this);
        stop.setText("STOP SEQUENCE");
        stop.setOnClickListener(v -> {
            prefs.edit().putBoolean("sequence_active", false)
                .putBoolean("bot_enabled", false).putBoolean("awaiting_home_icon", false).apply();
            status.setText("Sequence stopped.");
        });
        root.addView(stop);

        TextView note = new TextView(this);
        note.setText("\nImportant: Home Screen icon detection depends on launcher accessibility labels. The game-play detector is still visual/heuristic, not a verified full Ludo rules-and-board solver. Keep the phone awake and test one clone first.");
        note.setTextSize(13);
        note.setPadding(0, 14, 0, 0);
        root.addView(note);
        setContentView(scroll);
    }

    private void startSequence() {
        int games = 13;
        try { games = Integer.parseInt(gamesInput.getText().toString().trim()); }
        catch (Exception ignored) {}
        if (games < 1 || games > 500) {
            gamesInput.setError("Enter 1 to 500");
            return;
        }
        if (!isAccessibilityEnabled()) {
            status.setText("Enable Ludo Smart Bot Accessibility first.");
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            return;
        }
        prefs.edit().putInt("games_per_clone", games)
            .putInt("clone_limit", 30)
            .putInt("queue_index", 0)
            .putInt("games_done", 0)
            .putString("visited_home_icons", "")
            .putBoolean("sequence_active", true)
            .putBoolean("bot_enabled", true)
            .putBoolean("awaiting_home_icon", true)
            .apply();
        status.setText("Starting. Returning to Home Screen to find the first Ludo icon.");
        finish();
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
}
