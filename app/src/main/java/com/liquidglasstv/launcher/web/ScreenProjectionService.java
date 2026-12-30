package com.liquidglasstv.launcher.web;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.DisplayMetrics;

import com.liquidglasstv.launcher.R;
import java.io.ByteArrayOutputStream;

/** Actual Android display capture. Started only after the system's MediaProjection consent. */
public final class ScreenProjectionService extends Service {
    private static final String CHANNEL = "web_screen_projection";
    private static final String STOP = "com.liquidglasstv.launcher.web.STOP_PROJECTION";
    private static final String DATA = "projection_data", CODE = "projection_result";
    private static volatile byte[] latest;
    private static volatile boolean running;
    private static volatile long demandAt, latestAt;
    private HandlerThread captureThread;
    private Handler capture;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private long lastFrame;
    private volatile boolean stopping;
    private MediaProjection.Callback callback;
    private final Handler main = new Handler(android.os.Looper.getMainLooper());

    static void start(Context context, int resultCode, Intent resultData) {
        latest = null;
        demandAt = 0L; latestAt = 0L;
        running = false;
        Intent intent = new Intent(context, ScreenProjectionService.class);
        intent.putExtra(DATA, resultData).putExtra(CODE, resultCode);
        context.startForegroundService(intent);
    }
    static void stop(Context context) {
        latest = null;
        demandAt = 0L; latestAt = 0L;
        running = false;
        context.stopService(new Intent(context, ScreenProjectionService.class));
    }
    static boolean running() { return running; }
    static byte[] frame() {
        if (!running) return null;
        demandAt = android.os.SystemClock.elapsedRealtime();
        return demandAt - latestAt <= 3000L ? latest : null;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction())) {
            stopSelf(); return START_NOT_STICKY;
        }
        // Never reuse a permission grant for a second virtual display.
        if (projection != null) return START_NOT_STICKY;
        Intent data = Build.VERSION.SDK_INT >= 33 ? intent.getParcelableExtra(DATA, Intent.class)
                : (Intent) intent.getParcelableExtra(DATA);
        int result = intent.getIntExtra(CODE, 0);
        if (data == null || result != android.app.Activity.RESULT_OK) {
            stopSelf(); return START_NOT_STICKY;
        }
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,
                    getString(R.string.web_projection_notification), NotificationManager.IMPORTANCE_LOW));
            Intent stop = new Intent(this, ScreenProjectionService.class).setAction(STOP);
            PendingIntent stopIntent = PendingIntent.getService(this, 0, stop,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification notification = new Notification.Builder(this, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_menu_camera)
                    .setContentTitle(getString(R.string.web_projection_notification))
                    .setContentText(getString(R.string.web_projection_notification_text))
                    .setOngoing(true)
                    .addAction(new Notification.Action.Builder(null, getString(R.string.web_projection_stop), stopIntent).build())
                    .build();
            if (Build.VERSION.SDK_INT >= 29) startForeground(8271, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(8271, notification);

            MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
            projection = manager.getMediaProjection(result, data);
            if (projection == null) throw new IllegalStateException("No screen permission");
            captureThread = new HandlerThread("web-display-capture");
            captureThread.start();
            capture = new Handler(captureThread.getLooper());
            callback = new MediaProjection.Callback() {
                @Override public void onStop() { stopSelf(); }
            };
            projection.registerCallback(callback, main);
            DisplayMetrics dm = new DisplayMetrics();
            dm.setTo(getResources().getDisplayMetrics());
            // The real display is sampled at up to 960 px width, not re-rendered from launcher preferences.
            android.view.WindowManager wm = getSystemService(android.view.WindowManager.class);
            if (wm != null) wm.getDefaultDisplay().getRealMetrics(dm);
            float scale = Math.min(1f, 960f / Math.max(dm.widthPixels, dm.heightPixels));
            int width = Math.max(2, Math.round(dm.widthPixels * scale));
            int height = Math.max(2, Math.round(dm.heightPixels * scale));
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
            reader.setOnImageAvailableListener(r -> captureImage(r, width, height), capture);
            display = projection.createVirtualDisplay("LiquidGlassTV web preview", width, height,
                    Math.max(1, dm.densityDpi), DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    reader.getSurface(), null, capture);
            if (display == null) throw new IllegalStateException("Display capture unavailable");
            running = true;
            main.postDelayed(this::stopSelf, LocalWebServer.SESSION_MS);
        } catch (RuntimeException failed) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void captureImage(ImageReader source, int width, int height) {
        if (stopping) return;
        try (Image image = source.acquireLatestImage()) {
            if (image == null || stopping) return;
            long now = android.os.SystemClock.elapsedRealtime();
            if (demandAt == 0L || now - demandAt > 2500L || now - lastFrame < 400L) return;
            lastFrame = now;
            Image.Plane plane = image.getPlanes()[0];
            int strideWidth = plane.getRowStride() / plane.getPixelStride();
            if (plane.getPixelStride() != 4 || strideWidth < width) return;
            Bitmap padded = Bitmap.createBitmap(strideWidth, height, Bitmap.Config.ARGB_8888);
            Bitmap actual = padded;
            try {
                // Some devices omit the final row's padding. Copy row-by-row if necessary.
                java.nio.ByteBuffer buffer = plane.getBuffer();
                if (buffer.remaining() >= strideWidth * height * 4) padded.copyPixelsFromBuffer(buffer);
                else {
                    java.nio.ByteBuffer packed = java.nio.ByteBuffer.allocateDirect(width * height * 4);
                    for (int y = 0; y < height; y++) {
                        int begin = y * plane.getRowStride();
                        if (begin + width * 4 > buffer.limit()) return;
                        java.nio.ByteBuffer row = buffer.duplicate();
                        row.position(begin).limit(begin + width * 4);
                        packed.put(row);
                    }
                    packed.flip();
                    actual = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                    actual.copyPixelsFromBuffer(packed);
                }
                if (actual == padded && strideWidth != width)
                    actual = Bitmap.createBitmap(padded, 0, 0, width, height);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                actual.compress(Bitmap.CompressFormat.JPEG, 65, out);
                if (!stopping) { latest = out.toByteArray(); latestAt = now; }
            } finally {
                if (actual != padded) actual.recycle();
                padded.recycle();
            }
        } catch (RuntimeException ignored) { }
    }

    @Override public void onDestroy() {
        stopping = true; running = false; latest = null; demandAt = 0L; latestAt = 0L;
        main.removeCallbacksAndMessages(null);
        if (display != null) display.release();
        if (reader != null) {
            reader.setOnImageAvailableListener(null, null);
            reader.close();
        }
        if (projection != null) {
            if (callback != null) projection.unregisterCallback(callback);
            projection.stop();
        }
        if (captureThread != null) captureThread.quitSafely();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
