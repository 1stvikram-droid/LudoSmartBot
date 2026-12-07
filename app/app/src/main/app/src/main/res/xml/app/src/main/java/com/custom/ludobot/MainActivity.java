
package com.custom.ludobot;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        TextView text = new TextView(this);
        text.setText("LUDO SMART BOT\n\nAPP SUCCESSFULLY OPENED!");
        text.setTextSize(24);
        text.setPadding(30, 100, 30, 30);

        setContentView(text);
    }
}
