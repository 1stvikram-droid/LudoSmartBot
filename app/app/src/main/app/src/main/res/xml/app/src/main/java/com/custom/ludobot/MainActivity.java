
package com.custom.ludobot;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.Gravity;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(35, 40, 35, 40);

        TextView title = new TextView(this);
        title.setText("🎮 LUDO SMART BOT");
        title.setTextSize(27);
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        TextView status = new TextView(this);
        status.setText("\nBot Status: Accessibility Permission Required");
        status.setTextSize(16);
        status.setGravity(Gravity.CENTER);
        layout.addView(status);

        Button enable = new Button(this);
        enable.setText("ENABLE BOT");
        layout.addView(enable);

        enable.setOnClickListener(v -> {
            startActivity(new Intent(
                Settings.ACTION_ACCESSIBILITY_SETTINGS
            ));
        });

        TextView info = new TextView(this);
        info.setText("\n1. Enable Ludo Smart Bot in Accessibility.\n\n2. Return to this app.\n\n3. Open Ludo Royal to test.");
        info.setTextSize(16);
        layout.addView(info);

        setContentView(layout);
    }
}
