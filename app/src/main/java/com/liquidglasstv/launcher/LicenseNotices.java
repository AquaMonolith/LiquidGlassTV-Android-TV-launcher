package com.liquidglasstv.launcher;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Local, verbatim legal attribution. Never normalize legal punctuation or fetch it over the network. */
final class LicenseNotices {
    private static final String[] ASSETS = {
            "licenses/LiquidGlassTV-MIT.txt",
            "licenses/Outfit-OFL.txt",
            "licenses/CleanYourTV-MIT.txt"
    };

    private LicenseNotices() { }

    static void show(Context context, AlertDialog.Builder builder) {
        final String content;
        try {
            StringBuilder text = new StringBuilder();
            for (String asset : ASSETS) {
                if (text.length() > 0) text.append("\n\n");
                text.append(read(context, asset));
            }
            content = text.toString();
        } catch (IOException unavailable) {
            builder.setTitle(R.string.about_licenses)
                    .setMessage(R.string.about_licenses_unavailable)
                    .setPositiveButton(R.string.close, null).show();
            return;
        }
        ScrollView scroll = new ScrollView(context);
        scroll.setId(R.id.licenseNoticeScroll);
        scroll.setFocusable(true);
        scroll.setFocusableInTouchMode(true);
        TextView text = new TextView(context);
        text.setText(content); // Keep the original license text unchanged.
        text.setTextSize(15);
        text.setTextColor(0xFFF0F3F6);
        int padding = Math.round(18 * context.getResources().getDisplayMetrics().density);
        text.setPadding(padding, padding, padding, padding);
        scroll.addView(text);
        builder.setTitle(R.string.about_licenses)
                .setView(scroll)
                .setPositiveButton(R.string.close, null).show();
        scroll.requestFocus();
    }

    private static String read(Context context, String asset) throws IOException {
        try (InputStream input = context.getAssets().open(asset);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int size;
            while ((size = input.read(buffer)) != -1) {
                if (output.size() + size > 32 * 1024) throw new IOException("Notice too large");
                output.write(buffer, 0, size);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
