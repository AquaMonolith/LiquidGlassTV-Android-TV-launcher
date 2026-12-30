package com.liquidglasstv.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.database.ContentObserver;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.MediaRouter;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.net.wifi.p2p.WifiP2pConfig;
import android.net.wifi.p2p.WifiP2pManager;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.util.Xml;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.GridView;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.liquidglasstv.launcher.compat.DeviceQuirks;
import com.liquidglasstv.launcher.compat.RootShell;
import com.liquidglasstv.launcher.perf.DeviceProfile;
import com.liquidglasstv.launcher.system.MediaIslandListener;
import com.liquidglasstv.launcher.ui.AnimPolicy;
import com.liquidglasstv.launcher.ui.AppArtworkLoader;
import com.liquidglasstv.launcher.ui.AppGridModel;
import com.liquidglasstv.launcher.ui.DynamicIslandView;
import com.liquidglasstv.launcher.ui.FocusScale;
import com.liquidglasstv.launcher.ui.GlassUiHelper;
import com.liquidglasstv.launcher.ui.GlassDesign;
import com.liquidglasstv.launcher.ui.HomeComposition;
import com.liquidglasstv.launcher.ui.AmbientPosition;
import com.liquidglasstv.launcher.ui.HomeQuickPanelController;
import com.liquidglasstv.launcher.ui.WallpaperLoader;
import com.liquidglasstv.launcher.update.ApkInstallReceiver;
import com.liquidglasstv.launcher.update.ApkInstaller;
import com.liquidglasstv.launcher.update.BundledApk;
import com.liquidglasstv.launcher.update.Updater;
import com.liquidglasstv.launcher.update.Version;

import org.xmlpull.v1.XmlPullParser;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.security.MessageDigest;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final String APP_VERSION = BuildConfig.VERSION_NAME;
    private static final int APP_VERSION_CODE = BuildConfig.VERSION_CODE;
    private static final String GITHUB_REPO = "AquaMonolith/LiquidGlassTV-Android-TV-launcher";
    private static final String GITHUB_PAGE_URL = "https://github.com/" + GITHUB_REPO;
    private static final String GITHUB_RELEASES_URL =
            "https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest";

    private static final String PREFS = "liquidglasstv_settings";
    private static final String KEY_RECEIVER_INSTALLED = "receiver_installed_v1";
    private static final String KEY_RECEIVER_PENDING = "receiver_install_pending_v1";
    private static final String KEY_RECEIVER_ASKED = "receiver_install_asked_v1";
    private static final String KEY_RECEIVER_PERMISSION_WAITING = "receiver_install_permission_waiting_v1";
    private static final String RECEIVER_ASSET = "receiver.apk";
    private static final String RECEIVER_URL = "https://github.com/AquaMonolith/LiquidGlassTV-Android-TV-launcher/releases/download/receiver-1.2.21/receiver.apk";
    private static final String RECEIVER_SHA256 = "ffa16674ee50e14db057fb2f6a311876028eb383d8195b743d254e29f63bdf00";
    private static final String KEY_MIGRATED_LEGACY = "migrated_legacy_prefs";
    private static final String KEY_DI_PROMPTED = "di_permission_prompted_v1";
    private static final String KEY_FAVORITES = "favorites_order";
    private static final String KEY_VOLUME = "media_volume";
    private static final String KEY_APP_SORT = "app_sort";
    private static final String KEY_LAUNCH_PREFIX = "app_launches_";
    private static final String KEY_LAST_LAUNCH_PREFIX = "app_last_launch_";
    private static final String KEY_HIDDEN_APPS = "hidden_apps";
    private static final String KEY_SLEEP_STATUS = "sleep_status";
    private static final String KEY_UPDATE_AVAILABLE = "update_available";
    private static final String KEY_UPDATE_VERSION = "update_version";
    private static final String KEY_UPDATE_CODE = "update_code";
    private static final String KEY_UPDATE_CHANGELOG = "update_changelog";
    private static final String KEY_UPDATE_APK_URL = "update_apk_url";
    private static final String KEY_UPDATE_SHA256 = "update_sha256";
    private static final String KEY_UPDATE_LAST_CHECK = "update_last_check";
    private static final String KEY_RECEIVER_NAME = "receiver_name";
    private static final String KEY_OPTIMIZED = "system_optimized_v1";
    private static final String KEY_HIDE_BLOAT = "hide_bloat";
    private static final String DEFAULT_RECEIVER_NAME = "LiquidGlassTV";
    private static final String RECEIVER_PKG = "top.jast.miracastreceiver";
    private static final long UPDATE_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L;
    private static final String KEY_BG_TYPE = "bg_type";
    private static final String KEY_PERFORMANCE_MODE = "performance_mode";
    private static final String KEY_WALLPAPER = "wallpaper";
    private static final String KEY_CUSTOM_WP_APPLIED = "custom_wp_applied";
    private static final String KEY_COLOR = "color";
    private static final String KEY_SEEDED = "seeded";
    private static final String KEY_NIGHT_DIM = "night_dim";
    private static final String KEY_AMBIENT = "ambient_on";
    private static final String KEY_DISPLAY_TYPE = "display_type";
    private static final String KEY_AMBIENT_DELAY = "ambient_delay";
    private static final String KEY_CLOCK_24 = "clock_24";
    private static final String KEY_CLOCK_SIZE = "clock_size_sp";
    private static final String KEY_CLOCK_STYLE = "clock_style";
    private static final String KEY_HOME_LAYOUT = "home_layout";
    private static final String KEY_GLASS_OPACITY = "glass_opacity";
    private static final String KEY_GLASS_ADAPTIVE = "glass_adaptive";
    private static final String KEY_CLOCK_WEIGHT = "clock_weight";
    private static final String KEY_SHOW_DATE = "show_date";
    private static final String KEY_SLIDESHOW = "slideshow";
    private static final String KEY_SLIDESHOW_SET = "slideshow_set";
    private static final String KEY_SLIDESHOW_INTERVAL = "slideshow_interval";
    private static final String KEY_WEATHER_MODE = "weather_mode";
    private static final String KEY_WEATHER_STYLE = "weather_style";
    private static final String KEY_WEATHER_VALUE = "weather_value";
    private static final String KEY_WEATHER_LABEL = "weather_label";
    private static final String KEY_WEATHER_CACHE = "weather_cache";
    private static final String KEY_WEATHER_FX = "weather_fx";
    private static final String KEY_SHOW_WEATHER = "show_weather";
    private static final String KEY_SHOW_GREETING = "show_greeting";
    private static final String KEY_SHOW_CLOCK = "show_clock";
    private static final String KEY_SHOW_WIFI = "show_wifi";
    private static final String KEY_SHOW_CONTROL_PANEL = "show_control_panel";
    private static final String KEY_GARLAND = "new_year_garland";
    private static final String KEY_TREE = "new_year_tree";
    private static final String KEY_ANIM_BROKEN_PREFIX = "anim_broken_";
    private static final String KEY_LANG = "app_lang";
    private static final String KEY_DOCK_LABELS = "dock_labels";
    private static final String KEY_DOCK_SIZE = "dock_size_dp";
    private static final String KEY_DOCK_BOTTOM = "dock_bottom_dp";
    private static final String KEY_CENTER_OFFSET = "center_offset_dp";
    private static final String KEY_WEATHER_SIZE = "weather_size_pct";
    private static final String KEY_WEATHER_OFFSET = "weather_offset_dp";
    private static final String KEY_WEATHER_Y = "weather_y_dp";
    private static final String KEY_MIGRATED_V8_1 = "migrated_v8_1";
    private static final String POS_PREFIX = "pos_";
    private static final String CELL_PREFIX = "cell_";
    private static final int GRID_COLS = 9;
    private static final int GRID_ROWS = 5;
    private static final int[] DEFAULT_COLS = {8, 4, 1, 4};
    private static final int[] DEFAULT_ROWS = {0, 1, 2, 4};
    private static final int[] TILE_W = {1, 3, 3, 5};
    private static final int[] TILE_H = {1, 2, 3, 1};

    private static final int ORIGINAL_WALLPAPER_COUNT = 34;
    private static final int WALLPAPER_COUNT = 38;
    private static final int[] WALLPAPERS = {R.drawable.wp01, R.drawable.wp02, R.drawable.wp03, R.drawable.wp04, R.drawable.wp05, R.drawable.wp06, R.drawable.wp07, R.drawable.wp08, R.drawable.wp09, R.drawable.wp10, R.drawable.wp11, R.drawable.wp12, R.drawable.wp13, R.drawable.wp14, R.drawable.wp15, R.drawable.wp16, R.drawable.wp17, R.drawable.wp18, R.drawable.wp19, R.drawable.wp20, R.drawable.wp21, R.drawable.wp22, R.drawable.wp23, R.drawable.wp24, R.drawable.wp25, R.drawable.wp26, R.drawable.wp27, R.drawable.wp28, R.drawable.wp29, R.drawable.wp30, R.drawable.wp31, R.drawable.wp32, R.drawable.wp33, R.drawable.wp34, R.drawable.wp35, R.drawable.wp36, R.drawable.wp37, R.drawable.wp38};
    private static final int ANIM_COUNT = 4;
    private static final int TOTAL_WALLPAPERS = WALLPAPER_COUNT + ANIM_COUNT;
    private static final int[] ANIM_RAW = {
            R.raw.wp_anim_01, R.raw.wp_anim_02, R.raw.wp_anim_03, R.raw.wp_anim_04
    };
    private static final int[] ANIM_PREVIEW = {
            R.drawable.wp_anim_01, R.drawable.wp_anim_02, R.drawable.wp_anim_03, R.drawable.wp_anim_04
    };
    private static final int[] COLORS = {
            R.drawable.bg_dark, R.drawable.bg_blue, R.drawable.bg_green, R.drawable.bg_purple
    };
    private static final long[] SLIDESHOW_MS = {30000L, 60000L, 300000L, 900000L};

    private static final String[] PANEL_KEYS = {
            "topButtons", "centerBlock", "weatherPanel", "favoritesScroll"
    };
    private static final int[] PANEL_LABELS = {
            R.string.panel_buttons, R.string.panel_clock,
            R.string.panel_weather, R.string.panel_favorites
    };

    private static class AppInfo implements AppGridModel.Entry {
        String label;
        String key;
        Drawable icon;
        Intent launchIntent;
        int launchCount;
        long firstInstallTime;
        long lastLaunchTime;
        boolean tvApp;

        @Override public String key() { return key; }
        @Override public String label() { return label; }
        @Override public int launchCount() { return launchCount; }
        @Override public long firstInstallTime() { return firstInstallTime; }
        @Override public long lastLaunchTime() { return lastLaunchTime; }
    }

    private static class WeatherData {
        String icon = "☀";
        String temp = "--";
        String condition = "";
        String high = "--";
        String low = "--";
        String location = "";
        List<String> days = new ArrayList<String>();
        List<String> icons = new ArrayList<String>();
        List<String> highs = new ArrayList<String>();
        List<String> lows = new ArrayList<String>();
        List<String> rain = new ArrayList<String>();
        int kind = 0;
    }

    private SharedPreferences prefs;
    private View rootView;
    private View staticWallpaperView;
    private View uiSafeContainer;
    private View sleepOverlay;
    private DynamicIslandView dynamicIsland;
    private TextureView animatedWallpaper;
    private MediaPlayer animPlayer;
    private boolean animPrepared;
    private boolean activityResumed;
    private Surface animSurface;
    private int animPending = -1;
    private int animPos = 0;

    private TextView greetingView;
    private TextView clockView;
    private TextView dateView;
    private LinearLayout favoritesContainer;
    private View glassPreviewView;
    private View wifiButton;
    private View topButtons;
    private View centerBlock;
    private View weatherPanel;
    private View favoritesScroll;
    private View homeControlPanel;
    private HomeQuickPanelController homeQuickPanelController;
    private String appliedHomeLayout;
    private boolean islandClockSurface;
    private TextView weatherIcon;
    private TextView weatherTemp;
    private TextView weatherCondition;
    private TextView weatherHighLow;
    private TextView weatherLocation;
    private LinearLayout weatherStripRow;
    private View weatherLine;
    private View weatherCard;
    private View weatherStrip;
    private WeatherData lastWeather;
    private long lastWeatherFetchMs = 0L;
    private WallpaperLoader wallpaperLoader;
    private WallpaperLoader wallpaperPreviewLoader;
    private int bgGeneration = 0;
    private ConnectivityManager.NetworkCallback netCallback;
    private final Runnable weatherRefreshTick = new Runnable() {
        @Override public void run() {
            loadWeather();
            handler.postDelayed(this, 30L * 60L * 1000L);
        }
    };
    
    private int weatherCardBgRes = R.drawable.weather_card_bg;
    private GarlandView garlandView;
    private TreeView treeView;
    private WeatherFxView weatherFx;
    private View ambientView;
    private TextView ambientClock;
    private TextView ambientDate;
    private TextView ambientWeather;
    private TextView ambientHint;
    private View dimOverlay;
    private Button dimPill;
    private boolean settingsDialogOpen;
    private AlertDialog settingsPanelDialog;
    private boolean updateInProgress = false;
    private boolean receiverInstallInProgress = false;
    private AlertDialog lastModalDialog;
    private TextView settingsBadge;
    private TextView ccUpdatesBadge;
    private TextView settingsTitleRef;
    private TextView settingsSubtitleRef;
    private LinearLayout settingsContentRef;
    private int settingsSectionRef = 0;
    private WeatherFxView previewFx;
    private TextView lineIcon;
    private TextView lineTemp;
    private TextView lineText;
    private TextView lineLocation;
    private boolean weatherDarkText = false;
    private int wallpaperTint = 0xFF1D2533;
    private int weatherColorIcon = 0xFFB5D4F4;
    private int weatherColorTemp = 0xFFFFFFFF;
    private int weatherColorCondition = 0xF2FFFFFF;
    private int weatherColorHighLow = 0xFFB3C7D9;
    private int weatherColorLocation = 0xFF9FB3C8;
    private TextView wifiText;
    private int wifiTick;
    private AudioManager audioManager;
    private int lastVolume = -1;
    private int restoreVolume = -1;
    private long restoreUntil = 0;
    private boolean hubOpen;
    private AlertDialog hubDialog;

    private List<AppInfo> apps = new ArrayList<AppInfo>();
    private boolean appsLoading = false;
    private boolean appsReloadPending;
    private boolean appsLoaded;
    private boolean packagesChanged = true;
    private boolean packagesReceiverRegistered;
    private AppArtworkLoader appArtwork;
    private AlertDialog appsDialog;
    private Runnable refreshAppsDialog;
    private AppGridModel.Filter appsFilter = AppGridModel.Filter.ALL;
    private final Map<AppGridModel.Filter, String> appGridSelections =
            new EnumMap<>(AppGridModel.Filter.class);
    private final List<Runnable> appsCallbacks = new ArrayList<>();
    private final ExecutorService appsExecutor = Executors.newSingleThreadExecutor();
    private final BroadcastReceiver packageChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            packagesChanged = true;
            iconCache.evictAll();
            if (appArtwork != null) appArtwork.invalidate();
            if (activityResumed) loadAppsAsync(null);
        }
    };
    private final android.util.LruCache<String, Drawable> iconCache =
            new android.util.LruCache<String, Drawable>(2048) {
                @Override protected int sizeOf(String key, Drawable value) {
                    int bytes = 0;
                    if (value instanceof BitmapDrawable) {
                        Bitmap bitmap = ((BitmapDrawable) value).getBitmap();
                        if (bitmap != null) bytes = bitmap.getByteCount();
                    }
                    if (bytes == 0) {
                        int w = Math.max(48, Math.min(256, value.getIntrinsicWidth()));
                        int h = Math.max(48, Math.min(256, value.getIntrinsicHeight()));
                        bytes = w * h * 4;
                    }
                    return Math.max(1, (bytes + 1023) / 1024);
                }
            };
    private LinkedHashSet<String> favorites = new LinkedHashSet<String>();
    private LinkedHashSet<String> hidden = new LinkedHashSet<String>();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable sleepRunnable;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", L.locale());
    private final SimpleDateFormat timeFormat12 = new SimpleDateFormat("h:mm a", L.locale());
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("EEEE, d MMMM", L.locale());
    private final Calendar clockCalendar = Calendar.getInstance();
    private final SimpleDateFormat isoFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
    private final SimpleDateFormat shortDayFormat = new SimpleDateFormat("EEE", L.locale());

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            Date now = new Date();
            String timeText = (prefs.getBoolean(KEY_CLOCK_24, true) ? timeFormat : timeFormat12).format(now);
            if (clockView != null && !timeText.contentEquals(clockView.getText())) {
                clockView.setText(timeText);
            }
            if (ambientClock != null && ambientView != null && ambientView.getVisibility() == View.VISIBLE
                    && !timeText.contentEquals(ambientClock.getText())) {
                ambientClock.setText(timeText);
            }
            String dateText = dateFormat.format(now);
            if (dateText.length() > 0) dateText = L.capitalize(dateText);
            if (dateView != null && !dateText.contentEquals(dateView.getText())) {
                dateView.setText(dateText);
            }
            if (ambientView != null && ambientView.getVisibility() == View.VISIBLE) {
                if (ambientDate != null) ambientDate.setText(dateText);
                shiftAmbient(now.getTime());
            }
            boolean showDate = showHomeDate();
            if (dateView != null && (dateView.getVisibility() == View.VISIBLE) != showDate) {
                dateView.setVisibility(showDate ? View.VISIBLE : View.GONE);
            }
            if (greetingView != null && greetingView.getVisibility() == View.VISIBLE) {
                clockCalendar.setTimeInMillis(now.getTime());
                int hour = clockCalendar.get(Calendar.HOUR_OF_DAY);
                String greeting = hour < 5 ? getString(R.string.greeting_night)
                        : hour < 12 ? getString(R.string.greeting_morning)
                        : hour < 18 ? getString(R.string.greeting_day)
                        : getString(R.string.greeting_evening);
                if (!greeting.contentEquals(greetingView.getText())) {
                    greetingView.setText(greeting);
                }
            }
            updateWifiChip();
            long delay = 60000L - (System.currentTimeMillis() % 60000L) + 200L;
            handler.removeCallbacks(this);
            handler.postAtTime(this, SystemClock.uptimeMillis() + delay);
        }
    };

    private ContentObserver volumeObserver;

    private void startVolumeObserver() {
        if (audioManager == null) return;
        if (volumeObserver == null) {
            volumeObserver = new ContentObserver(handler) {
                @Override public void onChange(boolean selfChange) {
                    handleVolumeChange();
                }
            };
            try {
                getContentResolver().registerContentObserver(
                        Settings.System.getUriFor("volume_music"), false, volumeObserver);
            } catch (Exception ignored) {
            }
        }
        handleVolumeChange();
    }

    private void stopVolumeObserver() {
        if (volumeObserver != null) {
            try {
                getContentResolver().unregisterContentObserver(volumeObserver);
            } catch (Exception ignored) {
            }
            volumeObserver = null;
        }
    }

    private void handleVolumeChange() {
        if (audioManager == null) return;
        int v = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (restoreVolume >= 0 && System.currentTimeMillis() < restoreUntil) {
            if (v != restoreVolume) {
                applyVolume(restoreVolume);
            } else {
                restoreVolume = -1;
                lastVolume = v;
                prefs.edit().putInt(KEY_VOLUME, v).apply();
            }
        } else {
            if (restoreVolume >= 0) restoreVolume = -1;
            if (v > 0 && v != lastVolume) {
                lastVolume = v;
                prefs.edit().putInt(KEY_VOLUME, v).apply();
            }
        }
    }

    private final Runnable slideshowTick = new Runnable() {
        @Override
        public void run() {
            if (!prefs.getBoolean(KEY_SLIDESHOW, false)) return;
            List<Integer> selected = slideshowSelection();
            if (selected.isEmpty()) return;
            int current = prefs.getInt(KEY_WALLPAPER, 0);
            int pos = selected.indexOf(current);
            int next = selected.get((pos + 1) % selected.size());
            prefs.edit().putString(KEY_BG_TYPE, "wallpaper").putInt(KEY_WALLPAPER, next).apply();
            applyBackground();
            scheduleSlideshow();
        }
    };

    @Override
    protected void attachBaseContext(Context newBase) {
        try {
            SharedPreferences p = newBase.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String lang = p.getString(KEY_LANG, "system");
            if ("ru".equals(lang) || "en".equals(lang)) {
                Locale locale = new Locale(lang);
                Locale.setDefault(locale);
                android.content.res.Configuration config =
                        new android.content.res.Configuration(newBase.getResources().getConfiguration());
                config.setLocale(locale);
                newBase = newBase.createConfigurationContext(config);
            }
        } catch (Exception ignored) {
        }
        super.attachBaseContext(newBase);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        // Keep the display active while the launcher (including its own screensaver) is visible.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        DeviceQuirks.applyImmersive(getWindow());
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        // Existing installations keep their current screensaver until the display type is chosen in settings.
        if (!prefs.contains(KEY_DISPLAY_TYPE)) {
            boolean fresh = prefs.getAll().isEmpty();
            try {
                android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
                fresh = fresh && info.firstInstallTime == info.lastUpdateTime;
            } catch (PackageManager.NameNotFoundException e) {
                fresh = false;
            }
            prefs.edit().putString(KEY_DISPLAY_TYPE, fresh ? "pending" : "standard").apply();
        }
        DeviceProfile.get(this).selectMode(prefs.getString(KEY_PERFORMANCE_MODE, "auto"));
        wallpaperLoader = new WallpaperLoader(this);
        animatedWallpaper = (TextureView) findViewById(R.id.animatedWallpaper);
        animatedWallpaper.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int w, int h) {
                animSurface = new Surface(texture);
                if (animPending >= 0) attachAnimPlayer(animPending);
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int w, int h) {
            }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                stopAnimPlayer();
                if (animSurface != null) {
                    animSurface.release();
                    animSurface = null;
                }
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {
            }
        });

        migrateLegacyPrefs();
        migrateWallpaperSelection();
        registerPackageChanges();
        prefetchReceiverApk();
        
        // This is a foreground UI timer, not a persisted device-power schedule.
        prefs.edit().remove(KEY_SLEEP_STATUS).apply();
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (audioManager != null) {
            int savedVolume = prefs.getInt(KEY_VOLUME, -1);
            try {
                int hdmiVolume = Settings.System.getInt(getContentResolver(), "volume_music_hdmi");
                if (hdmiVolume > 0) savedVolume = hdmiVolume;
            } catch (Settings.SettingNotFoundException ignored) {
            }
            int maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            if (savedVolume >= 0 && savedVolume <= maxVolume) {
                prefs.edit().putInt(KEY_VOLUME, savedVolume).apply();
                int currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                if (currentVolume == savedVolume) {
                    lastVolume = currentVolume;
                } else {
                    restoreVolume = savedVolume;
                    restoreUntil = System.currentTimeMillis() + 20000;
                    applyVolume(savedVolume);
                    lastVolume = savedVolume;
                }
            }
        }
        if (!prefs.getBoolean(KEY_MIGRATED_V8_1, false)) {
            SharedPreferences.Editor e = prefs.edit();
            e.putString(KEY_BG_TYPE, "wallpaper")
                    .putInt(KEY_WALLPAPER, WALLPAPER_COUNT - 1)
                    .putBoolean(KEY_MIGRATED_V8_1, true);
            for (String key : PANEL_KEYS) {
                e.remove(CELL_PREFIX + key);
                e.remove(POS_PREFIX + key);
            }
            e.apply();
        }
        rootView = findViewById(R.id.root);
        staticWallpaperView = findViewById(R.id.staticWallpaperView);
        if (staticWallpaperView != null) {
            staticWallpaperView.setScaleX(1.03f);
            staticWallpaperView.setScaleY(1.03f);
        }
        if (animatedWallpaper != null) {
            animatedWallpaper.setScaleX(1.03f);
            animatedWallpaper.setScaleY(1.03f);
        }
        iconCache.resize(DeviceProfile.get(this).iconCacheKb());
        appArtwork = new AppArtworkLoader(this,
                Math.max(1024, Math.min(4096, DeviceProfile.get(this).iconCacheKb() / 2)));
        // Overscan safe area: 5% по краям только для UI, обои и эффекты занимают весь экран (U-1).
        uiSafeContainer = findViewById(R.id.uiSafeContainer);
        int overscanX = Math.round(getResources().getDisplayMetrics().widthPixels * 0.05f);
        int overscanY = Math.round(getResources().getDisplayMetrics().heightPixels * 0.05f);
        if (uiSafeContainer != null) {
            uiSafeContainer.setPadding(overscanX, overscanY, overscanX, overscanY);
        } else {
            rootView.setPadding(overscanX, overscanY, overscanX, overscanY);
        }
        dynamicIsland = new DynamicIslandView(this);
        dynamicIsland.setId(View.generateViewId());
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        dlp.topMargin = dpToPx(2);
        ((ViewGroup) (uiSafeContainer != null ? uiSafeContainer : rootView)).addView(dynamicIsland, dlp);
        dynamicIsland.setNextFocusDownId(R.id.settingsButton);
        dynamicIsland.attach();
        wifiButton = findViewById(R.id.wifiButton);
        wifiText = (TextView) findViewById(R.id.wifiText);
        topButtons = findViewById(R.id.topButtons);
        pinTopControlsToCorner(topButtons, dynamicIsland);
        centerBlock = findViewById(R.id.centerBlock);
        weatherPanel = findViewById(R.id.weatherPanel);
        favoritesScroll = findViewById(R.id.favoritesScroll);
        homeControlPanel = findViewById(R.id.homeControlPanel);

        greetingView = (TextView) findViewById(R.id.greeting);
        clockView = (TextView) findViewById(R.id.clock);
        dateView = (TextView) findViewById(R.id.date);
        favoritesContainer = (LinearLayout) findViewById(R.id.favoritesContainer);

        weatherIcon = (TextView) findViewById(R.id.weatherIcon);
        weatherTemp = (TextView) findViewById(R.id.weatherTemp);
        weatherCondition = (TextView) findViewById(R.id.weatherCondition);
        weatherHighLow = (TextView) findViewById(R.id.weatherHighLow);
        weatherLocation = (TextView) findViewById(R.id.weatherLocation);
        weatherStripRow = (LinearLayout) findViewById(R.id.weatherStripRow);
        weatherLine = findViewById(R.id.weatherLine);
        weatherCard = findViewById(R.id.weatherCard);
        weatherStrip = findViewById(R.id.weatherStrip);
        lineIcon = (TextView) findViewById(R.id.lineIcon);
        lineTemp = (TextView) findViewById(R.id.lineTemp);
        lineText = (TextView) findViewById(R.id.lineText);
        lineLocation = (TextView) findViewById(R.id.lineLocation);
        applyWeatherStyle();

        View settingsButton = findViewById(R.id.settingsButton);
        settingsBadge = (TextView) findViewById(R.id.settingsBadge);

        favorites = loadFavorites();
        hidden = loadHidden();
        applyBackground();
        if (!"9x5a".equals(prefs.getString(CELL_PREFIX + "grid", ""))) {
            SharedPreferences.Editor e = prefs.edit();
            for (String key : PANEL_KEYS) {
                e.remove(CELL_PREFIX + key);
                e.remove(POS_PREFIX + key);
            }
            e.putString(CELL_PREFIX + "grid", "9x5a").apply();
        }
        rootView.getViewTreeObserver().addOnGlobalLayoutListener(this::layoutHomeContent);

        renderFavorites();
        loadAppsAsync(null);
        applyHomeStyle();
        ensureGarland();
        applyGarland();
        ensureTree();
        applyTree();

        settingsButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showControlCenter(); }
        });
        bindHomeQuickPanel();
        wifiButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); } catch (Exception ignored) {}
            }
        });
        FocusScale.ScaleSource topScale = () -> GlassDesign.focusScale(DeviceProfile.get(this).tier() == DeviceProfile.Tier.LOW);
        for (View chip : new View[]{wifiButton, settingsButton}) {
            FocusScale.bind(chip, chip, topScale, 0f, 4f, 160L, 120L,
                    new android.view.animation.DecelerateInterpolator(), null, false);
            FocusScale.bindPressFeedback(chip, chip, topScale);
        }
        updateWifiChip();

        handler.post(clockTick);
        startVolumeObserver();
        loadWeather();
        scheduleSlideshow();
        applyNightDim();
        scheduleAmbient();
        applyUpdateBadge(prefs.getBoolean(KEY_UPDATE_AVAILABLE, false));
        maybeAutoCheckUpdates();
        handler.post(this::maybePromptDisplayType);
    }

    private boolean oledMode() {
        String type = prefs.getString(KEY_DISPLAY_TYPE, "standard");
        return "oled".equals(type) || "unknown".equals(type);
    }

    private void maybePromptDisplayType() {
        if (isFinishing() || isDestroyed()) return;
        if (!"pending".equals(prefs.getString(KEY_DISPLAY_TYPE, "standard"))) {
            continueInitialPrompts();
            return;
        }
        String[] types = {"oled", "standard", "unknown"};
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.display_type_title)
                .setItems(new String[]{getString(R.string.display_type_oled),
                        getString(R.string.display_type_standard),
                        getString(R.string.display_type_unknown)}, (d, which) -> {
                    prefs.edit().putString(KEY_DISPLAY_TYPE, types[which]).apply();
                    scheduleAmbient();
                })
                .setCancelable(false)
                .create();
        dialog.setOnDismissListener(d -> {
            if (!isFinishing() && !isDestroyed()
                    && !"pending".equals(prefs.getString(KEY_DISPLAY_TYPE, "standard"))) continueInitialPrompts();
        });
        dialog.show();
    }

    private void continueInitialPrompts() {
        ensureReceiverInstalled();
        handler.postDelayed(this::maybeAskDynamicIslandPermission, 1200L);
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        if (packagesChanged && !appsLoading) loadAppsAsync(null);
        handler.removeCallbacks(clockTick);
        handler.post(clockTick);
        startVolumeObserver();
        scheduleSlideshow();
        if (System.currentTimeMillis() - lastWeatherFetchMs > 10L * 60L * 1000L) {
            loadWeather();
        }
        startWeatherRefresh();
        applyNightDim();
        applyWeatherLayout();
        scheduleAmbient();
        checkReceiverInstallResult();
        resumeReceiverInstallAfterPermission();
        MediaIslandListener.refreshNow(this);
        resumeHomeEffects();
        startAmbientMotion();
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        super.onPause();
        handler.removeCallbacks(clockTick);
        stopVolumeObserver();
        handler.removeCallbacks(slideshowTick);
        handler.removeCallbacks(ambientIdle);
        stopAmbientMotion();
        if (sleepRunnable != null) {
            handler.removeCallbacks(sleepRunnable);
            sleepRunnable = null;
            prefs.edit().remove(KEY_SLEEP_STATUS).apply();
            updateHomeQuickPowerStatus();
        }
        stopWeatherRefresh();
        pauseHomeEffects();
    }

    
    private boolean effectsPausedForDialog = false;

    private boolean canRunHomeEffects() {
        return activityResumed && !effectsPausedForDialog && !isSleeping()
                && (ambientView == null || ambientView.getVisibility() != View.VISIBLE);
    }

    private void pauseHomeEffects() {
        if (weatherFx != null) weatherFx.stop();
        if (garlandView != null) garlandView.stop();
        if (treeView != null) treeView.stop();
        pauseAnimPlayer();
    }

    private void resumeHomeEffects() {
        if (!canRunHomeEffects()) return;
        resumeWeatherFx();
        applyGarland();
        applyTree();
        if (animPending >= 0) {
            if (animPlayer == null) attachAnimPlayer(animPending);
            else if (animPrepared) {
                try { if (!animPlayer.isPlaying()) animPlayer.start(); } catch (Exception ignored) {}
            }
        }
    }

    private void pauseEffectsForDialog() {
        effectsPausedForDialog = true;
        pauseHomeEffects();
        applyDockNeighborWave(-1);
    }

    private void resumeEffectsAfterDialog() {
        effectsPausedForDialog = false;
        resumeHomeEffects();
    }

    private void resumeWeatherFx() {
        if (weatherFx == null && rootView instanceof FrameLayout) {
            FrameLayout root = (FrameLayout) rootView;
            for (int i = 0; i < root.getChildCount(); i++) {
                View child = root.getChildAt(i);
                if (child instanceof WeatherFxView) {
                    weatherFx = (WeatherFxView) child;
                    break;
                }
            }
        }
        if (weatherFx != null) {
            weatherFx.resume();
        }
    }

    
    private void ensureWeatherFx() {
        if (weatherFx != null) return;
        if (!(rootView instanceof FrameLayout)) return;
        FrameLayout root = (FrameLayout) rootView;
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof WeatherFxView) {
                weatherFx = (WeatherFxView) child;
                return;
            }
        }
        WeatherFxView fx = new WeatherFxView(this);
        fx.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        int uiIdx = uiSafeContainer != null ? root.indexOfChild(uiSafeContainer) : -1;
        int wpIdx = animatedWallpaper != null ? root.indexOfChild(animatedWallpaper) : -1;
        int insertAt = uiIdx >= 0 ? uiIdx : (wpIdx >= 0 ? wpIdx + 1 : 0);
        root.addView(fx, insertAt);
        weatherFx = fx;
    }

    private String weatherFxSetting() {
        return prefs.getString(KEY_WEATHER_FX, "auto");
    }

    
    private int weatherFxEffectiveMode() {
        String v = weatherFxSetting();
        if ("snow".equals(v)) return WeatherFxView.SNOW;
        if ("rain".equals(v)) return WeatherFxView.RAIN;
        if ("sun".equals(v)) return WeatherFxView.SUN;
        if ("cloud".equals(v)) return WeatherFxView.CLOUD;
        if ("fog".equals(v)) return WeatherFxView.FOG;
        if ("thunder".equals(v)) return WeatherFxView.THUNDER;
        if ("off".equals(v)) return WeatherFxView.CLEAR;
        
        return lastWeather != null ? lastWeather.kind : WeatherFxView.CLEAR;
    }

    private String weatherFxLabel() {
        String v = weatherFxSetting();
        if ("snow".equals(v)) return getString(R.string.lgt_001);
        if ("rain".equals(v)) return getString(R.string.lgt_002);
        if ("sun".equals(v)) return getString(R.string.lgt_003);
        if ("cloud".equals(v)) return getString(R.string.lgt_004);
        if ("fog".equals(v)) return getString(R.string.lgt_005);
        if ("thunder".equals(v)) return getString(R.string.lgt_006);
        if ("off".equals(v)) return getString(R.string.lgt_007);
        return getString(R.string.lgt_008);
    }

    private void applyWeatherFx() {
        if (weatherFx == null) return;
        weatherFx.setMode(weatherFxEffectiveMode());
        if (!canRunHomeEffects()) weatherFx.stop();
        else weatherFx.resume();
    }

    
    private void ensureGarland() {
        if (garlandView != null || !(rootView instanceof FrameLayout)) return;
        FrameLayout root = (FrameLayout) rootView;
        GarlandView g = new GarlandView(this);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dpToPx(52));
        glp.gravity = Gravity.TOP;
        root.addView(g, glp);
        garlandView = g;
    }

    private void applyGarland() {
        if (garlandView == null) return;
        boolean on = prefs.getBoolean(KEY_GARLAND, true);
        garlandView.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on && canRunHomeEffects()) garlandView.start();
        else garlandView.stop();
    }

    private void ensureTree() {
        if (treeView != null || !(rootView instanceof FrameLayout)) return;
        FrameLayout root = (FrameLayout) rootView;
        TreeView tv = new TreeView(this);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dpToPx(238), dpToPx(295));
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.rightMargin = dpToPx(18);
        lp.bottomMargin = dpToPx(6);
        root.addView(tv, lp);
        treeView = tv;
    }

    private void applyTree() {
        if (treeView == null) return;
        boolean on = prefs.getBoolean(KEY_TREE, true);
        treeView.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on && canRunHomeEffects()) treeView.start();
        else treeView.stop();
    }

    
    @android.annotation.SuppressLint("MissingPermission")
    private void resetMiracastP2p() {
        if (!DeviceQuirks.hasWifiDirect(this)) {
            Toast.makeText(this, getString(R.string.lgt_009), Toast.LENGTH_LONG).show();
            return;
        }
        String perm = DeviceQuirks.wifiDirectRuntimePermission();
        if (checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{perm}, 4242);
            return;
        }
        try {
            final WifiP2pManager mgr = (WifiP2pManager) getSystemService(Context.WIFI_P2P_SERVICE);
            if (mgr == null) {
                Toast.makeText(this, getString(R.string.lgt_010), Toast.LENGTH_LONG).show();
                return;
            }
            final WifiP2pManager.Channel ch = mgr.initialize(this, getMainLooper(), null);
            if (ch == null) {
                Toast.makeText(this, getString(R.string.lgt_011), Toast.LENGTH_LONG).show();
                return;
            }
            mgr.removeGroup(ch, new WifiP2pManager.ActionListener() {
                @Override public void onSuccess() {
                    WifiP2pManager.ActionListener createListener = new WifiP2pManager.ActionListener() {
                        @Override public void onSuccess() {
                            Toast.makeText(MainActivity.this,
                                    getString(R.string.lgt_012),
                                    Toast.LENGTH_LONG).show();
                            try {
                                Intent r = new Intent();
                                r.setComponent(new ComponentName("top.jast.miracastreceiver",
                                        "top.jast.miracastreceiver.ui.MainActivity"));
                                r.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                startActivity(r);
                            } catch (Exception ignored) {
                            }
                        }
                        @Override public void onFailure(int reason) {
                            Toast.makeText(MainActivity.this,
                                    getString(R.string.lgt_013)
                                            + " (" + reason + ")", Toast.LENGTH_LONG).show();
                        }
                    };
                    if (Build.VERSION.SDK_INT >= 29) {
                        mgr.createGroup(ch, buildP2pConfig29(), createListener);
                    } else {
                        // До Android 10 createGroup с конфигурацией недоступен: создаём группу без заданной частоты.
                        mgr.createGroup(ch, createListener);
                    }
                }
                @Override public void onFailure(int reason) {
                    Toast.makeText(MainActivity.this,
                            getString(R.string.lgt_014)
                                    + " (" + reason + ")", Toast.LENGTH_LONG).show();
                }
            });
        } catch (Exception e) {
            android.util.Log.e("LGT_P2P", "resetMiracastP2p failed", e);
            Toast.makeText(this, getString(R.string.lgt_015) + ": " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    @android.annotation.TargetApi(29)
    private static WifiP2pConfig buildP2pConfig29() {
        return new WifiP2pConfig.Builder()
                .setNetworkName("DIRECT-LGT")
                .setPassphrase("liquidglass")
                .setGroupOperatingFrequency(2437)
                .build();
    }

    private void migrateLegacyPrefs() {
        if (prefs.getBoolean(KEY_MIGRATED_LEGACY, false)) return;
        new Thread(new Runnable() {
            @Override public void run() {
                if (prefs.getBoolean(KEY_MIGRATED_LEGACY, false)) return;
                try {
                    String xml = RootShell.runForOutput(
                            "cat /data/data/com.gospodin.launcher/shared_prefs/gospodin_tv_settings.xml", 15);
                    if (xml != null && xml.contains("<map>")) {
                        SharedPreferences.Editor e = prefs.edit();
                        XmlPullParser xp = Xml.newPullParser();
                        xp.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
                        xp.setInput(new java.io.StringReader(xml));
                        int event = xp.getEventType();
                        while (event != XmlPullParser.END_DOCUMENT) {
                            if (event == XmlPullParser.START_TAG) {
                                String tag = xp.getName();
                                String key = xp.getAttributeValue(null, "name");
                                if (key != null && !"map".equals(tag)) {
                                    String value = xp.getAttributeValue(null, "value");
                                    if ("string".equals(tag)) {
                                        e.putString(key, xp.nextText());
                                    } else if ("boolean".equals(tag)) {
                                        e.putBoolean(key, "true".equals(value));
                                    } else if ("int".equals(tag)) {
                                        try { e.putInt(key, Integer.parseInt(value)); } catch (Exception ignored) {}
                                    } else if ("long".equals(tag)) {
                                        try { e.putLong(key, Long.parseLong(value)); } catch (Exception ignored) {}
                                    } else if ("float".equals(tag)) {
                                        try { e.putFloat(key, Float.parseFloat(value)); } catch (Exception ignored) {}
                                    }
                                }
                            }
                            event = xp.next();
                        }
                        e.putBoolean(KEY_MIGRATED_LEGACY, true).apply();
                        return;
                    }
                } catch (Exception ignored) {
                }
                prefs.edit().putBoolean(KEY_MIGRATED_LEGACY, true).apply();
            }
        }).start();
    }

    private boolean isReceiverInstalled() {
        try {
            getPackageManager().getPackageInfo(RECEIVER_PKG, 0);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void ensureReceiverInstalled() {
        if (isReceiverInstalled()) {
            prefs.edit().putBoolean(KEY_RECEIVER_INSTALLED, true).apply();
            return;
        }
        if (prefs.getBoolean(KEY_RECEIVER_PENDING, false)) return;
        if (prefs.getBoolean(KEY_RECEIVER_ASKED, false)) return;
        showReceiverInstallDialog(false);
    }

    /** Позволяет установить приёмник по нажатию на его плитку, даже если первый запрос пропущен. */
    private void showReceiverInstallDialog(final boolean fromTile) {
        handler.post(new Runnable() {
            @Override public void run() {
                if (isFinishing() || isReceiverInstalled() || receiverInstallInProgress) return;
                AlertDialog.Builder builder = new AlertDialog.Builder(MainActivity.this)
                        .setTitle(getString(R.string.lgt_016))
                        .setMessage(getString(R.string.lgt_017))
                        .setPositiveButton(getString(R.string.lgt_018), new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                installBundledReceiver();
                            }
                        });
                if (fromTile) {
                    builder.setNegativeButton(R.string.cancel, null);
                } else {
                    builder.setNegativeButton(getString(R.string.lgt_019), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            prefs.edit().putBoolean(KEY_RECEIVER_ASKED, true).apply();
                        }
                    });
                }
                lastModalDialog = builder.show();
            }
        });
    }

    private void prefetchReceiverApk() {
        if (isReceiverInstalled() || prefs.getBoolean(KEY_RECEIVER_ASKED, false)) return;
        new Thread(new Runnable() {
            @Override public void run() {
                BundledApk.downloadVerified(getApplicationContext(), RECEIVER_URL, RECEIVER_SHA256,
                        new File(getFilesDir(), RECEIVER_ASSET));
            }
        }, "receiver-apk-prefetch").start();
    }

    private void resumeReceiverInstallAfterPermission() {
        if (!prefs.getBoolean(KEY_RECEIVER_PERMISSION_WAITING, false)) return;
        prefs.edit().putBoolean(KEY_RECEIVER_PERMISSION_WAITING, false).apply();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && getPackageManager().canRequestPackageInstalls()) {
            handler.postDelayed(new Runnable() {
                @Override public void run() {
                    if (!isFinishing() && !isReceiverInstalled()) installBundledReceiver();
                }
            }, 250L);
        } else {
            Toast.makeText(this, R.string.lgt_020, Toast.LENGTH_LONG).show();
        }
    }

    private void installBundledReceiver() {
        if (receiverInstallInProgress) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !getPackageManager().canRequestPackageInstalls()) {
            prefs.edit().putBoolean(KEY_RECEIVER_PERMISSION_WAITING, true).apply();
            try {
                Intent permission = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:" + getPackageName()));
                startActivity(permission);
            } catch (Exception e) {
                prefs.edit().putBoolean(KEY_RECEIVER_PERMISSION_WAITING, false).apply();
                Toast.makeText(this, R.string.lgt_020, Toast.LENGTH_LONG).show();
            }
            return;
        }
        receiverInstallInProgress = true;
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dpToPx(24), dpToPx(20), dpToPx(24), dpToPx(20));
        box.setBackgroundResource(R.drawable.dialog_panel);
        final TextView pctText = new TextView(this);
        pctText.setText(R.string.lgt_241);
        pctText.setTextColor(0xFFFFFFFF);
        pctText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
        pctText.setIncludeFontPadding(false);
        box.addView(pctText, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(10));
        bp.topMargin = dpToPx(14);
        box.addView(bar, bp);
        final AlertDialog progress = new AlertDialog.Builder(this).setView(box).setCancelable(true).create();
        if (progress.getWindow() != null) {
            progress.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        final java.util.concurrent.atomic.AtomicBoolean cancelled =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        bar.setIndeterminate(true);
        progress.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override public void onCancel(DialogInterface dialog) {
                cancelled.set(true);
            }
        });
        lastModalDialog = progress;
        pauseEffectsForDialog();
        progress.show();

        new Thread(new Runnable() {
            @Override public void run() {
                File dest = new File(getFilesDir(), RECEIVER_ASSET);
                boolean verified = BundledApk.downloadVerified(MainActivity.this, RECEIVER_URL,
                        RECEIVER_SHA256, dest, new BundledApk.ProgressListener() {
                            @Override public void onProgress(final int percent) {
                                handler.post(new Runnable() {
                                    @Override public void run() {
                                        bar.setIndeterminate(false);
                                        bar.setProgress(percent);
                                        pctText.setText(getString(R.string.lgt_242) + percent + "%");
                                    }
                                });
                            }
                            @Override public boolean isCancelled() {
                                return cancelled.get();
                            }
                        });
                final boolean started;
                if (!verified) {
                    started = false;
                } else {
                    started = ApkInstaller.install(MainActivity.this, dest);
                }
                handler.post(new Runnable() {
                    @Override public void run() {
                        try { progress.dismiss(); } catch (Exception ignored) {}
                        lastModalDialog = null;
                        resumeEffectsAfterDialog();
                        receiverInstallInProgress = false;
                        if (cancelled.get()) {
                            Toast.makeText(MainActivity.this, getString(R.string.lgt_243), Toast.LENGTH_SHORT).show();
                        } else if (started) {
                            prefs.edit().putBoolean(KEY_RECEIVER_PENDING, true).apply();
                            Toast.makeText(MainActivity.this, getString(R.string.lgt_021), Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(MainActivity.this, getString(R.string.lgt_020), Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void checkReceiverInstallResult() {
        if (!prefs.getBoolean(KEY_RECEIVER_PENDING, false)) return;
        int status = ApkInstallReceiver.lastStatus(this);
        if (status == PackageInstaller.STATUS_SUCCESS) {
            prefs.edit().putBoolean(KEY_RECEIVER_INSTALLED, true).putBoolean(KEY_RECEIVER_PENDING, false).apply();
            ApkInstallReceiver.clearStatus(this);
        } else if (status == PackageInstaller.STATUS_FAILURE
                || status == PackageInstaller.STATUS_FAILURE_ABORTED
                || status == PackageInstaller.STATUS_FAILURE_BLOCKED
                || status == PackageInstaller.STATUS_FAILURE_CONFLICT
                || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE
                || status == PackageInstaller.STATUS_FAILURE_INVALID) {
            prefs.edit().putBoolean(KEY_RECEIVER_PENDING, false).apply();
            ApkInstallReceiver.clearStatus(this);
        }
    }

    private int dockSizeDp() {
        int size = prefs.getInt(KEY_DOCK_SIZE, 66);
        int limit = Math.max(48, Math.min(90, screenHeightDp() / 6));
        return Math.max(48, Math.min(limit, size));
    }

    private int screenHeightDp() {
        return (int) (getResources().getDisplayMetrics().heightPixels
                / Math.max(1f, getResources().getDisplayMetrics().density));
    }

    private int dockBottomDp() {
        int bottom = prefs.getInt(KEY_DOCK_BOTTOM, 36);
        int max = Math.min(260, Math.max(60, screenHeightDp() / 3));
        return Math.max(0, Math.min(max, bottom));
    }

    private int centerOffsetDp() {
        int off = prefs.getInt(KEY_CENTER_OFFSET, 0);
        return Math.max(-50, Math.min(50, off));
    }

    private int weatherYDp() {
        int off = prefs.getInt(KEY_WEATHER_Y, 0);
        return Math.max(-10, Math.min(10, off));
    }

    private void syncWeatherPanelBelowClock() {
        requestHomeLayout();
    }

    private void applyWeatherYOffset() {
        requestHomeLayout();
    }

    private void applyWeatherLayout() {
        requestHomeLayout();
    }

    private void requestHomeLayout() {
        if (rootView != null) rootView.requestLayout();
    }

    private boolean showHomeDate() {
        return prefs.getBoolean(KEY_SHOW_DATE, true) && !"minimal".equals(clockStyle());
    }

    private String clockStyle() {
        return prefs.getString(KEY_CLOCK_STYLE, "classic");
    }

    private void applyHomeVisibility() {
        applyWeatherLayout();
        boolean showWeather = prefs.getBoolean(KEY_SHOW_WEATHER, true);
        String style = clockStyle();
        String layout = homeLayout();
        boolean showGreeting = prefs.getBoolean(KEY_SHOW_GREETING, true)
                && !"minimal".equals(style) && !"compact".equals(style);
        boolean showClock = prefs.getBoolean(KEY_SHOW_CLOCK, true);
        boolean showDate = showHomeDate();
        boolean showWifi = prefs.getBoolean(KEY_SHOW_WIFI, true);
        boolean showCp = prefs.getBoolean(KEY_SHOW_CONTROL_PANEL, true);

        if (weatherPanel != null) weatherPanel.setVisibility(showWeather ? View.VISIBLE : View.GONE);
        if (greetingView != null) greetingView.setVisibility(showGreeting ? View.VISIBLE : View.GONE);
        if (clockView != null) {
            clockView.setVisibility(showClock ? View.VISIBLE : View.GONE);
            int weight = prefs.getInt(KEY_CLOCK_WEIGHT, Typeface.BOLD);
            if (weight != Typeface.NORMAL && weight != Typeface.BOLD) weight = Typeface.BOLD;
            float size = GlassDesign.clockSize(style, prefs.getInt(KEY_CLOCK_SIZE, 96), screenHeightDp());
            float layoutScale = "cinematic".equals(layout) ? 1.12f
                    : "compact".equals(layout) ? 0.72f : "focus".equals(layout) ? 1.05f : 1f;
            float clockTextSize = size * layoutScale;
            clockView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, clockTextSize);
            float labelTextSize = Math.max(14f, Math.min(28f, clockTextSize * 0.1875f));
            if (greetingView != null) {
                greetingView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, labelTextSize);
            }
            if (dateView != null) {
                dateView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, labelTextSize);
            }
            boolean light = weight == Typeface.NORMAL
                    && ("cinematic".equals(style) || "minimal".equals(style));
            clockView.setTypeface(Typeface.create(light ? "sans-serif-light" : "sans-serif", weight));
            clockView.setLetterSpacing(light ? -0.035f : -0.015f);
        }
        if (dateView != null) dateView.setVisibility(showDate ? View.VISIBLE : View.GONE);
        if (centerBlock != null) centerBlock.setVisibility(showClock || showGreeting || showDate ? View.VISIBLE : View.GONE);
        if (centerBlock != null) {
            boolean useIslandSurface = "islands".equals(layout);
            if (islandClockSurface != useIslandSurface) {
                centerBlock.setBackgroundResource(useIslandSurface ? R.drawable.glass_panel : 0);
                int inset = useIslandSurface ? dpToPx(18) : 0;
                centerBlock.setPadding(inset, inset, inset, inset);
                islandClockSurface = useIslandSurface;
            }
        }
        if (wifiButton != null) wifiButton.setVisibility(showWifi ? View.VISIBLE : View.GONE);
        boolean controlCenterLayout = "control_center".equals(layout);
        if (topButtons != null) topButtons.setVisibility((showWifi || showCp) && !controlCenterLayout
                ? View.VISIBLE : View.GONE);
        if (homeControlPanel != null) homeControlPanel.setVisibility(controlCenterLayout ? View.VISIBLE : View.GONE);

        View cp = findViewById(R.id.settingsButton);
        if (cp != null) cp.setVisibility(showCp ? View.VISIBLE : View.GONE);
        if (wifiButton != null && cp != null) {
            wifiButton.setNextFocusRightId(showCp ? R.id.settingsButton : View.NO_ID);
        }
    }

    private void bindHomeQuickPanel() {
        if (homeControlPanel == null) return;
        homeQuickPanelController = new HomeQuickPanelController(homeControlPanel,
                new HomeQuickPanelController.Actions() {
                    @Override public void onPower() {
                        if (sleepRunnable != null) cancelSleep(null);
                        else scheduleSleep(5, null);
                        updateHomeQuickPowerStatus();
                    }
                    @Override public void onWifi() { openSettingsIntent(Settings.ACTION_WIFI_SETTINGS); }
                    @Override public void onSound() { openSettingsIntent(Settings.ACTION_SOUND_SETTINGS); }
                    @Override public void onApps() { showAppsGrid(); }
                    @Override public void onSettings() { showLauncherSettingsPanel(); }
                });
        updateHomeQuickPowerStatus();
    }

    private void updateHomeQuickPowerStatus() {
        if (homeQuickPanelController == null) return;
        String current = prefs.getString(KEY_SLEEP_STATUS, "");
        homeQuickPanelController.setPowerStatus(current.length() == 0
                ? getString(R.string.sleep_off) : current);
    }

    

    @Override
    protected void onDestroy() {
        activityResumed = false;
        if (packagesReceiverRegistered) {
            unregisterReceiver(packageChanges);
            packagesReceiverRegistered = false;
        }
        appsExecutor.shutdownNow();
        appsCallbacks.clear();
        if (appArtwork != null) appArtwork.close();
        if (appsDialog != null) appsDialog.dismiss();
        if (wallpaperLoader != null) wallpaperLoader.close();
        if (wallpaperPreviewLoader != null) wallpaperPreviewLoader.close();
        stopAmbientMotion();
        super.onDestroy();
        handler.removeCallbacks(ambientIdle);
        handler.removeCallbacks(sleepRunnable);
        if (weatherFx != null) {
            weatherFx.stop();
            weatherFx = null;
        }
        if (garlandView != null) garlandView.stop();
        if (treeView != null) treeView.stop();
        if (dynamicIsland != null) dynamicIsland.detach();
        stopAnimatedWallpaper();
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        scheduleAmbient();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int powerKey = event.getKeyCode();
        if (powerKey == KeyEvent.KEYCODE_POWER || powerKey == KeyEvent.KEYCODE_TV_POWER
                || powerKey == KeyEvent.KEYCODE_SLEEP || powerKey == KeyEvent.KEYCODE_WAKEUP) {
            return super.dispatchKeyEvent(event);
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (isSleeping()) {
                wakeFromSleep();
                return true;
            }
            if (ambientView != null && ambientView.getVisibility() == View.VISIBLE) {
                hideAmbient();
                return true;
            }
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_APP_SWITCH
                    || code == KeyEvent.KEYCODE_HELP || code == KeyEvent.KEYCODE_F1
                    || code == KeyEvent.KEYCODE_SETTINGS || code == KeyEvent.KEYCODE_GUIDE
                    || code == KeyEvent.KEYCODE_TV || code == KeyEvent.KEYCODE_PROG_RED
                    || code == KeyEvent.KEYCODE_PROG_GREEN || code == KeyEvent.KEYCODE_PROG_YELLOW
                    || code == KeyEvent.KEYCODE_PROG_BLUE) {
                showControlCenter();
                return true;
            }

            View focused = getCurrentFocus();
            int id = focused == null ? 0 : focused.getId();
            if (focused != null && focused.getParent() == favoritesContainer
                    && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                int idx = favoritesContainer.indexOfChild(focused);
                int next = idx + (code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                if (next >= 0 && next < favoritesContainer.getChildCount()) {
                    View target = favoritesContainer.getChildAt(next);
                    if (target.requestFocus()) {
                        scrollDockToFocused(target);
                    }
                } else if (event.getRepeatCount() == 0) {
                    bounceDockEdge(code == KeyEvent.KEYCODE_DPAD_LEFT);
                }
                return true;
            }
            View cpBtn = findViewById(R.id.settingsButton);
            boolean cpShown = cpBtn != null && cpBtn.getVisibility() == View.VISIBLE;
            boolean wifiShown = wifiButton != null && wifiButton.getVisibility() == View.VISIBLE;
            if (id == R.id.wifiButton && code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (cpShown) cpBtn.requestFocus();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && id == R.id.settingsButton) {
                if (wifiShown) wifiButton.requestFocus();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_DOWN
                    && (id == R.id.wifiButton || id == R.id.settingsButton)) {
                View first = favoritesContainer.getChildCount() > 0 ? favoritesContainer.getChildAt(0) : null;
                if (first != null) first.requestFocus();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        
        
        dismissActiveDialogs();
    }

    private void dismissActiveDialogs() {
        if (lastModalDialog != null && lastModalDialog.isShowing()) lastModalDialog.dismiss();
        if (settingsPanelDialog != null && settingsPanelDialog.isShowing()) settingsPanelDialog.dismiss();
        if (hubDialog != null && hubDialog.isShowing()) hubDialog.dismiss();
        if (ambientView != null && ambientView.getVisibility() == View.VISIBLE) hideAmbient();
    }

    
    private final Runnable ambientIdle = new Runnable() {
        @Override public void run() {
            if (!prefs.getBoolean(KEY_AMBIENT, true)) return;
            if (settingsDialogOpen || !hasWindowFocus()
                    || (ambientView != null && ambientView.getVisibility() == View.VISIBLE)) {
                scheduleAmbient();
                return;
            }
            showAmbient();
        }
    };

    private static final long[] AMBIENT_DELAYS = {30000L, 60000L, 120000L, 300000L, 600000L, 900000L};

    private long ambientDelay() {
        return prefs.getLong(KEY_AMBIENT_DELAY, 60000L);
    }

    private String ambientDelayLabel() {
        long d = ambientDelay();
        if (d == 30000L) return getString(R.string.lgt_023);
        if (d == 60000L) return getString(R.string.lgt_024);
        if (d == 120000L) return getString(R.string.lgt_025);
        if (d == 300000L) return getString(R.string.lgt_026);
        if (d == 600000L) return getString(R.string.lgt_027);
        if (d == 900000L) return getString(R.string.lgt_028);
        return (d / 1000L) + getString(R.string.lgt_029);
    }

    private void scheduleAmbient() {
        handler.removeCallbacks(ambientIdle);
        if (prefs.getBoolean(KEY_AMBIENT, true)) handler.postDelayed(ambientIdle, ambientDelay());
    }

    private final Runnable ambientMotion = new Runnable() {
        @Override public void run() {
            if (!activityResumed || !oledMode() || isSleeping()
                    || ambientView == null || ambientView.getVisibility() != View.VISIBLE) return;
            shiftAmbient(System.currentTimeMillis());
            handler.postDelayed(this, 33L);
        }
    };

    private void startAmbientMotion() {
        stopAmbientMotion();
        if (activityResumed && oledMode() && !isSleeping() && ambientView != null
                && ambientView.getVisibility() == View.VISIBLE) handler.post(ambientMotion);
    }

    private void stopAmbientMotion() {
        handler.removeCallbacks(ambientMotion);
    }

    private void shiftAmbient(long timeMs) {
        if (ambientView == null || ambientClock == null
                || !(ambientClock.getParent() instanceof View)) return;
        View block = (View) ambientClock.getParent();
        if (oledMode()) {
            float[] offsets = AmbientPosition.offsets(ambientView.getWidth(), ambientView.getHeight(),
                    block.getWidth(), block.getHeight(), dpToPx(32),
                    android.os.SystemClock.elapsedRealtime(), dpToPx(23), dpToPx(17));
            block.setTranslationX(offsets[0]);
            block.setTranslationY(offsets[1]);
        } else {
            int slot = (int) ((timeMs / 60000L) % 8);
            block.setTranslationX(dpToPx(new int[]{-12, 0, 12, 12, 12, 0, -12, -12}[slot]));
            block.setTranslationY(dpToPx(new int[]{-10, -10, -10, 0, 10, 10, 10, 0}[slot]));
        }
    }

    private void applyAmbientDisplayStyle() {
        boolean oled = oledMode();
        int margin = oled ? dpToPx(32) : 0;
        ambientView.setPadding(margin, margin, margin, margin);
        ambientClock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, oled
                ? Math.min(100, screenHeightDp() * .18f)
                : Math.min(132, screenHeightDp() * .24f));
        ambientClock.setTextColor(oled ? 0xFF9A9A9A : 0xFFFFFFFF);
        ambientDate.setTextColor(oled ? 0xFF808080 : 0xCCFFFFFF);
        ambientWeather.setTextColor(oled ? 0xFF808080 : weatherColorLocation);
        ambientHint.setTextColor(oled ? 0xFF666666 : 0xAAFFFFFF);
    }

    private void showAmbient() {
        if (ambientView == null) {
            FrameLayout f = new FrameLayout(this);
            f.setBackgroundColor(0xFF000000);
            f.setClickable(true);
            f.setFocusable(false);
            f.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { hideAmbient(); }
            });
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            f.addView(box, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            ambientDate = new TextView(this);
            ambientDate.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20);
            ambientDate.setTextColor(0xFF808080);
            ambientClock = new TextView(this);
            ambientClock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, Math.min(100, screenHeightDp() * 0.18f));
            ambientClock.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
            ambientClock.setTextColor(0xFF9A9A9A);
            ambientClock.setIncludeFontPadding(false);
            ambientWeather = new TextView(this);
            ambientWeather.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20);
            ambientWeather.setTextColor(0xFF808080);
            ambientWeather.setGravity(Gravity.CENTER);
            ambientWeather.setMaxLines(2);
            ambientWeather.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView hint = new TextView(this);
            ambientHint = hint;
            hint.setText(getString(R.string.lgt_030));
            hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
            hint.setTextColor(0xFF666666);
            hint.setPadding(0, dpToPx(26), 0, 0);
            box.addView(ambientDate);
            box.addView(ambientClock);
            box.addView(ambientWeather);
            box.addView(hint);
            ambientView = f;
            f.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                    shiftAmbient(System.currentTimeMillis()));
            box.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                    shiftAmbient(System.currentTimeMillis()));
            ((FrameLayout) rootView).addView(f, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            applyWeatherContrast();
        }
        applyAmbientDisplayStyle();
        ambientDate.setText(dateView.getText());
        ambientClock.setText(clockView.getText());
        updateAmbientWeather();
        ambientView.setVisibility(View.VISIBLE);
        shiftAmbient(System.currentTimeMillis());
        startAmbientMotion();
        handler.removeCallbacks(slideshowTick);
        pauseHomeEffects();
        ambientView.setAlpha(0f);
        ambientView.animate().alpha(1f).setDuration(AnimPolicy.duration(this, 450L)).start();
    }

    private void hideAmbient() {
        if (ambientView == null || ambientView.getVisibility() != View.VISIBLE) return;
        stopAmbientMotion();
        ambientView.animate().alpha(0f).setDuration(AnimPolicy.duration(this, 300L)).withEndAction(new Runnable() {
            @Override public void run() {
                ambientView.setVisibility(View.GONE);
                scheduleSlideshow();
                resumeHomeEffects();
            }
        }).start();
        scheduleAmbient();
    }

    private void updateAmbientWeather() {
        if (ambientWeather == null) return;
        if (lastWeather != null) {
            ambientWeather.setText((oledMode() ? "" : lastWeather.icon + " ") + lastWeather.temp + "° · "
                    + lastWeather.condition + " · " + lastWeather.location);
        } else {
            ambientWeather.setText(getString(R.string.lgt_031));
        }
    }

    
    private void applyNightDim() {
        boolean on = prefs.getBoolean(KEY_NIGHT_DIM, false);
        if (on) {
            if (dimOverlay == null) {
                View ov = new View(this);
                ov.setBackgroundColor(0x66000000);
                ov.setClickable(false);
                ov.setFocusable(false);
                ((FrameLayout) rootView).addView(ov, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
                dimOverlay = ov;
                Button pill = new Button(this);
                pill.setText(getString(R.string.lgt_032));
                pill.setAllCaps(false);
                pill.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
                pill.setTextColor(0xFFFFFFFF);
                pill.setBackgroundResource(R.drawable.glass_panel_focus);
                pill.setPadding(dpToPx(14), dpToPx(6), dpToPx(14), dpToPx(6));
                pill.setFocusable(true);
                pill.setClickable(true);
                FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.END);
                plp.bottomMargin = dpToPx(14);
                plp.rightMargin = dpToPx(18);
                ((FrameLayout) rootView).addView(pill, plp);
                pill.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.edit().putBoolean(KEY_NIGHT_DIM, false).apply();
                        applyNightDim();
                    }
                });
                dimPill = pill;
            }
            dimOverlay.setVisibility(View.VISIBLE);
            dimPill.setVisibility(View.VISIBLE);
            dimOverlay.bringToFront();
            dimPill.bringToFront();
        } else if (dimOverlay != null) {
            dimOverlay.setVisibility(View.GONE);
            dimPill.setVisibility(View.GONE);
        }
    }

    
    private boolean portOpen(String host, int port) {
        
        
        
        String[] hosts = {"127.0.0.1", host};
        for (String h : hosts) {
            Socket socket = null;
            try {
                socket = new Socket();
                socket.connect(new InetSocketAddress(h, port), 300);
                return true;
            } catch (Exception ignored) {
            } finally {
                try { if (socket != null) socket.close(); } catch (Exception e) {}
            }
        }
        return false;
    }

;



    private View panelByKey(String key) {
        if (key.equals(PANEL_KEYS[0])) return topButtons;
        if (key.equals(PANEL_KEYS[1])) return centerBlock;
        if (key.equals(PANEL_KEYS[2])) return weatherPanel;
        return favoritesScroll;
    }

    private int clampCol(int index, int col) {
        int half = TILE_W[index] / 2;
        return Math.max(half, Math.min(GRID_COLS - 1 - half, col));
    }

    private int clampRow(int index, int row) {
        int half = TILE_H[index] / 2;
        return Math.max(half, Math.min(GRID_ROWS - 1 - half, row));
    }

    private int[] getCell(int index) {
        String key = PANEL_KEYS[index];
        String raw = prefs.getString(CELL_PREFIX + key, "");
        if (raw.length() > 0) {
            String[] p = raw.split(",");
            try {
                return new int[]{clampCol(index, Integer.parseInt(p[0])), clampRow(index, Integer.parseInt(p[1]))};
            } catch (Exception ignored) {}
        }
        String old = prefs.getString(POS_PREFIX + key, "");
        if (old.length() > 0) {
            String[] p = old.split(",");
            try {
                View v = panelByKey(key);
                int w = v != null && v.getWidth() > 0 ? v.getWidth() : fallbackWidth(index);
                int h = v != null && v.getHeight() > 0 ? v.getHeight() : fallbackHeight(index);
                int cw = Math.max(1, safeContentWidth() / GRID_COLS);
                int ch = Math.max(1, safeContentHeight() / GRID_ROWS);
                int centerX = Integer.parseInt(p[0]) + w / 2;
                int centerY = Integer.parseInt(p[1]) + h / 2;
                return new int[]{
                        clampCol(index, Math.round(centerX / (float) cw - 0.5f)),
                        clampRow(index, Math.round(centerY / (float) ch - 0.5f))
                };
            } catch (Exception ignored) {}
        }
        return new int[]{clampCol(index, DEFAULT_COLS[index]), clampRow(index, DEFAULT_ROWS[index])};
    }

    private void setWallpaperResource(int id) {
        View target = wallpaperView();
        if (target != null) target.setBackgroundResource(id);
    }

    private View wallpaperView() {
        return staticWallpaperView != null ? staticWallpaperView : rootView;
    }

    private int safeContentWidth() {
        View safe = uiSafeContainer != null ? uiSafeContainer : rootView;
        return safe.getWidth() - safe.getPaddingLeft() - safe.getPaddingRight();
    }

    private int safeContentHeight() {
        View safe = uiSafeContainer != null ? uiSafeContainer : rootView;
        return safe.getHeight() - safe.getPaddingTop() - safe.getPaddingBottom();
    }

    private int fallbackWidth(int index) {
        if (index == 0) return dpToPx(300);
        if (index == 1) return dpToPx(380);
        if (index == 2) return dpToPx(440);
        return dpToPx(700);
    }

    private int fallbackHeight(int index) {
        if (index == 0) return dpToPx(70);
        if (index == 1) return dpToPx(130);
        if (index == 2) return dpToPx(220);
        return dpToPx(132);
    }

    private void saveCell(int index, int col, int row) {
        String key = PANEL_KEYS[index];
        prefs.edit().putBoolean("home_layout_custom_positions", true)
                .putString(CELL_PREFIX + key, col + "," + row).apply();
    }

    private void applySinglePosition(int index) {
        View moving = panelByKey(PANEL_KEYS[index]);
        if ("islands".equals(homeLayout()) && AnimPolicy.enabled(this) && moving != null) {
            moving.animate().cancel();
            moving.setAlpha(.82f);
            requestHomeLayout();
            moving.post(() -> moving.animate().alpha(1f)
                    .setDuration(AnimPolicy.duration(this, 160L))
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start());
        } else {
            requestHomeLayout();
        }
    }

    private void applyPositions() {
        requestHomeLayout();
    }

    private void showConstructorDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dpToPx(18), dpToPx(18), dpToPx(18), dpToPx(18));

        final ConstructorView field = new ConstructorView(this);
        field.setLayoutParams(new LinearLayout.LayoutParams(dpToPx(560), dpToPx(340)));
        box.addView(field);

        final TextView hint = new TextView(this);
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(14f);
        hint.setGravity(Gravity.CENTER);
        hint.setText(getString(R.string.lgt_035));
        box.addView(hint);
        field.hint = hint;

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);
        buttons.setPadding(0, dpToPx(12), 0, 0);

        Button reset = new Button(this);
        reset.setText(R.string.constructor_reset);
        Button done = new Button(this);
        done.setText(R.string.constructor_done);
        done.setPadding(dpToPx(20), 0, dpToPx(20), 0);
        buttons.addView(reset);
        buttons.addView(done);
        box.addView(buttons);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.constructor).setView(box).create();
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override public boolean onKey(DialogInterface d, int keyCode, KeyEvent event) {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                View focused = ((Dialog) d).getCurrentFocus();
                if (focused instanceof Button && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                        || keyCode == KeyEvent.KEYCODE_ENTER)) return false;
                if (keyCode == KeyEvent.KEYCODE_BACK) {
                    d.dismiss();
                    return true;
                }
                return field.handleKey(keyCode);
            }
        });
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                SharedPreferences.Editor e = prefs.edit();
                for (String key : PANEL_KEYS) {
                    e.remove(CELL_PREFIX + key);
                    e.remove(POS_PREFIX + key);
                }
                e.apply();
                dialog.dismiss();
                recreate();
            }
        });
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                field.saveAll();
                applyPositions();
            }
        });
        dialog.show();
    }

    private class ConstructorView extends View {
        Paint gridPaint = new Paint();
        Paint tilePaint = new Paint();
        Paint textPaint = new Paint();
        int[] cols = new int[PANEL_KEYS.length];
        int[] rows = new int[PANEL_KEYS.length];
        int selected = 0;
        boolean picked;
        TextView hint;

        ConstructorView(Context context) {
            super(context);
            setFocusable(true);
            gridPaint.setColor(0x66FFFFFF);
            gridPaint.setStrokeWidth(dpToPx(1));
            tilePaint.setStyle(Paint.Style.FILL);
            textPaint.setColor(Color.WHITE);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dpToPx(14));
            textPaint.setFakeBoldText(true);
            for (int i = 0; i < PANEL_KEYS.length; i++) {
                int[] cell = getCell(i);
                cols[i] = cell[0];
                rows[i] = cell[1];
            }
        }

        void saveAll() {
            for (int i = 0; i < PANEL_KEYS.length; i++) saveCell(i, cols[i], rows[i]);
        }

        boolean handleKey(int code) {
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                if (picked) {
                    saveCell(selected, cols[selected], rows[selected]);
                    applySinglePosition(selected);
                    picked = false;
                    if (hint != null) hint.setText(getString(R.string.lgt_036));
                } else {
                    picked = true;
                    if (hint != null) hint.setText(getString(R.string.lgt_037));
                }
                invalidate();
                return true;
            }
            int dx = 0, dy = 0;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) dx = -1;
            else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) dx = 1;
            else if (code == KeyEvent.KEYCODE_DPAD_UP) dy = -1;
            else if (code == KeyEvent.KEYCODE_DPAD_DOWN) dy = 1;
            else return false;

            if (picked) {
                cols[selected] = clampCol(selected, cols[selected] + dx);
                rows[selected] = clampRow(selected, rows[selected] + dy);
                saveCell(selected, cols[selected], rows[selected]);
                applySinglePosition(selected);
            } else {
                int best = -1;
                float bestDist = Float.MAX_VALUE;
                for (int i = 0; i < PANEL_KEYS.length; i++) {
                    if (i == selected) continue;
                    int dc = cols[i] - cols[selected];
                    int dr = rows[i] - rows[selected];
                    boolean ok = (dx < 0 && dc < 0) || (dx > 0 && dc > 0) || (dy < 0 && dr < 0) || (dy > 0 && dr > 0);
                    if (!ok) continue;
                    float dist = Math.abs(dc) + Math.abs(dr);
                    if (dist < bestDist) {
                        bestDist = dist;
                        best = i;
                    }
                }
                if (best >= 0) selected = best;
            }
            invalidate();
            return true;
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cw = getWidth() / (float) GRID_COLS;
            float ch = getHeight() / (float) GRID_ROWS;
            for (int c = 0; c <= GRID_COLS; c++) {
                float x = c * cw;
                canvas.drawLine(x, 0, x, getHeight(), gridPaint);
            }
            for (int r = 0; r <= GRID_ROWS; r++) {
                float y = r * ch;
                canvas.drawLine(0, y, getWidth(), y, gridPaint);
            }

            int[] colors = {0x664285F4, 0x6634D399, 0x66FF9800, 0x66EC407A};
            for (int i = 0; i < PANEL_KEYS.length; i++) {
                float cx = (cols[i] + 0.5f) * cw;
                float cy = (rows[i] + 0.5f) * ch;
                float tw = TILE_W[i] * cw * 0.86f;
                float th = TILE_H[i] * ch * 0.78f;
                RectF rect = new RectF(cx - tw / 2, cy - th / 2, cx + tw / 2, cy + th / 2);
                tilePaint.setColor(colors[i % colors.length]);
                canvas.drawRoundRect(rect, dpToPx(12), dpToPx(12), tilePaint);
                if (i == selected) {
                    tilePaint.setStyle(Paint.Style.STROKE);
                    tilePaint.setColor(picked ? Color.YELLOW : Color.WHITE);
                    tilePaint.setStrokeWidth(picked ? dpToPx(5) : dpToPx(3));
                    canvas.drawRoundRect(rect, dpToPx(12), dpToPx(12), tilePaint);
                    tilePaint.setStyle(Paint.Style.FILL);
                }
                String[] shortLabels = {getString(R.string.lgt_038), getString(R.string.lgt_039), getString(R.string.lgt_040), getString(R.string.lgt_041)};
                canvas.drawText(shortLabels[i], cx, cy + dpToPx(5), textPaint);
            }
        }
    }

    private LinkedHashSet<String> loadFavorites() {
        LinkedHashSet<String> result = new LinkedHashSet<String>();
        String raw = prefs.getString(KEY_FAVORITES, "");
        if (raw.length() > 0) {
            for (String part : raw.split("\\|")) if (part.length() > 0) result.add(part);
        }
        return result;
    }

    private void saveFavorites() {
        StringBuilder sb = new StringBuilder();
        for (String key : favorites) {
            if (sb.length() > 0) sb.append("|");
            sb.append(key);
        }
        prefs.edit().putString(KEY_FAVORITES, sb.toString()).apply();
    }

    private LinkedHashSet<String> loadHidden() {
        LinkedHashSet<String> result = new LinkedHashSet<String>();
        String raw = prefs.getString(KEY_HIDDEN_APPS, "");
        if (raw.length() > 0) {
            for (String part : raw.split("\\|")) if (part.length() > 0) result.add(part);
        }
        return result;
    }

    private void saveHidden() {
        StringBuilder sb = new StringBuilder();
        for (String key : hidden) {
            if (sb.length() > 0) sb.append("|");
            sb.append(key);
        }
        prefs.edit().putString(KEY_HIDDEN_APPS, sb.toString()).apply();
    }

    private void stopAnimPlayer() {
        animPrepared = false;
        if (animPlayer != null) {
            try { animPlayer.release(); } catch (Exception ignored) {}
            animPlayer = null;
        }
    }

    private void pauseAnimPlayer() {
        if (animPlayer == null) return;
        try {
            if (animPlayer.isPlaying()) {
                animPos = animPlayer.getCurrentPosition();
                animPlayer.pause();
            }
        } catch (Exception ignored) {}
    }

    private void stopAnimatedWallpaper() {
        stopAnimPlayer();
        animPending = -1;
        animPos = 0;
        if (animatedWallpaper != null) animatedWallpaper.setVisibility(View.GONE);
    }

    private void attachAnimPlayer(int idx) {
        stopAnimPlayer();
        if (!canRunHomeEffects() || animSurface == null || idx < 0 || idx >= ANIM_COUNT) return;
        try {
            MediaPlayer mp = new MediaPlayer();
            animPlayer = mp;
            Uri uri = Uri.parse("android.resource://" + getPackageName() + "/" + ANIM_RAW[idx]);
            mp.setDataSource(this, uri);
            mp.setLooping(true);
            mp.setSurface(animSurface);
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA).build());
            mp.setVolume(0f, 0f);
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer m) {
                    if (m != animPlayer) return;
                    animPrepared = true;
                    try {
                        if (animPos > 0) m.seekTo(animPos);
                        if (canRunHomeEffects()) m.start();
                    } catch (Exception ignored) {}
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer m, int what, int extra) {
                    if (m != animPlayer) return true;
                    final int brokenIdx = animPending;
                    stopAnimPlayer();
                    if (brokenIdx >= 0 && brokenIdx < ANIM_COUNT) {
                        prefs.edit().putBoolean(KEY_ANIM_BROKEN_PREFIX + brokenIdx, true).apply();
                        animPending = -1;
                        if (animatedWallpaper != null) animatedWallpaper.setVisibility(View.GONE);
                        setWallpaperResource(ANIM_PREVIEW[brokenIdx]);
                    }
                    return true;
                }
            });
            mp.prepareAsync();
        } catch (Exception ignored) {
            stopAnimPlayer();
        }
    }

    private void startAnimatedWallpaper(int idx) {
        if (animatedWallpaper == null || idx < 0 || idx >= ANIM_COUNT) return;
        if (!DeviceProfile.get(this).allowLiveWallpaper()
                || prefs.getBoolean(KEY_ANIM_BROKEN_PREFIX + idx, false)) {
            // Этот ролик уже не проигрался на устройстве: показываем статичный кадр.
            stopAnimatedWallpaper();
            setWallpaperResource(ANIM_PREVIEW[idx]);
            applyWeatherContrast();
            return;
        }
        if (animPending != idx) {
            stopAnimPlayer();
            animPos = 0;
        }
        animPending = idx;
        setWallpaperResource(ANIM_PREVIEW[idx]);
        animatedWallpaper.setVisibility(View.VISIBLE);
        if (canRunHomeEffects() && animatedWallpaper.isAvailable()) {
            if (animSurface == null) animSurface = new Surface(animatedWallpaper.getSurfaceTexture());
            if (animPlayer == null) attachAnimPlayer(idx);
            else if (animPrepared) {
                try { if (!animPlayer.isPlaying()) animPlayer.start(); } catch (Exception ignored) {}
            }
        }
    }

    private void applyBackground() {
        wallpaperLoader.cancel();
        String type = prefs.getString(KEY_BG_TYPE, "wallpaper");
        if ("color".equals(type)) {
            stopAnimatedWallpaper();
            int index = prefs.getInt(KEY_COLOR, 0);
            if (index < 0 || index >= COLORS.length) index = 0;
            setWallpaperResource(COLORS[index]);
        } else {
            int index = prefs.getInt(KEY_WALLPAPER, 0);
            if (index < 0 || index >= TOTAL_WALLPAPERS) index = 0;
            if (index >= WALLPAPER_COUNT) {
                int ai = index - WALLPAPER_COUNT;
                if (ai >= ANIM_COUNT) ai = 0;
                startAnimatedWallpaper(ai);
            } else {
                stopAnimatedWallpaper();
                final int id = WALLPAPERS[index];
                final int gen = ++bgGeneration;
                wallpaperLoader.load(id, new WallpaperLoader.Callback() {
                    @Override public void onWallpaper(BitmapDrawable drawable, int resId) {
                        if (gen != bgGeneration) return;
                        if (drawable != null) {
                            if (AnimPolicy.enabled(MainActivity.this)) {
                                GlassUiHelper.setBackgroundSmooth(wallpaperView(), drawable,
                                        (int) AnimPolicy.duration(MainActivity.this, 380L));
                            } else {
                                wallpaperView().setBackground(drawable);
                            }
                        } else {
                            setWallpaperResource(id);
                        }
                        applyWeatherContrast();
                    }
                });
                return;
            }
        }
        bgGeneration++;
        applyWeatherContrast();
    }

    
    private Drawable applyBackgroundDrawable() {
        String type = prefs.getString(KEY_BG_TYPE, "wallpaper");
        int id;
        if ("color".equals(type)) {
            int index = prefs.getInt(KEY_COLOR, 0);
            if (index < 0 || index >= COLORS.length) index = 0;
            id = COLORS[index];
        } else {
            int index = prefs.getInt(KEY_WALLPAPER, 0);
            if (index < 0 || index >= TOTAL_WALLPAPERS) index = 0;
            if (index >= WALLPAPER_COUNT) {
                int ai = index - WALLPAPER_COUNT;
                if (ai >= ANIM_COUNT) ai = 0;
                id = ANIM_PREVIEW[ai];
            } else {
                id = WALLPAPERS[index];
            }
        }
        BitmapDrawable thumb = WallpaperLoader.decodeThumb(this, id);
        if (thumb != null) return thumb;
        try { return getResources().getDrawable(id); } catch (Exception e) { return null; }
    }

    private boolean isLightWeatherBackground() {
        wallpaperTint = 0xFF1D2533;
        if (!"wallpaper".equals(prefs.getString(KEY_BG_TYPE, "wallpaper"))) return false;
        Drawable bg = wallpaperView().getBackground();
        if (bg instanceof android.graphics.drawable.TransitionDrawable) {
            android.graphics.drawable.TransitionDrawable td =
                    (android.graphics.drawable.TransitionDrawable) bg;
            int layers = td.getNumberOfLayers();
            if (layers > 0) bg = td.getDrawable(layers - 1);
        }
        if (!(bg instanceof BitmapDrawable)) return false;
        Bitmap bitmap = ((BitmapDrawable) bg).getBitmap();
        if (bitmap == null) return false;
        Bitmap small = Bitmap.createScaledBitmap(bitmap, 24, 24, false);
        long sum = 0, red = 0, green = 0, blue = 0;
        int count = 0;
        for (int y = 0; y < small.getHeight(); y++) {
            for (int x = 0; x < small.getWidth(); x++) {
                int pixel = small.getPixel(x, y);
                int alpha = Color.alpha(pixel);
                if (alpha < 16) continue;
                int r = Color.red(pixel);
                int g = Color.green(pixel);
                int b = Color.blue(pixel);
                int luminance = (299 * r + 587 * g + 114 * b) / 1000;
                sum += luminance;
                red += r; green += g; blue += b;
                count++;
            }
        }
        if (small != bitmap) small.recycle();
        if (count > 0) wallpaperTint = GlassDesign.wallpaperTint((int)(red / count), (int)(green / count), (int)(blue / count));
        return count > 0 && sum / count > 160;
    }

    private void applyWeatherContrast() {
        weatherDarkText = isLightWeatherBackground();
        weatherColorIcon = 0xFFB5D4F4;
        weatherColorTemp = 0xFFFFFFFF;
        weatherColorCondition = 0xF2FFFFFF;
        weatherColorHighLow = 0xFFD4E3F2;
        weatherColorLocation = 0xFFD4E3F2;
        if (weatherIcon != null) weatherIcon.setTextColor(weatherColorIcon);
        if (weatherTemp != null) weatherTemp.setTextColor(weatherColorTemp);
        if (weatherCondition != null) weatherCondition.setTextColor(weatherColorCondition);
        if (weatherHighLow != null) weatherHighLow.setTextColor(weatherColorHighLow);
        if (weatherLocation != null) weatherLocation.setTextColor(weatherColorLocation);
        if (lineIcon != null) lineIcon.setTextColor(weatherColorIcon);
        if (lineTemp != null) lineTemp.setTextColor(weatherColorTemp);
        if (lineText != null) lineText.setTextColor(weatherColorCondition);
        if (lineLocation != null) lineLocation.setTextColor(weatherColorLocation);
        if (ambientWeather != null) ambientWeather.setTextColor(oledMode() ? 0xFF808080 : weatherColorLocation);
        if (weatherStripRow != null) {
            for (int i = 0; i < weatherStripRow.getChildCount(); i++) {
                View cell = weatherStripRow.getChildAt(i);
                if (!(cell instanceof ViewGroup)) continue;
                ViewGroup group = (ViewGroup) cell;
                if (group.getChildCount() > 0 && group.getChildAt(0) instanceof TextView) {
                    ((TextView) group.getChildAt(0)).setTextColor(weatherColorHighLow);
                }
                if (group.getChildCount() > 1 && group.getChildAt(1) instanceof TextView) {
                    ((TextView) group.getChildAt(1)).setTextColor(weatherColorIcon);
                }
                if (group.getChildCount() > 2 && group.getChildAt(2) instanceof TextView) {
                    ((TextView) group.getChildAt(2)).setTextColor(weatherColorTemp);
                }
            }
        }
        applyAdaptiveGlass();
    }

    private GradientDrawable glassSurface(int radius, int opacity) {
        int base = prefs.getBoolean(KEY_GLASS_ADAPTIVE, true) ? wallpaperTint : 0xFF1D2533;
        GradientDrawable surface = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{GlassDesign.surfaceColor(base, opacity, weatherDarkText, true),
                        GlassDesign.surfaceColor(base, opacity, weatherDarkText, false)});
        surface.setCornerRadius(dpToPx(radius));
        surface.setStroke(dpToPx(1), 0x42FFFFFF);
        return surface;
    }

    private void applyAdaptiveGlass() {
        int opacity = prefs.getInt(KEY_GLASS_OPACITY, 78);
        if (glassPreviewView != null) glassPreviewView.setBackground(glassSurface(10, opacity));
        if (favoritesContainer != null) {
            favoritesContainer.setBackground(glassSurface(26, opacity));
        }
        if (weatherPanel != null) {
            weatherPanel.setBackgroundColor(Color.TRANSPARENT);
        }
        int pillRes = weatherDarkText ? R.drawable.pill_bg_dark : R.drawable.pill_bg;
        View wifi = findViewById(R.id.wifiButton);
        View cp = findViewById(R.id.settingsButton);
        if (wifi != null) wifi.setBackgroundResource(pillRes);
        if (cp != null) cp.setBackgroundResource(pillRes);
    }

    private void registerPackageChanges() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(packageChanges, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(packageChanges, filter);
        }
        packagesReceiverRegistered = true;
    }

    private void loadAppsAsync(final Runnable onDone) {
        if (isFinishing() || isDestroyed() || appsExecutor.isShutdown()) return;
        if (onDone != null) appsCallbacks.add(onDone);
        if (appsLoading) {
            appsReloadPending = true;
            return;
        }
        if (packagesChanged) iconCache.evictAll();
        packagesChanged = false;
        appsLoading = true;
        appsExecutor.execute(() -> {
            List<AppInfo> loaded = null;
            try {
                loaded = loadApps();
            } catch (RuntimeException e) {
                android.util.Log.w("LiquidGlassTV", "Could not refresh apps", e);
            }
            final List<AppInfo> result = loaded;
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                appsLoading = false;
                if (appsReloadPending || packagesChanged) {
                    appsReloadPending = false;
                    loadAppsAsync(null);
                    return;
                }
                if (result != null) {
                    apps = result;
                    for (AppInfo app : apps) {
                        app.launchCount = prefs.getInt(KEY_LAUNCH_PREFIX + app.key, 0);
                        app.lastLaunchTime = prefs.getLong(KEY_LAST_LAUNCH_PREFIX + app.key, 0);
                    }
                    appsLoaded = true;
                    if (!prefs.getBoolean(KEY_SEEDED, false)) {
                        for (AppInfo app : apps) {
                            if (favorites.size() >= 6) break;
                            favorites.add(app.key);
                        }
                        if (!apps.isEmpty()) {
                            saveFavorites();
                            prefs.edit().putBoolean(KEY_SEEDED, true).apply();
                        }
                    }
                    renderFavorites();
                    if (refreshAppsDialog != null) refreshAppsDialog.run();
                } else {
                    packagesChanged = true;
                }
                List<Runnable> callbacks = new ArrayList<>(appsCallbacks);
                appsCallbacks.clear();
                for (Runnable callback : callbacks) callback.run();
            });
        });
    }

    private List<AppInfo> loadApps() {
        List<AppInfo> result = new ArrayList<AppInfo>();
        PackageManager pm = getPackageManager();
        Map<String, ResolveInfo> activities = new java.util.LinkedHashMap<>();
        Map<String, String> categories = new HashMap<>();
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
            for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
                if (info.activityInfo == null) continue;
                String key = info.activityInfo.packageName + "/" + info.activityInfo.name;
                if (!activities.containsKey(key)) {
                    activities.put(key, info);
                    categories.put(key, category);
                }
            }
        }
        for (ResolveInfo info : activities.values()) {
            if (info.activityInfo == null || info.activityInfo.packageName.equals(getPackageName())) continue;
            if (prefs.getBoolean(KEY_HIDE_BLOAT, true)
                    && SystemOptimizer.isBloat(info.activityInfo.packageName)) continue;
            AppInfo app = new AppInfo();
            CharSequence label = info.loadLabel(pm);
            app.label = label == null ? info.activityInfo.packageName : label.toString();
            app.key = info.activityInfo.packageName + "/" + info.activityInfo.name;
            Drawable cachedIcon = iconCache.get(app.key);
            if (cachedIcon == null) {
                cachedIcon = info.loadIcon(pm);
                if (cachedIcon == null) cachedIcon = pm.getDefaultActivityIcon();
                if (cachedIcon != null) iconCache.put(app.key, cachedIcon);
            }
            app.icon = cachedIcon;
            Intent launch = new Intent(Intent.ACTION_MAIN);
            launch.addCategory(categories.get(app.key));
            launch.setComponent(new ComponentName(info.activityInfo.packageName, info.activityInfo.name));
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            app.launchIntent = launch;
            app.tvApp = Intent.CATEGORY_LEANBACK_LAUNCHER.equals(categories.get(app.key));
            app.launchCount = prefs.getInt(KEY_LAUNCH_PREFIX + app.key, 0);
            app.lastLaunchTime = prefs.getLong(KEY_LAST_LAUNCH_PREFIX + app.key, 0);
            try {
                app.firstInstallTime = pm.getPackageInfo(info.activityInfo.packageName, 0).firstInstallTime;
            } catch (Exception ignored) {
                app.firstInstallTime = 0;
            }
            result.add(app);
        }
        return AppGridModel.select(result, java.util.Collections.emptySet(),
                java.util.Collections.emptySet(), AppGridModel.Filter.ALL,
                prefs.getString(KEY_APP_SORT, "name"));
    }

    private boolean launch(AppInfo app) {
        try {
            Intent intent = new Intent(app.launchIntent);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(intent);
            overridePendingTransition(0, 0);
            int count = prefs.getInt(KEY_LAUNCH_PREFIX + app.key, 0);
            app.launchCount = count == Integer.MAX_VALUE ? count : count + 1;
            app.lastLaunchTime = System.currentTimeMillis();
            prefs.edit()
                    .putInt(KEY_LAUNCH_PREFIX + app.key, app.launchCount)
                    .putLong(KEY_LAST_LAUNCH_PREFIX + app.key, app.lastLaunchTime)
                    .apply();
            return true;
        } catch (Exception e) {
            Toast.makeText(this, R.string.launch_error, Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private String currentSortLabel() {
        String mode = prefs.getString(KEY_APP_SORT, "name");
        if ("frequency".equals(mode)) return getString(R.string.sort_frequency);
        if ("date".equals(mode)) return getString(R.string.sort_date);
        return getString(R.string.sort_name);
    }

    private void showSortDialog() {
        final String[] keys = {"name", "frequency", "date"};
        final String[] labels = {getString(R.string.sort_name),
                getString(R.string.sort_frequency), getString(R.string.sort_date)};
        String cur = prefs.getString(KEY_APP_SORT, "name");
        int checked = 0;
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(cur)) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.sort_apps)
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        prefs.edit().putString(KEY_APP_SORT, keys[which]).apply();
                        dialog.dismiss();
                        Toast.makeText(MainActivity.this,
                                getString(R.string.sort_applied, labels[which]), Toast.LENGTH_SHORT).show();
                        if (refreshAppsDialog != null) refreshAppsDialog.run();
                        else if (activityResumed) showAppsGrid();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void toggleFavorite(AppInfo app) {
        if (favorites.contains(app.key)) {
            favorites.remove(app.key);
            Toast.makeText(this, R.string.removed_favorite, Toast.LENGTH_SHORT).show();
        } else {
            favorites.add(app.key);
            Toast.makeText(this, R.string.added_favorite, Toast.LENGTH_SHORT).show();
        }
        saveFavorites();
        renderFavorites();
    }

    private void moveFavorite(final AppInfo app, int delta) {
        List<String> order = new ArrayList<String>(favorites);
        int from = order.indexOf(app.key);
        int to = from + delta;
        if (from < 0 || to < 0 || to >= order.size()) return;
        Collections.swap(order, from, to);
        favorites = new LinkedHashSet<String>(order);
        saveFavorites();
        renderFavorites();
        favoritesContainer.postDelayed(new Runnable() {
            @Override public void run() {
                int idx = new ArrayList<String>(favorites).indexOf(app.key);
                if (idx >= 0 && idx < favoritesContainer.getChildCount()) {
                    favoritesContainer.getChildAt(idx).requestFocus();
                }
            }
        }, 120);
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private void bindFocusTextColors(View card) {
        bindFocusTextColors(card, 1.0f, 0f);
    }

    private void pinTopControlsToCorner(View topButtons, View dynamicIsland) {
        if (topButtons != null && topButtons.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) topButtons.getLayoutParams();
            lp.gravity = Gravity.TOP | Gravity.END;
            lp.topMargin = dpToPx(16);
            lp.rightMargin = dpToPx(16);
            topButtons.setLayoutParams(lp);
        }
        if (dynamicIsland != null && dynamicIsland.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams dlp = (FrameLayout.LayoutParams) dynamicIsland.getLayoutParams();
            dlp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            // Keep 2dp: island sits above the greeting block without overlapping it
            dlp.topMargin = dpToPx(2);
            dynamicIsland.setLayoutParams(dlp);
        }
    }

    private boolean animOnForFocus(View view) {
        return AnimPolicy.enabled(view.getContext()) && DeviceProfile.get(this).tier() != DeviceProfile.Tier.LOW;
    }

    private enum ControlGlyphMotion {
        BLUETOOTH, SOUND, MEMORY, CHANNELS, LAUNCHER, UPDATE, GEAR, SLEEP, AIRPLAY
    }

    private void bindControlCenterFocus(final View tile, final ImageView iconView,
                                        final ControlGlyphMotion motion) {
        if (tile == null) return;
        FocusScale.bind(tile, tile, new FocusScale.ScaleSource() {
            @Override public float focusedScale() { return 1f; }
        }, -1f, 4f, 180L, 140L,
                new android.view.animation.DecelerateInterpolator(),
                new android.view.animation.DecelerateInterpolator(),
                false,
                new FocusScale.ExtraListener() {
                    @Override public void onFocus(View v, boolean hasFocus) {
                        if (iconView == null) return;
                        long duration = AnimPolicy.duration(v.getContext(), hasFocus ? 180L : 120L);
                        tile.animate().cancel();
                        tile.animate().translationZ(hasFocus ? dpToPx(3) : 0f)
                                .setDuration(duration).start();
                        animateControlGlyph(iconView, motion, hasFocus);
                    }
                });
    }

    private void animateControlGlyph(ImageView glyph, ControlGlyphMotion motion, boolean hasFocus) {
        Object current = glyph.getTag();
        if (current instanceof android.animation.Animator) {
            ((android.animation.Animator) current).cancel();
        }
        glyph.setTag(null);
        glyph.animate().cancel();
        glyph.setRotation(0f);
        glyph.setTranslationY(0f);
        glyph.setAlpha(1f);

        android.graphics.drawable.Drawable drawable = glyph.getDrawable();
        if (drawable instanceof android.graphics.drawable.Animatable) {
            ((android.graphics.drawable.Animatable) drawable).stop();
        }
        if (!hasFocus || !animOnForFocus(glyph)) {
            if (motion == ControlGlyphMotion.SOUND) glyph.setImageResource(R.drawable.ic_cc_sound);
            return;
        }
        if (motion == ControlGlyphMotion.SOUND) {
            glyph.setImageResource(R.drawable.avd_cc_sound);
            android.graphics.drawable.Drawable sound = glyph.getDrawable();
            if (sound instanceof android.graphics.drawable.Animatable) {
                ((android.graphics.drawable.Animatable) sound).start();
            }
            return;
        }

        String property = "rotation";
        float[] values;
        long duration = 760L;
        switch (motion) {
            case BLUETOOTH:
                values = new float[]{-8f, 8f, 0f};
                break;
            case MEMORY:
                property = "alpha";
                values = new float[]{0.58f, 1f, 0.58f};
                duration = 920L;
                break;
            case CHANNELS:
                property = "translationY";
                values = new float[]{0f, -3f, 0f};
                duration = 900L;
                break;
            case LAUNCHER:
                values = new float[]{-5f, 5f, 0f};
                duration = 880L;
                break;
            case UPDATE:
                property = "translationY";
                values = new float[]{0f, 3f, 0f};
                duration = 680L;
                break;
            case GEAR:
                values = new float[]{0f, 360f};
                duration = 1500L;
                break;
            case SLEEP:
                values = new float[]{-7f, 7f, 0f};
                duration = 1200L;
                break;
            case AIRPLAY:
            default:
                property = "translationY";
                values = new float[]{0f, -2f, 0f};
                duration = 820L;
                break;
        }
        android.animation.ObjectAnimator animator =
                android.animation.ObjectAnimator.ofFloat(glyph, property, values);
        animator.setDuration(AnimPolicy.duration(glyph.getContext(), duration));
        animator.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        animator.setRepeatMode(motion == ControlGlyphMotion.GEAR
                ? android.animation.ValueAnimator.RESTART : android.animation.ValueAnimator.REVERSE);
        if (motion == ControlGlyphMotion.GEAR) {
            animator.setInterpolator(new android.view.animation.LinearInterpolator());
        } else {
            animator.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        }
        glyph.setTag(animator);
        animator.start();
    }

    private void bindFocusTextColors(View card, boolean needScale) {
        bindFocusTextColors(card, needScale ? 1.06f : 1.0f, needScale ? 6f : 0f);
    }

    private void bindFocusTextColors(View card, final float focusScale, final float liftDp) {
        FocusScale.bind(card, card,
                new FocusScale.ScaleSource() {
                    @Override public float focusedScale() {
                        return Math.max(1.0f, focusScale);
                    }
                },
                0f, liftDp, 120L, 120L, null, null,
                true);
    }

    private void bindDockFocus(View item) {
        final View frame = item.findViewById(R.id.dockIconFrame);
        final TextView label = (TextView) item.findViewById(R.id.dockLabel);
        AppleIcons.applyOutline(frame);
        final float density = getResources().getDisplayMetrics().density;

        // Dark glass capsule for the app label so it stays readable on light wallpapers
        if (label != null) {
            android.graphics.drawable.GradientDrawable pillBg = new android.graphics.drawable.GradientDrawable();
            pillBg.setColor(0xC812161F);
            pillBg.setCornerRadius(density * 10f);
            pillBg.setStroke(Math.max(1, Math.round(density)), 0x38FFFFFF);
            label.setBackground(pillBg);
            label.setPadding(dpToPx(9), dpToPx(3), dpToPx(9), dpToPx(3));
            label.setScaleX(0.86f);
            label.setScaleY(0.86f);
        }

        final GlassEdgeDrawable edge = new GlassEdgeDrawable(density, 2, 100, 0);
        edge.setAlpha(0);
        frame.setForeground(edge);
        ImageView iconView = (ImageView) item.findViewById(R.id.dockIcon);
        final int accent = GlassUiHelper.extractAccentColor(
                iconView != null ? iconView.getDrawable() : null, 0xFF64B5F6);
        FocusScale.ScaleSource scaleSrc = new FocusScale.ScaleSource() {
            @Override public float focusedScale() {
                return GlassDesign.focusScale(DeviceProfile.get(MainActivity.this).tier() == DeviceProfile.Tier.LOW);
            }
        };
        FocusScale.bindPressFeedback(item, frame, scaleSrc);
        FocusScale.bind(item, frame, scaleSrc,
                -1f, 2f, 180L, 140L,
                new android.view.animation.OvershootInterpolator(0.7f),
                new android.view.animation.DecelerateInterpolator(),
                false,
                new FocusScale.ExtraListener() {
                    @Override public void onFocus(View v, boolean hasFocus) {
                        boolean animOn = AnimPolicy.enabled(MainActivity.this);
                        edge.setAlpha(hasFocus ? 255 : 0);
                        boolean rich = DeviceProfile.get(MainActivity.this).tier() == DeviceProfile.Tier.HIGH
                                && animatedWallpaper.getVisibility() != View.VISIBLE;
                        edge.setAmbientGlow(accent, hasFocus ? 0.65f : 0f, false);
                        if (hasFocus && animOn && rich) edge.triggerSweep();
                        if (hasFocus) frame.setTranslationX(0f);
                        if (hasFocus) scrollDockToFocused(v);
                        if (label != null) {
                            label.animate().cancel();
                            long d = AnimPolicy.duration(MainActivity.this, 180L);
                            label.animate().alpha(hasFocus ? 1f : 0f)
                                    .scaleX(hasFocus ? 1f : 0.86f)
                                    .scaleY(hasFocus ? 1f : 0.86f)
                                    .translationY(hasFocus ? 0f : -4f * density)
                                    .setDuration(d).start();
                        }
                        if (favoritesContainer != null) {
                            if (hasFocus) {
                                applyDockNeighborWave(favoritesContainer.indexOfChild(v));
                            } else {
                                rootView.post(new Runnable() {
                                    @Override public void run() {
                                        if (favoritesContainer != null && !favoritesContainer.hasFocus()) {
                                            applyDockNeighborWave(-1);
                                            staticWallpaperView.animate().cancel();
                                            staticWallpaperView.animate().translationX(0f)
                                                    .setDuration(AnimPolicy.duration(MainActivity.this, 180L)).start();
                                        }
                                    }
                                });
                            }
                        }
                        if (hasFocus && animOn && favoritesContainer != null
                                && DeviceProfile.get(MainActivity.this).tier() != DeviceProfile.Tier.LOW
                                && animatedWallpaper.getVisibility() != View.VISIBLE) {
                            int idx = favoritesContainer.indexOfChild(v);
                            int total = Math.max(1, favoritesContainer.getChildCount() - 1);
                            float norm = (idx / (float) total) - 0.5f;
                            float shiftPx = -norm * dpToPx(8);
                            View bgTarget = (animatedWallpaper != null
                                    && animatedWallpaper.getVisibility() == View.VISIBLE)
                                    ? animatedWallpaper : staticWallpaperView;
                            if (bgTarget != null) {
                                bgTarget.animate().cancel();
                                bgTarget.animate().translationX(shiftPx)
                                        .setDuration(AnimPolicy.duration(MainActivity.this, 320L))
                                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                                        .start();
                            }
                        }
                    }
                });
    }

    /** Magnetic wave: neighboring dock icons gently part and lift. */
    private void applyDockNeighborWave(int focusedIndex) {
        if (favoritesContainer == null) return;
        boolean animOn = AnimPolicy.enabled(this);
        boolean neighbors = DeviceProfile.get(this).tier() != DeviceProfile.Tier.LOW;
        float density = getResources().getDisplayMetrics().density;
        long dur = animOn && neighbors ? AnimPolicy.duration(this, 220L) : 0L;

        for (int i = 0; i < favoritesContainer.getChildCount(); i++) {
            if (i == focusedIndex) continue;
            View child = favoritesContainer.getChildAt(i);
            View frame = child.findViewById(R.id.dockIconFrame);
            if (frame == null) continue;

            int dist = i - focusedIndex;
            float targetScale = 1.0f;
            float shiftX = 0f;
            if (focusedIndex >= 0 && neighbors && animOn) {
                if (Math.abs(dist) == 1) {
                    targetScale = 1.025f;
                    shiftX = (dist < 0 ? -3f : 3f) * density;
                } else if (Math.abs(dist) == 2) {
                    targetScale = 1.01f;
                    shiftX = (dist < 0 ? -1.5f : 1.5f) * density;
                }
            }
            frame.animate().cancel();
            frame.animate()
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .translationX(shiftX).translationY(0f).translationZ(0f)
                    .setDuration(dur)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
        }
    }

    /** Spring bounce of the whole dock when hitting its left or right edge. */
    private void bounceDockEdge(boolean leftEdge) {
        if (favoritesContainer == null || !AnimPolicy.enabled(this)
                || DeviceProfile.get(this).tier() == DeviceProfile.Tier.LOW) return;
        float shift = (leftEdge ? 12f : -12f) * getResources().getDisplayMetrics().density;
        favoritesContainer.animate().cancel();
        favoritesContainer.animate()
                .translationX(shift)
                .setDuration(90L)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        favoritesContainer.animate()
                                .translationX(0f)
                                .setDuration(240L)
                                .setInterpolator(new android.view.animation.OvershootInterpolator(2.2f))
                                .start();
                    }
                })
                .start();
    }

    private void renderFavorites() {
        View previous = favoritesContainer.findFocus();
        String previousKey = previous != null && previous.getTag() instanceof AppInfo
                ? ((AppInfo) previous.getTag()).key : null;
        boolean hadDockFocus = previous != null;
        float density = getResources().getDisplayMetrics().density;
        int dock = dockSizeDp();
        float ratio = dock / 66f;
        int pad = dockPaddingPx();
        favoritesContainer.setBackground(glassSurface(26, prefs.getInt(KEY_GLASS_OPACITY, 78)));
        favoritesContainer.setForeground(null);
        favoritesContainer.setPadding(pad, pad, pad, pad);
        favoritesContainer.removeAllViews();
        Map<String, AppInfo> byKey = new HashMap<String, AppInfo>();
        for (AppInfo app : apps) byKey.put(app.key, app);
        for (String key : favorites) {
            AppInfo app = byKey.get(key);
            if (app == null) continue;
            View item = makeDockView(app);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dpToPx(dock), dpToPx(dock));
            lp.setMargins(0, 0, Math.round(dpToPx(18) * ratio), 0);
            item.setLayoutParams(lp);
            if (item.getId() == View.NO_ID) item.setId(View.generateViewId());
            favoritesContainer.addView(item);
        }
        View allAppsTile = makeAllAppsTile(dpToPx(dock), ratio);
        LinearLayout.LayoutParams allLp = new LinearLayout.LayoutParams(dpToPx(dock), dpToPx(dock));
        allLp.setMargins(0, 0, 0, 0);
        allAppsTile.setLayoutParams(allLp);
        favoritesContainer.addView(allAppsTile);

        int childCount = favoritesContainer.getChildCount();
        for (int i = 0; i < childCount; i++) {
            View child = favoritesContainer.getChildAt(i);
            if (i > 0) child.setNextFocusLeftId(favoritesContainer.getChildAt(i - 1).getId());
            if (i < childCount - 1) child.setNextFocusRightId(favoritesContainer.getChildAt(i + 1).getId());
        }
        if (childCount > 0) {
            int firstId = favoritesContainer.getChildAt(0).getId();
            if (wifiButton != null) wifiButton.setNextFocusDownId(firstId);
            View cpBtn = findViewById(R.id.settingsButton);
            if (cpBtn != null) {
                cpBtn.setNextFocusDownId(firstId);
                if (dynamicIsland != null) cpBtn.setNextFocusUpId(dynamicIsland.getId());
            }
            if (dynamicIsland != null) dynamicIsland.setNextFocusDownId(firstId);
        }

        requestHomeLayout();
        if (hadDockFocus) {
            View restore = allAppsTile;
            for (int i = 0; i < favoritesContainer.getChildCount(); i++) {
                View child = favoritesContainer.getChildAt(i);
                if (child.getTag() instanceof AppInfo && ((AppInfo) child.getTag()).key.equals(previousKey)) {
                    restore = child;
                    break;
                }
            }
            restore.requestFocus();
        }
        favoritesScroll.post(new Runnable() {
            @Override public void run() { centerDockScroll(); }
        });
    }

    private void centerDockScroll() {
        if (favoritesScroll == null || favoritesContainer == null) return;
        int scrollW = favoritesScroll.getWidth();
        int contentW = favoritesContainer.getMeasuredWidth();
        if (scrollW <= 0 || contentW <= 0) return;
        int side = Math.max(0, (scrollW - contentW) / 2);
        int top = favoritesScroll.getPaddingTop();
        if (favoritesScroll.getPaddingLeft() != side || favoritesScroll.getPaddingRight() != side
                || favoritesScroll.getPaddingBottom() != 0) {
            favoritesScroll.setPadding(side, top, side, 0);
        }
    }

    private View makeAllAppsTile(final int dockPx, final float ratio) {
        View view = LayoutInflater.from(this).inflate(R.layout.dock_item, null);
        view.setId(View.generateViewId());
        FrameLayout frame = view.findViewById(R.id.dockIconFrame);
        frame.setLayoutParams(new FrameLayout.LayoutParams(dockPx, dockPx));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(0xB81C2430);
        bg.setCornerRadius(AppleIcons.cornerRadius(dockPx));
        Drawable glyph = getResources().getDrawable(R.drawable.ic_tab_apps);
        int inset = Math.round(dockPx * 0.24f);
        LayerDrawable icon = new LayerDrawable(new Drawable[]{
                bg, new android.graphics.drawable.InsetDrawable(glyph, inset, inset, inset, inset)
        });
        ((ImageView) view.findViewById(R.id.dockIcon)).setImageDrawable(icon);
        if (prefs.getBoolean(KEY_DOCK_LABELS, false)) {
            TextView labelView = new TextView(this);
            labelView.setId(R.id.dockLabel);
            labelView.setText(R.string.all_apps);
            labelView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
            labelView.setTextColor(0xF2FFFFFF);
            labelView.setSingleLine(false);
            labelView.setMaxWidth(dpToPx(180));
            labelView.setMaxLines(2);
            labelView.setGravity(Gravity.CENTER);
            labelView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labelView.setIncludeFontPadding(false);
            labelView.setShadowLayer(4f, 1f, 1f, 0x99000000);
            labelView.setAlpha(0f);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            lp.topMargin = -Math.round(dpToPx(46) * ratio);
            ((FrameLayout) view).addView(labelView, lp);
        }
        view.setDefaultFocusHighlightEnabled(false);
        view.setNextFocusUpId(R.id.settingsButton);
        view.setContentDescription(getString(R.string.all_apps));
        bindDockFocus(view);
        view.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showAppsGrid();
            }
        });
        return view;
    }

    private void scrollDockToFocused(View v) {
        if (favoritesScroll == null || v == null) return;
        int[] childLoc = new int[2];
        int[] scrollLoc = new int[2];
        v.getLocationInWindow(childLoc);
        favoritesScroll.getLocationInWindow(scrollLoc);
        int targetX = favoritesScroll.getScrollX() + childLoc[0] - scrollLoc[0] + v.getWidth() / 2 - favoritesScroll.getWidth() / 2;
        android.widget.HorizontalScrollView dock = (android.widget.HorizontalScrollView) favoritesScroll;
        if (AnimPolicy.enabled(this)) dock.smoothScrollTo(Math.max(0, targetX), 0);
        else dock.scrollTo(Math.max(0, targetX), 0);
    }

    private View makeDockView(final AppInfo app) {
        View view = LayoutInflater.from(this).inflate(R.layout.dock_item, null);
        int dock = dockSizeDp();
        int dockPx = dpToPx(dock);
        float ratio = dock / 66f;
        View frame = view.findViewById(R.id.dockIconFrame);
        frame.setLayoutParams(new FrameLayout.LayoutParams(dockPx, dockPx));
        frame.setForeground(new GlassEdgeDrawable(getResources().getDisplayMetrics().density, 1, 80, 0));
        String pkg = app.key.contains("/") ? app.key.substring(0, app.key.indexOf('/')) : app.key;
        Drawable icon = AppleIcons.dockIcon(this, pkg, app.icon, dockPx);
        ((ImageView) view.findViewById(R.id.dockIcon)).setImageDrawable(icon);
        String label = app.label;
        if (label != null && label.endsWith(" +")) label = label.substring(0, label.length() - 2).trim();
        if (prefs.getBoolean(KEY_DOCK_LABELS, false)) {
            TextView labelView = new TextView(this);
            labelView.setId(R.id.dockLabel);
            labelView.setText(label);
            labelView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
            labelView.setTextColor(0xF2FFFFFF);
            labelView.setSingleLine(false);
            labelView.setMaxLines(2);
            labelView.setMaxWidth(dpToPx(180));
            labelView.setGravity(Gravity.CENTER);
            labelView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labelView.setIncludeFontPadding(false);
            labelView.setShadowLayer(4f, 1f, 1f, 0x99000000);
            labelView.setAlpha(0f);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            lp.topMargin = -Math.round(dpToPx(46) * ratio);
            ((FrameLayout) view).addView(labelView, lp);
        }
        view.setDefaultFocusHighlightEnabled(false);
        view.setNextFocusUpId(R.id.settingsButton);
        view.setContentDescription(getString(R.string.lgt_245, label));
        bindDockFocus(view);
        view.setTag(app);
        view.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { launch((AppInfo) v.getTag()); }
        });
        view.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { toggleFavorite((AppInfo) v.getTag()); return true; }
        });
        return view;
    }

    private void migrateWallpaperSelection() {
        String key = "wallpaper_collection_38";
        if (prefs.getBoolean(key, false)) return;
        SharedPreferences.Editor edit = prefs.edit();
        int old = prefs.getInt(KEY_WALLPAPER, -1);
        if (old >= ORIGINAL_WALLPAPER_COUNT && old < ORIGINAL_WALLPAPER_COUNT + ANIM_COUNT) {
            edit.putInt(KEY_WALLPAPER, old + WALLPAPER_COUNT - ORIGINAL_WALLPAPER_COUNT);
        }
        String raw = prefs.getString(KEY_SLIDESHOW_SET, "");
        if (!raw.isEmpty()) {
            StringBuilder updated = new StringBuilder();
            for (String part : raw.split(",")) {
                try {
                    int index = Integer.parseInt(part.trim());
                    if (index >= ORIGINAL_WALLPAPER_COUNT && index < ORIGINAL_WALLPAPER_COUNT + ANIM_COUNT) {
                        index += WALLPAPER_COUNT - ORIGINAL_WALLPAPER_COUNT;
                    }
                    if (index < 0 || index >= TOTAL_WALLPAPERS) continue;
                    if (updated.length() > 0) updated.append(",");
                    updated.append(index);
                } catch (NumberFormatException ignored) {}
            }
            edit.putString(KEY_SLIDESHOW_SET, updated.toString());
        }
        edit.putBoolean(key, true).apply();
    }

    private List<Integer> slideshowSelection() {
        List<Integer> result = new ArrayList<Integer>();
        String raw = prefs.getString(KEY_SLIDESHOW_SET, "");
        if (raw.length() == 0) {
            for (int i = 0; i < WALLPAPER_COUNT; i++) result.add(i);
            return result;
        }
        for (String part : raw.split(",")) {
            try {
                int idx = Integer.parseInt(part.trim());
                if (idx >= 0 && idx < TOTAL_WALLPAPERS && !result.contains(idx)) result.add(idx);
            } catch (Exception ignored) {}
        }
        return result;
    }

    private String slideshowCountLabel() {
        int n = slideshowSelection().size();
        return n + getString(R.string.lgt_042);
    }

    private void scheduleSlideshow() {
        handler.removeCallbacks(slideshowTick);
        if (ambientView != null && ambientView.getVisibility() == View.VISIBLE) return;
        if (!prefs.getBoolean(KEY_SLIDESHOW, false)) return;
        int intervalIndex = prefs.getInt(KEY_SLIDESHOW_INTERVAL, 1);
        if (intervalIndex < 0 || intervalIndex >= SLIDESHOW_MS.length) intervalIndex = 1;
        handler.postDelayed(slideshowTick, SLIDESHOW_MS[intervalIndex]);
    }

    private void showWallpaperCollection(final AlertDialog settingsDialog) {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int widthDp = Math.round(dm.widthPixels / dm.density);
        int heightDp = Math.round(dm.heightPixels / dm.density);
        int thumbW = Math.max(100, Math.min(290, Math.min((widthDp - 112) / 2,
                Math.round(((heightDp - 156) / 2f - 50) * 16f / 9f))));
        int thumbWidth = dpToPx(thumbW);
        int thumbHeight = Math.round(thumbWidth * 9f / 16f);
        int pad = dpToPx(8);
        int gap = dpToPx(14);
        int cardWidth = thumbWidth + pad * 2;

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dpToPx(18), dpToPx(12), dpToPx(18), dpToPx(18));
        content.setBackgroundColor(0xFF131A27);

        AlertDialog gallery = new AlertDialog.Builder(this)
                .setTitle(R.string.wallpaper_collection).setView(content).create();
        CharSequence[] names = getResources().getStringArray(R.array.wallpaper_names);
        View[] tiles = new View[WALLPAPER_COUNT - ORIGINAL_WALLPAPER_COUNT];
        int current = "wallpaper".equals(prefs.getString(KEY_BG_TYPE, "wallpaper"))
                ? prefs.getInt(KEY_WALLPAPER, -1) : -1;
        int selectedPosition = current >= ORIGINAL_WALLPAPER_COUNT && current < WALLPAPER_COUNT
                ? current - ORIGINAL_WALLPAPER_COUNT : 0;
        for (int i = 0; i < tiles.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rowLp.topMargin = gap;
            content.addView(row, rowLp);
            for (int j = i; j < Math.min(i + 2, tiles.length); j++) {
                final int index = ORIGINAL_WALLPAPER_COUNT + j;
                LinearLayout tile = new LinearLayout(this);
                tile.setId(View.generateViewId());
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setPadding(pad, pad, pad, pad);
                tile.setFocusable(true);
                tile.setClickable(true);
                tile.setDefaultFocusHighlightEnabled(false);
                tile.setContentDescription(names[index]);
                android.graphics.drawable.StateListDrawable background = new android.graphics.drawable.StateListDrawable();
                GradientDrawable focused = new GradientDrawable();
                focused.setColor(0xFF303D52);
                focused.setCornerRadius(dpToPx(14));
                focused.setStroke(dpToPx(2), 0xFFE4F3FF);
                GradientDrawable normal = new GradientDrawable();
                normal.setColor(0xFF202A3A);
                normal.setCornerRadius(dpToPx(14));
                normal.setStroke(dpToPx(1), current == index ? 0xFF74ABD9 : 0xFF42516A);
                background.addState(new int[]{android.R.attr.state_focused}, focused);
                background.addState(new int[]{}, normal);
                tile.setBackground(background);
                LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(cardWidth,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                if (j % 2 == 0) tileLp.rightMargin = gap;
                row.addView(tile, tileLp);

                ImageView image = new ImageView(this);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                GradientDrawable shape = new GradientDrawable();
                shape.setColor(0xFF101722);
                shape.setCornerRadius(dpToPx(10));
                image.setBackground(shape);
                image.setClipToOutline(true);
                image.setImageDrawable(WallpaperLoader.decodeThumb(this, WALLPAPERS[index]));
                tile.addView(image, new LinearLayout.LayoutParams(thumbWidth, thumbHeight));

                TextView label = new TextView(this);
                label.setText(names[index]);
                label.setTextColor(Color.WHITE);
                label.setTextSize(15);
                label.setSingleLine(true);
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                label.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(30));
                labelLp.topMargin = dpToPx(4);
                tile.addView(label, labelLp);
                tile.setOnClickListener(v -> {
                    prefs.edit().putString(KEY_BG_TYPE, "wallpaper").putInt(KEY_WALLPAPER, index).apply();
                    applyBackground();
                    scheduleSlideshow();
                    gallery.dismiss();
                    settingsDialog.dismiss();
                });
                tiles[j] = tile;
            }
        }
        for (int i = 0; i < tiles.length; i++) {
            if (i % 2 == 0 && i + 1 < tiles.length) tiles[i].setNextFocusRightId(tiles[i + 1].getId());
            if (i % 2 == 1) tiles[i].setNextFocusLeftId(tiles[i - 1].getId());
            if (i >= 2) tiles[i].setNextFocusUpId(tiles[i - 2].getId());
            if (i + 2 < tiles.length) tiles[i].setNextFocusDownId(tiles[i + 2].getId());
        }
        gallery.setOnShowListener(d -> {
            if (gallery.getWindow() != null) {
                gallery.getWindow().setLayout(cardWidth * 2 + gap + dpToPx(64),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            tiles[selectedPosition].requestFocus();
        });
        gallery.show();
    }

    private void showWallpaperPreview() {
        View view = LayoutInflater.from(this).inflate(R.layout.wallpaper_preview, null);
        final FrameLayout frame = (FrameLayout) view.findViewById(R.id.previewFrame);
        final TextView name = (TextView) view.findViewById(R.id.previewName);
        Button prev = (Button) view.findViewById(R.id.previewPrev);
        Button next = (Button) view.findViewById(R.id.previewNext);
        Button choose = (Button) view.findViewById(R.id.previewChoose);
        final int[] index = {Math.max(0, Math.min(TOTAL_WALLPAPERS - 1, prefs.getInt(KEY_WALLPAPER, 0)))};
        final CharSequence[] names = getResources().getStringArray(R.array.wallpaper_names);

        final android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        prev.setAllCaps(false);
        next.setAllCaps(false);
        choose.setAllCaps(false);
        for (Button b : new Button[]{prev, next, choose}) {
            b.setTextColor(0xFFF5FAFF);
            b.setBackgroundResource(R.drawable.settings_nav_active);
        }
        
        prev.setFocusable(false);
        next.setFocusable(false);
        choose.setTextColor(0xFFFFFFFF);

        
        final View mini = LayoutInflater.from(this).inflate(R.layout.activity_main, frame, false);
        mini.setLayoutParams(new FrameLayout.LayoutParams(dm.widthPixels, dm.heightPixels));
        mini.setPivotX(0f);
        mini.setPivotY(0f);
        if (mini instanceof ViewGroup) {
            ((ViewGroup) mini).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
        frame.addView(mini);
        populateHomePreview(mini);
        frame.post(new Runnable() {
            @Override public void run() {
                int fw = frame.getWidth();
                int fh = frame.getHeight();
                if (fw <= 0 || fh <= 0) return;
                float s = Math.min(fw / (float) dm.widthPixels, fh / (float) dm.heightPixels);
                mini.setScaleX(s);
                mini.setScaleY(s);
                mini.setTranslationX((fw - dm.widthPixels * s) / 2f);
                mini.setTranslationY((fh - dm.heightPixels * s) / 2f);
            }
        });

        final AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();
        lastModalDialog = dialog;
        if (wallpaperPreviewLoader != null) wallpaperPreviewLoader.close();
        final WallpaperLoader previewLoader = new WallpaperLoader(this, true);
        wallpaperPreviewLoader = previewLoader;
        final View previewWallpaper = mini.findViewById(R.id.staticWallpaperView);
        dialog.setOnDismissListener(d -> {
            previewLoader.close();
            if (wallpaperPreviewLoader == previewLoader) wallpaperPreviewLoader = null;
        });

        final Runnable[] render = new Runnable[1];
        render[0] = new Runnable() {
            @Override public void run() {
                int id;
                if (index[0] >= WALLPAPER_COUNT) {
                    int ai = index[0] - WALLPAPER_COUNT;
                    if (ai < 0 || ai >= ANIM_COUNT) ai = 0;
                    id = ANIM_PREVIEW[ai];
                } else {
                    id = WALLPAPERS[index[0]];
                }
                previewLoader.load(id, (drawable, resId) -> {
                    if (drawable != null && previewWallpaper != null) previewWallpaper.setBackground(drawable);
                });
                if (index[0] >= 0 && index[0] < names.length) name.setText(names[index[0]]);
            }
        };
        final Runnable stepPrev = new Runnable() {
            @Override public void run() {
                index[0] = (index[0] - 1 + TOTAL_WALLPAPERS) % TOTAL_WALLPAPERS;
                render[0].run();
            }
        };
        final Runnable stepNext = new Runnable() {
            @Override public void run() {
                index[0] = (index[0] + 1) % TOTAL_WALLPAPERS;
                render[0].run();
            }
        };
        prev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stepPrev.run(); }
        });
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stepNext.run(); }
        });
        choose.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.edit().putString(KEY_BG_TYPE, "wallpaper").putInt(KEY_WALLPAPER, index[0]).apply();
                applyBackground();
                dialog.dismiss();
            }
        });
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override public boolean onKey(DialogInterface d, int keyCode, android.view.KeyEvent event) {
                if (event.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                    stepPrev.run();
                    return true;
                }
                if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
                    stepNext.run();
                    return true;
                }
                return false;
            }
        });
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface d) {
                choose.requestFocus();
                choose.requestFocusFromTouch();
                choose.post(new Runnable() {
                    @Override public void run() {
                        choose.requestFocus();
                        choose.requestFocusFromTouch();
                    }
                });
            }
        });

        render[0].run();
        dialog.show();
    }

    
    private void populateHomePreview(View mini) {
        Date now = new Date();
        boolean clock24 = prefs.getBoolean(KEY_CLOCK_24, true);
        setTextIfFound(mini, R.id.clock, clock24
                ? timeFormat.format(now)
                : new SimpleDateFormat(getString(R.string.lgt_043), L.locale()).format(now));
        String dateText = dateFormat.format(now);
        if (dateText.length() > 0) {
            dateText = L.capitalize(dateText);
        }
        setTextIfFound(mini, R.id.date, dateText);
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String greeting = hour < 5 ? getString(R.string.greeting_night)
                : hour < 12 ? getString(R.string.greeting_morning)
                : hour < 18 ? getString(R.string.greeting_day)
                : getString(R.string.greeting_evening);
        setTextIfFound(mini, R.id.greeting, greeting);
        if (wifiText != null) setTextIfFound(mini, R.id.wifiText, wifiText.getText().toString());

        populateWeatherPreview(mini);
        String style = prefs.getString(KEY_WEATHER_STYLE, "card");
        View wLine = mini.findViewById(R.id.weatherLine);
        View wCard = mini.findViewById(R.id.weatherCard);
        View wStrip = mini.findViewById(R.id.weatherStrip);
        if (wLine != null) wLine.setVisibility("line".equals(style) ? View.VISIBLE : View.GONE);
        if (wCard != null) wCard.setVisibility("card".equals(style) ? View.VISIBLE : View.GONE);
        if (wStrip != null) wStrip.setVisibility("strip".equals(style) ? View.VISIBLE : View.GONE);
        View wPanel = mini.findViewById(R.id.weatherPanel);
        if (wPanel != null) {
            wPanel.setVisibility(prefs.getBoolean(KEY_SHOW_WEATHER, true) ? View.VISIBLE : View.GONE);
            int pct = Math.max(75, Math.min(90, prefs.getInt(KEY_WEATHER_SIZE, 100)));
            float f = pct / 100f;
            wPanel.setPivotX(0f);
            wPanel.setPivotY(0f);
            wPanel.setScaleX(f);
            wPanel.setScaleY(f);
            ViewGroup.LayoutParams wlp = wPanel.getLayoutParams();
            if (wlp instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams wflp = (FrameLayout.LayoutParams) wlp;
                wflp.width = Math.round(dpToPx("line".equals(style) ? 340 : 280) * f);
                int off = Math.max(34, Math.min(154, prefs.getInt(KEY_WEATHER_OFFSET, 34)));
                int previewWidth = mini.getWidth() > 0 ? mini.getWidth() : dpToPx(420);
                int previewPanelWidth = Math.round(dpToPx("line".equals(style) ? 340 : 280) * f);
                int previewMaxLeft = Math.max(0, previewWidth - previewPanelWidth);
                int previewLeft = dpToPx(34) + dpToPx((off - 34) / 4);
                wflp.leftMargin = Math.max(0, Math.min(previewMaxLeft, previewLeft));
                wflp.setMarginStart(wflp.leftMargin);
                wPanel.setLayoutParams(wflp);
            }
        }
        View g = mini.findViewById(R.id.greeting);
        if (g != null) g.setVisibility(prefs.getBoolean(KEY_SHOW_GREETING, true) ? View.VISIBLE : View.GONE);
        View c = mini.findViewById(R.id.clock);
        if (c != null) c.setVisibility(prefs.getBoolean(KEY_SHOW_CLOCK, true) ? View.VISIBLE : View.GONE);
        View d = mini.findViewById(R.id.date);
        if (d != null) d.setVisibility(prefs.getBoolean(KEY_SHOW_DATE, true) ? View.VISIBLE : View.GONE);
        View w = mini.findViewById(R.id.wifiButton);
        if (w != null) w.setVisibility(prefs.getBoolean(KEY_SHOW_WIFI, true) ? View.VISIBLE : View.GONE);
        View cp = mini.findViewById(R.id.settingsButton);
        if (cp != null) cp.setVisibility(prefs.getBoolean(KEY_SHOW_CONTROL_PANEL, true) ? View.VISIBLE : View.GONE);

        LinearLayout dock = (LinearLayout) mini.findViewById(R.id.favoritesContainer);
        if (dock != null) {
            float dens = getResources().getDisplayMetrics().density;
            dock.setForeground(new GlassEdgeDrawable(dens, 1, 80, Math.round(dens * 28.85f)));
            dock.removeAllViews();
            Map<String, AppInfo> byKey = new HashMap<String, AppInfo>();
            for (AppInfo app : apps) byKey.put(app.key, app);
            int n = 0;
            for (String key : favorites) {
                AppInfo app = byKey.get(key);
                if (app == null) continue;
                View item = makeDockView(app);
                int dockPx = dockSizeDp();
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dpToPx(dockPx), dpToPx(dockPx));
                ilp.setMargins(0, 0, dpToPx(18), 0);
                item.setLayoutParams(ilp);
                dock.addView(item);
                if (++n >= 8) break;
            }
        }
    }

    private String[] settingsSections() {
        return new String[]{
                getString(R.string.lgt_044),
                getString(R.string.lgt_045),
                getString(R.string.lgt_046),
                getString(R.string.lgt_047)
        };
    }
    private String[] settingsSubtitles() {
        return new String[]{
            getString(R.string.lgt_048),
            getString(R.string.lgt_049),
            getString(R.string.lgt_050),
            getString(R.string.lgt_051)
        };
    }
    private static final int[] SETTINGS_ICONS = {
            R.drawable.ic_tab_apps, R.drawable.ic_tab_home,
            R.drawable.ic_tab_image, R.drawable.ic_tab_info
    };

    private void showWideLauncherSettingsPanel() {
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.HORIZONTAL);
        shell.setBackgroundResource(R.drawable.home_settings_panel);
        shell.setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14));

        ScrollView navScroll = new ScrollView(this);
        navScroll.setFillViewport(true);
        navScroll.setVerticalScrollBarEnabled(false);
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.VERTICAL);
        nav.setPadding(0, dpToPx(6), dpToPx(12), dpToPx(6));
        navScroll.addView(nav);
        shell.addView(navScroll, new LinearLayout.LayoutParams(dpToPx(204), -1));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dpToPx(16), dpToPx(6), 0, 0);
        shell.addView(right, new LinearLayout.LayoutParams(0, -1, 1f));
        TextView title = new TextView(this);
        title.setTextSize(24);
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(null, Typeface.BOLD);
        right.addView(title);
        TextView subtitle = new TextView(this);
        subtitle.setTextColor(0xFFB3C7D9);
        subtitle.setTextSize(13);
        subtitle.setPadding(0, dpToPx(4), 0, dpToPx(10));
        right.addView(subtitle);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        right.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        final AlertDialog dialog = new AlertDialog.Builder(this).setView(shell).create();
        settingsDialogOpen = true;
        settingsPanelDialog = dialog;
        lastModalDialog = dialog;
        settingsTitleRef = title;
        settingsSubtitleRef = subtitle;
        settingsContentRef = body;
        String[] labels = settingsSections();
        final View[] rows = new View[labels.length];
        final int[] selected = {Math.max(0, Math.min(labels.length - 1, settingsSectionRef))};
        final Runnable update = () -> {
            for (int i = 0; i < rows.length; i++) rows[i].setSelected(i == selected[0]);
            renderSettingsSection(selected[0], title, subtitle, body, dialog);
            scroll.scrollTo(0, 0);
        };
        TextView heading = new TextView(this);
        heading.setText(R.string.lgt_052);
        heading.setTextSize(19);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setTextColor(0xFFFFFFFF);
        heading.setPadding(dpToPx(8), 0, 0, dpToPx(18));
        nav.addView(heading);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView item = new TextView(this);
            item.setText(labels[i]);
            item.setTextSize(15);
            item.setTextColor(0xFFFFFFFF);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dpToPx(12), 0, dpToPx(8), 0);
            item.setCompoundDrawablesWithIntrinsicBounds(SETTINGS_ICONS[i], 0, 0, 0);
            item.setCompoundDrawablePadding(dpToPx(9));
            item.setBackgroundResource(R.drawable.settings_section_nav);
            item.setFocusable(true);
            item.setClickable(true);
            item.setDefaultFocusHighlightEnabled(false);
            item.setId(View.generateViewId());
            rows[i] = item;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dpToPx(54));
            lp.bottomMargin = dpToPx(6);
            nav.addView(item, lp);
            item.setOnClickListener(v -> { selected[0] = index; update.run(); });
            item.setOnKeyListener((v, key, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && key == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    if (selected[0] != index) { selected[0] = index; update.run(); }
                    java.util.ArrayList<View> focusables = body.getFocusables(View.FOCUS_FORWARD);
                    if (!focusables.isEmpty()) focusables.get(0).requestFocus();
                    return true;
                }
                return false;
            });
        }
        update.run();
        dialog.setOnDismissListener(d -> {
            settingsDialogOpen = false;
            settingsPanelDialog = null;
            if (previewFx != null) { previewFx.stop(); previewFx = null; }
            resumeEffectsAfterDialog();
            scheduleAmbient();
        });
        dialog.setOnKeyListener((d, code, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_HOME) { d.dismiss(); return true; }
            if (code == KeyEvent.KEYCODE_BACK && body.hasFocus()) {
                rows[selected[0]].requestFocus();
                return true;
            }
            return false;
        });
        dialog.show();
        pauseEffectsForDialog();
        WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
        lp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        lp.x = dpToPx(20);
        dialog.getWindow().setAttributes(lp);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        dialog.getWindow().setLayout(Math.min(dpToPx(740), getResources().getDisplayMetrics().widthPixels - dpToPx(40)),
                getResources().getDisplayMetrics().heightPixels - dpToPx(40));
        rows[selected[0]].requestFocus();
    }

    private void showLauncherSettingsPanel() {
        if (getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density >= 840f) {
            showWideLauncherSettingsPanel();
            return;
        }
        final View view = LayoutInflater.from(this).inflate(R.layout.dialog_launcher_settings, null);
        final LinearLayout content = (LinearLayout) view.findViewById(R.id.settingsContent);
        final View panel = view.findViewById(R.id.settingsPanel);
        final ScrollView scroll = (ScrollView) view.findViewById(R.id.settingsScroll);
        final android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        final Runnable[] resize = new Runnable[1];
        final AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();
        settingsDialogOpen = true;
        settingsPanelDialog = dialog;
        lastModalDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                settingsDialogOpen = false;
                settingsPanelDialog = null;
                if (previewFx != null) { previewFx.stop(); previewFx = null; }
                resumeEffectsAfterDialog();
                scheduleAmbient();
            }
        });
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override public boolean onKey(DialogInterface d, int code, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_HOME) {
                    d.dismiss();
                    return true;
                }
                return false;
            }
        });

        TextView title = new TextView(this);
        title.setText(getString(R.string.lgt_052));
        title.setTextSize(24);
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setIncludeFontPadding(false);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleLp.bottomMargin = dpToPx(12);
        content.addView(title, titleLp);

        settingsTitleRef = new TextView(this);
        settingsSubtitleRef = new TextView(this);
        settingsTitleRef.setVisibility(View.GONE);
        settingsSubtitleRef.setVisibility(View.GONE);

        final String[] labels = settingsSections();
        final View[] headers = new View[labels.length];
        final TextView[] chevrons = new TextView[labels.length];
        final LinearLayout[] bodies = new LinearLayout[labels.length];
        final int[] open = {-1};
        final Runnable[] showOpen = new Runnable[1];

        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dpToPx(14), dpToPx(11), dpToPx(14), dpToPx(11));
            header.setFocusable(true);
            header.setClickable(true);
            header.setDefaultFocusHighlightEnabled(false);
            header.setBackgroundResource(R.drawable.home_settings_row);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            hlp.topMargin = dpToPx(i == 0 ? 6 : 2);
            hlp.bottomMargin = dpToPx(4);
            header.setLayoutParams(hlp);
            TextView headText = new TextView(this);
            headText.setText(labels[i].toUpperCase(L.locale()));
            headText.setTextSize(12);
            headText.setTextColor(0xCCFFFFFF);
            headText.setLetterSpacing(0.18f);
            headText.setIncludeFontPadding(false);
            header.addView(headText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView chev = new TextView(this);
            chev.setText("\u203A");
            chev.setTextSize(18);
            chev.setTextColor(0xB3FFFFFF);
            chev.setGravity(Gravity.CENTER);
            header.addView(chev, new LinearLayout.LayoutParams(dpToPx(24), LinearLayout.LayoutParams.WRAP_CONTENT));
            headers[i] = header;
            chevrons[i] = chev;
            content.addView(header);

            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dpToPx(8), dpToPx(2), 0, dpToPx(8));
            bodies[i] = body;
            content.addView(body, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            header.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    open[0] = open[0] == idx ? -1 : idx;
                    showOpen[0].run();
                }
            });
        }

        resize[0] = new Runnable() {
            @Override public void run() {
                int side = dpToPx(20);
                int fixedW = Math.min(dm.widthPixels - side * 2, dpToPx(440));
                int fixedH = Math.min(dm.heightPixels - side * 2, dpToPx(460));
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        fixedW, fixedH, Gravity.END);
                lp.setMargins(side, side, side, side);
                panel.setLayoutParams(lp);
            }
        };

        showOpen[0] = new Runnable() {
            @Override public void run() {
                for (int i = 0; i < bodies.length; i++) {
                    boolean isOpen = i == open[0];
                    bodies[i].setVisibility(isOpen ? View.VISIBLE : View.GONE);
                    chevrons[i].setRotation(isOpen ? 90f : 0f);
                }
                if (open[0] >= 0) {
                    settingsContentRef = bodies[open[0]];
                    renderSettingsSection(open[0], settingsTitleRef, settingsSubtitleRef,
                            bodies[open[0]], dialog);
                    final int opened = open[0];
                    scroll.post(new Runnable() {
                        @Override public void run() {
                            View col = scroll.getChildAt(0);
                            if (col == null) return;
                            int range = Math.max(0, col.getMeasuredHeight() - scroll.getHeight());
                            int target = headers[opened].getTop() - dpToPx(48);
                            scroll.scrollTo(0, Math.max(0, Math.min(range, target)));
                        }
                    });
                }
                resize[0].run();
            }
        };
        showOpen[0].run();

        dialog.show();
        pauseEffectsForDialog();
        if (dialog.getWindow() != null) {
            android.view.Window w = dialog.getWindow();
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = dm.widthPixels;
            lp.height = dm.heightPixels;
            lp.gravity = Gravity.TOP | Gravity.START;
            w.setAttributes(lp);
            w.setLayout(dm.widthPixels, dm.heightPixels);
        }
        panel.post(new Runnable() {
            @Override public void run() { resize[0].run(); }
        });
        headers[0].requestFocus();
        headers[0].post(new Runnable() {
            @Override public void run() { headers[0].requestFocus(); }
        });
    }

    
    private void refreshSettingsSection() {
        if (settingsPanelDialog != null && settingsPanelDialog.isShowing()
                && settingsTitleRef != null && settingsSubtitleRef != null && settingsContentRef != null) {
            renderSettingsSection(settingsSectionRef, settingsTitleRef, settingsSubtitleRef,
                    settingsContentRef, settingsPanelDialog);
        }
    }

    private void updateSettingsNav(View[] navViews, int active) {
        for (int i = 0; i < navViews.length; i++) {
            View v = navViews[i];
            boolean on = i == active;
            v.setBackgroundResource(on ? R.drawable.settings_nav_active : R.drawable.settings_row_bg);
            Object[] tags = (Object[]) v.getTag();
            if (tags != null) {
                ((ImageView) tags[0]).setColorFilter(on ? 0xFFFFFFFF : 0xFFAFC1D2);
                ((TextView) tags[1]).setTextColor(on ? 0xFFF5FAFF : 0xFFAFC1D2);
            }
        }
    }

    private String hiddenCountLabel() {
        int n = hidden.size();
        int m = n % 10, d = n % 100;
        String word = (d >= 11 && d <= 14) ? getString(R.string.lgt_053) : (m == 1 ? getString(R.string.lgt_054) : (m >= 2 && m <= 4 ? getString(R.string.lgt_055) : getString(R.string.lgt_053)));
        return n + " " + word;
    }

    private void settingsStepper(LinearLayout card, final String name, final String suffix,
                                 final String prefKey, final int def, final int min, final int max, final int step,
                                 final Runnable onChange) {
        final LinearLayout row = settingsRowBase(card, name, null, 0, false);
        final TextView val = new TextView(this);
        val.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        val.setTextColor(0xFFFFFFFF);
        val.setIncludeFontPadding(false);
        val.setMaxWidth(dpToPx(170));
        val.setSingleLine(true);
        val.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(val, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        if (KEY_GLASS_OPACITY.equals(prefKey)) {
            View preview = new View(this);
            preview.setContentDescription(getString(R.string.glass_opacity));
            LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(dpToPx(64), dpToPx(34));
            previewLp.setMargins(dpToPx(12), 0, dpToPx(4), 0);
            row.addView(preview, previewLp);
            glassPreviewView = preview;
            preview.setBackground(glassSurface(10, prefs.getInt(KEY_GLASS_OPACITY, def)));
        }
        int storedValue = prefs.getInt(prefKey, def);
        int boundedValue = Math.max(min, Math.min(max, storedValue));
        if (boundedValue != storedValue) prefs.edit().putInt(prefKey, boundedValue).apply();
        if (KEY_GLASS_OPACITY.equals(prefKey)) val.setMaxWidth(dpToPx(90));
        final Runnable show = new Runnable() {
            @Override public void run() {
                val.setText("\u2039  " + prefs.getInt(prefKey, def) + suffix + "  \u203A");
                if (KEY_GLASS_OPACITY.equals(prefKey) && glassPreviewView != null) {
                    glassPreviewView.setBackground(glassSurface(10, prefs.getInt(KEY_GLASS_OPACITY, def)));
                }
            }
        };
        show.run();
        row.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent e) {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                int d = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1
                        : keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
                if (d == 0) return false;
                int cur = prefs.getInt(prefKey, def);
                int next = Math.max(min, Math.min(max, cur + d * step));
                if (next != cur) {
                    prefs.edit().putInt(prefKey, next).apply();
                    show.run();
                    applyHomeVisibility();
                    if (onChange != null) onChange.run();
                }
                return true;
            }
        });
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int cur = prefs.getInt(prefKey, def);
                int next = cur + step;
                if (next > max) next = min;
                prefs.edit().putInt(prefKey, next).apply();
                show.run();
                applyHomeVisibility();
                if (onChange != null) onChange.run();
            }
        });
    }

    private Runnable settingsWallpaperStepper(LinearLayout card, final String name,
                                              final int base, final int count, final Runnable refresh) {
        final LinearLayout row = settingsRowBase(card, name, null, 0, false);
        final TextView val = new TextView(this);
        val.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        val.setTextColor(0xFFFFFFFF);
        val.setIncludeFontPadding(false);
        val.setMaxWidth(dpToPx(170));
        val.setSingleLine(true);
        val.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(val, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        final Runnable show = new Runnable() {
            @Override public void run() {
                int cur = prefs.getInt(KEY_WALLPAPER, 0);
                boolean active = cur >= base && cur < base + count;
                int sub = active ? cur - base : 0;
                val.setText(active ? "\u2039  " + (sub + 1) + " / " + count + "  \u203A" : "\u2039  - / " + count + "  \u203A");
            }
        };
        show.run();
        final Runnable apply = new Runnable() {
            @Override public void run() {
                prefs.edit().putString(KEY_BG_TYPE, "wallpaper").apply();
                applyBackground();
                applyWeatherStyle();
                scheduleSlideshow();
                show.run();
                if (refresh != null) refresh.run();
            }
        };
        row.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent e) {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                int d = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1
                        : keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
                if (d == 0) return false;
                int cur = prefs.getInt(KEY_WALLPAPER, 0);
                boolean active = cur >= base && cur < base + count;
                int next = active ? (cur - base + d + count) % count : d > 0 ? 0 : count - 1;
                prefs.edit().putInt(KEY_WALLPAPER, base + next).apply();
                apply.run();
                return true;
            }
        });
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int cur = prefs.getInt(KEY_WALLPAPER, 0);
                int next = cur >= base && cur < base + count ? (cur - base + 1) % count : 0;
                prefs.edit().putInt(KEY_WALLPAPER, base + next).apply();
                apply.run();
            }
        });
        return show;
    }

    private void settingsChooser(LinearLayout card, final String name, final String prefKey, final int def,
                                 final int[] values, final String[] labels) {
        final LinearLayout row = settingsRowBase(card, name, null, 0, false);
        final TextView val = new TextView(this);
        val.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        val.setTextColor(0xFFFFFFFF);
        val.setIncludeFontPadding(false);
        val.setMaxWidth(dpToPx(170));
        val.setSingleLine(true);
        val.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(val, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        final int[] at = {0};
        for (int i = 0; i < values.length; i++) if (values[i] == def) at[0] = i;
        final Runnable show = new Runnable() {
            @Override public void run() {
                int cur = prefs.getInt(prefKey, def);
                boolean found = false;
                for (int i = 0; i < values.length; i++) {
                    if (values[i] == cur) {
                        at[0] = i;
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    at[0] = 0;
                    for (int i = 0; i < values.length; i++) if (values[i] == def) at[0] = i;
                    prefs.edit().putInt(prefKey, def).apply();
                }
                val.setText("\u2039  " + labels[at[0]] + "  \u203A");
            }
        };
        show.run();
        row.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent e) {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                int d = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1
                        : keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
                if (d == 0) return false;
                at[0] = (at[0] + d + values.length) % values.length;
                prefs.edit().putInt(prefKey, values[at[0]]).apply();
                show.run();
                applyHomeVisibility();
                return true;
            }
        });
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                at[0] = (at[0] + 1) % values.length;
                prefs.edit().putInt(prefKey, values[at[0]]).apply();
                show.run();
                applyHomeVisibility();
            }
        });
    }
    private void settingsBoolChooser(LinearLayout card, final String name, final String prefKey,
                                     final String[] labels) {
        final LinearLayout row = settingsRowBase(card, name, null, 0, false);
        final TextView val = new TextView(this);
        val.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        val.setTextColor(0xFFFFFFFF);
        val.setIncludeFontPadding(false);
        val.setMaxWidth(dpToPx(170));
        val.setSingleLine(true);
        val.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(val, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        final int[] at = {0};
        final Runnable show = new Runnable() {
            @Override public void run() {
                at[0] = prefs.getBoolean(prefKey, false) ? 0 : 1;
                val.setText("\u2039  " + labels[at[0]] + "  \u203A");
            }
        };
        show.run();
        row.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent e) {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                int d = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1
                        : keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
                if (d == 0) return false;
                boolean now = (at[0] + d + 2) % 2 == 0;
                prefs.edit().putBoolean(prefKey, now).apply();
                show.run();
                renderFavorites();
                return true;
            }
        });
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean now = !prefs.getBoolean(prefKey, false);
                prefs.edit().putBoolean(prefKey, now).apply();
                show.run();
                renderFavorites();
            }
        });
    }

    private void settingsStringChooser(LinearLayout card, final String name, final String prefKey,
                                       final String def, final String[] values, final String[] labels,
                                       final Runnable onChange) {
        final LinearLayout row = settingsRowBase(card, name, null, 0, false);
        final TextView val = new TextView(this);
        val.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        val.setTextColor(0xFFFFFFFF);
        val.setIncludeFontPadding(false);
        val.setMaxWidth(dpToPx(170));
        val.setSingleLine(true);
        val.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(val, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        final int[] at = {0};
        final Runnable show = new Runnable() {
            @Override public void run() {
                String cur = prefs.getString(prefKey, def);
                boolean found = false;
                for (int i = 0; i < values.length; i++) {
                    if (values[i].equals(cur)) {
                        at[0] = i;
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    at[0] = 0;
                    prefs.edit().putString(prefKey, def).apply();
                }
                val.setText("\u2039  " + labels[at[0]] + "  \u203A");
            }
        };
        show.run();
        row.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent e) {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                int d = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1
                        : keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
                if (d == 0) return false;
                at[0] = (at[0] + d + values.length) % values.length;
                prefs.edit().putString(prefKey, values[at[0]]).apply();
                show.run();
                if (onChange != null) onChange.run();
                return true;
            }
        });
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                at[0] = (at[0] + 1) % values.length;
                prefs.edit().putString(prefKey, values[at[0]]).apply();
                show.run();
                if (onChange != null) onChange.run();
            }
        });
    }

    private String weatherStyleLabel() {
        String style = prefs.getString(KEY_WEATHER_STYLE, "card");
        if ("line".equals(style)) return getString(R.string.lgt_056);
        if ("strip".equals(style)) return getString(R.string.lgt_057);
        return getString(R.string.lgt_058);
    }

    private void openSettingsIntent(String action) {
        try { startActivity(new Intent(action)); } catch (Exception ignored) {}
    }

    private LinearLayout settingsGroup(LinearLayout content, String titleText) {
        TextView head = new TextView(this);
        head.setText(titleText.toUpperCase(L.locale()));
        head.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        head.setTextColor(0xCCFFFFFF);
        head.setLetterSpacing(0.18f);
        head.setIncludeFontPadding(false);
        head.setPadding(dpToPx(4), dpToPx(14), dpToPx(4), dpToPx(6));
        content.addView(head);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dpToPx(8), 0, 0, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dpToPx(6);
        content.addView(card, lp);
        return card;
    }

    private LinearLayout settingsRowBase(LinearLayout card, String name, String value, int iconRes, boolean chevron) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpToPx(14), dpToPx(11), dpToPx(14), dpToPx(11));
        row.setBackgroundResource(R.drawable.home_settings_row);
        row.setFocusable(true);
        row.setClickable(true);
        row.setDefaultFocusHighlightEnabled(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dpToPx(4);
        row.setLayoutParams(lp);
        TextView tv = new TextView(this);
        tv.setText(name);
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setTextColor(0xE6FFFFFF);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setIncludeFontPadding(false);
        row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (value != null && value.length() > 0) {
            TextView val = new TextView(this);
            val.setText(value);
            val.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
            val.setTextColor(0xFFFFFFFF);
            val.setMaxWidth(dpToPx(170));
            val.setSingleLine(true);
            val.setEllipsize(android.text.TextUtils.TruncateAt.END);
            val.setIncludeFontPadding(false);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            vlp.leftMargin = dpToPx(8);
            row.addView(val, vlp);
        }
        if (chevron) {
            TextView ch = new TextView(this);
            ch.setText("\u203A");
            ch.setTextSize(18);
            ch.setTextColor(0xB3FFFFFF);
            ch.setGravity(Gravity.CENTER);
            row.addView(ch, new LinearLayout.LayoutParams(dpToPx(20), LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        card.addView(row);
        return row;
    }

    private void settingsRow(LinearLayout card, String name, String value, int iconRes, boolean chevron,
                             final AlertDialog dialog, final Runnable action) {
        settingsRow(card, name, value, iconRes, chevron, dialog, action, true);
    }

    
    private void settingsRow(LinearLayout card, String name, String value, int iconRes, boolean chevron,
                             final AlertDialog dialog, final Runnable action, final boolean keepOpen) {
        LinearLayout row = settingsRowBase(card, name, value, iconRes, chevron);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!keepOpen) dialog.dismiss();
                action.run();
            }
        });
    }

    private void settingsSwitch(LinearLayout card, String name, int iconRes, final String prefKey, boolean def) {
        LinearLayout row = settingsRowBase(card, name, null, iconRes, false);
        final Switch sw = new Switch(this);
        sw.setChecked(prefs.getBoolean(prefKey, def));
        sw.setClickable(false);
        sw.setFocusable(false);
        sw.setThumbTintList(ColorStateList.valueOf(sw.isChecked() ? 0xFFFFFFFF : 0xFF8FA8BC));
        sw.setTrackTintList(ColorStateList.valueOf(sw.isChecked() ? 0x66FFFFFF : 0x33FFFFFF));
        row.addView(sw, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean now = !prefs.getBoolean(prefKey, def);
                prefs.edit().putBoolean(prefKey, now).apply();
                sw.setChecked(now);
                sw.setThumbTintList(ColorStateList.valueOf(now ? 0xFFFFFFFF : 0xFF8FA8BC));
                sw.setTrackTintList(ColorStateList.valueOf(now ? 0x66FFFFFF : 0x33FFFFFF));
                if (KEY_GLASS_ADAPTIVE.equals(prefKey)) {
                    applyAdaptiveGlass();
                } else if (KEY_SLIDESHOW.equals(prefKey)) {
                    scheduleSlideshow();
                } else if (KEY_NIGHT_DIM.equals(prefKey)) {
                    applyNightDim();
                } else if (KEY_AMBIENT.equals(prefKey)) {
                    scheduleAmbient();
                } else if (KEY_GARLAND.equals(prefKey)) {
                    applyGarland();
                } else if (KEY_TREE.equals(prefKey)) {
                    applyTree();
                } else if (KEY_SHOW_WEATHER.equals(prefKey) || KEY_SHOW_GREETING.equals(prefKey)
                        || KEY_SHOW_CLOCK.equals(prefKey) || KEY_SHOW_DATE.equals(prefKey)
                        || KEY_SHOW_WIFI.equals(prefKey) || KEY_SHOW_CONTROL_PANEL.equals(prefKey)
                        || KEY_CLOCK_24.equals(prefKey)) {
                    applyHomeVisibility();
                    syncWeatherPanelBelowClock();
                    clockTick.run();
                }
            }
        });
    }

    private void renderSettingsSection(int section, TextView title, TextView subtitle,
                                       final LinearLayout content, final AlertDialog dialog) {
        settingsSectionRef = section;
        title.setText(settingsSections()[section]);
        subtitle.setText(settingsSubtitles()[section]);
        content.removeAllViews();
        content.setAlpha(0f);
        content.setTranslationX(dpToPx(24));
        content.animate().alpha(1f).translationX(0f).setDuration(AnimPolicy.duration(this, 220L)).start();

        if (section == 0) {
            LinearLayout g1 = settingsGroup(content, getString(R.string.lgt_041));
            settingsRow(g1, getString(R.string.lgt_059), favorites.size() + " " + getString(R.string.lgt_060).trim(), R.drawable.ic_tab_apps, true, dialog, new Runnable() {
                @Override public void run() { showFavoritesDialog(); }
            });
            settingsRow(g1, getString(R.string.lgt_061), currentSortLabel(), R.drawable.ic_tab_apps, true, dialog, new Runnable() {
                @Override public void run() { showSortDialog(); }
            });
            settingsRow(g1, getString(R.string.lgt_062), hiddenCountLabel(), R.drawable.ic_tab_apps, true, dialog, new Runnable() {
                @Override public void run() { showRestoreHiddenDialog(); }
            });
            LinearLayout g2 = settingsGroup(content, getString(R.string.lgt_063));
            settingsRow(g2, getString(R.string.lgt_064), "", R.drawable.ic_tab_apps, true, dialog, new Runnable() {
                @Override public void run() { showAppsGrid(); }
            });
            settingsRow(g2, getString(R.string.lgt_065), "", R.drawable.ic_tab_apps, true, dialog, new Runnable() {
                @Override public void run() { openSettingsIntent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS); }
            });
            settingsRow(g2, getString(R.string.lgt_066), "", R.drawable.ic_tab_apps, true, dialog, new Runnable() {
                @Override public void run() { openSettingsIntent(Settings.ACTION_SETTINGS); }
            });
        } else if (section == 1) {
            LinearLayout gv = settingsGroup(content, getString(R.string.lgt_067));
            settingsSwitch(gv, "Wi-Fi", R.drawable.ic_tab_home, KEY_SHOW_WIFI, true);
            settingsSwitch(gv, getString(R.string.lgt_068), R.drawable.ic_tab_home, KEY_SHOW_CONTROL_PANEL, true);
            settingsStringChooser(gv, getString(R.string.lang_title), KEY_LANG, "system",
                    new String[]{"system", "ru", "en"},
                    new String[]{getString(R.string.lang_system), getString(R.string.lang_ru), getString(R.string.lang_en)},
                    new Runnable() {
                        @Override public void run() { recreate(); }
                    });

            LinearLayout gw = settingsGroup(content, getString(R.string.lgt_040));
            settingsSwitch(gw, getString(R.string.lgt_069), R.drawable.ic_tab_clock, KEY_SHOW_WEATHER, true);
            settingsStringChooser(gw, getString(R.string.lgt_070), KEY_WEATHER_STYLE, "card",
                    new String[]{"line", "card", "strip"},
                    new String[]{
                            getString(R.string.lgt_056), getString(R.string.lgt_058), getString(R.string.lgt_057)
                    },
                    new Runnable() {
                        @Override public void run() { applyWeatherStyle(); }
                    });
            settingsStepper(gw, getString(R.string.lgt_071), "%",
                    KEY_WEATHER_SIZE, 100, 75, 90, 5, () -> syncWeatherPanelBelowClock());
            settingsStepper(gw, getString(R.string.lgt_072), " dp",
                    KEY_WEATHER_OFFSET, 34, 34, 154, 10, () -> requestHomeLayout());
            settingsStepper(gw, getString(R.string.lgt_073), " dp",
                    KEY_WEATHER_Y, 0, -10, 10, 5, new Runnable() {
                        @Override public void run() { applyWeatherYOffset(); }
                    });
            settingsRow(gw, getString(R.string.lgt_074), weatherLocation.getText().toString(), R.drawable.ic_tab_clock, true, dialog, new Runnable() {
                @Override public void run() { showWeatherDialog(); }
            });
            settingsRow(gw, getString(R.string.lgt_075), weatherFxLabel(), R.drawable.ic_tab_clock, true, dialog, new Runnable() {
                @Override public void run() { showWeatherFxDialog(); }
            }, true);

            LinearLayout gc = settingsGroup(content, getString(R.string.lgt_076));
            settingsStringChooser(gc, getString(R.string.home_layout_title), KEY_HOME_LAYOUT, "cinematic",
                new String[]{"cinematic", "control_center", "islands", "classic", "compact", "focus"},
                new String[]{getString(R.string.home_layout_cinematic),
                        getString(R.string.home_layout_control_center), getString(R.string.home_layout_islands),
                        getString(R.string.home_layout_classic),
                        getString(R.string.home_layout_compact), getString(R.string.home_layout_focus)},
                () -> applyHomeLayout());
            settingsRow(gc, getString(R.string.home_layout_customize), "", R.drawable.ic_tab_home,
                    true, dialog, () -> showConstructorDialog());
        settingsStringChooser(gc, getString(R.string.clock_style_title), KEY_CLOCK_STYLE, "classic",
                    new String[]{"classic", "minimal", "cinematic", "compact"},
                    new String[]{getString(R.string.clock_classic), getString(R.string.clock_minimal),
                            getString(R.string.clock_cinematic), getString(R.string.clock_compact)},
                    () -> { applyHomeVisibility(); syncWeatherPanelBelowClock(); });
            settingsSwitch(gc, getString(R.string.lgt_077), R.drawable.ic_tab_clock, KEY_SHOW_CLOCK, true);
            settingsSwitch(gc, getString(R.string.lgt_078), R.drawable.ic_tab_clock, KEY_SHOW_DATE, true);
            settingsSwitch(gc, getString(R.string.lgt_079), R.drawable.ic_tab_clock, KEY_SHOW_GREETING, true);
            settingsSwitch(gc, getString(R.string.clock_format_24), R.drawable.ic_tab_clock, KEY_CLOCK_24, true);
            settingsStepper(gc, getString(R.string.lgt_080), " sp",
                    KEY_CLOCK_SIZE, 96, 64, 144, 8, () -> syncWeatherPanelBelowClock());
            settingsStepper(gc, getString(R.string.lgt_081), " dp",
                    KEY_CENTER_OFFSET, 0, -50, 50, 5, new Runnable() {
                        @Override public void run() {
                            applySinglePosition(1);
                        }
                    });
            settingsChooser(gc, getString(R.string.lgt_082), KEY_CLOCK_WEIGHT, Typeface.BOLD,
                    new int[]{Typeface.NORMAL, Typeface.BOLD},
                    new String[]{
                            getString(R.string.lgt_083), getString(R.string.lgt_084)
                    });

            LinearLayout glass = settingsGroup(content, getString(R.string.glass_title));
            settingsSwitch(glass, getString(R.string.glass_adaptive), R.drawable.ic_tab_image, KEY_GLASS_ADAPTIVE, true);
            settingsStepper(glass, getString(R.string.glass_opacity), "%", KEY_GLASS_OPACITY, 78, 70, 95, 5,
                    () -> applyAdaptiveGlass());

            LinearLayout gd = settingsGroup(content, getString(R.string.lgt_085));
            settingsStepper(gd, getString(R.string.lgt_086), " dp",
                    KEY_DOCK_SIZE, 66, 48, 90, 6, new Runnable() {
                        @Override public void run() { renderFavorites(); }
                    });
            settingsStepper(gd, getString(R.string.lgt_087), " dp",
                    KEY_DOCK_BOTTOM, 36, 0, 260, 10, new Runnable() {
                        @Override public void run() { applySinglePosition(3); }
                    });
            settingsBoolChooser(gd, getString(R.string.lgt_088), KEY_DOCK_LABELS,
                    new String[]{
                            getString(R.string.lgt_089),
                            getString(R.string.lgt_090)
                    });

            LinearLayout performance = settingsGroup(content, getString(R.string.performance_title));
            settingsStringChooser(performance, getString(R.string.performance_mode), KEY_PERFORMANCE_MODE,
                    "auto", new String[]{"auto", "lite", "balanced", "ultra"},
                    new String[]{getString(R.string.performance_auto), "Lite", "Balanced", "Ultra"},
                    () -> {
                        DeviceProfile.get(this).selectMode(prefs.getString(KEY_PERFORMANCE_MODE, "auto"));
                        staticWallpaperView.animate().cancel();
                        staticWallpaperView.setTranslationX(0f);
                        animatedWallpaper.animate().cancel();
                        animatedWallpaper.setTranslationX(0f);
                        applyDockNeighborWave(-1);
                        applyBackground();
                        applyWeatherFx();
                    });

            LinearLayout gf = settingsGroup(content, getString(R.string.lgt_091));
            settingsSwitch(gf, getString(R.string.lgt_092), R.drawable.ic_tab_home, KEY_GARLAND, true);
            settingsSwitch(gf, getString(R.string.lgt_093), R.drawable.ic_tab_home, KEY_TREE, true);

            LinearLayout g2 = settingsGroup(content, getString(R.string.lgt_094));
            settingsSwitch(g2, getString(R.string.lgt_095), R.drawable.ic_tab_home, KEY_NIGHT_DIM, false);
            settingsSwitch(g2, getString(R.string.lgt_096), R.drawable.ic_tab_home, KEY_AMBIENT, true);
            settingsStringChooser(g2, getString(R.string.display_type_title), KEY_DISPLAY_TYPE, "standard",
                    new String[]{"standard", "oled", "unknown"},
                    new String[]{getString(R.string.display_type_standard), getString(R.string.display_type_oled),
                            getString(R.string.display_type_unknown)}, () -> scheduleAmbient());
            settingsRow(g2, getString(R.string.lgt_097), ambientDelayLabel(), R.drawable.ic_tab_clock, true, dialog, new Runnable() {
                @Override public void run() { showAmbientDelayDialog(); }
            }, true);
            settingsRow(g2, getString(R.string.lgt_098), "",
                    R.drawable.ic_tab_home, false, dialog, new Runnable() {
                        @Override public void run() { resetMiracastP2p(); }
                    });
            settingsRow(g2, getString(R.string.launcher_service), "", R.drawable.ic_tab_home, true, dialog, new Runnable() {
                @Override public void run() { showLauncherServiceMenu(dialog); }
            });
        } else if (section == 2) {
            LinearLayout g1 = settingsGroup(content, getString(R.string.lgt_099));
            settingsRow(g1, getString(R.string.wallpaper_collection), "", R.drawable.ic_tab_image, true,
                    dialog, () -> showWallpaperCollection(dialog));
            final Runnable[] wpRefresh = new Runnable[2];
            Runnable syncWallpaper = new Runnable() {
                @Override public void run() {
                    if (wpRefresh[0] != null) wpRefresh[0].run();
                    if (wpRefresh[1] != null) wpRefresh[1].run();
                }
            };
            wpRefresh[0] = settingsWallpaperStepper(g1, getString(R.string.lgt_100),
                    0, WALLPAPER_COUNT, syncWallpaper);
            wpRefresh[1] = settingsWallpaperStepper(g1, getString(R.string.lgt_101),
                    WALLPAPER_COUNT, ANIM_COUNT, syncWallpaper);
            LinearLayout g2 = settingsGroup(content, getString(R.string.lgt_102));
            settingsSwitch(g2, getString(R.string.lgt_103), R.drawable.ic_tab_image, KEY_SLIDESHOW, false);
            String[] intervals = getResources().getStringArray(R.array.slideshow_intervals);
            int idx = Math.max(0, Math.min(intervals.length - 1, prefs.getInt(KEY_SLIDESHOW_INTERVAL, 1)));
            settingsRow(g2, getString(R.string.lgt_104), intervals[idx], R.drawable.ic_tab_image, true, dialog, new Runnable() {
                @Override public void run() { showSlideshowDialog(); }
            }, true);
            settingsRow(g2, getString(R.string.slideshow_pick), slideshowCountLabel(), R.drawable.ic_tab_image, true, dialog, new Runnable() {
                @Override public void run() { showSlideshowPicker(); }
            }, true);
        } else {
            LinearLayout g1 = settingsGroup(content, getString(R.string.lgt_105));
            settingsRow(g1, getString(R.string.lgt_106), APP_VERSION, R.drawable.ic_tab_info, false, dialog, new Runnable() {
                @Override public void run() {
                    Toast.makeText(MainActivity.this,
                            getString(R.string.app_name) + " " + APP_VERSION, Toast.LENGTH_SHORT).show();
                }
            });
            settingsRow(g1, getString(R.string.lgt_107), receiverName(), R.drawable.ic_tab_info, true, dialog, new Runnable() {
                @Override public void run() { showReceiverNameDialog(); }
            }, true);
            settingsRow(g1, getString(R.string.lgt_108), getString(R.string.lgt_109), R.drawable.ic_tab_info, true, dialog, new Runnable() {
                @Override public void run() { showQrDialog(); }
            }, true);
            settingsRow(g1, getString(R.string.settings_backup), "", R.drawable.ic_tab_info, false, dialog, new Runnable() {
                @Override public void run() { backupSettings(); }
            });
            settingsRow(g1, getString(R.string.settings_restore), "", R.drawable.ic_tab_info, false, dialog, new Runnable() {
                @Override public void run() { restoreSettings(); }
            });
            LinearLayout g2 = settingsGroup(content, getString(R.string.lgt_063));
            settingsRow(g2, getString(R.string.lgt_110), "", R.drawable.ic_tab_info, true, dialog, new Runnable() {
                @Override public void run() {
                    try {
                        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                        i.setData(Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                    } catch (Exception ignored) {}
                }
            });
            settingsRow(g2, getString(R.string.lgt_111), "", R.drawable.ic_tab_info, true, dialog, new Runnable() {
                @Override public void run() { openSettingsIntent(Settings.ACTION_SETTINGS); }
            });
            settingsRow(g2, getString(R.string.lgt_112),
                    SystemOptimizer.canDisableSystemApps(this) ? getString(R.string.lgt_113) : getString(R.string.lgt_114),
                    R.drawable.ic_tab_info, true, dialog, new Runnable() {
                        @Override public void run() { showOptimizerDialog(); }
                    }, true);
            settingsRow(g2, getString(R.string.check_update), "", R.drawable.ic_tab_info, false, dialog, new Runnable() {
                @Override public void run() { showUpdateCheck(); }
            });
            settingsRow(g2, getString(R.string.di_permission_title),
                    MediaIslandListener.hasNotificationAccess(MainActivity.this)
                            ? getString(R.string.di_permission_on) : getString(R.string.di_permission_off),
                    R.drawable.ic_tab_info, true, dialog, new Runnable() {
                        @Override public void run() { openNotificationListenerSettings(); }
                    }, true);
        }
    }




    private void showWeatherFxDialog() {
        final String[] values = {"auto", "snow", "rain", "sun", "cloud", "fog", "thunder", "off"};
        final String[] labels = {getString(R.string.lgt_008), getString(R.string.lgt_001), getString(R.string.lgt_002), getString(R.string.lgt_003), getString(R.string.lgt_004), getString(R.string.lgt_005), getString(R.string.lgt_006), getString(R.string.lgt_007)};
        final int[] modes = {-1, WeatherFxView.SNOW, WeatherFxView.RAIN,
                WeatherFxView.SUN, WeatherFxView.CLOUD, WeatherFxView.FOG,
                WeatherFxView.THUNDER, WeatherFxView.CLEAR};
        String cur = weatherFxSetting();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dpToPx(18), dpToPx(14), dpToPx(18), dpToPx(8));
        root.setBackgroundResource(R.drawable.dialog_preview_panel);

        TextView head = new TextView(this);
        head.setText(getString(R.string.lgt_075));
        head.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20);
        head.setTextColor(0xFFF5FAFF);
        head.setTypeface(null, Typeface.BOLD);
        head.setPadding(dpToPx(4), 0, 0, dpToPx(10));
        root.addView(head);

        
        final FrameLayout preview = new FrameLayout(this);
        int ph = dpToPx(92);
        preview.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ph));
        Drawable wp = applyBackgroundDrawable();
        if (wp != null) preview.setBackground(wp);
        else preview.setBackgroundColor(0xFF141820);
        final WeatherFxView fx = new WeatherFxView(this);
        fx.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        preview.addView(fx);
        previewFx = fx;
        TextView pvLabel = new TextView(this);
        pvLabel.setText(getString(R.string.lgt_121));
        pvLabel.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11);
        pvLabel.setTextColor(0xAAFFFFFF);
        pvLabel.setGravity(Gravity.END);
        pvLabel.setPadding(0, 0, dpToPx(10), dpToPx(6));
        preview.addView(pvLabel, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        LinearLayout.LayoutParams pvLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ph);
        pvLp.bottomMargin = dpToPx(12);
        root.addView(preview, pvLp);

        final View[] rows = new View[values.length];
        final AlertDialog[] holder = new AlertDialog[1];
        for (int i = 0; i < values.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dpToPx(14), dpToPx(7), dpToPx(14), dpToPx(7));
            row.setFocusable(true);
            row.setClickable(true);
            row.setBackgroundResource(R.drawable.settings_row_bg);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dpToPx(2);
            row.setLayoutParams(rlp);
            TextView tv = new TextView(this);
            tv.setText(labels[i]);
            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
            tv.setTextColor(0xFFF5FAFF);
            row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            ImageView mark = new ImageView(this);
            mark.setImageResource(R.drawable.ic_row_chev);
            mark.setColorFilter(0xFFFFFFFF);
            mark.setVisibility(cur.equals(values[i]) ? View.VISIBLE : View.INVISIBLE);
            row.addView(mark, new LinearLayout.LayoutParams(dpToPx(16), dpToPx(16)));
            row.setTag(mark);
            rows[i] = row;
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    prefs.edit().putString(KEY_WEATHER_FX, values[idx]).apply();
                    for (int j = 0; j < rows.length; j++) {
                        ((ImageView) rows[j].getTag()).setVisibility(j == idx ? View.VISIBLE : View.INVISIBLE);
                    }
                    int previewMode = modes[idx];
                    if (previewMode < 0) previewMode = lastWeather != null ? lastWeather.kind : WeatherFxView.CLEAR;
                    fx.setMode(WeatherFxView.CLEAR);
                    fx.setMode(previewMode);
                    ensureWeatherFx();
                    applyWeatherFx();
                    refreshSettingsSection();
                }
            });
            root.addView(row);
        }

        Button done = new Button(this);
        done.setText(getString(R.string.lgt_122));
        done.setTextColor(0xFFFFFFFF);
        done.setBackgroundResource(R.drawable.settings_nav_active);
        done.setPadding(dpToPx(20), dpToPx(6), dpToPx(20), dpToPx(6));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.END;
        blp.topMargin = dpToPx(6);
        root.addView(done, blp);

        final AlertDialog dialog = new AlertDialog.Builder(this).setView(root).create();
        holder[0] = dialog;
        lastModalDialog = dialog;
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                fx.stop();
                if (previewFx == fx) previewFx = null;
                refreshSettingsSection();
            }
        });
        int start = 0;
        for (int i = 0; i < values.length; i++) if (values[i].equals(cur)) start = i;
        fx.setMode(modes[start] < 0 ? (lastWeather != null ? lastWeather.kind : WeatherFxView.CLEAR) : modes[start]);
        final int focusIdx = start;
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface d) {
                
                focusRowLater(rows[focusIdx]);
            }
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
            lp.width = dpToPx(420);
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            dialog.getWindow().setAttributes(lp);
        }
        focusRowLater(rows[focusIdx]);
    }

    private void showAmbientDelayDialog() {
        long cur = ambientDelay();
        int checked = 1;
        for (int i = 0; i < AMBIENT_DELAYS.length; i++) if (AMBIENT_DELAYS[i] == cur) checked = i;
        final String[] labels = {
                getString(R.string.lgt_023), getString(R.string.lgt_024), getString(R.string.lgt_025),
                getString(R.string.lgt_026), getString(R.string.lgt_027), getString(R.string.lgt_028)
        };
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.lgt_097))
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        prefs.edit().putLong(KEY_AMBIENT_DELAY, AMBIENT_DELAYS[which]).apply();
                        d.dismiss();
                        scheduleAmbient();
                        refreshSettingsSection();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    

    private void showOptimizerDialog() {
        final boolean full = SystemOptimizer.canDisableSystemApps(this);
        if (!full) {
            String msg = getString(R.string.lgt_123)
                    + getString(R.string.lgt_124)
                    + getString(R.string.lgt_125);
            final AlertDialog d = new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.lgt_112))
                    .setMessage(msg)
                    .setPositiveButton(getString(R.string.lgt_126), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int which) {
                            prefs.edit().putBoolean(KEY_HIDE_BLOAT, true).apply();
                            boolean animOk = SystemOptimizer.applyAnimations(MainActivity.this);
                            loadAppsAsync(null);
                            Toast.makeText(MainActivity.this,
                                    getString(R.string.lgt_127), Toast.LENGTH_SHORT).show();
                            if (!animOk) {
                                Toast.makeText(MainActivity.this, getString(R.string.lgt_128), Toast.LENGTH_LONG).show();
                            }
                        }
                    })
                    .setNeutralButton(getString(R.string.lgt_129), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int which) {
                            prefs.edit().putBoolean(KEY_HIDE_BLOAT, false).apply();
                            loadAppsAsync(null);
                            Toast.makeText(MainActivity.this, getString(R.string.lgt_130),
                                    Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
            lastModalDialog = d;
            d.show();
            return;
        }
        Toast.makeText(this, getString(R.string.lgt_131), Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                final List<SystemOptimizer.Candidate> plan = SystemOptimizer.plan(MainActivity.this);
                handler.post(new Runnable() {
                    @Override public void run() { showOptimizerPlanDialog(plan); }
                });
            }
        }).start();
    }

    private void showOptimizerPlanDialog(final List<SystemOptimizer.Candidate> plan) {
        StringBuilder sb = new StringBuilder();
        if (plan.isEmpty()) {
            sb.append(getString(R.string.lgt_132));
        } else {
            sb.append(getString(R.string.lgt_133));
            sb.append("\n\n");
            int limit = Math.min(plan.size(), 25);
            for (int i = 0; i < limit; i++) {
                sb.append("• ").append(plan.get(i).label).append("\n");
            }
            if (plan.size() > limit) {
                sb.append("… ").append(getString(R.string.lgt_134)).append(plan.size() - limit);
            }
        }
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.lgt_112))
                .setMessage(sb.toString())
                .setPositiveButton(plan.isEmpty() ? null : getString(R.string.lgt_135), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        new Thread(new Runnable() {
                            @Override public void run() {
                                final SystemOptimizer.Result res = SystemOptimizer.disable(MainActivity.this, plan);
                                final boolean animOk = SystemOptimizer.applyAnimations(MainActivity.this);
                                handler.post(new Runnable() {
                                    @Override public void run() {
                                        if (res == SystemOptimizer.Result.OK) {
                                            Toast.makeText(MainActivity.this, getString(R.string.lgt_136), Toast.LENGTH_LONG).show();
                                        } else if (res == SystemOptimizer.Result.NO_PRIVILEGE) {
                                            Toast.makeText(MainActivity.this, getString(R.string.lgt_137), Toast.LENGTH_LONG).show();
                                        } else {
                                            Toast.makeText(MainActivity.this, getString(R.string.lgt_138), Toast.LENGTH_LONG).show();
                                        }
                                        if (!animOk) {
                                            Toast.makeText(MainActivity.this, getString(R.string.lgt_128), Toast.LENGTH_LONG).show();
                                                    }
                                        loadAppsAsync(null);
                                    }
                                });
                            }
                        }).start();
                    }
                })
                .setNeutralButton(getString(R.string.lgt_129), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        new Thread(new Runnable() {
                            @Override public void run() {
                                final SystemOptimizer.Result res = SystemOptimizer.restore(MainActivity.this);
                                handler.post(new Runnable() {
                                    @Override public void run() {
                                        Toast.makeText(MainActivity.this, res == SystemOptimizer.Result.OK
                                                ? getString(R.string.lgt_139)
                                                : getString(R.string.lgt_140), Toast.LENGTH_LONG).show();
                                        loadAppsAsync(null);
                                    }
                                });
                            }
                        }).start();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        lastModalDialog = d;
        d.show();
    }

    private String receiverName() {
        String n = prefs.getString(KEY_RECEIVER_NAME, "");
        return n == null || n.trim().isEmpty() ? DEFAULT_RECEIVER_NAME : n.trim();
    }

    private String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
    }

    
    private void showReceiverNameDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dpToPx(20), dpToPx(10), dpToPx(20), dpToPx(4));
        TextView hint = new TextView(this);
        hint.setText(getString(R.string.lgt_141));
        hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setTextColor(0xFFAFC1D2);
        box.addView(hint);
        final EditText input = new EditText(this);
        input.setText(receiverName());
        input.setSingleLine(true);
        input.setMaxLines(1);
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
        input.setTextColor(0xFFF5FAFF);
        input.setHint(R.string.receiver_name_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.receiver_name_title)
                .setView(box)
                .setPositiveButton(getString(R.string.lgt_142), null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        lastModalDialog = dialog;
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface d) {
                input.requestFocus();
                input.requestFocusFromTouch();
                input.setSelection(input.getText().length());
            }
        });
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override public boolean onKey(DialogInterface d, int code, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_HOME) {
                    d.dismiss();
                    return true;
                }
                return false;
            }
        });
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) name = DEFAULT_RECEIVER_NAME;
                if (name.length() > 40) name = name.substring(0, 40);
                dialog.dismiss();
                applyReceiverName(name);
            }
        });
    }

    private void applyReceiverName(final String name) {
        prefs.edit().putString(KEY_RECEIVER_NAME, name).apply();
        refreshSettingsSection();
        new Thread(new Runnable() {
            @Override public void run() {
                final String prefsPath = "/data/data/" + RECEIVER_PKG + "/shared_prefs/miracast_settings.xml";
                boolean ok = false;
                try {
                    String xml = RootShell.runForOutput("cat " + prefsPath, 10);
                    String escaped = escapeXml(name);
                    String tag = "<string name=\"receiver_name\">" + escaped + "</string>";
                    if (xml != null && xml.contains("<string name=\"receiver_name\">")) {
                        xml = xml.replaceAll("<string name=\"receiver_name\">[^<]*</string>",
                                java.util.regex.Matcher.quoteReplacement(tag));
                    } else if (xml != null && xml.contains("</map>")) {
                        xml = xml.replace("</map>", "    " + tag + "\n</map>");
                    } else {
                        xml = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n    "
                                + tag + "\n</map>\n";
                    }
                    ok = RootShell.runWithInput("cat > " + prefsPath, xml, 10);
                    if (ok) {
                        RootShell.run("am force-stop " + RECEIVER_PKG + "; am broadcast -a android.intent.action.BOOT_COMPLETED -n "
                                + RECEIVER_PKG + "/.receiver.BootReceiver");
                    }
                } catch (Exception ignored) {
                }
                final boolean applied = ok;
                handler.post(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(MainActivity.this, applied
                                        ? getString(R.string.receiver_name_applied, name)
                                        : getString(R.string.receiver_name_root_needed),
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private void applyUpdateBadge(boolean available) {
        int vis = available ? View.VISIBLE : View.GONE;
        if (settingsBadge != null) settingsBadge.setVisibility(vis);
        if (ccUpdatesBadge != null) ccUpdatesBadge.setVisibility(vis);
    }

    private static int[] versionParts(String s) {
        if (s == null) return new int[0];
        String t = s.trim().replaceAll("^v", "").replaceAll("[^0-9.]", "");
        if (t.isEmpty()) return new int[0];
        String[] p = t.split("\\.");
        int[] out = new int[p.length];
        for (int i = 0; i < p.length; i++) {
            try { out[i] = Integer.parseInt(p[i]); } catch (Exception ignored) { out[i] = 0; }
        }
        return out;
    }

    private boolean versionNewer(String remote, String local) {
        return Version.parse(remote).isNewerThan(Version.parse(local));
    }

    private JSONObject fetchLatestRelease() throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(GITHUB_RELEASES_URL).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", "LiquidGlassTV");
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        int code = conn.getResponseCode();
        if (code != 200) throw new Exception("HTTP " + code);
        BufferedReader r = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) sb.append(line);
        r.close();
        conn.disconnect();
        return new JSONObject(sb.toString());
    }

    private void maybeAutoCheckUpdates() {
        if (prefs.getBoolean(KEY_UPDATE_AVAILABLE, false)) {
            int code = prefs.getInt(KEY_UPDATE_CODE, -1);
            boolean stillNewer = code > 0
                    ? code > APP_VERSION_CODE
                    : versionNewer(prefs.getString(KEY_UPDATE_VERSION, ""), APP_VERSION);
            if (stillNewer) return;
            prefs.edit().putBoolean(KEY_UPDATE_AVAILABLE, false)
                    .putLong(KEY_UPDATE_LAST_CHECK, 0L).apply();
            applyUpdateBadge(false);
        }
        long last = prefs.getLong(KEY_UPDATE_LAST_CHECK, 0L);
        if (System.currentTimeMillis() - last < UPDATE_CHECK_INTERVAL_MS) return;
        checkForUpdates(false, null);
    }

    private void checkForUpdates(final boolean manual, final Runnable onDone) {
        if (manual) Toast.makeText(this, R.string.update_checking, Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                boolean available = false;
                String error = null;
                try {
                    JSONObject rel = fetchLatestRelease();
                    String vname = rel.optString("tag_name", "").replaceAll("^v", "").trim();
                    if (vname.isEmpty()) vname = rel.optString("name", "").replaceAll("^v", "").trim();
                    String notes = rel.optString("body", "");
                    String apkUrl = "";
                    String sha = "";
                    JSONArray assets = rel.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.optJSONObject(i);
                            if (a == null) continue;
                            if (!a.optString("name", "").toLowerCase(Locale.ROOT).endsWith(".apk")) continue;
                            apkUrl = a.optString("browser_download_url", "");
                            String digest = a.optString("digest", "");
                            if (digest.toLowerCase(Locale.ROOT).startsWith("sha256:")) {
                                sha = digest.substring(7);
                            }
                            break;
                        }
                    }
                    Version latest = Version.parse(vname);
                    int remoteCode = Updater.parseVersionCode(notes);
                    boolean newer = remoteCode > 0
                            ? remoteCode > APP_VERSION_CODE
                            : (latest.isValid() && latest.isNewerThan(Version.parse(APP_VERSION)));
                    available = newer && apkUrl.startsWith("https://") && sha.length() == 64;
                    if (newer && sha.length() != 64) {
                        error = getString(R.string.lgt_143);
                    } else if (!vname.isEmpty() && !newer && apkUrl.isEmpty()) {
                        error = getString(R.string.lgt_144);
                    }
                    SharedPreferences.Editor e = prefs.edit();
                    e.putBoolean(KEY_UPDATE_AVAILABLE, available);
                    e.putLong(KEY_UPDATE_LAST_CHECK, System.currentTimeMillis());
                    if (available) {
                        e.putString(KEY_UPDATE_VERSION, vname);
                        e.putInt(KEY_UPDATE_CODE, remoteCode);
                        e.putString(KEY_UPDATE_CHANGELOG, notes);
                        e.putString(KEY_UPDATE_APK_URL, apkUrl);
                        e.putString(KEY_UPDATE_SHA256, sha);
                    } else {
                        e.remove(KEY_UPDATE_VERSION).remove(KEY_UPDATE_CODE)
                                .remove(KEY_UPDATE_CHANGELOG)
                                .remove(KEY_UPDATE_APK_URL).remove(KEY_UPDATE_SHA256);
                    }
                    e.apply();
                } catch (Exception ex) {
                    error = ex.getMessage();
                }
                final boolean found = available;
                final String err = error;
                handler.post(new Runnable() {
                    @Override public void run() {
                        applyUpdateBadge(found);
                        if (onDone != null) onDone.run();
                        if (manual) {
                            String msg = found
                                    ? getString(R.string.update_available, prefs.getString(KEY_UPDATE_VERSION, ""))
                                      + (prefs.getString(KEY_UPDATE_CHANGELOG, "").trim().isEmpty()
                                         ? "" : "\n\n" + prefs.getString(KEY_UPDATE_CHANGELOG, "").trim())
                                    : (err != null && !err.isEmpty()
                                        ? err : getString(R.string.update_up_to_date, APP_VERSION));
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle(R.string.check_update)
                                    .setMessage(msg)
                                    .setPositiveButton(found ? R.string.update_install : android.R.string.ok,
                                            found ? new DialogInterface.OnClickListener() {
                                                @Override public void onClick(DialogInterface d, int which) {
                                                    downloadAndInstallUpdate();
                                                }
                                            } : null)
                                    .setNegativeButton(android.R.string.cancel, null)
                                    .show();
                        }
                    }
                });
            }
        }).start();
    }

    private void showQrDialog() {
        int size = dpToPx(260);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dpToPx(24), dpToPx(16), dpToPx(24), dpToPx(8));

        QrCodeView qr = new QrCodeView(this);
        qr.setQrText(GITHUB_PAGE_URL);
        box.addView(qr, new LinearLayout.LayoutParams(size, size));

        TextView title = new TextView(this);
        title.setText(getString(R.string.lgt_145));
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 17);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dpToPx(14), 0, dpToPx(4));
        box.addView(title);

        TextView hint = new TextView(this);
        hint.setText(getString(R.string.lgt_146));
        hint.setTextColor(0xFFAFC1D2);
        hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setGravity(Gravity.CENTER);
        box.addView(hint);

        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.lgt_147))
                .setView(box)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        lastModalDialog = d;
        d.show();
    }

    private void showUpdateCheck() {
        boolean found = prefs.getBoolean(KEY_UPDATE_AVAILABLE, false);
        String msg = getString(R.string.version_installed, APP_VERSION)
                + "\n\n" + getString(R.string.update_manual_info, APP_VERSION);
        if (found) {
            msg = getString(R.string.update_available, prefs.getString(KEY_UPDATE_VERSION, "")) + "\n" + msg;
        }
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(R.string.check_update)
                .setMessage(msg)
                .setPositiveButton(found ? getString(R.string.update_install) : getString(R.string.lgt_148),
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                if (prefs.getBoolean(KEY_UPDATE_AVAILABLE, false)) downloadAndInstallUpdate();
                                else checkForUpdates(true, null);
                            }
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        lastModalDialog = d;
        d.show();
    }

    private void downloadAndInstallUpdate() {
        if (updateInProgress) return;
        updateInProgress = true;
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dpToPx(24), dpToPx(20), dpToPx(24), dpToPx(20));
        box.setBackgroundResource(R.drawable.dialog_panel);
        final TextView pctText = new TextView(this);
        pctText.setText(getString(R.string.lgt_149));
        pctText.setTextColor(0xFFFFFFFF);
        pctText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
        pctText.setIncludeFontPadding(false);
        box.addView(pctText, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(10));
        bp.topMargin = dpToPx(14);
        box.addView(bar, bp);
        final AlertDialog progress = new AlertDialog.Builder(this).setView(box).setCancelable(true).create();
        if (progress.getWindow() != null) {
            progress.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        final Updater updater = new Updater(this, GITHUB_REPO);
        progress.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override public void onCancel(DialogInterface dialog) {
                updater.cancel();
            }
        });
        lastModalDialog = progress;
        progress.show();

        new Thread(new Runnable() {
            @Override public void run() {
                final Updater.Outcome outcome = updater
                        .update(new Updater.Progress() {
                            @Override public void onPercent(final int percent) {
                                handler.post(new Runnable() {
                                    @Override public void run() {
                                        bar.setProgress(percent);
                                        pctText.setText(getString(R.string.lgt_150) + percent + "%");
                                    }
                                });
                            }
                        });
                handler.post(new Runnable() {
                    @Override public void run() {
                        try { progress.dismiss(); } catch (Exception ignored) {}
                        lastModalDialog = null;
                        updateInProgress = false;
                        if (outcome == Updater.Outcome.INSTALL_STARTED) {
                            prefs.edit().putBoolean(KEY_UPDATE_AVAILABLE, false)
                                    .putLong(KEY_UPDATE_LAST_CHECK, 0L).apply();
                            applyUpdateBadge(false);
                            Toast.makeText(MainActivity.this, getString(R.string.lgt_151), Toast.LENGTH_LONG).show();
                        } else if (outcome == Updater.Outcome.UP_TO_DATE) {
                            Toast.makeText(MainActivity.this, getString(R.string.update_up_to_date, APP_VERSION), Toast.LENGTH_LONG).show();
                        } else if (outcome == Updater.Outcome.FAILED_NO_DIGEST) {
                            Toast.makeText(MainActivity.this, getString(R.string.lgt_143), Toast.LENGTH_LONG).show();
                        } else if (outcome == Updater.Outcome.FAILED_HASH) {
                            Toast.makeText(MainActivity.this, R.string.update_hash_failed, Toast.LENGTH_LONG).show();
                        } else if (outcome == Updater.Outcome.FAILED_SIGNATURE) {
                            Toast.makeText(MainActivity.this, getString(R.string.lgt_152), Toast.LENGTH_LONG).show();
                        } else if (outcome == Updater.Outcome.CANCELLED) {
                            Toast.makeText(MainActivity.this, getString(R.string.update_cancelled), Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(MainActivity.this, R.string.update_failed, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private File settingsBackupFile() {
        File dir = getExternalFilesDir(null);
        return dir == null ? null : new File(dir, "settings_backup.json");
    }

    private void backupSettings() {
        File file = settingsBackupFile();
        if (file == null) {
            Toast.makeText(this, R.string.settings_no_backup, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            JSONObject root = new JSONObject();
            for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if (value instanceof String) root.put(key, (String) value);
                else if (value instanceof Boolean) root.put(key, (Boolean) value);
                else if (value instanceof Integer) root.put(key, (Integer) value);
                else if (value instanceof Long) root.put(key, (Long) value);
                else if (value instanceof Float) root.put(key, (Float) value);
                else if (value instanceof java.util.Set) root.put(key, new JSONArray((java.util.Collection<?>) value));
            }
            FileWriter writer = new FileWriter(file, false);
            writer.write(root.toString());
            writer.close();
            Toast.makeText(this, R.string.settings_backup_done, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, R.string.settings_no_backup, Toast.LENGTH_SHORT).show();
        }
    }

    
    private static boolean isRestoreDenied(String key) {
        return KEY_UPDATE_AVAILABLE.equals(key)
                || KEY_UPDATE_VERSION.equals(key)
                || KEY_UPDATE_CODE.equals(key)
                || KEY_UPDATE_CHANGELOG.equals(key)
                || KEY_UPDATE_APK_URL.equals(key)
                || KEY_UPDATE_SHA256.equals(key)
                || KEY_UPDATE_LAST_CHECK.equals(key)
                || KEY_RECEIVER_NAME.equals(key)
                || KEY_SEEDED.equals(key)
                || KEY_SLEEP_STATUS.equals(key)
                || (CELL_PREFIX + "grid").equals(key)
                || key.startsWith("migrated_");
    }

    private void restoreSettings() {
        File file = settingsBackupFile();
        if (file == null || !file.exists()) {
            Toast.makeText(this, R.string.settings_no_backup, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            BufferedReader reader = new BufferedReader(new FileReader(file));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            reader.close();
            JSONObject root = new JSONObject(sb.toString());

            
            Map<String, Object> checked = new HashMap<String, Object>();
            for (Iterator<String> it = root.keys(); it.hasNext();) {
                String key = it.next();
                if (isRestoreDenied(key)) continue;
                Object value = root.get(key);
                if (JSONObject.NULL.equals(value)) {
                    checked.put(key, null);
                } else if (value instanceof String || value instanceof Boolean
                        || value instanceof Integer || value instanceof Long) {
                    checked.put(key, value);
                } else if (value instanceof Float || value instanceof Double) {
                    checked.put(key, ((Number) value).floatValue());
                } else if (value instanceof JSONArray) {
                    JSONArray arr = (JSONArray) value;
                    java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<String>();
                    for (int i = 0; i < arr.length(); i++) {
                        Object element = arr.get(i);
                        if (!(element instanceof String)) {
                            throw new IllegalArgumentException("bad value: " + key);
                        }
                        set.add((String) element);
                    }
                    checked.put(key, set);
                } else {
                    throw new IllegalArgumentException("bad value: " + key);
                }
            }

            SharedPreferences.Editor editor = prefs.edit();
            editor.clear();
            for (Map.Entry<String, Object> entry : checked.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if (value == null) editor.remove(key);
                else if (value instanceof String) editor.putString(key, (String) value);
                else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
                else if (value instanceof Integer) editor.putInt(key, (Integer) value);
                else if (value instanceof Long) editor.putLong(key, (Long) value);
                else if (value instanceof Float) editor.putFloat(key, (Float) value);
                else if (value instanceof java.util.Set) {
                    @SuppressWarnings("unchecked")
                    java.util.Set<String> set = (java.util.Set<String>) value;
                    editor.putStringSet(key, set);
                }
            }
            if (!editor.commit()) {
                throw new IllegalStateException("Failed to persist restored settings");
            }
            applyBackground();
            applyWeatherStyle();
            applyWeatherFx();
            Toast.makeText(this, R.string.settings_restore_done, Toast.LENGTH_SHORT).show();
            recreate();
        } catch (Exception e) {
            Toast.makeText(this, R.string.settings_no_backup, Toast.LENGTH_SHORT).show();
        }
    }



    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1001 && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            boolean wasOpen = hubOpen;
            if (hubDialog != null) hubDialog.dismiss();
            if (wasOpen) showControlCenter();
        }
        if (requestCode == 4242 && grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            resetMiracastP2p();
        }
    }

    private void maybeAskDynamicIslandPermission() {
        if (MediaIslandListener.hasNotificationAccess(this)) return;
        if (prefs.getBoolean(KEY_DI_PROMPTED, false)) return;
        if (isFinishing() || isDestroyed()) return;
        prefs.edit().putBoolean(KEY_DI_PROMPTED, true).commit();
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(R.string.di_permission_title)
                .setMessage(R.string.di_permission_msg)
                .setPositiveButton(R.string.di_permission_open, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        openNotificationListenerSettings();
                    }
                })
                .setNegativeButton(R.string.di_permission_later, null)
                .create();
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dialog) { resumeEffectsAfterDialog(); }
        });
        d.show();
        pauseEffectsForDialog();
    }

    private void openNotificationListenerSettings() {
        String[] actions = {
                Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
                "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"
        };
        try {
            Intent i;
            if (Build.VERSION.SDK_INT >= 30) {
                i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS);
                i.putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        new ComponentName(this, MediaIslandListener.class).flattenToString());
            } else {
                i = new Intent(actions[0]);
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.resolveActivity(getPackageManager()) != null) {
                startActivity(i);
                return;
            }
        } catch (Exception ignored) {
        }
        for (String action : actions) {
            try {
                Intent i = new Intent(action);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (i.resolveActivity(getPackageManager()) != null) {
                    startActivity(i);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static void disableClippingRecursively(ViewGroup group) {
        group.setClipChildren(false);
        group.setClipToPadding(false);
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ViewGroup) {
                disableClippingRecursively((ViewGroup) child);
            }
        }
    }

    private void showLauncherServiceMenu(final AlertDialog settingsDialog) {
        final AlertDialog serviceDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.launcher_service)
                .setItems(new String[]{getString(R.string.restart_launcher)}, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface menu, int which) {
                        settingsDialog.dismiss();
                        recreate();
                    }
                })
                .create();
        serviceDialog.show();
    }

    private void showControlCenter() {
        hubOpen = true;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1001);
        }
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_control_center, null);
        if (!DeviceQuirks.hasWifiDirect(this)) {
            View castTile = view.findViewById(R.id.ccAirPlay);
            if (castTile != null) castTile.setVisibility(View.GONE);
        }
        TextView memoryStatus = (TextView) view.findViewById(R.id.ccMemoryStatus);
        ccUpdatesBadge = (TextView) view.findViewById(R.id.ccUpdatesBadge);
        applyUpdateBadge(prefs.getBoolean(KEY_UPDATE_AVAILABLE, false));

        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            memoryStatus.setText(getString(R.string.lgt_160) + formatBytes(mi.availMem) + " · "+ (int)(100L * mi.availMem / Math.max(1L, mi.totalMem)) + getString(R.string.lgt_161));
        }

        final AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();
        hubDialog = dialog;
        lastModalDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) { hubOpen = false; resumeEffectsAfterDialog(); }
        });
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override public boolean onKey(DialogInterface d, int code, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN
                        && (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_HOME)) {
                    d.dismiss();
                    return true;
                }
                return false;
            }
        });

        bindControlCenterFocus(view.findViewById(R.id.ccBluetooth), view.findViewById(R.id.ccGlyphBluetooth), ControlGlyphMotion.BLUETOOTH);
        bindControlCenterFocus(view.findViewById(R.id.ccSound), view.findViewById(R.id.ccGlyphSound), ControlGlyphMotion.SOUND);
        bindControlCenterFocus(view.findViewById(R.id.ccMemory), view.findViewById(R.id.ccGlyphMemory), ControlGlyphMotion.MEMORY);
        bindControlCenterFocus(view.findViewById(R.id.ccChannels), view.findViewById(R.id.ccGlyphChannels), ControlGlyphMotion.CHANNELS);
        bindControlCenterFocus(view.findViewById(R.id.ccLauncher), view.findViewById(R.id.ccGlyphLauncher), ControlGlyphMotion.LAUNCHER);
        bindControlCenterFocus(view.findViewById(R.id.ccUpdates), view.findViewById(R.id.ccGlyphUpdates), ControlGlyphMotion.UPDATE);
        bindControlCenterFocus(view.findViewById(R.id.ccSystem), view.findViewById(R.id.ccGlyphSystem), ControlGlyphMotion.GEAR);
        bindControlCenterFocus(view.findViewById(R.id.ccSleep), view.findViewById(R.id.ccGlyphSleep), ControlGlyphMotion.SLEEP);
        bindControlCenterFocus(view.findViewById(R.id.ccAirPlay), view.findViewById(R.id.ccGlyphAirPlay), ControlGlyphMotion.AIRPLAY);

        setControlAction(view, R.id.ccBluetooth, dialog, Settings.ACTION_BLUETOOTH_SETTINGS);
        setControlAction(view, R.id.ccSound, dialog, Settings.ACTION_SOUND_SETTINGS);
        setControlAction(view, R.id.ccSystem, dialog, Settings.ACTION_SETTINGS);
        View launcherCard = view.findViewById(R.id.ccLauncher);
        launcherCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); showLauncherSettingsPanel(); }
        });
        toastCard(view, R.id.ccMemory, dialog, getString(R.string.lgt_162) + memoryStatus.getText());
        View updatesCard = view.findViewById(R.id.ccUpdates);
        updatesCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dialog.dismiss();
                showUpdateCheck();
            }
        });
        toastCard(view, R.id.ccChannels, dialog, getString(R.string.lgt_163));
        View sleepCard = view.findViewById(R.id.ccSleep);
        ((TextView) view.findViewById(R.id.ccSleepStatus)).setText(
                prefs.getString(KEY_SLEEP_STATUS, getString(R.string.sleep_off)));
        sleepCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dialog.dismiss();
                showSleepDialog((TextView) view.findViewById(R.id.ccSleepStatus));
            }
        });
        View airPlayCard = view.findViewById(R.id.ccAirPlay);
        airPlayCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); openAirPlay(); }
        });
        android.view.Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                w.setBackgroundBlurRadius(dpToPx(30));
            }
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.gravity = Gravity.TOP | Gravity.END;
            wlp.x = dpToPx(20);
            wlp.y = dpToPx(20);
            wlp.width = Math.min(dpToPx(440), getResources().getDisplayMetrics().widthPixels - dpToPx(40));
            wlp.height = Math.min(dpToPx(460), getResources().getDisplayMetrics().heightPixels - dpToPx(40));
            wlp.dimAmount = 0f;
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            ((ViewGroup) view).setClipChildren(false);
            ((ViewGroup) view).setClipToPadding(false);
            w.setAttributes(wlp);
        }
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(Math.min(dpToPx(440), getResources().getDisplayMetrics().widthPixels - dpToPx(40)),
                    Math.min(dpToPx(460), getResources().getDisplayMetrics().heightPixels - dpToPx(40)));
        }
        if (AnimPolicy.enabled(this)) {
            view.setTranslationX(dpToPx(24));
            view.setAlpha(0f);
            view.animate().translationX(0f).alpha(1f).setDuration(180L).start();
        }
        android.view.Window shownWindow = dialog.getWindow();
        if (shownWindow != null && shownWindow.getDecorView() instanceof ViewGroup) {
            disableClippingRecursively((ViewGroup) shownWindow.getDecorView());
        }
        pauseEffectsForDialog();
        View first = view.findViewById(R.id.ccBluetooth);
        if (first != null) {
            first.requestFocus();
            first.post(new Runnable() {
                @Override public void run() { first.requestFocus(); }
            });
        }
    }

    private void setControlAction(View root, int id, final AlertDialog dialog, final String action) {
        root.findViewById(id).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dialog.dismiss();
                try { startActivity(new Intent(action)); } catch (Exception ignored) {}
            }
        });
    }

    

    private void toastCard(View root, int id, final AlertDialog dialog, final String message) {
        root.findViewById(id).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dialog.dismiss();
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showSleepDialog(final TextView status) {
        CharSequence[] items = new CharSequence[]{
                getString(R.string.sleep_off), getString(R.string.sleep_5),
                getString(R.string.sleep_10), getString(R.string.sleep_30)
        };
        new AlertDialog.Builder(this).setTitle(R.string.sleep_timer)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) cancelSleep(status);
                        else scheduleSleep(which == 1 ? 5 : (which == 2 ? 10 : 30), status);
                    }
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private boolean isSleeping() {
        return sleepOverlay != null && sleepOverlay.getVisibility() == View.VISIBLE;
    }

    private void wakeFromSleep() {
        if (sleepOverlay != null) {
            sleepOverlay.setVisibility(View.GONE);
            if (sleepOverlay.getParent() instanceof ViewGroup) {
                ((ViewGroup) sleepOverlay.getParent()).removeView(sleepOverlay);
            }
        }
        resumeHomeEffects();
        scheduleAmbient();
        startAmbientMotion();
    }

    private void enterSleep() {
        if (rootView instanceof FrameLayout) {
            FrameLayout root = (FrameLayout) rootView;
            if (sleepOverlay == null) {
                sleepOverlay = new View(this);
                sleepOverlay.setBackgroundColor(Color.BLACK);
                sleepOverlay.setClickable(true);
                sleepOverlay.setFocusable(false);
                sleepOverlay.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { wakeFromSleep(); }
                });
            }
            if (sleepOverlay.getParent() != root) {
                if (sleepOverlay.getParent() instanceof ViewGroup) {
                    ((ViewGroup) sleepOverlay.getParent()).removeView(sleepOverlay);
                }
                root.addView(sleepOverlay, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            }
            sleepOverlay.bringToFront();
            sleepOverlay.setVisibility(View.VISIBLE);
        }
        pauseHomeEffects();
        stopAmbientMotion();
        // A launcher timer only darkens the UI; physical power remains under system/user control.
        prefs.edit().putString(KEY_SLEEP_STATUS, getString(R.string.sleep_dimmed)).apply();
    }

    private void cancelSleep(TextView status) {
        if (sleepRunnable != null) {
            handler.removeCallbacks(sleepRunnable);
            sleepRunnable = null;
        }
        if (isSleeping()) wakeFromSleep();
        prefs.edit().remove(KEY_SLEEP_STATUS).apply();
        if (status != null) status.setText(R.string.sleep_off);
        updateHomeQuickPowerStatus();
    }

    private void scheduleSleep(int minutes, final TextView status) {
        cancelSleep(status);
        sleepRunnable = new Runnable() {
            @Override public void run() {
                sleepRunnable = null;
                enterSleep();
            }
        };
        handler.postDelayed(sleepRunnable, minutes * 60L * 1000L);
        String label = getString(R.string.sleep_timer) + " · " + minutes;
        prefs.edit().putString(KEY_SLEEP_STATUS, label).apply();
        if (status != null) status.setText(label);
        updateHomeQuickPowerStatus();
        Toast.makeText(this, getString(R.string.sleep_timer) + " " + minutes, Toast.LENGTH_SHORT).show();
    }

    private static final String MIRACAST_RECEIVER_PKG = "top.jast.miracastreceiver";

    private boolean launchMiracastReceiver() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(MIRACAST_RECEIVER_PKG);
        if (launch == null) return false;
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(launch);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void openAirPlay() {
        if (launchMiracastReceiver()) return;
        showReceiverInstallDialog(true);
    }

    


    private void updateWifiChip() {
        if (wifiText == null) return;
        String label = "Wi-Fi";
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            WifiInfo info = wm == null ? null : wm.getConnectionInfo();
            if (info != null) {
                String ssid = info.getSSID();
                if (ssid != null && ssid.startsWith("\"") && ssid.endsWith("\"")) {
                    ssid = ssid.substring(1, ssid.length() - 1);
                }
                if (ssid != null && ssid.length() > 0 && !"<unknown ssid>".equals(ssid)) {
                    label = ssid;
                }
            }
        } catch (Exception ignored) {}
        wifiText.setText(label);
    }

    private String formatBytes(long bytes) {
        if (bytes >= 1024L * 1024L * 1024L) {
            return String.format(L.locale(), getString(R.string.lgt_164), bytes / (1024.0 * 1024.0 * 1024.0));
        }
        return String.format(L.locale(), getString(R.string.lgt_165), bytes / (1024.0 * 1024.0));
    }

    private void showColorDialog() {
        new AlertDialog.Builder(this).setTitle(R.string.solid_background)
                .setSingleChoiceItems(R.array.background_names, prefs.getInt(KEY_COLOR, 0),
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                prefs.edit().putString(KEY_BG_TYPE, "color").putInt(KEY_COLOR, which).apply();
                                applyBackground();
                                dialog.dismiss();
                            }
                        }).show();
    }

    private void showSlideshowDialog() {
        CharSequence[] items = new CharSequence[]{
                prefs.getBoolean(KEY_SLIDESHOW, false) ? getString(R.string.slideshow_off) : getString(R.string.slideshow_on),
                getString(R.string.slideshow_pick), getString(R.string.slideshow_interval)
        };
        new AlertDialog.Builder(this).setTitle(R.string.slideshow)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            prefs.edit().putBoolean(KEY_SLIDESHOW, !prefs.getBoolean(KEY_SLIDESHOW, false)).apply();
                            scheduleSlideshow();
                            refreshSettingsSection();
                        } else if (which == 1) {
                            showSlideshowPicker();
                        } else {
                            new AlertDialog.Builder(MainActivity.this).setTitle(R.string.slideshow_interval)
                                    .setSingleChoiceItems(R.array.slideshow_intervals, prefs.getInt(KEY_SLIDESHOW_INTERVAL, 1),
                                            new DialogInterface.OnClickListener() {
                                                @Override public void onClick(DialogInterface d, int w) {
                                                    prefs.edit().putInt(KEY_SLIDESHOW_INTERVAL, w).apply();
                                                    scheduleSlideshow();
                                                    d.dismiss();
                                                    refreshSettingsSection();
                                                }
                                            }).show();
                        }
                    }
                }).show();
    }

    private void showSlideshowPicker() {
        final List<Integer> selected = slideshowSelection();
        final CharSequence[] allNames = getResources().getStringArray(R.array.wallpaper_names);
        final CharSequence[] names = new CharSequence[TOTAL_WALLPAPERS];
        for (int i = 0; i < TOTAL_WALLPAPERS; i++) {
            names[i] = i < allNames.length ? allNames[i] : ("Wallpaper " + (i + 1));
        }
        final boolean[] checked = new boolean[TOTAL_WALLPAPERS];
        for (int i = 0; i < TOTAL_WALLPAPERS; i++) checked[i] = selected.contains(i);
        new AlertDialog.Builder(this).setTitle(R.string.slideshow_pick)
                .setMultiChoiceItems(names, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        if (isChecked) {
                            if (!selected.contains(which)) selected.add(which);
                        } else {
                            selected.remove(Integer.valueOf(which));
                        }
                    }
                })
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        java.util.Collections.sort(selected);
                        StringBuilder sb = new StringBuilder();
                        for (Integer i : selected) {
                            if (sb.length() > 0) sb.append(",");
                            sb.append(i);
                        }
                        prefs.edit().putString(KEY_SLIDESHOW_SET, sb.toString()).commit();
                        scheduleSlideshow();
                        refreshSettingsSection();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showWeatherDialog() {
        CharSequence[] items = new CharSequence[]{
                getString(R.string.weather_auto), getString(R.string.weather_city),
                getString(R.string.weather_coords), getString(R.string.weather_refresh)
        };
        new AlertDialog.Builder(this).setTitle(R.string.weather_settings)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            prefs.edit().putString(KEY_WEATHER_MODE, "auto").apply();
                            loadWeather(true);
                        } else if (which == 1) {
                            showCityPicker();
                        } else if (which == 2) {
                            showCoordsInput();
                        } else {
                            loadWeather(true);
                        }
                    }
                }).show();
    }

    private void showCityPicker() {
        new AlertDialog.Builder(this).setTitle(R.string.weather_city)
                .setItems(R.array.weather_cities, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        String[] coords = getResources().getStringArray(R.array.weather_city_slugs);
                        String[] cities = getResources().getStringArray(R.array.weather_cities);
                        prefs.edit().putString(KEY_WEATHER_MODE, "city")
                                .putString(KEY_WEATHER_VALUE, coords[which])
                                .putString(KEY_WEATHER_LABEL, cities[which]).apply();
                        loadWeather(true);
                    }
                }).show();
    }

    private void showCoordsInput() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setHint("55.75, 37.61");
        input.setText(prefs.getString(KEY_WEATHER_VALUE, ""));
        new AlertDialog.Builder(this).setTitle(R.string.weather_coords).setView(input)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        prefs.edit().putString(KEY_WEATHER_MODE, "coords")
                                .putString(KEY_WEATHER_VALUE, input.getText().toString().trim())
                                .putString(KEY_WEATHER_LABEL, getString(R.string.lgt_166)).apply();
                        loadWeather(true);
                    }
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private void startWeatherRefresh() {
        handler.removeCallbacks(weatherRefreshTick);
        handler.postDelayed(weatherRefreshTick, 30L * 60L * 1000L);
        if (netCallback == null) {
            try {
                final ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) {
                    netCallback = new ConnectivityManager.NetworkCallback() {
                        @Override public void onAvailable(android.net.Network network) {
                            if (System.currentTimeMillis() - lastWeatherFetchMs > 10L * 60L * 1000L) {
                                loadWeather();
                            }
                        }
                    };
                    cm.registerDefaultNetworkCallback(netCallback);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private void stopWeatherRefresh() {
        handler.removeCallbacks(weatherRefreshTick);
        if (netCallback != null) {
            try {
                ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) cm.unregisterNetworkCallback(netCallback);
            } catch (Exception ignored) {
            }
            netCallback = null;
        }
    }

    private void loadWeather() {
        loadWeather(false);
    }

    private void loadWeather(final boolean force) {
        lastWeatherFetchMs = System.currentTimeMillis();
        new Thread(new Runnable() {
            @Override public void run() {
                String mode = prefs.getString(KEY_WEATHER_MODE, "auto");
                String coords = prefs.getString(KEY_WEATHER_VALUE, "");
                String label = prefs.getString(KEY_WEATHER_LABEL, "");

                if ("auto".equals(mode) || force && coords.length() == 0) {
                    String[] place = fetchPlace();
                    if (place != null) {
                        coords = place[0];
                        label = place[1];
                        prefs.edit().putString(KEY_WEATHER_VALUE, coords)
                                .putString(KEY_WEATHER_LABEL, label).apply();
                    }
                }
                if (coords.length() == 0 || !validCoords(coords)) {
                    coords = "59.9311,30.3609";
                    label = getString(R.string.lgt_167);
                }
                if (label.length() == 0) label = autoLabelForCoords(coords);
                label = localizeCity(label);

                String json = fetchUrl(buildWeatherUrl(coords));
                final boolean fresh = json != null && json.length() > 50;
                if (!fresh) {
                    if (force) {
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                Toast.makeText(MainActivity.this, getString(R.string.lgt_168), Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                    json = prefs.getString(KEY_WEATHER_CACHE, "");
                } else {
                    prefs.edit().putString(KEY_WEATHER_CACHE, json).apply();
                }

                if (json != null && json.length() > 50) {
                    final WeatherData data = parseWeather(json, label);
                    
                    
                    runOnUiThread(new Runnable() {
                        @Override public void run() { updateWeatherViews(data); }
                    });
                } else {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            weatherCondition.setText(R.string.weather_unknown);
                        }
                    });
                }
            }
        }).start();
    }

    private String[] fetchPlace() {
        final long deadline = System.currentTimeMillis() + 10000L;
        String raw = fetchUrl("https://ipapi.co/json/");
        if (raw != null) {
            try {
                JSONObject jo = new JSONObject(raw);
                double lat = jo.getDouble("latitude");
                double lon = jo.getDouble("longitude");
                return new String[]{lat + "," + lon, normalizeCity(jo.optString("city", ""), lat, lon)};
            } catch (Exception ignored) {}
        }
        if (System.currentTimeMillis() > deadline) return null;
        raw = fetchUrl("https://ipwho.is/?fields=success,latitude,longitude,city");
        if (raw != null) {
            try {
                JSONObject jo = new JSONObject(raw);
                if (jo.optBoolean("success", false)) {
                    double lat = jo.getDouble("latitude");
                    double lon = jo.getDouble("longitude");
                    return new String[]{lat + "," + lon, normalizeCity(jo.optString("city", ""), lat, lon)};
                }
            } catch (Exception ignored) {}
        }
        if (System.currentTimeMillis() > deadline) return null;
        raw = fetchUrl("https://ipinfo.io/json");
        if (raw != null) {
            try {
                JSONObject jo = new JSONObject(raw);
                String[] loc = jo.optString("loc", "").split(",");
                if (loc.length == 2) {
                    double lat = Double.parseDouble(loc[0].trim());
                    double lon = Double.parseDouble(loc[1].trim());
                    return new String[]{lat + "," + lon, normalizeCity(jo.optString("city", ""), lat, lon)};
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private String normalizeCity(String city, double lat, double lon) {
        if (lat > 59.7 && lat < 60.1 && lon > 30.0 && lon < 30.8) return getString(R.string.lgt_167);
        if (lat > 55.5 && lat < 56.0 && lon > 37.3 && lon < 37.9) return getString(R.string.lgt_169);
        if (city == null || city.length() == 0 || "unknown".equalsIgnoreCase(city)) return getString(R.string.lgt_170);
        if ("Saint Petersburg".equalsIgnoreCase(city) || "Санкт-Петербург".equals(city)) {
            return getString(R.string.lgt_167);
        }
        if ("Moscow".equalsIgnoreCase(city) || "Москва".equals(city)) {
            return getString(R.string.lgt_169);
        }
        return city;
    }

    private String localizeCity(String value) {
        if (value == null) return getString(R.string.lgt_170);
        if ("Санкт-Петербург".equals(value) || "Saint Petersburg".equalsIgnoreCase(value)) {
            return getString(R.string.lgt_167);
        }
        if ("Москва".equals(value) || "Moscow".equalsIgnoreCase(value)) {
            return getString(R.string.lgt_169);
        }
        if ("Координаты".equals(value) || "Coordinates".equalsIgnoreCase(value)) {
            return getString(R.string.lgt_166);
        }
        return value;
    }

    private String autoLabelForCoords(String coords) {
        String[] p = coords.split(",");
        if (p.length != 2) return getString(R.string.lgt_170);
        try {
            return normalizeCity("", Double.parseDouble(p[0].trim()), Double.parseDouble(p[1].trim()));
        } catch (Exception e) {
            return getString(R.string.lgt_170);
        }
    }

    private boolean validCoords(String coords) {
        String[] p = coords.split(",");
        if (p.length != 2) return false;
        try {
            double lat = Double.parseDouble(p[0].trim());
            double lon = Double.parseDouble(p[1].trim());
            return lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180;
        } catch (Exception e) {
            return false;
        }
    }

    private String buildWeatherUrl(String coords) {
        String[] p = coords.split(",");
        String lat = p.length > 0 ? p[0].trim() : "55.7558";
        String lon = p.length > 1 ? p[1].trim() : "37.6173";
        return "https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                + "&current=temperature_2m,weather_code,apparent_temperature"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
                + "&timezone=auto&forecast_days=7";
    }

    private String fetchUrl(String urlString) {
        return fetchUrl(urlString, 1000000);
    }

    private String fetchUrl(String urlString, int limit) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            int status = conn.getResponseCode();
            BufferedReader reader = new BufferedReader(new InputStreamReader(
                    status >= 400 ? conn.getErrorStream() : conn.getInputStream(), "UTF-8"));
            if (status >= 400) return null;
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null && sb.length() < limit) sb.append(line);
            reader.close();
            conn.disconnect();
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private WeatherData parseWeather(String json, String label) {
        WeatherData d = new WeatherData();
        try {
            JSONObject root = new JSONObject(json);
            JSONObject current = root.getJSONObject("current");
            JSONObject daily = root.getJSONObject("daily");
            int nowCode = current.optInt("weather_code", 0);
            if (nowCode >= 95) d.kind = WeatherFxView.THUNDER;
            else if ((nowCode >= 51 && nowCode <= 67) || (nowCode >= 80 && nowCode <= 82)) d.kind = WeatherFxView.RAIN;
            else if ((nowCode >= 71 && nowCode <= 77) || nowCode == 85 || nowCode == 86) d.kind = WeatherFxView.SNOW;
            else if (nowCode == 45 || nowCode == 48) d.kind = WeatherFxView.FOG;
            else if (nowCode == 0 || nowCode == 1) d.kind = WeatherFxView.SUN;
            else if (nowCode == 2 || nowCode == 3) d.kind = WeatherFxView.CLOUD;
            d.icon = weatherIcon(nowCode);
            d.temp = String.valueOf(Math.round(current.optDouble("temperature_2m", 0)));
            d.condition = weatherText(nowCode);

            JSONArray max = daily.getJSONArray("temperature_2m_max");
            JSONArray min = daily.getJSONArray("temperature_2m_min");
            JSONArray codes = daily.getJSONArray("weather_code");
            JSONArray rain = daily.optJSONArray("precipitation_probability_max");
            JSONArray times = daily.getJSONArray("time");

            if (max.length() > 0) d.high = String.valueOf(Math.round(max.optDouble(0, 0)));
            if (min.length() > 0) d.low = String.valueOf(Math.round(min.optDouble(0, 0)));

            int count = Math.min(7, Math.min(max.length(), Math.min(min.length(), codes.length())));
            for (int i = 0; i < count; i++) {
                String day;
                try {
                    Date date = isoFormat.parse(times.getString(i));
                    day = shortDayFormat.format(date);
                    day = L.capitalize(day);
                } catch (Exception e) {
                    day = times.getString(i).substring(5);
                }
                d.days.add(day);
                d.icons.add(weatherIcon(codes.optInt(i, 0)));
                d.highs.add(String.valueOf(Math.round(max.optDouble(i, 0))));
                d.lows.add(String.valueOf(Math.round(min.optDouble(i, 0))));
                d.rain.add(rain == null ? "0" : String.valueOf(rain.optInt(i, 0)));
            }
            d.location = (label == null || label.length() == 0) ? getString(R.string.lgt_170) : label;
        } catch (Exception e) {
            d.condition = getString(R.string.weather_unknown);
        }
        return d;
    }

    private String weatherIcon(int code) {
        if (code == 0) return "☀";
        if (code == 1 || code == 2) return "🌤";
        if (code == 3) return "☁";
        if (code == 45 || code == 48) return "🌫";
        if (code >= 51 && code <= 57) return "🌦";
        if (code >= 61 && code <= 67) return "🌧";
        if (code >= 71 && code <= 77) return "🌨";
        if (code >= 80 && code <= 82) return "🌧";
        if (code >= 85 && code <= 86) return "🌨";
        if (code >= 95) return "⛈";
        return "☁";
    }

    private String weatherText(int code) {
        if (code == 0) return getString(R.string.lgt_171);
        if (code == 1) return getString(R.string.lgt_172);
        if (code == 2) return getString(R.string.lgt_173);
        if (code == 3) return getString(R.string.lgt_174);
        if (code == 45 || code == 48) return getString(R.string.lgt_005);
        if (code >= 51 && code <= 57) return getString(R.string.lgt_175);
        if (code >= 61 && code <= 67) return getString(R.string.lgt_002);
        if (code >= 71 && code <= 77) return getString(R.string.lgt_001);
        if (code >= 80 && code <= 82) return getString(R.string.lgt_176);
        if (code >= 85 && code <= 86) return getString(R.string.lgt_177);
        if (code >= 95) return getString(R.string.lgt_006);
        return getString(R.string.lgt_004);
    }

    private void applyVolume(int target) {
        if (audioManager == null) return;
        int current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        int delta = target - current;
        if (delta == 0) return;
        int direction = delta > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        int steps = Math.min(Math.abs(delta), 15);
        for (int i = 0; i < steps; i++) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0);
        }
    }

    
    private String homeLayout() {
        return prefs.getString(KEY_HOME_LAYOUT, "cinematic");
    }

    private void applyHomeLayout() {
        String nextLayout = homeLayout();
        boolean changed = appliedHomeLayout != null && !appliedHomeLayout.equals(nextLayout);
        applyHomeVisibility();
        applyWeatherStyle();
        applyAdaptiveGlass();
        requestHomeLayout();
        appliedHomeLayout = nextLayout;
        if (changed && AnimPolicy.enabled(this) && rootView != null) {
            rootView.post(() -> animateHomeLayoutTransition(nextLayout));
        }
    }

    private void animateHomeLayoutTransition(String layout) {
        View[] views = "control_center".equals(layout)
                ? new View[]{centerBlock, weatherPanel, homeControlPanel}
                : "islands".equals(layout)
                ? new View[]{centerBlock, weatherPanel, favoritesScroll, topButtons}
                : new View[]{centerBlock, weatherPanel, favoritesScroll};
        long duration = AnimPolicy.duration(this, 220L);
        for (int i = 0; i < views.length; i++) {
            View view = views[i];
            if (view == null || view.getVisibility() != View.VISIBLE) continue;
            view.animate().cancel();
            view.setTranslationY(dpToPx(12));
            view.setAlpha(.72f);
            view.animate().translationY(0f).alpha(1f).setDuration(duration)
                    .setStartDelay("islands".equals(layout) ? i * 55L : 0L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
    }

    private int dockPaddingPx() {
        return Math.max(dpToPx(10), Math.round(dpToPx(14) * dockSizeDp() / 66f));
    }

    private int measureHome(View view, int width, boolean exactWidth) {
        if (view == null || view.getVisibility() == View.GONE) return 0;
        view.measure(View.MeasureSpec.makeMeasureSpec(Math.max(1, width),
                        exactWidth ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return view.getMeasuredHeight();
    }

    private void placeHome(View view, HomeComposition.Box box, boolean scale) {
        if (view == null || view.getVisibility() == View.GONE || box.width <= 0 || box.height <= 0) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) view.getLayoutParams();
        int gravity = Gravity.TOP | Gravity.LEFT;
        if (lp.gravity != gravity || lp.width != box.width || lp.height != box.height
                || lp.leftMargin != box.x || lp.topMargin != box.y || lp.rightMargin != 0 || lp.bottomMargin != 0
                || lp.getMarginStart() != box.x || lp.getMarginEnd() != 0) {
            lp.gravity = gravity;
            lp.width = box.width;
            lp.height = box.height;
            lp.setMargins(box.x, box.y, 0, 0);
            lp.setMarginStart(box.x);
            lp.setMarginEnd(0);
            view.setLayoutParams(lp);
        }
        if (scale) {
            view.setPivotX(0f);
            view.setPivotY(0f);
            view.setScaleX(box.scale);
            view.setScaleY(box.scale);
        }
    }

    private void layoutHomeContent() {
        if (centerBlock == null || weatherPanel == null || favoritesScroll == null) return;
        int width = safeContentWidth();
        int height = safeContentHeight();
        if (width <= 0 || height <= 0) return;
        int gap = Math.min(dpToPx(20), Math.max(1, height / 24));
        int edge = Math.min(dpToPx(32), Math.max(1, width / 24));
        String layout = homeLayout();
        boolean customPositions = prefs.getBoolean("home_layout_custom_positions", false);
        boolean customCards = "islands".equals(layout) || customPositions;
        int focusRoom = dpToPx(12);
        int top = focusRoom;
        int usableW = Math.max(1, width - focusRoom * 2);

        int controlsH = measureHome(topButtons, usableW, false);
        int controlsW = controlsH == 0 ? 0 : topButtons.getMeasuredWidth();
        if (controlsH > 0) {
            if (!customCards) {
                placeHome(topButtons, HomeComposition.fit(focusRoom, top, usableW, controlsH,
                        controlsW, controlsH, 1f, 1f, 0f, 0, 0), true);
            }
            top += controlsH + gap;
        }
        int islandH = measureHome(dynamicIsland, usableW, false);
        if (islandH > 0) {
            int islandW = dynamicIsland.getMeasuredWidth();
            boolean sameRow = controlsH > 0 && islandW + 2 * controlsW + 3 * gap <= usableW;
            int islandY = sameRow ? focusRoom : top;
            placeHome(dynamicIsland, HomeComposition.fit(focusRoom, islandY, usableW, islandH,
                    islandW, islandH, 1f, .5f, 0f, 0, 0), false);
            top = sameRow ? Math.max(top, islandY + islandH + gap) : islandY + islandH + gap;
        }

        int dockPx = dpToPx(dockSizeDp());
        int labelRoom = prefs.getBoolean(KEY_DOCK_LABELS, false)
                ? Math.round(dpToPx(54) * dockSizeDp() / 66f) + dpToPx(12) : dpToPx(10);
        int dockHeight = dockPx + 2 * dockPaddingPx() + labelRoom + dpToPx(6);
        int maxBottom = Math.max(0, height - top - dockHeight - Math.min(dpToPx(180), height / 3) - gap);
        int dockBottom = Math.min(dpToPx(dockBottomDp()), maxBottom);
        if (!customCards) {
            FrameLayout.LayoutParams dock = (FrameLayout.LayoutParams) favoritesScroll.getLayoutParams();
            int dockGravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            if (dock.gravity != dockGravity || dock.height != dockHeight || dock.width != -1
                    || dock.bottomMargin != dockBottom || dock.topMargin != 0
                    || dock.leftMargin != 0 || dock.rightMargin != 0) {
                dock.gravity = dockGravity;
                dock.width = ViewGroup.LayoutParams.MATCH_PARENT;
                dock.height = dockHeight;
                dock.setMargins(0, 0, 0, dockBottom);
                dock.setMarginStart(0);
                dock.setMarginEnd(0);
                favoritesScroll.setLayoutParams(dock);
            }
        }
        if (favoritesScroll.getPaddingTop() != labelRoom) {
            favoritesScroll.setPadding(favoritesScroll.getPaddingLeft(), labelRoom,
                    favoritesScroll.getPaddingRight(), 0);
        }
        int layoutDockBottom = Math.min(dpToPx(36), Math.max(0, height - dockHeight - top - gap));
        int bottom = Math.max(top + 1, height - dockHeight - layoutDockBottom - gap);

        if (customCards) {
            int[] controlsCell = getCell(0);
            int controlsWidth = topButtons == null ? 0 : topButtons.getMeasuredWidth();
            int controlsHeight = topButtons == null ? 0 : topButtons.getMeasuredHeight();
            if (controlsWidth > 0 && controlsHeight > 0) {
                int cx = Math.round((controlsCell[0] + .5f) * width / GRID_COLS);
                int cy = Math.round((controlsCell[1] + .5f) * height / GRID_ROWS);
                int left = Math.max(0, Math.min(width - controlsWidth, cx - controlsWidth / 2));
                int y = Math.max(0, Math.min(height - controlsHeight, cy - controlsHeight / 2));
                placeHome(topButtons,
                        new HomeComposition.Box(left, y, controlsWidth, controlsHeight, 1f), false);
            }
            int[] dockCell = getCell(3);
            int dockWidth = Math.max(dpToPx(480), width * TILE_W[3] / GRID_COLS);
            dockWidth = Math.min(width, dockWidth);
            int dockCenterX = Math.round((dockCell[0] + .5f) * width / GRID_COLS);
            int dockCenterY = Math.round((dockCell[1] + .5f) * height / GRID_ROWS);
            int dockX = Math.max(0, Math.min(width - dockWidth, dockCenterX - dockWidth / 2));
            int dockY = Math.max(0, Math.min(height - dockHeight, dockCenterY - dockHeight / 2));
            placeHome(favoritesScroll,
                    new HomeComposition.Box(dockX, dockY, dockWidth, dockHeight, 1f), false);
            if (favoritesScroll instanceof android.widget.HorizontalScrollView) {
                ((android.widget.HorizontalScrollView) favoritesScroll).setFillViewport(true);
            }
            if (favoritesContainer != null) {
                favoritesContainer.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
            }
        } else if (favoritesScroll instanceof android.widget.HorizontalScrollView) {
            ((android.widget.HorizontalScrollView) favoritesScroll).setFillViewport(false);
            if (favoritesContainer != null) favoritesContainer.setGravity(Gravity.CENTER_VERTICAL);
        }

        int clockGravity = Gravity.TOP | (("cinematic".equals(layout)
                || "control_center".equals(layout) || "islands".equals(layout))
                ? Gravity.CENTER_HORIZONTAL : Gravity.START);
        if (((LinearLayout) centerBlock).getGravity() != clockGravity) {
            ((LinearLayout) centerBlock).setGravity(clockGravity);
        }
        int clockH = 0;
        int clockW = 0;
        if (centerBlock.getVisibility() != View.GONE) {
            centerBlock.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            clockH = centerBlock.getMeasuredHeight();
            clockW = centerBlock.getMeasuredWidth();
        }
        String weatherStyle = prefs.getString(KEY_WEATHER_STYLE, "card");
        int weatherW = dpToPx("line".equals(weatherStyle) ? 340 : 280);
        int weatherH = measureHome(weatherPanel, weatherW, true);
        if (weatherH == 0) weatherW = 0;
        float weatherScale = Math.max(75, Math.min(90, prefs.getInt(KEY_WEATHER_SIZE, 100))) / 100f;
        int clockDx = 0;
        int clockDy = dpToPx(centerOffsetDp());
        int weatherDx = dpToPx(prefs.getInt(KEY_WEATHER_OFFSET, 34) - 34);
        int weatherDy = dpToPx(weatherYDp());
        if (prefs.getBoolean("home_layout_custom_positions", false)) {
            HomeComposition.Box[] defaults = HomeComposition.arrange(layout, width, top, bottom, edge, gap,
                    clockW, clockH, weatherW, weatherH, weatherScale, 0, 0, 0, 0);
            int[] clockCell = getCell(1);
            int[] weatherCell = getCell(2);
            clockDx += Math.round((clockCell[0] + .5f) * width / GRID_COLS)
                    - (defaults[0].x + defaults[0].right()) / 2;
            clockDy += Math.round((clockCell[1] + .5f) * height / GRID_ROWS)
                    - (defaults[0].y + defaults[0].bottom()) / 2;
            weatherDx += Math.round((weatherCell[0] + .5f) * width / GRID_COLS)
                    - (defaults[1].x + defaults[1].right()) / 2;
            weatherDy += Math.round((weatherCell[1] + .5f) * height / GRID_ROWS)
                    - (defaults[1].y + defaults[1].bottom()) / 2;
        }
        HomeComposition.Box[] boxes = HomeComposition.arrange(layout, width, top, bottom, edge, gap,
                clockW, clockH, weatherW, weatherH, weatherScale, clockDx, clockDy, weatherDx, weatherDy);
        placeHome(centerBlock, boxes[0], true);
        placeHome(weatherPanel, boxes[1], true);

        if ("control_center".equals(layout) && homeControlPanel != null
                && homeControlPanel.getVisibility() == View.VISIBLE) {
            int panelW = Math.min(dpToPx(360), Math.max(dpToPx(280), width / 3));
            int panelH = measureHome(homeControlPanel, panelW, true);
            if (panelH > 0) {
                int panelRoomH = Math.max(1, bottom - top);
                HomeComposition.Box panel = HomeComposition.fit(width - edge - panelW, top,
                        panelW, panelRoomH, panelW, panelH, 1f, 1f, .22f, 0, 0);
                placeHome(homeControlPanel, panel, false);
            }
        }
    }

    private void applyHomeStyle() {
        ensureWeatherFx();
        applyWeatherFx();
        applyHomeVisibility();
        syncWeatherPanelBelowClock();
        rootView.post(new Runnable() {
            @Override public void run() { applyHomeLayout(); }
        });
    }

    private void applyWeatherStyle() {
        String style = prefs.getString(KEY_WEATHER_STYLE, "card");
        if (weatherLine == null || weatherCard == null || weatherStrip == null) return;
        weatherLine.setVisibility("line".equals(style) ? View.VISIBLE : View.GONE);
        weatherCard.setVisibility("card".equals(style) ? View.VISIBLE : View.GONE);
        weatherStrip.setVisibility("strip".equals(style) ? View.VISIBLE : View.GONE);
        
        applyWeatherLayout();

    }

    private void showWeatherStyleDialog() {
        final String[] values = {"line", "card", "strip"};
        final String[] labels = {getString(R.string.lgt_056), getString(R.string.lgt_058), getString(R.string.lgt_057)};
        String cur = prefs.getString(KEY_WEATHER_STYLE, "card");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dpToPx(18), dpToPx(16), dpToPx(18), dpToPx(12));
        root.setBackgroundResource(R.drawable.dialog_preview_panel);

        TextView head = new TextView(this);
        head.setText(getString(R.string.lgt_070));
        head.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20);
        head.setTextColor(0xFFF5FAFF);
        head.setTypeface(null, Typeface.BOLD);
        head.setPadding(dpToPx(4), 0, 0, dpToPx(10));
        root.addView(head);

        
        final FrameLayout preview = new FrameLayout(this);
        int ph = dpToPx(172);
        LinearLayout.LayoutParams pvlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ph);
        pvlp.bottomMargin = dpToPx(12);
        preview.setLayoutParams(pvlp);
        Drawable wp = applyBackgroundDrawable();
        if (wp != null) preview.setBackground(wp);
        else preview.setBackgroundColor(0xFF141820);
        final View pv = LayoutInflater.from(this).inflate(R.layout.weather_panel, null);
        pv.setFocusable(false);
        pv.setClickable(false);
        FrameLayout.LayoutParams pvp = new FrameLayout.LayoutParams(
                dpToPx(350), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        preview.addView(pv, pvp);
        root.addView(preview);
        populateWeatherPreview(pv);

        final View pvLine = pv.findViewById(R.id.weatherLine);
        final View pvCard = pv.findViewById(R.id.weatherCard);
        final View pvStrip = pv.findViewById(R.id.weatherStrip);

        final View[] rows = new View[values.length];
        final AlertDialog[] holder = new AlertDialog[1];
        for (int i = 0; i < values.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dpToPx(14), dpToPx(11), dpToPx(14), dpToPx(11));
            row.setFocusable(true);
            row.setClickable(true);
            row.setBackgroundResource(R.drawable.settings_row_bg);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dpToPx(2);
            row.setLayoutParams(rlp);
            TextView tv = new TextView(this);
            tv.setText(labels[i]);
            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
            tv.setTextColor(0xFFF5FAFF);
            row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            ImageView mark = new ImageView(this);
            mark.setImageResource(R.drawable.ic_row_chev);
            mark.setColorFilter(0xFFFFFFFF);
            mark.setVisibility(cur.equals(values[i]) ? View.VISIBLE : View.INVISIBLE);
            row.addView(mark, new LinearLayout.LayoutParams(dpToPx(16), dpToPx(16)));
            row.setTag(mark);
            rows[i] = row;
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    prefs.edit().putString(KEY_WEATHER_STYLE, values[idx]).apply();
                    applyWeatherStyle();
                    for (int j = 0; j < rows.length; j++) {
                        ((ImageView) rows[j].getTag()).setVisibility(j == idx ? View.VISIBLE : View.INVISIBLE);
                    }
                    pvLine.setVisibility("line".equals(values[idx]) ? View.VISIBLE : View.GONE);
                    pvCard.setVisibility("card".equals(values[idx]) ? View.VISIBLE : View.GONE);
                    pvStrip.setVisibility("strip".equals(values[idx]) ? View.VISIBLE : View.GONE);
                    refreshSettingsSection();
                }
            });
            root.addView(row);
        }

        Button done = new Button(this);
        done.setText(getString(R.string.lgt_122));
        done.setTextColor(0xFFFFFFFF);
        done.setBackgroundResource(R.drawable.settings_nav_active);
        done.setPadding(dpToPx(20), dpToPx(8), dpToPx(20), dpToPx(8));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.END;
        blp.topMargin = dpToPx(8);
        root.addView(done, blp);

        final AlertDialog dialog = new AlertDialog.Builder(this).setView(root).create();
        holder[0] = dialog;
        lastModalDialog = dialog;
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) { refreshSettingsSection(); }
        });

        int start = 1;
        for (int i = 0; i < values.length; i++) if (values[i].equals(cur)) start = i;
        pvLine.setVisibility("line".equals(cur) ? View.VISIBLE : View.GONE);
        pvCard.setVisibility("card".equals(cur) ? View.VISIBLE : View.GONE);
        pvStrip.setVisibility("strip".equals(cur) ? View.VISIBLE : View.GONE);
        final int focusIdx = start;
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface d) {
                focusRowLater(rows[focusIdx]);
            }
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
            lp.width = dpToPx(420);
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            dialog.getWindow().setAttributes(lp);
        }
        focusRowLater(rows[focusIdx]);
    }

    
    private void populateWeatherPreview(View pv) {
        WeatherData d = lastWeather;
        String icon = d != null ? d.icon : "☀";
        String temp = d != null ? d.temp + "°" : "-3°";
        String cond = d != null ? d.condition : getString(R.string.lgt_180);
        String loc = d != null ? d.location : getString(R.string.lgt_167);
        String high = d != null ? d.high : "0";
        String low = d != null ? d.low : "-5";
        setTextIfFound(pv, R.id.weatherIcon, icon);
        setTextIfFound(pv, R.id.weatherTemp, temp);
        setTextIfFound(pv, R.id.weatherCondition, cond);
        setTextIfFound(pv, R.id.weatherHighLow, getString(R.string.lgt_181) + high + getString(R.string.lgt_182) + low + "°");
        setTextIfFound(pv, R.id.weatherLocation, loc);
        setTextIfFound(pv, R.id.lineIcon, icon);
        setTextIfFound(pv, R.id.lineTemp, temp);
        setTextIfFound(pv, R.id.lineText, cond);
        setTextIfFound(pv, R.id.lineLocation, loc + getString(R.string.lgt_178) + high + getString(R.string.lgt_179) + low + "°");

        LinearLayout stripRow = (LinearLayout) pv.findViewById(R.id.weatherStripRow);
        if (stripRow != null) {
            stripRow.removeAllViews();
            String[] days = {getString(R.string.lgt_183), getString(R.string.lgt_184), getString(R.string.lgt_185), getString(R.string.lgt_186)};
            String[] icons = {"☀", "☁", "🌧", "❄"};
            String[] temps = {high + "°", "-1°", "-2°", low + "°"};
            if (d != null && !d.days.isEmpty()) {
                for (int i = 0; i < Math.min(4, d.days.size()); i++) {
                    days[i] = d.days.get(i);
                    if (i < d.icons.size()) icons[i] = d.icons.get(i);
                    if (i < d.highs.size()) temps[i] = d.highs.get(i) + "°";
                }
            }
            for (int i = 0; i < 4; i++) {
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                TextView day = new TextView(this);
                day.setText(days[i]);
                day.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11);
                day.setTextColor(0xB3FFFFFF);
                day.setGravity(Gravity.CENTER_HORIZONTAL);
                TextView ic = new TextView(this);
                ic.setText(icons[i]);
                ic.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
                ic.setTextColor(0xFFFFFFFF);
                ic.setGravity(Gravity.CENTER_HORIZONTAL);
                TextView tp = new TextView(this);
                tp.setText(temps[i]);
                tp.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
                tp.setTextColor(0xFFFFFFFF);
                tp.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.addView(day);
                cell.addView(ic);
                cell.addView(tp);
                stripRow.addView(cell);
            }
        }
    }

    
    private void focusRowLater(final View row) {
        if (row == null) return;
        Runnable r = new Runnable() {
            @Override public void run() {
                if (row.isAttachedToWindow() && !row.isFocused()) {
                    
                    
                    row.requestFocusFromTouch();
                    if (!row.isFocused()) row.requestFocus();
                }
            }
        };
        row.post(r);
        row.postDelayed(r, 160);
        row.postDelayed(r, 340);
        row.postDelayed(r, 650);
        row.postDelayed(r, 1100);
    }

    private void setTextIfFound(View root, int id, String text) {
        TextView tv = (TextView) root.findViewById(id);
        if (tv != null) tv.setText(text);
    }

    private void updateWeatherViews(WeatherData d) {
        lastWeather = d;
        weatherIcon.setText(d.icon);
        weatherTemp.setText(d.temp + "°");
        weatherCondition.setText(d.condition);
        weatherHighLow.setText(getString(R.string.lgt_181) + d.high + getString(R.string.lgt_182) + d.low + "°");
        weatherLocation.setText(d.location);
        lineIcon.setText(d.icon);
        lineTemp.setText(d.temp + "°");
        lineText.setText(d.condition);
        lineLocation.setText(d.location + getString(R.string.lgt_178) + d.high + getString(R.string.lgt_179) + d.low + "°");

        weatherStripRow.removeAllViews();
        int count = Math.min(4, d.days.size());
        for (int i = 0; i < count; i++) {
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView day = new TextView(this);
            day.setText(d.days.get(i));
            day.setTextColor(weatherColorHighLow);
            day.setTextSize(11f);
            day.setGravity(Gravity.CENTER);

            TextView icon = new TextView(this);
            icon.setText(i < d.icons.size() ? d.icons.get(i) : d.icon);
            icon.setTextSize(17f);
            icon.setTextColor(weatherColorIcon);
            icon.setGravity(Gravity.CENTER);

            TextView hi = new TextView(this);
            hi.setText((i < d.highs.size() ? d.highs.get(i) : d.high) + "°");
            hi.setTextColor(weatherColorTemp);
            hi.setTextSize(13f);
            hi.setGravity(Gravity.CENTER);

            cell.addView(day);
            cell.addView(icon);
            cell.addView(hi);
            weatherStripRow.addView(cell);
        }
        applyWeatherFx();
        updateAmbientWeather();
    }

    private void showFavoritesDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_favorites, null);
        final LinearLayout list = (LinearLayout) view.findViewById(R.id.favManagerList);

        final AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();
        for (int i = 0; i < apps.size(); i++) {
            final AppInfo app = apps.get(i);
            View row = LayoutInflater.from(this).inflate(R.layout.fav_manager_item, null);
            ((ImageView) row.findViewById(R.id.favItemIcon)).setImageDrawable(app.icon);
            ((TextView) row.findViewById(R.id.favItemLabel)).setText(app.label);
            final CheckBox check = (CheckBox) row.findViewById(R.id.favItemCheck);
            check.setChecked(favorites.contains(app.key));
            check.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton button, boolean isChecked) {
                    if (isChecked) favorites.add(app.key); else favorites.remove(app.key);
                    saveFavorites();
                    renderFavorites();
                }
            });
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { check.toggle(); }
            });
            list.addView(row);
        }
        dialog.show();
    }

    private void showHideAppDialog() {
        final List<AppInfo> visible = new ArrayList<AppInfo>();
        for (AppInfo app : apps) {
            if (!hidden.contains(app.key)) visible.add(app);
        }
        if (visible.isEmpty()) return;
        final CharSequence[] names = new CharSequence[visible.size()];
        for (int i = 0; i < visible.size(); i++) names[i] = visible.get(i).label;
        new AlertDialog.Builder(this).setTitle(R.string.hide_app)
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        AppInfo app = visible.get(which);
                        hidden.add(app.key);
                        saveHidden();
                        Toast.makeText(MainActivity.this, R.string.app_hidden, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showRestoreHiddenDialog() {
        final List<AppInfo> hiddenApps = new ArrayList<AppInfo>();
        for (AppInfo app : apps) {
            if (hidden.contains(app.key)) hiddenApps.add(app);
        }
        if (hiddenApps.isEmpty()) {
            Toast.makeText(this, R.string.no_hidden_apps, Toast.LENGTH_SHORT).show();
            return;
        }
        final CharSequence[] names = new CharSequence[hiddenApps.size()];
        for (int i = 0; i < hiddenApps.size(); i++) names[i] = hiddenApps.get(i).label;
        new AlertDialog.Builder(this).setTitle(R.string.restore_hidden)
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        AppInfo app = hiddenApps.get(which);
                        hidden.remove(app.key);
                        saveHidden();
                        Toast.makeText(MainActivity.this, R.string.app_restored, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private Drawable copyAppIcon(Drawable icon) {
        if (icon == null) return getPackageManager().getDefaultActivityIcon();
        Drawable.ConstantState state = icon.getConstantState();
        return state == null ? icon : state.newDrawable(getResources()).mutate();
    }

    private void showAppsGrid() {
        if (appsDialog != null && appsDialog.isShowing()) return;
        if (!appsLoaded && appsLoading) {
            appsCallbacks.add(() -> {
                if (activityResumed) showAppsGrid();
            });
            return;
        }
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_apps_grid, null);
        GridView grid = view.findViewById(R.id.appsGrid);
        TextView count = view.findViewById(R.id.appsCount);
        TextView empty = view.findViewById(R.id.appsEmpty);
        View hint = view.findViewById(R.id.appsHint);
        View[] chips = {view.findViewById(R.id.appsFilterAll),
                view.findViewById(R.id.appsFilterFavorites), view.findViewById(R.id.appsFilterRecent)};
        AppGridModel.Filter[] filters = AppGridModel.Filter.values();
        List<AppInfo> visible = new ArrayList<>();
        int maxW = getResources().getDisplayMetrics().widthPixels - dpToPx(48);
        int dialogW = Math.min(maxW, dpToPx(900));
        int columns = Math.max(2, Math.min(6, (dialogW - dpToPx(32)) / dpToPx(132)));
        grid.setNumColumns(columns);

        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return visible.size(); }
            @Override public Object getItem(int position) { return visible.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                View tile = convertView != null ? convertView
                        : LayoutInflater.from(MainActivity.this).inflate(R.layout.app_tile, parent, false);
                AppInfo app = visible.get(position);
                boolean favorite = favorites.contains(app.key);
                ((ImageView) tile.findViewById(R.id.appTileIcon)).setImageDrawable(copyAppIcon(app.icon));
                ((TextView) tile.findViewById(R.id.appTileLabel)).setText(app.label);
                tile.findViewById(R.id.appTileFavorite).setVisibility(favorite ? View.VISIBLE : View.GONE);
                tile.setContentDescription(getString(favorite
                        ? R.string.apps_open_favorite : R.string.lgt_245, app.label));
                appArtwork.bind(tile.findViewById(R.id.appTileBanner),
                        app.launchIntent.getComponent(), app.tvApp);
                return tile;
            }
        };
        grid.setAdapter(adapter);
        grid.setEmptyView(empty);

        Runnable refresh = () -> {
            int previous = grid.getSelectedItemPosition();
            String key = appGridSelections.get(appsFilter);
            visible.clear();
            visible.addAll(AppGridModel.select(apps, favorites, hidden, appsFilter,
                    prefs.getString(KEY_APP_SORT, "name")));
            for (int i = 0; i < chips.length; i++) {
                chips[i].setSelected(filters[i] == appsFilter);
                chips[i].setNextFocusDownId(visible.isEmpty() ? View.NO_ID : grid.getId());
            }
            View activeChip = chips[appsFilter.ordinal()];
            grid.setNextFocusUpId(activeChip.getId());
            count.setText(getResources().getQuantityString(
                    R.plurals.apps_grid_count, visible.size(), visible.size()));
            empty.setText(appsFilter == AppGridModel.Filter.FAVORITES ? R.string.apps_empty_favorites
                    : appsFilter == AppGridModel.Filter.RECENT ? R.string.apps_empty_recent : R.string.apps_empty_all);
            hint.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
            int maxHeight = Math.round(getResources().getDisplayMetrics().heightPixels * 0.53f);
            int rows = Math.max(1, (visible.size() + columns - 1) / columns);
            ViewGroup.LayoutParams lp = grid.getLayoutParams();
            lp.height = Math.min(maxHeight, rows * dpToPx(126) + (rows - 1) * dpToPx(8));
            grid.setLayoutParams(lp);
            adapter.notifyDataSetChanged();
            int selection = AppGridModel.selection(visible, key, previous);
            if (selection >= 0) grid.setSelection(selection);
            else activeChip.requestFocus();
        };
        refreshAppsDialog = refresh;
        for (int i = 0; i < chips.length; i++) {
            AppGridModel.Filter filter = filters[i];
            chips[i].setOnClickListener(v -> {
                if (appsFilter == filter) return;
                appsFilter = filter;
                if (!appGridSelections.containsKey(filter)) grid.setSelection(0);
                refresh.run();
            });
        }
        grid.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View tile,
                                                 int position, long id) {
                if (position >= 0 && position < visible.size() && grid.hasFocus()) {
                    appGridSelections.put(appsFilter, visible.get(position).key);
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        grid.setOnItemClickListener((parent, tile, position, id) -> {
            AppInfo app = visible.get(position);
            appGridSelections.put(appsFilter, app.key);
            if (launch(app) && appsDialog != null) appsDialog.dismiss();
        });
        grid.setOnItemLongClickListener((parent, tile, position, id) -> {
            AppInfo app = visible.get(position);
            appGridSelections.put(appsFilter, app.key);
            toggleFavorite(app);
            refresh.run();
            return true;
        });

        AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();
        appsDialog = dialog;
        dialog.setOnDismissListener(d -> {
            appArtwork.cancelPending();
            appsDialog = null;
            refreshAppsDialog = null;
            resumeEffectsAfterDialog();
        });
        refresh.run();
        dialog.show();
        pauseEffectsForDialog();
        if (AnimPolicy.enabled(this)) {
            view.setTranslationY(dpToPx(18));
            view.setAlpha(0f);
            view.animate().translationY(0f).alpha(1f)
                    .setDuration(AnimPolicy.duration(this, 220L))
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
        if (!visible.isEmpty()) {
            grid.requestFocus();
            grid.setSelection(AppGridModel.selection(visible, appGridSelections.get(appsFilter), 0));
        } else chips[appsFilter.ordinal()].requestFocus();
        android.view.Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.width = dialogW;
            wlp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(wlp);
        }
    }

}
