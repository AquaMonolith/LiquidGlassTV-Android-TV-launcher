package com.liquidglasstv.smokefixture;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Starts a real, independent media-playback fixture, like a normal media app. */
public class PlayerActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setText("TV smoke player");
        text.setTextSize(32);
        text.setTextColor(Color.WHITE);
        text.setBackgroundColor(0xFF1F4261);
        text.setGravity(Gravity.CENTER);
        setContentView(text);
        Intent service = new Intent(this, PlayerService.class);
        service.putExtra("late_mode", getIntent().getStringExtra("late_mode"));
        startForegroundService(service);
    }
}
