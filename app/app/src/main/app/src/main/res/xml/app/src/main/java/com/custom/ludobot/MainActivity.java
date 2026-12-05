package com.custom.ludobot;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 100, 50, 50);

        TextView txt = new TextView(this);
        txt.setText("Niche button dabakar 'Ludo Smart Bot' ko ON karein, phir apna Ludo game khol lein:");
        txt.setTextSize(18);
        layout.addView(txt);

        Button btn = new Button(this);
        btn.setText("Accessibility Settings Kholein");
        btn.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        layout.addView(btn);

        setContentView(layout);
    }
}
