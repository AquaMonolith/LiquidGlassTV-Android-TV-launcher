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
import android.media.AudioManager;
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
import com.liquidglasstv.launcher.system.MediaHistoryStore;
import com.liquidglasstv.launcher.ui.AnimPolicy;
import com.liquidglasstv.launcher.ui.AppArtworkLoader;
import com.liquidglasstv.launcher.ui.AppGridModel;
import com.liquidglasstv.launcher.ui.DockOrderEdit;
import com.liquidglasstv.launcher.ui.DockMenuConfirm;
import com.liquidglasstv.launcher.ui.VisualPreviewDraft;
import com.liquidglasstv.launcher.ui.DynamicIslandView;
import com.liquidglasstv.launcher.ui.FocusScale;
import com.liquidglasstv.launcher.ui.GlassUiHelper;
import com.liquidglasstv.launcher.ui.GlassDesign;
import com.liquidglasstv.launcher.ui.HomeComposition;
import com.liquidglasstv.launcher.ui.HomeFocusRouting;
import com.liquidglasstv.launcher.ui.DockGeometry;
import com.liquidglasstv.launcher.ui.DockFocusLabelView;
import com.liquidglasstv.launcher.ui.AmbientBehavior;
import com.liquidglasstv.launcher.ui.AmbientPosition;
import com.liquidglasstv.launcher.ui.ControlCenterMotion;
import com.liquidglasstv.launcher.ui.ControlCenterCaption;
import com.liquidglasstv.launcher.ui.ControlCenterReveal;
import com.liquidglasstv.launcher.ui.ControlCenterHomeTransition;
import com.liquidglasstv.launcher.ui.ControlCenterSsid;
import com.liquidglasstv.launcher.ui.GlassToast;
import com.liquidglasstv.launcher.ui.VisibleText;
import com.liquidglasstv.launcher.ui.ControlCenterBackdrop;
import com.liquidglasstv.launcher.ui.WallpaperLoader;
import com.liquidglasstv.launcher.ui.LauncherDialogs;
import com.liquidglasstv.launcher.update.ApkInstallReceiver;
import com.liquidglasstv.launcher.update.ApkInstaller;
import com.liquidglasstv.launcher.update.BundledApk;
import com.liquidglasstv.launcher.update.Updater;
import com.liquidglasstv.launcher.update.CompanionBridge;
import com.liquidglasstv.launcher.update.CompanionBootstrap;
import com.liquidglasstv.launcher.update.UpdateCompletionReceiver;
import com.liquidglasstv.launcher.update.UpdateCheckPolicy;
import com.liquidglasstv.launcher.ui.SoftwareUpdateView;
import com.liquidglasstv.launcher.web.RemoteSettings;
import com.liquidglasstv.launcher.web.WebSettingsSession;
import com.liquidglasstv.launcher.web.PhoneOptimizer;

import org.xmlpull.v1.XmlPullParser;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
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
import java.util.HashSet;
import java.util.Set;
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
    private static final String KEY_UPDATE_SIZE = "update_size";
    private static final String KEY_UPDATE_LAST_CHECK = "update_last_check";
    private static final String KEY_UPDATE_LAST_ATTEMPT = "update_last_attempt";
    private static final String KEY_UPDATE_CHECK_RESULT = "update_check_result";
    private static final String KEY_RECEIVER_NAME = "receiver_name";
    private static final String KEY_OPTIMIZED = "system_optimized_v1";
    private static final String KEY_HIDE_BLOAT = "hide_bloat";
    private static final String KEY_VISUALLY_HIDDEN_PACKAGES = "visually_hidden_packages";
    private static final String DEFAULT_RECEIVER_NAME = "LiquidGlassTV";
    private static final String RECEIVER_PKG = "top.jast.miracastreceiver";

    private static final String KEY_BG_TYPE = "bg_type";
    private static final String KEY_PERFORMANCE_MODE = "performance_mode";
    private static final String KEY_WALLPAPER = "wallpaper";
    private static final String KEY_CUSTOM_WP_APPLIED = "custom_wp_applied";
    private static final String KEY_COLOR = "color";
    private static final String KEY_SEEDED = "seeded";
    private static final String KEY_NIGHT_DIM = "night_dim";
    private static final String KEY_AMBIENT = "ambient_on";
    // Retain the serialized key used by old automatic backups.
    private static final String KEY_AMBIENT_BEHAVIOR = "display_type";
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
    private static final String KEY_WEATHER_CACHE_COORDS = "weather_cache_coords";
    private static final String KEY_WEATHER_CACHE_TIME = "weather_cache_time";
    private static final String KEY_SHOW_WEATHER = "show_weather";
    private static final String KEY_SHOW_GREETING = "show_greeting";
    private static final String KEY_SHOW_CLOCK = "show_clock";
    private static final String KEY_SHOW_WIFI = "show_wifi";
    private static final String KEY_SHOW_CONTROL_PANEL = "show_control_panel";
    private static final String KEY_GARLAND = "new_year_garland";
    private static final String KEY_TREE = "new_year_tree";
    private static final String KEY_LANG = "app_lang";
    private static final String KEY_DOCK_LABELS = "dock_labels";
    private static final String KEY_DOCK_SIZE = "dock_size_dp";
    private static final String KEY_DOCK_BOTTOM = "dock_bottom_dp"; // legacy migration only
    private static final String KEY_DOCK_X = "dock_pos_x_pct";
    private static final String KEY_DOCK_Y = "dock_pos_y_pct";
    private static final String KEY_DOCK_Y_BASELINE = "migrated_dock_y_baseline_v1";
    private static final String KEY_CLOCK_X = "clock_pos_x_pct";
    private static final String KEY_CLOCK_Y = "clock_pos_y_pct";
    private static final String KEY_WEATHER_X = "weather_pos_x_pct";
    private static final String KEY_WEATHER_Y_PERCENT = "weather_pos_y_pct";
    private static final String KEY_HOME_POSITIONS_V2 = "migrated_display_positions_v2";
    private static final String KEY_CENTER_OFFSET = "center_offset_dp";
    private static final String KEY_WEATHER_SIZE = "weather_size_pct";
    private static final int WEATHER_SIZE_MIN = WeatherEffectPolicy.SIZE_MIN;
    private static final int WEATHER_SIZE_DEFAULT = WeatherEffectPolicy.SIZE_DEFAULT;
    private static final int WEATHER_SIZE_MAX = WeatherEffectPolicy.SIZE_MAX;
    private static final String KEY_WEATHER_OFFSET = "weather_offset_dp";
    private static final String KEY_WEATHER_Y = "weather_y_dp";
    private static final String KEY_MIGRATED_V8_1 = "migrated_v8_1";
    private static final String POS_PREFIX = "pos_";
    private static final String CELL_PREFIX = "cell_";

    private static final int FEATURED_END = WallpaperSelection.COUNT;
    private static final int[] WALLPAPERS = {R.drawable.wp02, R.drawable.wp03, R.drawable.wp04, R.drawable.wp05, R.drawable.wp07, R.drawable.wp08, R.drawable.wp11, R.drawable.wp12, R.drawable.wp13, R.drawable.wp16, R.drawable.wp17, R.drawable.wp18, R.drawable.wp19, R.drawable.wp20, R.drawable.wp21, R.drawable.wp23, R.drawable.wp34, R.drawable.wp35, R.drawable.wp36, R.drawable.wp37, R.drawable.wp38};
    private static final int WALLPAPER_COUNT = WALLPAPERS.length;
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
        String temp = "—";
        String condition = "";
        String high = "—";
        String low = "—";
        String location = "";
        List<String> days = new ArrayList<String>();
        List<String> icons = new ArrayList<String>();
        List<String> highs = new ArrayList<String>();
        List<String> lows = new ArrayList<String>();
        List<String> rain = new ArrayList<String>();
        int kind = 0;
        boolean valid;
    }

    private SharedPreferences prefs;
    private static final int WEB_SCREEN_CAPTURE_REQUEST = 9284;
    private WebSettingsSession webSettingsSession;
    private AlertDialog webSettingsQr;
    private boolean webProjectionPending, webSessionStarting;
    private int webSessionGeneration;
    private View rootView;
    private View staticWallpaperView;
    private View uiSafeContainer;
    private DynamicIslandView dynamicIsland;
    private boolean activityResumed;
    private boolean notificationSettingsPending;
    private final Runnable islandHomeRecheck = () -> {
        if (activityResumed && dynamicIsland != null) dynamicIsland.refresh();
    };

    private TextView greetingView;
    private TextView clockView;
    private TextView dateView;
    private LinearLayout favoritesContainer;
    private DockFocusLabelView dockFocusLabel;
    private DockGeometry.Metrics renderedDockMetrics;
    private boolean rebuildingDock;
    private View glassPreviewView;
    private View wifiButton;
    private View topButtons;
    private View centerBlock;
    private View weatherPanel;
    private View favoritesScroll;
    private View homeControlPanel;
    private String appliedHomeLayout;
    private boolean islandClockSurface;
    private int lastHomeWidth, lastHomeHeight;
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
    private volatile long lastWeatherFetchMs = 0L;
    private final java.util.concurrent.atomic.AtomicInteger weatherFetchGeneration =
            new java.util.concurrent.atomic.AtomicInteger();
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
    // Process-wide gates also prevent duplicate requests during Activity recreation.
    private static final java.util.concurrent.atomic.AtomicBoolean UPDATE_CHECK_RUNNING = new java.util.concurrent.atomic.AtomicBoolean();
    private static final java.util.concurrent.atomic.AtomicBoolean UPDATE_DOWNLOAD_RUNNING = new java.util.concurrent.atomic.AtomicBoolean();
    private AlertDialog updateScreenDialog;
    private SoftwareUpdateView updateScreen;
    private final Runnable updateCheckTick = this::maybeAutoCheckUpdates;
    private boolean receiverInstallInProgress = false;
    private AlertDialog lastModalDialog;
    private final LauncherDialogs launcherDialogs = new LauncherDialogs(this::dismissActiveDialogs);
    private long homeGeneration;
    private boolean homeReceiverRegistered;
    private final BroadcastReceiver homeReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(intent.getAction())
                    && "homekey".equals(intent.getStringExtra("reason"))) dismissActiveDialogs();
        }
    };
    private TextView settingsBadge;
    private TextView ccUpdatesBadge;
    private TextView settingsTitleRef;
    private TextView settingsSubtitleRef;
    private LinearLayout settingsContentRef;
    private int settingsSectionRef = 0;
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
    private ControlCenterReveal hubReveal;
    private boolean hubReturnFocus, hubCloseHome;
    private final ControlCenterHomeTransition hubHome = new ControlCenterHomeTransition();
    // Android may pause/stop the singleTask launcher before delivering its HOME intent.
    // Keep the existing window for a bounded round trip, never an indefinite background dialog.
    private final Runnable hubBackgroundCleanup = () -> {
        if (hubHome.expire() && hubDialog != null) hubDialog.dismiss();
    };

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
    private DockOrderEdit dockOrderEdit;
    private AlertDialog dockContextDialog;
    private LinkedHashSet<String> hidden = new LinkedHashSet<String>();

    private final Handler handler = new Handler(Looper.getMainLooper());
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
            String timeText = (visualBoolean(KEY_CLOCK_24, true) ? timeFormat : timeFormat12).format(now);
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
        IntentFilter homeFilter = new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(homeReceiver, homeFilter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(homeReceiver, homeFilter);
        homeReceiverRegistered = true;
        setContentView(R.layout.activity_main);
        // Keep the display active while the launcher (including its own screensaver) is visible.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        DeviceQuirks.applyImmersive(getWindow());
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        normalizeAmbientBehavior();
        DeviceProfile.get(this).selectMode(normalizeGraphicsPreference());
        wallpaperLoader = new WallpaperLoader(this);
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
                    .putInt(KEY_WALLPAPER, FEATURED_END - 1)
                    .putBoolean(KEY_MIGRATED_V8_1, true);
            e.apply();
        }
        rootView = findViewById(R.id.root);
        staticWallpaperView = findViewById(R.id.staticWallpaperView);
        iconCache.resize(DeviceProfile.get(this).iconCacheKb());
        appArtwork = new AppArtworkLoader(this,
                Math.max(1024, Math.min(4096, DeviceProfile.get(this).iconCacheKb() / 2)));
        // Use the display's actual measured bounds; never impose a second overscan inset.
        uiSafeContainer = findViewById(R.id.uiSafeContainer);
        View homeContainer = uiSafeContainer != null ? uiSafeContainer : rootView;
        homeContainer.setPadding(0, 0, 0, 0);
        dynamicIsland = new DynamicIslandView(this);
        dynamicIsland.setId(View.generateViewId());
        // The island belongs to the foreground of the home UI, above manually positioned cards.
        dynamicIsland.setElevation(dpToPx(12));
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        dlp.topMargin = dpToPx(2);
        ((ViewGroup) (uiSafeContainer != null ? uiSafeContainer : rootView)).addView(dynamicIsland, dlp);
        dynamicIsland.setHomeFocusLinks(R.id.settingsButton, View.NO_ID);
        dynamicIsland.setVisibilityChanged(() -> {
            handler.post(() -> { refreshHomeFocusLinks(); requestHomeLayout(); });
        });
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
        favoritesScroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) alignDockViewport();
        });
        // This is a separate, non-interactive drawing surface, not a label inside any tile.
        dockFocusLabel = new DockFocusLabelView(this);
        ((ViewGroup) homeContainer).addView(dockFocusLabel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rootView.getViewTreeObserver().addOnPreDrawListener(() -> {
            updateFocusedDockLabel();
            return true;
        });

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
        // The percent migration runs after the real home views have been measured.
        rootView.getViewTreeObserver().addOnGlobalLayoutListener(this::layoutHomeContent);

        renderFavorites();
        showPostUpdateInitialization();
        loadAppsAsync(this::finishPostUpdateInitialization);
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
        FocusScale.bind(wifiButton, wifiButton, topScale, 0f, 4f, 160L, 120L,
                new android.view.animation.DecelerateInterpolator(), null, false);
        FocusScale.bindPressFeedback(wifiButton, wifiButton, topScale);
        ControlCenterMotion.bind(settingsButton, findViewById(R.id.ccTopGlyph),
                ControlCenterMotion.Motion.CAPSULE, null);
        updateWifiChip();

        handler.post(clockTick);
        startVolumeObserver();
        restoreRecentWeather();
        loadWeather();
        scheduleSlideshow();
        applyNightDim();
        scheduleAmbient();
        applyUpdateBadge(confirmedUpdateAvailable());
        if (postUpdateOverlay != null) postUpdateOverlay.bringToFront();
        handler.post(this::continueInitialPrompts);
    }

    /** Migrate the old display-type preference without invalidating existing backup files. */
    private void normalizeAmbientBehavior() {
        Object raw = prefs.getAll().get(KEY_AMBIENT_BEHAVIOR);
        String behavior = AmbientBehavior.normalize(raw);
        if (!behavior.equals(raw)) prefs.edit().putString(KEY_AMBIENT_BEHAVIOR, behavior).apply();
    }

    private boolean animatedAmbientMode() {
        return AmbientBehavior.isAnimated(
                prefs.getString(KEY_AMBIENT_BEHAVIOR, AmbientBehavior.ANIMATED));
    }

    private void continueInitialPrompts() {
        if (isFinishing() || isDestroyed()) return;
        ensureReceiverInstalled();
        final long request = homeGeneration;
        handler.postDelayed(() -> { if (request == homeGeneration) maybeAskDynamicIslandPermission(); }, 1200L);
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        handler.removeCallbacks(hubBackgroundCleanup);
        ControlCenterHomeTransition.Resume resumeHub = hubHome.resume();
        if (hubDialog != null && hubDialog.isShowing()) {
            if (resumeHub == ControlCenterHomeTransition.Resume.REVERSE) {
                if (hubReveal != null) hubReveal.resumeMotion();
                closeControlCenter(true);
            } else if (resumeHub == ControlCenterHomeTransition.Resume.DISMISS) {
                hubDialog.dismiss();
            }
        }
        maybeAutoCheckUpdates();
        if (settingsDialogOpen && (notificationSettingsPending || CompanionBridge.available(this))) {
            refreshSettingsSection();
        }
        notificationSettingsPending = false;
        PhoneOptimizer.reconcileOnResume(this);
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
        refreshIslandAfterHome();
        resumeHomeEffects();
        startAmbientMotion();
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        handler.removeCallbacks(islandHomeRecheck);
        handler.removeCallbacks(updateCheckTick);
        if (hubDialog != null && hubDialog.isShowing()) {
            hubHome.pause();
            if (hubReveal != null) hubReveal.suspendMotion();
            handler.removeCallbacks(hubBackgroundCleanup);
            handler.postDelayed(hubBackgroundCleanup, ControlCenterHomeTransition.BACKGROUND_GRACE_MS);
        }
        if (dynamicIsland != null) dynamicIsland.pauseTicker();
        finishHomePreview(false, false);
        if (dockContextDialog != null) dockContextDialog.dismiss();
        super.onPause();
        handler.removeCallbacks(clockTick);
        stopVolumeObserver();
        handler.removeCallbacks(slideshowTick);
        handler.removeCallbacks(ambientIdle);
        stopAmbientMotion();
        stopWeatherRefresh();
        pauseHomeEffects();
    }

    
    private boolean effectsPausedForDialog = false;

    private boolean canRunHomeEffects() {
        return activityResumed && !effectsPausedForDialog
                && (ambientView == null || ambientView.getVisibility() != View.VISIBLE);
    }

    private void pauseHomeEffects() {
        if (weatherFx != null) weatherFx.stop();
        if (garlandView != null) garlandView.stop();
        if (treeView != null) treeView.stop();
    }

    private void resumeHomeEffects() {
        resumeWeatherFx();
        if (!canRunHomeEffects()) return;
        applyGarland();
        applyTree();
    }

    private void pauseEffectsForDialog() {
        effectsPausedForDialog = true;
        // The small transparent Control Center leaves the weather visible.
        if (garlandView != null) garlandView.stop();
        if (treeView != null) treeView.stop();
        applyWeatherFx();
        applyDockNeighborWave(-1);
    }

    private void resumeEffectsAfterDialog() {
        effectsPausedForDialog = false;
        resumeHomeEffects();
    }

    private void resumeWeatherFx() {
        ensureWeatherFx();
        applyWeatherFx();
    }

    private void ensureWeatherFx() {
        if (weatherFx != null || !(weatherPanel instanceof FrameLayout)) return;
        FrameLayout card = (FrameLayout) weatherPanel;
        WeatherFxView fx = new WeatherFxView(this);
        fx.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        card.addView(fx, 0); // Keep the readable weather text above the effect.
        weatherFx = fx;
    }

    private void applyWeatherFx() {
        if (weatherFx == null) return;
        weatherFx.setMode(lastWeather != null ? lastWeather.kind : WeatherFxView.CLEAR);
        boolean controlCenterVisible = hubOpen && hubDialog != null && hubDialog.isShowing();
        boolean homeVisible = activityResumed
                && (ambientView == null || ambientView.getVisibility() != View.VISIBLE)
                && weatherPanel != null && weatherPanel.getVisibility() == View.VISIBLE;
        if (!WeatherEffectPolicy.canAnimate(homeVisible, effectsPausedForDialog, controlCenterVisible)) {
            weatherFx.stop();
        } else {
            weatherFx.resume();
        }
    }

    
    private void ensureGarland() {
        if (garlandView != null || !(rootView instanceof FrameLayout)) return;
        FrameLayout root = (FrameLayout) rootView;
        GarlandView g = new GarlandView(this);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dpToPx(Math.round(GarlandGeometry.HEIGHT_DP)));
        glp.gravity = Gravity.TOP;
        // Behind the whole live UI container, not over greeting, clock or controls.
        int uiIndex = root.indexOfChild(uiSafeContainer);
        int wallpaperIndex = root.indexOfChild(staticWallpaperView);
        root.addView(g, uiIndex >= 0 ? uiIndex : Math.max(0, wallpaperIndex + 1), glp);
        garlandView = g;
    }

    private void applyGarland() {
        if (garlandView == null) return;
        boolean on = visualBoolean(KEY_GARLAND, true);
        garlandView.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on && canRunHomeEffects()) garlandView.start();
        else garlandView.stop();
    }

    private void ensureTree() {
        if (treeView != null || !(rootView instanceof FrameLayout)) return;
        FrameLayout root = (FrameLayout) rootView;
        TreeView tv = new TreeView(this);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dpToPx(238), dpToPx(322));
        lp.gravity = Gravity.BOTTOM | Gravity.RIGHT;
        lp.rightMargin = dpToPx(18);
        lp.bottomMargin = dpToPx(6);
        // Keep the entire tree and its animated lights behind the dock and all UI.
        int uiIndex = root.indexOfChild(uiSafeContainer);
        int wallpaperIndex = root.indexOfChild(staticWallpaperView);
        root.addView(tv, uiIndex >= 0 ? uiIndex : Math.max(0, wallpaperIndex + 1), lp);
        treeView = tv;
    }

    private void applyTree() {
        if (treeView == null) return;
        boolean on = visualBoolean(KEY_TREE, true);
        treeView.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on && canRunHomeEffects()) treeView.start();
        else treeView.stop();
    }

    
    @android.annotation.SuppressLint("MissingPermission")
    private void resetMiracastP2p() {
        if (!DeviceQuirks.hasWifiDirect(this)) {
            GlassToast.makeText(this, getString(R.string.lgt_009), Toast.LENGTH_LONG).show();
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
                GlassToast.makeText(this, getString(R.string.lgt_010), Toast.LENGTH_LONG).show();
                return;
            }
            final WifiP2pManager.Channel ch = mgr.initialize(this, getMainLooper(), null);
            if (ch == null) {
                GlassToast.makeText(this, getString(R.string.lgt_011), Toast.LENGTH_LONG).show();
                return;
            }
            mgr.removeGroup(ch, new WifiP2pManager.ActionListener() {
                @Override public void onSuccess() {
                    WifiP2pManager.ActionListener createListener = new WifiP2pManager.ActionListener() {
                        @Override public void onSuccess() {
                            GlassToast.makeText(MainActivity.this,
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
                            GlassToast.makeText(MainActivity.this,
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
                    GlassToast.makeText(MainActivity.this,
                            getString(R.string.lgt_014)
                                    + " (" + reason + ")", Toast.LENGTH_LONG).show();
                }
            });
        } catch (Exception e) {
            android.util.Log.e("LGT_P2P", "resetMiracastP2p failed", e);
            GlassToast.makeText(this, getString(R.string.lgt_015) + ": " + e.getMessage(),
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
                                        String imported = xp.nextText();
                                        e.putString(key, KEY_PERFORMANCE_MODE.equals(key)
                                                ? DeviceProfile.normalizeMode(imported) : imported);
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
                        handler.post(() -> {
                            if (!isDestroyed() && !isFinishing()) applyGraphicsMode();
                        });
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
        final long request = homeGeneration;
        handler.post(new Runnable() {
            @Override public void run() {
                if (request != homeGeneration || isFinishing() || isReceiverInstalled() || receiverInstallInProgress) return;
                AlertDialog.Builder builder = launcherDialogs.builder(MainActivity.this)
                        .setTitle(getString(R.string.lgt_016))
                        .setMessage(getString(R.string.lgt_017))
                        .setPositiveButton(getString(R.string.lgt_018), new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                installBundledReceiver();
                            }
                        });
                if (!fromTile) {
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
            GlassToast.makeText(this, R.string.lgt_020, Toast.LENGTH_LONG).show();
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
                GlassToast.makeText(this, R.string.lgt_020, Toast.LENGTH_LONG).show();
            }
            return;
        }
        receiverInstallInProgress = true;
        final com.liquidglasstv.launcher.ui.GlassProgress box = new com.liquidglasstv.launcher.ui.GlassProgress(
                this, R.string.lgt_241, R.drawable.ic_cc_airplay);
        final AlertDialog progress = launcherDialogs.builder(this).setView(box).setCancelable(true).create();
        if (progress.getWindow() != null) {
            progress.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        final java.util.concurrent.atomic.AtomicBoolean cancelled =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        final java.util.concurrent.atomic.AtomicBoolean receiverFinished = new java.util.concurrent.atomic.AtomicBoolean(false);
        progress.setOnCancelListener(d -> cancelled.set(true));
        progress.setOnDismissListener(d -> { if (!receiverFinished.get()) cancelled.set(true); });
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
                                        box.setPercent(percent);
                                    }
                                });
                            }
                            @Override public boolean isCancelled() {
                                return cancelled.get();
                            }
                        });
                final boolean started;
                if (!verified || cancelled.get()) {
                    started = false;
                } else {
                    started = ApkInstaller.install(MainActivity.this, dest);
                }
                receiverFinished.set(true);
                handler.post(new Runnable() {
                    @Override public void run() {
                        try { progress.dismiss(); } catch (Exception ignored) {}
                        lastModalDialog = null;
                        resumeEffectsAfterDialog();
                        receiverInstallInProgress = false;
                        if (cancelled.get()) {
                            GlassToast.makeText(MainActivity.this, getString(R.string.lgt_243), Toast.LENGTH_SHORT).show();
                        } else if (started) {
                            prefs.edit().putBoolean(KEY_RECEIVER_PENDING, true).apply();
                            GlassToast.makeText(MainActivity.this, getString(R.string.lgt_021), Toast.LENGTH_LONG).show();
                        } else {
                            GlassToast.makeText(MainActivity.this, getString(R.string.lgt_020), Toast.LENGTH_LONG).show();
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

    private int contentWidthPx() {
        int measured = rootView == null ? 0 : safeContentWidth();
        return measured > 0 ? measured : getResources().getDisplayMetrics().widthPixels;
    }

    private int contentHeightPx() {
        int measured = rootView == null ? 0 : safeContentHeight();
        return measured > 0 ? measured : getResources().getDisplayMetrics().heightPixels;
    }

    private int screenHeightDp() {
        return Math.round(contentHeightPx() / Math.max(.1f, getResources().getDisplayMetrics().density));
    }

    private float spToPx(float sp) {
        return android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics());
    }

    private int legacyDockLabelHeightPx() {
        // The old two-line in-tile label is measured only for position migration.
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(spToPx(14f));
        Paint.FontMetrics fm = paint.getFontMetrics();
        return (int) Math.ceil(2f * (fm.bottom - fm.top)) + dpToPx(8);
    }

    private int dockLabelClearancePx() {
        return dockFocusLabel != null ? dockFocusLabel.clearancePx() : dpToPx(38);
    }

    private int dockBottomMarginPx() { return dpToPx(36); }

    private int dockSizeMaxDp() {
        float density = Math.max(.1f, getResources().getDisplayMetrics().density);
        // Always reserve the same clearance: turning labels on/off cannot resize the dock.
        float usableHeight = Math.max(0f, (contentHeightPx() - dockLabelClearancePx()) / density - 8f);
        float usableWidth = contentWidthPx() / density - 8f;
        return Math.max(1, Math.min(144, (int) Math.floor(Math.min(usableHeight, usableWidth) * 66f / 94f)));
    }

    private int legacyDockHeightPx(int height) {
        float density = Math.max(.1f, getResources().getDisplayMetrics().density);
        int labelRoom = prefs.getBoolean(KEY_DOCK_LABELS, false)
                ? legacyDockLabelHeightPx() + dpToPx(6) : 0;
        float usableHeight = Math.max(0f, screenHeightDp() - labelRoom / density - 8f);
        float usableWidth = contentWidthPx() / density - 8f;
        int oldMax = Math.max(48, Math.min(144,
                (int) Math.floor(Math.min(usableHeight, usableWidth) * 66f / 94f)));
        int[] levels = com.liquidglasstv.launcher.ui.InlineEdit.sizeLevels(Math.min(48, oldMax), oldMax);
        int oldSize = levels[com.liquidglasstv.launcher.ui.InlineEdit.nearestLevel(levels,
                prefs.getInt(KEY_DOCK_SIZE, Math.min(oldMax, HomeComposition.defaultDockSizeDp(homeLayout()))))];
        int padding = Math.max(dpToPx(10), Math.round(dpToPx(14) * oldSize / 66f));
        return Math.min(height, dpToPx(oldSize) + labelRoom + 2 * padding);
    }

    private int dockSizeDefaultDp() {
        return Math.min(dockSizeMaxDp(), HomeComposition.defaultDockSizeDp(homeLayout()));
    }

    private int dockItemCount() {
        Set<String> available = dockAvailableKeys();
        int count = 1; // The All Apps tile is part of the shelf, too.
        for (String key : favorites) if (available.contains(key)) count++;
        return count;
    }

    private DockGeometry.Metrics dockMetrics(int width, int count) {
        int max = dockSizeMaxDp();
        int[] levels = com.liquidglasstv.launcher.ui.InlineEdit.sizeLevels(Math.min(48, max), max);
        int level = com.liquidglasstv.launcher.ui.InlineEdit.nearestLevel(levels,
                visualInt(KEY_DOCK_SIZE, dockSizeDefaultDp()));
        return DockGeometry.responsive(width, count, dpToPx(levels[0]), dpToPx(levels[levels.length - 1]),
                level, levels.length, getResources().getDisplayMetrics().density, "compact".equals(homeLayout()));
    }

    private Typeface clockTypeface() {
        int weight = visualInt(KEY_CLOCK_WEIGHT, Typeface.BOLD);
        if (weight != Typeface.NORMAL && weight != Typeface.BOLD) weight = Typeface.BOLD;
        boolean light = weight == Typeface.NORMAL
                && ("cinematic".equals(clockStyle()) || "minimal".equals(clockStyle()));
        return Typeface.create(light ? "sans-serif-light" : "sans-serif", weight);
    }

    private boolean clockFitsAt(int sizeSp, int width, int height) {
        int inset = "islands".equals(homeLayout()) ? dpToPx(36) : 0;
        Paint clockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        clockPaint.setTypeface(clockTypeface());
        clockPaint.setTextSize(spToPx(sizeSp));
        String sample = visualBoolean(KEY_CLOCK_24, true) ? "88:88" : "88:88 PM";
        float textWidth = clockPaint.measureText(sample);
        if (clockView != null && clockView.getText() != null) {
            textWidth = Math.max(textWidth, clockPaint.measureText(clockView.getText().toString()));
        }
        Paint.FontMetrics clockMetrics = clockPaint.getFontMetrics();
        float textHeight = clockMetrics.descent - clockMetrics.ascent;
        float labelSp = Math.max(14f, Math.min(28f, sizeSp * .1875f));
        Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        labelPaint.setTextSize(spToPx(labelSp));
        Paint.FontMetrics labelMetrics = labelPaint.getFontMetrics();
        float labelHeight = labelMetrics.bottom - labelMetrics.top + 2f;
        if (visualBoolean(KEY_SHOW_GREETING, true) && !"minimal".equals(clockStyle())
                && !"compact".equals(clockStyle())) {
            textHeight += labelHeight;
            if (greetingView != null) textWidth = Math.max(textWidth,
                    labelPaint.measureText(greetingView.getText().toString()));
        }
        if (showHomeDate()) {
            textHeight += labelHeight;
            if (dateView != null) textWidth = Math.max(textWidth,
                    labelPaint.measureText(dateView.getText().toString()));
        }
        // Include TextView rounding; the visible value is the actual SP, never a hidden scale.
        return Math.ceil(textWidth) + inset + 4 <= width && Math.ceil(textHeight) + inset + 4 <= height;
    }

    private int clockSizeMaxSp() {
        int width = contentWidthPx(), height = contentHeightPx();
        int low = 1, high = Math.max(1, (int) Math.ceil(height / Math.max(.5f, spToPx(1f))));
        while (low < high) {
            int mid = low + (high - low + 1) / 2;
            if (clockFitsAt(mid, width, height)) low = mid;
            else high = mid - 1;
        }
        return low;
    }

    private int clockSizeMinSp() {
        return Math.min(24, clockSizeMaxSp());
    }

    private int clockSizeDefaultSp() {
        int preferred = HomeComposition.defaultClockSizeSp(homeLayout());
        if ("compact".equals(clockStyle())) preferred = Math.round(preferred * .72f);
        else if ("cinematic".equals(clockStyle())) preferred = Math.round(preferred * 1.10f);
        int max = clockSizeMaxSp();
        return Math.max(Math.min(24, max), Math.min(max, preferred));
    }

    private int clockSizeSp() {
        int max = clockSizeMaxSp();
        return namedSizeValue(KEY_CLOCK_SIZE, clockSizeDefaultSp(), clockSizeMinSp(), max);
    }

    private int homePositionDefault(String key) {
        HomeComposition.Element element;
        boolean horizontal;
        if (KEY_CLOCK_X.equals(key) || KEY_CLOCK_Y.equals(key)) {
            element = HomeComposition.Element.CLOCK;
            horizontal = KEY_CLOCK_X.equals(key);
        } else if (KEY_WEATHER_X.equals(key) || KEY_WEATHER_Y_PERCENT.equals(key)) {
            element = HomeComposition.Element.WEATHER;
            horizontal = KEY_WEATHER_X.equals(key);
        } else {
            element = HomeComposition.Element.DOCK;
            horizontal = KEY_DOCK_X.equals(key);
        }
        return HomeComposition.defaultPosition(homeLayout(), element, horizontal);
    }

    private int homePosition(String key) {
        return Math.max(0, Math.min(100, visualInt(key, homePositionDefault(key))));
    }

    private void resetHomePositions() {
        prefs.edit().remove(KEY_CLOCK_X).remove(KEY_CLOCK_Y).remove(KEY_WEATHER_X)
                .remove(KEY_WEATHER_Y_PERCENT).remove(KEY_DOCK_X).remove(KEY_DOCK_Y).apply();
        requestHomeLayout();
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
        return visualBoolean(KEY_SHOW_DATE, true) && !"minimal".equals(clockStyle());
    }

    private String clockStyle() {
        return visualString(KEY_CLOCK_STYLE, "classic");
    }

    private void applyHomeVisibility() {
        applyWeatherLayout();
        boolean showWeather = visualBoolean(KEY_SHOW_WEATHER, true);
        String style = clockStyle();
        String layout = homeLayout();
        boolean showGreeting = visualBoolean(KEY_SHOW_GREETING, true)
                && !"minimal".equals(style) && !"compact".equals(style);
        boolean showClock = visualBoolean(KEY_SHOW_CLOCK, true);
        boolean showDate = showHomeDate();
        boolean showWifi = visualBoolean(KEY_SHOW_WIFI, false);
        boolean showCp = visualBoolean(KEY_SHOW_CONTROL_PANEL, true);

        if (weatherPanel != null) weatherPanel.setVisibility(showWeather ? View.VISIBLE : View.GONE);
        applyWeatherFx();
        if (greetingView != null) greetingView.setVisibility(showGreeting ? View.VISIBLE : View.GONE);
        if (clockView != null) {
            clockView.setVisibility(showClock ? View.VISIBLE : View.GONE);
            applyClockTypography();
        }
        if (dateView != null) dateView.setVisibility(showDate ? View.VISIBLE : View.GONE);
        if (centerBlock != null) centerBlock.setVisibility(showClock || showGreeting || showDate ? View.VISIBLE : View.GONE);
        if (centerBlock != null) {
            boolean useIslandSurface = "islands".equals(layout);
            if (islandClockSurface != useIslandSurface) {
                centerBlock.setBackground(useIslandSurface
                        ? glassSurface(18, visualInt(KEY_GLASS_OPACITY, 78)) : null);
                int inset = useIslandSurface ? dpToPx(18) : 0;
                centerBlock.setPadding(inset, inset, inset, inset);
                islandClockSurface = useIslandSurface;
            }
        }
        if (wifiButton != null) wifiButton.setVisibility(showWifi ? View.VISIBLE : View.GONE);
        boolean controlCenterLayout = "control_center".equals(layout);
        if (topButtons != null) topButtons.setVisibility((showWifi || showCp) && !controlCenterLayout
                ? View.VISIBLE : View.GONE);
        if (homeControlPanel != null) {
            homeControlPanel.setVisibility(controlCenterLayout ? View.VISIBLE : View.GONE);
            if (controlCenterLayout) updateInlineControlCenter();
        }

        View cp = findViewById(R.id.settingsButton);
        if (cp != null) cp.setVisibility(showCp ? View.VISIBLE : View.GONE);
        if (wifiButton != null && cp != null) {
            wifiButton.setNextFocusRightId(showCp ? R.id.settingsButton : View.NO_ID);
        }
        refreshHomeFocusLinks();
    }

    private void applyClockTypography() {
        if (clockView == null) return;
        float size = clockSizeSp();
        clockView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, size);
        float labelSize = Math.max(14f, Math.min(28f, size * .1875f));
        if (greetingView != null) greetingView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, labelSize);
        if (dateView != null) dateView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, labelSize);
        clockView.setTypeface(clockTypeface());
        boolean light = visualInt(KEY_CLOCK_WEIGHT, Typeface.BOLD) == Typeface.NORMAL
                && ("cinematic".equals(clockStyle()) || "minimal".equals(clockStyle()));
        clockView.setLetterSpacing(light ? -.035f : -.015f);
    }

    private void bindHomeQuickPanel() {
        if (homeControlPanel == null) return;
        View panel = homeControlPanel;
        TextView memoryStatus = panel.findViewById(R.id.ccMemoryStatus);
        ControlCenterSsid.bind(panel.findViewById(R.id.ccWifiStatus));
        updateInlineControlCenter();
        bindControlCenterTile(panel, R.id.ccWifi, R.id.ccGlyphWifi, ControlCenterMotion.Motion.WIFI, null);
        bindControlCenterTile(panel, R.id.ccBluetooth, R.id.ccGlyphBluetooth, ControlCenterMotion.Motion.BLUETOOTH, null);
        bindControlCenterTile(panel, R.id.ccSound, R.id.ccGlyphSound, ControlCenterMotion.Motion.SOUND, null);
        bindControlCenterTile(panel, R.id.ccMemory, R.id.ccGlyphMemory, ControlCenterMotion.Motion.MEMORY,
                memoryStatus.getText());
        bindControlCenterTile(panel, R.id.ccChannels, R.id.ccGlyphChannels, ControlCenterMotion.Motion.CHANNELS,
                getString(R.string.cc_inputs_sub));
        bindControlCenterTile(panel, R.id.ccLauncher, R.id.ccGlyphLauncher, ControlCenterMotion.Motion.LAUNCHER,
                getString(R.string.cc_launcher_sub));
        bindControlCenterTile(panel, R.id.ccUpdates, R.id.ccGlyphUpdates, ControlCenterMotion.Motion.UPDATE,
                getString(R.string.cc_updates_sub));
        bindControlCenterTile(panel, R.id.ccSystem, R.id.ccGlyphSystem, ControlCenterMotion.Motion.GEAR,
                getString(R.string.cc_system_sub));
        bindControlCenterTile(panel, R.id.ccSleep, R.id.ccGlyphSleep, ControlCenterMotion.Motion.SLEEP, null);
        bindControlCenterTile(panel, R.id.ccAirPlay, R.id.ccGlyphAirPlay, ControlCenterMotion.Motion.AIRPLAY,
                getString(R.string.cc_airplay_sub));

        panel.findViewById(R.id.ccWifi).setOnClickListener(v -> openSettingsIntent(Settings.ACTION_WIFI_SETTINGS));
        panel.findViewById(R.id.ccBluetooth).setOnClickListener(v -> openBluetoothSettings(null));
        panel.findViewById(R.id.ccSound).setOnClickListener(v -> openSettingsIntent(Settings.ACTION_SOUND_SETTINGS));
        panel.findViewById(R.id.ccSystem).setOnClickListener(v -> openSettingsIntent(Settings.ACTION_SETTINGS));
        panel.findViewById(R.id.ccLauncher).setOnClickListener(v -> showLauncherSettingsPanel());
        panel.findViewById(R.id.ccUpdates).setOnClickListener(v -> showUpdateCheck());
        panel.findViewById(R.id.ccMemory).setOnClickListener(v -> {
            updateInlineControlCenter();
            GlassToast.makeText(this, getString(R.string.lgt_162) + memoryStatus.getText(), Toast.LENGTH_LONG).show();
        });
        panel.findViewById(R.id.ccChannels).setOnClickListener(v ->
                GlassToast.makeText(this, getString(R.string.lgt_163), Toast.LENGTH_LONG).show());
        panel.findViewById(R.id.ccSleep).setOnClickListener(v -> openScreensaverSettings());
        panel.findViewById(R.id.ccAirPlay).setOnClickListener(v -> openAirPlay());
        if (!DeviceQuirks.hasWifiDirect(this)) panel.findViewById(R.id.ccAirPlay).setVisibility(View.GONE);
        refreshHomeFocusLinks();
    }

    private void updateInlineControlCenter() {
        if (homeControlPanel == null) return;
        TextView ccWifi = homeControlPanel.findViewById(R.id.ccWifiStatus);
        ControlCenterSsid.set(ccWifi, wifiText != null && !android.text.TextUtils.isEmpty(wifiText.getText())
                && !"Wi-Fi".contentEquals(wifiText.getText()) ? wifiText.getText()
                : getString(R.string.cc_wifi_settings));
        TextView memoryStatus = homeControlPanel.findViewById(R.id.ccMemoryStatus);
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            memoryStatus.setText(getString(R.string.lgt_160) + formatBytes(info.availMem)
                    + " · " + (int)(100L * info.availMem / Math.max(1L, info.totalMem)) + getString(R.string.lgt_161));
        }
        View badge = homeControlPanel.findViewById(R.id.ccUpdatesBadge);
        badge.setVisibility(prefs.getBoolean(KEY_UPDATE_AVAILABLE, false) ? View.VISIBLE : View.GONE);
    }

    private void openScreensaverSettings() {
        settingsSectionRef = SettingsSection.GENERAL.ordinal();
        showLauncherSettingsPanel();
    }

    private boolean inlineControlCenterVisible() {
        return homeControlPanel != null && homeControlPanel.getVisibility() == View.VISIBLE;
    }

    private static final int[] INLINE_BOTTOM_IDS =
            {R.id.ccSystem, R.id.ccMemory, R.id.ccChannels, R.id.ccUpdates, R.id.ccAirPlay};

    private static boolean canFocusHome(View view) {
        return view != null && view.isShown() && view.isEnabled() && view.isFocusable();
    }

    private static int focusId(View view) {
        return canFocusHome(view) ? view.getId() : View.NO_ID;
    }

    private static boolean requestHomeFocus(View view) {
        return canFocusHome(view) && view.requestFocus();
    }

    private View inlineEntry(int first, int alternate) {
        if (!inlineControlCenterVisible()) return null;
        View preferred = homeControlPanel.findViewById(first);
        if (canFocusHome(preferred)) return preferred;
        View fallback = homeControlPanel.findViewById(alternate);
        if (canFocusHome(fallback)) return fallback;
        for (int id : INLINE_BOTTOM_IDS) {
            View button = homeControlPanel.findViewById(id);
            if (canFocusHome(button)) return button;
        }
        return null;
    }

    private View upperHomeControl() {
        if (inlineControlCenterVisible()) return inlineEntry(R.id.ccLauncher, R.id.ccSystem);
        View settings = findViewById(R.id.settingsButton);
        if (canFocusHome(settings)) return settings;
        return canFocusHome(wifiButton) ? wifiButton : null;
    }

    private boolean focusUpperHomeControl() {
        if (requestHomeFocus(upperHomeControl())) return true;
        // A visibility change or disabled shortcut must not trap focus in the island.
        if (inlineControlCenterVisible())
            return requestHomeFocus(inlineEntry(R.id.ccSystem, R.id.ccLauncher));
        return requestHomeFocus(wifiButton);
    }

    private View firstDockTile() {
        return favoritesContainer == null || favoritesContainer.getChildCount() == 0
                ? null : favoritesContainer.getChildAt(0);
    }

    private boolean islandActionable() {
        return dynamicIsland != null && dynamicIsland.hasMediaControls();
    }

    private boolean focusIsland() {
        return islandActionable() && dynamicIsland.focusAction();
    }

    private void focusIslandOrDock() {
        if (!focusIsland()) requestHomeFocus(firstDockTile());
    }

    private boolean isInlineBottom(int id) {
        if (!inlineControlCenterVisible()) return false;
        for (int tileId : INLINE_BOTTOM_IDS) if (tileId == id) return true;
        return false;
    }

    private void refreshHomeFocusLinks() {
        if (favoritesContainer == null) return;
        int firstDock = focusId(firstDockTile());
        View settings = findViewById(R.id.settingsButton);
        int island = islandActionable() ? dynamicIsland.getId() : View.NO_ID;
        int upper = focusId(upperHomeControl());
        int inlineBottom = focusId(inlineEntry(R.id.ccSystem, R.id.ccLauncher));
        int up = HomeFocusRouting.dockUp(island, inlineBottom, upper);
        int down = HomeFocusRouting.panelDown(island, firstDock);

        if (inlineControlCenterVisible()) {
            for (int id : INLINE_BOTTOM_IDS) {
                View tile = homeControlPanel.findViewById(id);
                if (tile != null) tile.setNextFocusDownId(HomeFocusRouting.first(down, id));
            }
        }
        if (settings != null) {
            settings.setNextFocusDownId(HomeFocusRouting.first(down, settings.getId()));
            settings.setNextFocusLeftId(HomeFocusRouting.first(focusId(wifiButton), island, settings.getId()));
        }
        if (wifiButton != null) {
            wifiButton.setNextFocusDownId(HomeFocusRouting.first(down, wifiButton.getId()));
            wifiButton.setNextFocusLeftId(HomeFocusRouting.first(island, wifiButton.getId()));
            wifiButton.setNextFocusRightId(HomeFocusRouting.first(focusId(settings), wifiButton.getId()));
        }
        if (dynamicIsland != null) dynamicIsland.setHomeFocusLinks(upper, firstDock);
        for (int i = 0; i < favoritesContainer.getChildCount(); i++) {
            View tile = favoritesContainer.getChildAt(i);
            tile.setNextFocusUpId(HomeFocusRouting.first(up, tile.getId()));
        }
    }

    @Override
    protected void onDestroy() {
        activityResumed = false;
        handler.removeCallbacks(hubBackgroundCleanup);
        hubHome.clear();
        handler.removeCallbacks(updateCheckTick);
        weatherFetchGeneration.incrementAndGet();
        finishHomePreview(false, false);
        webSessionGeneration++;
        webProjectionPending = false;
        stopWebSettings();
        if (packagesReceiverRegistered) {
            unregisterReceiver(packageChanges);
            packagesReceiverRegistered = false;
        }
        if (homeReceiverRegistered) {
            unregisterReceiver(homeReceiver);
            homeReceiverRegistered = false;
        }
        launcherDialogs.dismissAll();
        appsExecutor.shutdownNow();
        appsCallbacks.clear();
        if (appArtwork != null) appArtwork.close();
        if (wallpaperLoader != null) wallpaperLoader.close();
        if (wallpaperPreviewLoader != null) wallpaperPreviewLoader.close();
        stopAmbientMotion();
        super.onDestroy();
        handler.removeCallbacks(ambientIdle);
        if (weatherFx != null) {
            weatherFx.stop();
            weatherFx = null;
        }
        if (garlandView != null) garlandView.stop();
        if (treeView != null) treeView.stop();
        if (dynamicIsland != null) dynamicIsland.detach();
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        scheduleAmbient();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (handleHomePreviewKey(event)) return true;
        int powerKey = event.getKeyCode();
        if (powerKey == KeyEvent.KEYCODE_HOME) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) dismissActiveDialogs();
            return true;
        }
        if (powerKey == KeyEvent.KEYCODE_POWER || powerKey == KeyEvent.KEYCODE_TV_POWER
                || powerKey == KeyEvent.KEYCODE_SLEEP || powerKey == KeyEvent.KEYCODE_WAKEUP) {
            return super.dispatchKeyEvent(event);
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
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
                if (inlineControlCenterVisible()) {
                    View firstTile = homeControlPanel.findViewById(R.id.ccLauncher);
                    if (firstTile != null) firstTile.requestFocus();
                } else showControlCenter();
                return true;
            }

            View focused = getCurrentFocus();
            int id = focused == null ? 0 : focused.getId();
            if (islandActionable() && dynamicIsland.hasFocus()) {
                if (code == KeyEvent.KEYCODE_DPAD_UP
                        || (code == KeyEvent.KEYCODE_DPAD_RIGHT && dynamicIsland.isRightmostAction(focused))) {
                    focusUpperHomeControl();
                    return true; // No available upper control: stay on the current media action.
                }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    requestHomeFocus(firstDockTile());
                    return true;
                }
            }
            if (focused != null && focused.getParent() == favoritesContainer
                    && code == KeyEvent.KEYCODE_DPAD_UP) {
                if (!focusIsland() && !requestHomeFocus(inlineEntry(R.id.ccSystem, R.id.ccLauncher)))
                    focusUpperHomeControl();
                return true;
            }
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
            if (id == R.id.wifiButton && code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                requestHomeFocus(findViewById(R.id.settingsButton));
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && id == R.id.settingsButton) {
                if (!requestHomeFocus(wifiButton)) focusIsland();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && id == R.id.wifiButton) {
                focusIsland();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_DOWN
                    && (id == R.id.wifiButton || id == R.id.settingsButton || isInlineBottom(id))) {
                focusIslandOrDock();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (homePreview != null) finishHomePreview(false, true);
        else closeControlCenter(false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        
        
        dismissActiveDialogs();
        refreshIslandAfterHome();
        maybeAutoCheckUpdates();
    }

    private void refreshIslandAfterHome() {
        if (dynamicIsland == null) return;
        dynamicIsland.refresh();
        handler.removeCallbacks(islandHomeRecheck);
        // Some TV players publish/destroy their session slightly after HOME returns.
        if (activityResumed) handler.postDelayed(islandHomeRecheck, 650L);
    }

    private void dismissActiveDialogs() {
        finishHomePreview(false, false);
        homeGeneration++;
        appsCallbacks.clear();
        if (closeControlCenter(true)) return;
        launcherDialogs.dismissAll();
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
            if (!activityResumed || !animatedAmbientMode()
                    || ambientView == null || ambientView.getVisibility() != View.VISIBLE) return;
            shiftAmbient(System.currentTimeMillis());
            handler.postDelayed(this, 33L);
        }
    };

    private void startAmbientMotion() {
        stopAmbientMotion();
        if (activityResumed && animatedAmbientMode() && ambientView != null
                && ambientView.getVisibility() == View.VISIBLE) handler.post(ambientMotion);
    }

    private void stopAmbientMotion() {
        handler.removeCallbacks(ambientMotion);
    }

    private void shiftAmbient(long timeMs) {
        if (ambientView == null || ambientClock == null
                || !(ambientClock.getParent() instanceof View)) return;
        View block = (View) ambientClock.getParent();
        if (animatedAmbientMode()) {
            float[] offsets = AmbientPosition.offsets(ambientView.getWidth(), ambientView.getHeight(),
                    block.getWidth(), block.getHeight(), dpToPx(32),
                    android.os.SystemClock.elapsedRealtime(), dpToPx(23), dpToPx(17));
            block.setTranslationX(offsets[0]);
            block.setTranslationY(offsets[1]);
        } else {
            // No continuous animation in static mode. Keep the existing small pixel shift
            // once per minute, bounded so it cannot clip text on a compact display.
            float[] offsets = AmbientPosition.staticOffsets(ambientView.getWidth(), ambientView.getHeight(),
                    block.getWidth(), block.getHeight(), timeMs, dpToPx(12), dpToPx(10));
            block.setTranslationX(offsets[0]);
            block.setTranslationY(offsets[1]);
        }
    }

    private void applyAmbientDisplayStyle() {
        boolean moving = animatedAmbientMode();
        int margin = moving ? dpToPx(32) : 0;
        ambientView.setPadding(margin, margin, margin, margin);
        ambientClock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, moving
                ? Math.min(100, screenHeightDp() * .18f)
                : Math.min(132, screenHeightDp() * .24f));
        ambientClock.setTextColor(moving ? 0xFF9A9A9A : 0xFFFFFFFF);
        ambientDate.setTextColor(moving ? 0xFF808080 : 0xCCFFFFFF);
        ambientWeather.setTextColor(moving ? 0xFF808080 : weatherColorLocation);
        ambientHint.setTextColor(moving ? 0xFF666666 : 0xAAFFFFFF);
    }

    private void applyAmbientBehavior() {
        if (ambientView != null && ambientView.getVisibility() == View.VISIBLE) {
            applyAmbientDisplayStyle();
            updateAmbientWeather();
            shiftAmbient(System.currentTimeMillis());
            startAmbientMotion();
        }
        scheduleAmbient();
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
            ambientWeather.setText((animatedAmbientMode() ? "" : lastWeather.icon + " ") + VisibleText.temperature(lastWeather.temp) + "° · "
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
                        // Never trap the viewer behind a dark overlay if snapshot storage is unavailable.
                        captureBeforeUiChange();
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

    private float legacyCenter(String oldKey, boolean horizontal, int span) {
        String cell = prefs.getString(CELL_PREFIX + oldKey, "");
        if (!cell.isEmpty()) {
            try {
                String[] parts = cell.split(",");
                int count = horizontal ? 9 : 5;
                int index = Math.max(0, Math.min(count - 1, Integer.parseInt(parts[horizontal ? 0 : 1])));
                // Old constructor cells were centered in a hard-coded 90% safe region.
                return (.05f + .90f * (index + .5f) / count) * span;
            } catch (RuntimeException ignored) {}
        }
        return Float.NaN;
    }

    private void migrateAxis(SharedPreferences.Editor editor, String newKey, String oldCellKey,
                             boolean horizontal, int span, int renderedSpan, int offsetPx,
                             boolean explicitLegacyOffset, boolean custom) {
        if (prefs.contains(newKey) || renderedSpan <= 0) return;
        int travel = HomeComposition.travel(span, renderedSpan);
        int oldDefault = KEY_DOCK_Y.equals(newKey)
                ? DockGeometry.legacyDefaultPercent(homeLayout()) : homePositionDefault(newKey);
        int target = HomeComposition.pixelAtPercent(travel, oldDefault);
        float oldCenter = custom ? legacyCenter(oldCellKey, horizontal, span) : Float.NaN;
        if (!Float.isNaN(oldCenter)) {
            target = Math.round(oldCenter - renderedSpan / 2f);
        } else if (custom) {
            String pos = prefs.getString(POS_PREFIX + oldCellKey, "");
            if (!pos.isEmpty()) {
                try {
                    target = Integer.parseInt(pos.split(",")[horizontal ? 0 : 1])
                            + Math.round(.05f * span);
                    oldCenter = target;
                } catch (RuntimeException ignored) {}
            }
        }
        if (!Float.isNaN(oldCenter) || explicitLegacyOffset) {
            editor.putInt(newKey, HomeComposition.percentAtPixel(travel, target + offsetPx));
        }
    }

    private void migrateHomePositions(int width, int height, int clockW, int clockH,
                                      int weatherW, int weatherH, float weatherScale,
                                      int dockW, int dockH) {
        if (homePreview != null || prefs.getBoolean(KEY_HOME_POSITIONS_V2, false)) return;
        boolean custom = prefs.getBoolean("home_layout_custom_positions", false);
        SharedPreferences.Editor editor = prefs.edit();
        int oldClockY = prefs.getInt(KEY_CENTER_OFFSET, 0);
        int oldWeatherX = prefs.getInt(KEY_WEATHER_OFFSET, 34) - 34;
        int oldWeatherY = prefs.getInt(KEY_WEATHER_Y, 0);
        int oldDockBottom = prefs.getInt(KEY_DOCK_BOTTOM, 36);
        migrateAxis(editor, KEY_CLOCK_X, "centerBlock", true, width,
                clockW > 0 ? clockW : dpToPx(240), 0, false, custom);
        migrateAxis(editor, KEY_CLOCK_Y, "centerBlock", false, height,
                clockH > 0 ? clockH : dpToPx(120),
                dpToPx(oldClockY), oldClockY != 0, custom);
        // A hidden card's old offsets still migrate against a reasonable intrinsic estimate.
        int renderedWeatherW = (int) Math.ceil(weatherW * (weatherScale > 0f ? weatherScale : .9f));
        int renderedWeatherH = weatherH > 0
                ? (int) Math.ceil(weatherH * weatherScale) : dpToPx(160);
        migrateAxis(editor, KEY_WEATHER_X, "weatherPanel", true, width, renderedWeatherW,
                dpToPx(oldWeatherX), oldWeatherX != 0, custom);
        migrateAxis(editor, KEY_WEATHER_Y_PERCENT, "weatherPanel", false, height, renderedWeatherH,
                dpToPx(oldWeatherY), oldWeatherY != 0, custom);
        migrateAxis(editor, KEY_DOCK_X, "favoritesScroll", true, width, dockW,
                0, false, custom);
        if (!prefs.contains(KEY_DOCK_Y)) {
            if (custom && (!Float.isNaN(legacyCenter("favoritesScroll", false, height))
                    || prefs.contains(POS_PREFIX + "favoritesScroll"))) {
                migrateAxis(editor, KEY_DOCK_Y, "favoritesScroll", false, height, dockH,
                        -dpToPx(oldDockBottom - 36), oldDockBottom != 36, true);
            } else if (oldDockBottom != 36) {
                int travel = HomeComposition.travel(height, dockH);
                editor.putInt(KEY_DOCK_Y, HomeComposition.percentAtPixel(travel, height - dockH - dpToPx(oldDockBottom)));
            }
        }
        editor.putBoolean(KEY_HOME_POSITIONS_V2, true).remove("home_layout_custom_positions");
        editor.remove(KEY_CENTER_OFFSET).remove(KEY_WEATHER_OFFSET).remove(KEY_WEATHER_Y).remove(KEY_DOCK_BOTTOM);
        for (String key : PANEL_KEYS) editor.remove(CELL_PREFIX + key).remove(POS_PREFIX + key);
        editor.apply();
    }

    private void migrateDockBaseline(int displayHeight, int oldDockHeight, int dockHeight) {
        if (homePreview != null || prefs.getBoolean(KEY_DOCK_Y_BASELINE, false)) return;
        SharedPreferences.Editor editor = prefs.edit();
        if (prefs.contains(KEY_DOCK_Y)) {
            int oldPercent = prefs.getInt(KEY_DOCK_Y, DockGeometry.legacyDefaultPercent(homeLayout()));
            int oldTravel = HomeComposition.travel(displayHeight, oldDockHeight);
            int newTravel = HomeComposition.travel(displayHeight, dockHeight);
            editor.putInt(KEY_DOCK_Y, DockGeometry.migratePercent(oldTravel, oldPercent,
                    newTravel, dockLabelClearancePx(), dockBottomMarginPx()));
        }
        // Unset positions use the new 50% baseline rather than inventing a stored override.
        editor.putBoolean(KEY_DOCK_Y_BASELINE, true).apply();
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

    private void applyBackground() {
        wallpaperLoader.cancel();
        final int gen = ++bgGeneration;
        String type = prefs.getString(KEY_BG_TYPE, "wallpaper");
        if ("color".equals(type)) {
            int index = prefs.getInt(KEY_COLOR, 0);
            if (index < 0 || index >= COLORS.length) index = 0;
            setWallpaperResource(COLORS[index]);
            applyWeatherContrast();
            return;
        }
        int index = WallpaperSelection.validIndex(prefs.getInt(KEY_WALLPAPER, 0));
        final int id = WALLPAPERS[index];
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
            id = WALLPAPERS[WallpaperSelection.validIndex(index)];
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
        if (ambientWeather != null) ambientWeather.setTextColor(animatedAmbientMode() ? 0xFF808080 : weatherColorLocation);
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
        int base = visualBoolean(KEY_GLASS_ADAPTIVE, true) ? wallpaperTint : 0xFF1D2533;
        GradientDrawable surface = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{GlassDesign.surfaceColor(base, opacity, weatherDarkText, true),
                        GlassDesign.surfaceColor(base, opacity, weatherDarkText, false)});
        surface.setCornerRadius(dpToPx(radius));
        // The entire glass surface, including its rim, disappears at zero opacity.
        int strokeAlpha = Math.round(66f * Math.max(0, Math.min(100, opacity)) / 100f);
        surface.setStroke(dpToPx(1), (strokeAlpha << 24) | 0x00FFFFFF);
        return surface;
    }

    private void applyAdaptiveGlass() {
        int opacity = visualInt(KEY_GLASS_OPACITY, 78);
        if (glassPreviewView != null) glassPreviewView.setBackground(glassSurface(10, opacity));
        if (favoritesContainer != null) {
            favoritesContainer.setBackground(glassSurface(26, opacity));
        }
        if (centerBlock != null && "islands".equals(homeLayout())) {
            centerBlock.setBackground(glassSurface(18, opacity));
        }
        if (weatherPanel != null) {
            weatherPanel.setBackgroundColor(Color.TRANSPARENT);
        }
        int pillRes = weatherDarkText ? R.drawable.pill_bg_dark : R.drawable.pill_bg;
        View wifi = findViewById(R.id.wifiButton);
        if (wifi != null) wifi.setBackgroundResource(pillRes);
        // The Control Center shortcut keeps its own compact translucent switch capsule.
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
        Set<String> visualHidden = visualHiddenPackages();
        for (ResolveInfo info : activities.values()) {
            if (info.activityInfo == null || info.activityInfo.packageName.equals(getPackageName())) continue;
            String pkg = info.activityInfo.packageName;
            if (visualHidden != null ? visualHidden.contains(pkg)
                    : prefs.getBoolean(KEY_HIDE_BLOAT, false) && SystemOptimizer.isBloat(pkg)) continue;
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
            ComponentName launched = intent.getComponent();
            if (launched != null) MediaHistoryStore.recordOpened(this, launched.getPackageName());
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
            GlassToast.makeText(this, R.string.launch_error, Toast.LENGTH_SHORT).show();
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
        launcherDialogs.builder(this)
                .setTitle(R.string.sort_apps)
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (!captureBeforeUiChange()) return;
                        prefs.edit().putString(KEY_APP_SORT, keys[which]).apply();
                        dialog.dismiss();
                        GlassToast.makeText(MainActivity.this,
                                getString(R.string.sort_applied, labels[which]), Toast.LENGTH_SHORT).show();
                        if (refreshAppsDialog != null) refreshAppsDialog.run();
                        else if (activityResumed) showAppsGrid();
                    }
                })
                .show();
    }

    private void toggleFavorite(AppInfo app) {
        if (!captureBeforeUiChange()) return;
        if (favorites.contains(app.key)) {
            favorites.remove(app.key);
            GlassToast.makeText(this, R.string.removed_favorite, Toast.LENGTH_SHORT).show();
        } else {
            favorites.add(app.key);
            GlassToast.makeText(this, R.string.added_favorite, Toast.LENGTH_SHORT).show();
        }
        saveFavorites();
        renderFavorites();
    }

    private Set<String> dockAvailableKeys() {
        Set<String> keys = new HashSet<>();
        for (AppInfo app : apps) keys.add(app.key);
        return keys;
    }

    private boolean dockEditIsCurrent() {
        return dockOrderEdit != null && dockOrderEdit.isCurrent(favorites, dockAvailableKeys());
    }

    private TextView dockMenuRow(int text, int icon) {
        TextView row = new TextView(this);
        row.setText(text);
        row.setTextSize(17);
        row.setTextColor(Color.WHITE);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpToPx(14), 0, dpToPx(14), 0);
        row.setBackgroundResource(R.drawable.home_settings_row);
        row.setCompoundDrawablesWithIntrinsicBounds(icon, 0, 0, 0);
        row.setCompoundDrawablePadding(dpToPx(12));
        row.setFocusable(true);
        row.setClickable(true);
        row.setDefaultFocusHighlightEnabled(false);
        row.setId(View.generateViewId());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dpToPx(54));
        lp.bottomMargin = dpToPx(7);
        row.setLayoutParams(lp);
        return row;
    }

    /** Long OK opens a contextual menu; moving is a draft until a fresh OK. */
    private void showDockContextMenu(final AppInfo app, final View anchor) {
        if (!favorites.contains(app.key) || !anchor.isAttachedToWindow()
                || isFinishing() || isDestroyed()
                || (dockContextDialog != null && dockContextDialog.isShowing())) return;
        final int oldIndex = favoritesContainer.indexOfChild(anchor);
        // Long OK transfers the remaining key-up to the new window. Release the
        // old tile's press feedback now rather than leaving it visually pressed.
        anchor.setPressed(false);
        View anchorFrame = anchor.findViewById(R.id.dockIconFrame);
        if (anchorFrame != null) {
            anchorFrame.animate().cancel();
            float normalScale = anchor.hasFocus()
                    ? GlassDesign.focusScale(DeviceProfile.get(this).tier() == DeviceProfile.Tier.LOW)
                    : 1f;
            anchorFrame.setScaleX(normalScale);
            anchorFrame.setScaleY(normalScale);
        }
        final String[] restoreKey = {app.key};
        final boolean[] refresh = {false};

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundResource(R.drawable.cc_panel_glass);
        panel.setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12));

        TextView title = new TextView(this);
        title.setText(VisibleText.normalize(app.label));
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setTextSize(20);
        title.setTextColor(Color.WHITE);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(dpToPx(5), 0, dpToPx(5), dpToPx(3));
        panel.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(R.string.dock_menu_title);
        subtitle.setTextColor(0xBFFFFFFF);
        subtitle.setTextSize(12);
        subtitle.setPadding(dpToPx(5), 0, dpToPx(5), dpToPx(10));
        panel.addView(subtitle);

        TextView move = dockMenuRow(R.string.dock_menu_move, R.drawable.ic_dock_move);
        TextView hide = dockMenuRow(R.string.dock_menu_hide, R.drawable.ic_dock_hide);
        panel.addView(move);
        panel.addView(hide);
        move.setNextFocusDownId(hide.getId());
        hide.setNextFocusUpId(move.getId());

        TextView hint = new TextView(this);
        hint.setText(R.string.dock_menu_hint);
        hint.setTextColor(0xD4FFFFFF);
        hint.setTextSize(12);
        hint.setPadding(dpToPx(5), dpToPx(3), dpToPx(5), 0);
        panel.addView(hint);
        if (new DockOrderEdit(favorites, dockAvailableKeys(), app.key).count() <= 1) {
            move.setVisibility(View.GONE);
        }

        final AlertDialog dialog = launcherDialogs.builder(this).setView(panel).create();
        dockContextDialog = dialog;
        final Runnable updateMoveRow = () -> {
            if (!dockEditIsCurrent()) return;
            move.setText(getString(R.string.dock_move_position, dockOrderEdit.position(), dockOrderEdit.count()));
            move.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0);
            move.setGravity(Gravity.CENTER);
        };
        move.setOnClickListener(v -> {
            if (dockOrderEdit == null) {
                DockOrderEdit draft = new DockOrderEdit(favorites, dockAvailableKeys(), app.key);
                if (draft.count() <= 1 || !draft.isCurrent(favorites, dockAvailableKeys())) return;
                dockOrderEdit = draft;
                hide.setVisibility(View.GONE);
                move.setNextFocusDownId(move.getId());
                move.setNextFocusUpId(move.getId());
                move.setNextFocusLeftId(move.getId());
                move.setNextFocusRightId(move.getId());
                subtitle.setText(R.string.dock_menu_move);
                hint.setText(R.string.dock_move_hint);
                updateMoveRow.run();
                renderFavorites(); // Highlight the live draft behind the popup, without writing preferences.
                move.requestFocus();
                return;
            }
            if (dockEditIsCurrent()) {
                if (!captureBeforeUiChange()) return;
                favorites = new LinkedHashSet<>(dockOrderEdit.order());
                saveFavorites();
                refresh[0] = true;
            }
            dialog.dismiss();
        });
        hide.setOnClickListener(v -> {
            if (dockOrderEdit != null) return;
            if (favorites.contains(app.key)) {
                if (!captureBeforeUiChange()) return;
                favorites.remove(app.key);
                saveFavorites(); // Only dock membership changes; never touch hidden apps.
                restoreKey[0] = null;
                refresh[0] = true;
                GlassToast.makeText(this, R.string.dock_hidden, Toast.LENGTH_SHORT).show();
            }
            dialog.dismiss();
        });

        DockMenuConfirm confirm = new DockMenuConfirm();
        dialog.setOnKeyListener((d, key, event) -> {
            if (key == KeyEvent.KEYCODE_HOME) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) dismissActiveDialogs();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
                    || key == KeyEvent.KEYCODE_NUMPAD_ENTER || key == KeyEvent.KEYCODE_BUTTON_A) {
                // Ignore auto-repeat and the release of the original long OK.
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    confirm.down(event.getDownTime(), event.getRepeatCount());
                } else if (event.getAction() == KeyEvent.ACTION_UP
                        && confirm.up(event.getDownTime(), event.isCanceled())) {
                    View focused = dialog.getCurrentFocus();
                    if (focused == move || focused == hide) focused.performClick();
                }
                return true;
            }
            if (dockOrderEdit != null && (key == KeyEvent.KEYCODE_DPAD_LEFT
                    || key == KeyEvent.KEYCODE_DPAD_RIGHT || key == KeyEvent.KEYCODE_DPAD_UP
                    || key == KeyEvent.KEYCODE_DPAD_DOWN)) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    if (!dockEditIsCurrent()) {
                        dialog.dismiss();
                    } else if (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        if (dockOrderEdit.move(key == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1)) {
                            renderFavorites();
                            updateMoveRow.run();
                        }
                    }
                }
                return true;
            }
            return false; // Back dismisses normally and discards any draft.
        });
        dialog.setOnDismissListener(d -> {
            boolean hadDraft = dockOrderEdit != null;
            dockOrderEdit = null;
            dockContextDialog = null;
            if (isFinishing() || isDestroyed()) return;
            if (hadDraft || refresh[0]) renderFavorites();
            if (activityResumed) {
                favoritesContainer.post(() -> {
                    if (dockContextDialog == null && activityResumed) {
                        focusDockItem(restoreKey[0], oldIndex, true);
                    }
                });
                scheduleAmbient();
            }
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
            int margin = dpToPx(16);
            int width = Math.max(1, Math.min(dpToPx(328), metrics.widthPixels - 2 * margin));
            panel.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.AT_MOST));
            int height = panel.getMeasuredHeight();
            int[] anchorLocation = new int[2];
            anchor.getLocationOnScreen(anchorLocation);
            int x = Math.max(margin, Math.min(metrics.widthPixels - width - margin,
                    anchorLocation[0] + (anchor.getWidth() - width) / 2));
            int above = anchorLocation[1] - height - dpToPx(10);
            int below = anchorLocation[1] + anchor.getHeight() + dpToPx(10);
            int y = above >= margin ? above : Math.min(below, metrics.heightPixels - height - margin);
            WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.x = x;
            lp.y = Math.max(margin, y);
            dialog.getWindow().setAttributes(lp);
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        (move.getVisibility() == View.VISIBLE ? move : hide).requestFocus();
    }

    private void focusDockItem(String key, int fallback, boolean requestFocus) {
        if (favoritesContainer == null || favoritesContainer.getChildCount() == 0) return;
        View target = favoritesContainer.getChildAt(
                Math.max(0, Math.min(fallback, favoritesContainer.getChildCount() - 1)));
        for (int i = 0; i < favoritesContainer.getChildCount(); i++) {
            View item = favoritesContainer.getChildAt(i);
            if (item.getTag() instanceof AppInfo && ((AppInfo) item.getTag()).key.equals(key)) {
                target = item;
                break;
            }
        }
        if (requestFocus) target.requestFocus();
        scrollDockToFocused(target);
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

    private void bindControlCenterTile(View root, int tileId, int glyphId,
                                       ControlCenterMotion.Motion motion, CharSequence detail) {
        View tile = root.findViewById(tileId);
        ImageView glyph = root.findViewById(glyphId);
        TextView contextLabel = root.findViewById(R.id.ccContextLabel);
        ControlCenterMotion.bind(tile, glyph, motion, (focusedTile, focused) -> {
            if (contextLabel == null) return;
            if (focused && ControlCenterCaption.showFor(motion)) {
                contextLabel.setTag(focusedTile);
                contextLabel.setText(ControlCenterCaption.text(focusedTile.getContentDescription(), detail));
                contextLabel.setVisibility(View.VISIBLE);
            } else if (focused || contextLabel.getTag() == focusedTile) {
                // A labelled tile never repeats its text below the round controls.
                // Clear only the owning tile on blur, so focus order cannot hide a new caption.
                contextLabel.setTag(null);
                contextLabel.setText("");
                contextLabel.setVisibility(View.INVISIBLE);
            }
        });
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
        AppleIcons.applyOutline(frame);
        final float density = getResources().getDisplayMetrics().density;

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
                        if (!hasFocus) edge.cancelSweep();
                        edge.setAlpha(hasFocus ? 255 : 0);
                        edge.setAmbientGlow(accent, hasFocus ? 0.65f : 0f, false);
                        // One inexpensive rounded-icon reflection on a genuine home focus
                        // acquisition, not on every settings-preview rebuild. It runs in
                        // all graphics modes, but not when reduced motion disables animation.
                        if (DockGeometry.startFocusReflection(hasFocus, animOn, rebuildingDock,
                                homePreview != null, hasWindowFocus(), v.getParent() == favoritesContainer)) {
                            edge.triggerSweep();
                        }
                        if (hasFocus) frame.setTranslationX(0f);
                        if (hasFocus) scrollDockToFocused(v);
                        if (v.getParent() == favoritesContainer) updateFocusedDockLabel();
                        if (favoritesContainer != null) {
                            if (hasFocus) {
                                applyDockNeighborWave(favoritesContainer.indexOfChild(v));
                            } else {
                                rootView.post(new Runnable() {
                                    @Override public void run() {
                                        if (favoritesContainer != null && !favoritesContainer.hasFocus()) {
                                            applyDockNeighborWave(-1);
                                        }
                                    }
                                });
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
                || DeviceProfile.get(this).tier() == DeviceProfile.Tier.LOW
                || renderedDockMetrics == null || renderedDockMetrics.scrolling) return;
        // Never translate a full tile outside the finite viewport.
        float shift = (leftEdge ? 1f : -1f) * Math.min(dpToPx(8),
                renderedDockMetrics.horizontalPadding * .5f);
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
        DockGeometry.Metrics metrics = dockMetrics(contentWidthPx(), dockItemCount());
        renderedDockMetrics = metrics;
        rebuildingDock = true;
        if (dockFocusLabel != null) dockFocusLabel.clearLabel();
        favoritesContainer.setBackground(glassSurface(26, visualInt(KEY_GLASS_OPACITY, 78)));
        favoritesContainer.setForeground(null);
        favoritesContainer.setPadding(metrics.horizontalPadding, metrics.verticalPadding,
                metrics.horizontalPadding, metrics.verticalPadding);
        ((android.widget.HorizontalScrollView) favoritesScroll).setSmoothScrollingEnabled(false);
        favoritesContainer.removeAllViews();
        Map<String, AppInfo> byKey = new HashMap<String, AppInfo>();
        for (AppInfo app : apps) byKey.put(app.key, app);
        boolean previewOrder = dockEditIsCurrent();
        Iterable<String> order = previewOrder ? dockOrderEdit.order() : favorites;
        for (String key : order) {
            AppInfo app = byKey.get(key);
            if (app == null) continue;
            View item = makeDockView(app, metrics.icon);
            if (previewOrder && key.equals(dockOrderEdit.selected())) {
                // Keep the selected item identifiable even though focus is in the popup.
                GradientDrawable outline = new GradientDrawable();
                outline.setColor(Color.TRANSPARENT);
                outline.setCornerRadius(AppleIcons.cornerRadius(metrics.icon));
                outline.setStroke(dpToPx(3), 0xFFF7FCFF);
                item.findViewById(R.id.dockIconFrame).setForeground(outline);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(metrics.icon, metrics.icon);
            lp.setMargins(0, 0, metrics.gap, 0);
            item.setLayoutParams(lp);
            if (item.getId() == View.NO_ID) item.setId(View.generateViewId());
            favoritesContainer.addView(item);
        }
        View allAppsTile = makeAllAppsTile(metrics.icon);
        LinearLayout.LayoutParams allLp = new LinearLayout.LayoutParams(metrics.icon, metrics.icon);
        allLp.setMargins(0, 0, 0, 0);
        allAppsTile.setLayoutParams(allLp);
        favoritesContainer.addView(allAppsTile);

        int childCount = favoritesContainer.getChildCount();
        for (int i = 0; i < childCount; i++) {
            View child = favoritesContainer.getChildAt(i);
            if (i > 0) child.setNextFocusLeftId(favoritesContainer.getChildAt(i - 1).getId());
            if (i < childCount - 1) child.setNextFocusRightId(favoritesContainer.getChildAt(i + 1).getId());
        }
        refreshHomeFocusLinks();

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
        rebuildingDock = false;
        favoritesScroll.post(() -> {
            centerDockScroll();
            alignDockViewport();
        });
    }

    private void centerDockScroll() {
        // The dock viewport is measured to its content and placed independently on the display.
        if (favoritesScroll != null && favoritesContainer != null) requestHomeLayout();
    }

    private View makeAllAppsTile(final int dockPx) {
        View view = LayoutInflater.from(this).inflate(R.layout.dock_item, null);
        view.setId(View.generateViewId());
        FrameLayout frame = view.findViewById(R.id.dockIconFrame);
        frame.setLayoutParams(new FrameLayout.LayoutParams(dockPx, dockPx, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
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

    private void alignDockViewport() {
        if (favoritesScroll == null || favoritesContainer == null) return;
        if (dockEditIsCurrent()) {
            focusDockItem(dockOrderEdit.selected(), 0, false);
            return;
        }
        View focused = favoritesContainer.findFocus();
        if (focused != null && focused.getParent() == favoritesContainer) {
            scrollDockToFocused(focused);
        } else if (renderedDockMetrics != null && !renderedDockMetrics.scrolling) {
            favoritesScroll.scrollTo(0, 0);
        }
    }

    private void scrollDockToFocused(View v) {
        if (favoritesScroll == null || v == null || favoritesContainer == null
                || v.getParent() != favoritesContainer || renderedDockMetrics == null) return;
        DockGeometry.Metrics metrics = renderedDockMetrics;
        int index = favoritesContainer.indexOfChild(v);
        if (index < 0) return;
        int targetX = metrics.scrollForFocus(index);
        // Overflow is a whole-cell viewport: move atomically by the stride so the
        // remote never parks the shelf with a clipped half icon at either edge.
        favoritesScroll.scrollTo(targetX, 0);
        favoritesScroll.post(() -> {
            if (renderedDockMetrics == metrics && v.getParent() == favoritesContainer
                    && (v.hasFocus() || (dockEditIsCurrent() && v.getTag() instanceof AppInfo
                    && dockOrderEdit.selected().equals(((AppInfo) v.getTag()).key)))) {
                favoritesScroll.scrollTo(targetX, 0);
            }
        });
    }

    private View makeDockView(final AppInfo app, final int dockPx) {
        View view = LayoutInflater.from(this).inflate(R.layout.dock_item, null);
        View frame = view.findViewById(R.id.dockIconFrame);
        frame.setLayoutParams(new FrameLayout.LayoutParams(dockPx, dockPx, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        frame.setForeground(new GlassEdgeDrawable(getResources().getDisplayMetrics().density, 1, 80, 0));
        String pkg = app.key.contains("/") ? app.key.substring(0, app.key.indexOf('/')) : app.key;
        Drawable icon = AppleIcons.dockIcon(this, pkg, app.icon, dockPx);
        ((ImageView) view.findViewById(R.id.dockIcon)).setImageDrawable(icon);
        String label = dockAppName(app);
        view.setDefaultFocusHighlightEnabled(false);
        view.setNextFocusUpId(R.id.settingsButton);
        view.setContentDescription(getString(R.string.lgt_245, label));
        bindDockFocus(view);
        view.setTag(app);
        view.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { launch((AppInfo) v.getTag()); }
        });
        view.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                showDockContextMenu((AppInfo) v.getTag(), v);
                return true;
            }
        });
        return view;
    }

    private String dockAppName(AppInfo app) {
        String label = app.label == null ? "" : app.label;
        return label.endsWith(" +") ? label.substring(0, label.length() - 2).trim() : label;
    }

    private void updateFocusedDockLabel() {
        if (dockFocusLabel == null) return;
        View focused = favoritesContainer == null ? null : favoritesContainer.findFocus();
        boolean childFocused = focused != null && focused.getParent() == favoritesContainer;
        if (favoritesScroll == null || !DockGeometry.showFocusedLabel(
                visualBoolean(KEY_DOCK_LABELS, false), activityResumed, hasWindowFocus(), childFocused,
                dockContextDialog != null && dockContextDialog.isShowing(),
                ambientView != null && ambientView.getVisibility() == View.VISIBLE)) {
            dockFocusLabel.clearLabel();
            return;
        }
        String name = focused.getTag() instanceof AppInfo
                ? dockAppName((AppInfo) focused.getTag()) : getString(R.string.all_apps);
        View iconFrame = focused.findViewById(R.id.dockIconFrame);
        dockFocusLabel.showAdaptive(name, iconFrame != null ? iconFrame : focused, favoritesScroll);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus && favoritesContainer != null) {
            for (int i = 0; i < favoritesContainer.getChildCount(); i++) {
                View frame = favoritesContainer.getChildAt(i).findViewById(R.id.dockIconFrame);
                if (frame != null && frame.getForeground() instanceof GlassEdgeDrawable) {
                    ((GlassEdgeDrawable) frame.getForeground()).cancelSweep();
                }
            }
        }
        updateFocusedDockLabel();
    }

    private void migrateWallpaperSelection() {
        String key = "wallpaper_static_21";
        if (prefs.getBoolean(key, false)) return;
        boolean previous28 = prefs.getBoolean("wallpaper_static_28", false);
        boolean expanded = prefs.getBoolean("wallpaper_collection_38", false);
        SharedPreferences.Editor edit = prefs.edit();
        if (prefs.contains(KEY_WALLPAPER)) {
            edit.putInt(KEY_WALLPAPER, WallpaperSelection.migrateCatalogIndex(
                    prefs.getInt(KEY_WALLPAPER, -1), previous28, expanded));
        }
        if (prefs.contains(KEY_SLIDESHOW_SET)) {
            edit.putString(KEY_SLIDESHOW_SET, WallpaperSelection.migrateCatalogSlideshow(
                    prefs.getString(KEY_SLIDESHOW_SET, ""), previous28, expanded));
        }
        edit.putBoolean("wallpaper_collection_38", true)
                .putBoolean("wallpaper_static_28", true).putBoolean(key, true).apply();
    }

    private List<Integer> slideshowSelection() {
        return WallpaperSelection.decodeSlideshow(prefs.getString(KEY_SLIDESHOW_SET, ""));
    }

    private String slideshowCountLabel() {
        int n = slideshowSelection().size();
        return getString(R.string.wallpaper_selected_count, n, WALLPAPER_COUNT);
    }

    private void scheduleSlideshow() {
        handler.removeCallbacks(slideshowTick);
        if (ambientView != null && ambientView.getVisibility() == View.VISIBLE) return;
        if (!prefs.getBoolean(KEY_SLIDESHOW, false) || slideshowSelection().isEmpty()) return;
        int intervalIndex = prefs.getInt(KEY_SLIDESHOW_INTERVAL, 1);
        if (intervalIndex < 0 || intervalIndex >= SLIDESHOW_MS.length) intervalIndex = 1;
        handler.postDelayed(slideshowTick, SLIDESHOW_MS[intervalIndex]);
    }

    private void showWallpaperCollection(final AlertDialog settingsDialog) {
        List<Integer> selected = new ArrayList<>();
        int current = "wallpaper".equals(prefs.getString(KEY_BG_TYPE, "wallpaper"))
                ? prefs.getInt(KEY_WALLPAPER, -1) : -1;
        if (current >= 0 && current < WALLPAPER_COUNT) selected.add(current);
        com.liquidglasstv.launcher.ui.WallpaperGallery.show(this, launcherDialogs.builder(this), WALLPAPERS,
                getResources().getStringArray(R.array.wallpaper_names), selected, false,
                R.string.lgt_100, this::refreshSettingsSection, selection -> {
                    int index = selection.get(0);
                    if (!captureBeforeUiChange()) return;
                    prefs.edit().putString(KEY_BG_TYPE, "wallpaper").putInt(KEY_WALLPAPER, index).apply();
                    applyBackground();
                    applyWeatherStyle();
                    scheduleSlideshow();
                    refreshSettingsSection();
                });
    }

    private void showWallpaperPreview() {
        View view = LayoutInflater.from(this).inflate(R.layout.wallpaper_preview, null);
        final FrameLayout frame = (FrameLayout) view.findViewById(R.id.previewFrame);
        final TextView name = (TextView) view.findViewById(R.id.previewName);
        Button prev = (Button) view.findViewById(R.id.previewPrev);
        Button next = (Button) view.findViewById(R.id.previewNext);
        Button choose = (Button) view.findViewById(R.id.previewChoose);
        final int[] index = {Math.max(0, Math.min(WALLPAPER_COUNT - 1, prefs.getInt(KEY_WALLPAPER, 0)))};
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

        final AlertDialog dialog = launcherDialogs.builder(this).setView(view).create();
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
                int id = WALLPAPERS[index[0]];
                previewLoader.load(id, (drawable, resId) -> {
                    if (drawable != null && previewWallpaper != null) previewWallpaper.setBackground(drawable);
                });
                if (index[0] >= 0 && index[0] < names.length) name.setText(names[index[0]]);
            }
        };
        final Runnable stepPrev = new Runnable() {
            @Override public void run() {
                index[0] = (index[0] - 1 + WALLPAPER_COUNT) % WALLPAPER_COUNT;
                render[0].run();
            }
        };
        final Runnable stepNext = new Runnable() {
            @Override public void run() {
                index[0] = (index[0] + 1) % WALLPAPER_COUNT;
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
                if (!captureBeforeUiChange()) return;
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
        boolean clock24 = visualBoolean(KEY_CLOCK_24, true);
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
        String style = visualString(KEY_WEATHER_STYLE, "card");
        View wLine = mini.findViewById(R.id.weatherLine);
        View wCard = mini.findViewById(R.id.weatherCard);
        View wStrip = mini.findViewById(R.id.weatherStrip);
        if (wLine != null) wLine.setVisibility("line".equals(style) ? View.VISIBLE : View.GONE);
        if (wCard != null) wCard.setVisibility("card".equals(style) ? View.VISIBLE : View.GONE);
        if (wStrip != null) wStrip.setVisibility("strip".equals(style) ? View.VISIBLE : View.GONE);
        View wPanel = mini.findViewById(R.id.weatherPanel);
        int previewW = contentWidthPx(), previewH = contentHeightPx();
        if (wPanel != null) {
            wPanel.setVisibility(visualBoolean(KEY_SHOW_WEATHER, true) ? View.VISIBLE : View.GONE);
            int naturalW = dpToPx("line".equals(style) ? 340 : 280);
            int naturalH = measureHome(wPanel, naturalW, true);
            float scale = namedSizeValue(KEY_WEATHER_SIZE, WEATHER_SIZE_DEFAULT, WEATHER_SIZE_MIN, WEATHER_SIZE_MAX) / 100f;
            placeHome(wPanel, HomeComposition.place(previewW, previewH, naturalW, naturalH, scale,
                    homePosition(KEY_WEATHER_X), homePosition(KEY_WEATHER_Y_PERCENT)), true);
        }
        TextView g = mini.findViewById(R.id.greeting);
        boolean greetingVisible = visualBoolean(KEY_SHOW_GREETING, true)
                && !"minimal".equals(clockStyle()) && !"compact".equals(clockStyle());
        if (g != null) g.setVisibility(greetingVisible ? View.VISIBLE : View.GONE);
        TextView c = mini.findViewById(R.id.clock);
        if (c != null) {
            c.setVisibility(visualBoolean(KEY_SHOW_CLOCK, true) ? View.VISIBLE : View.GONE);
            c.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, clockSizeSp());
            c.setTypeface(clockTypeface());
        }
        TextView d = mini.findViewById(R.id.date);
        if (d != null) d.setVisibility(showHomeDate() ? View.VISIBLE : View.GONE);
        float labelSp = Math.max(14f, Math.min(28f, clockSizeSp() * .1875f));
        if (g != null) g.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, labelSp);
        if (d != null) d.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, labelSp);
        View previewClock = mini.findViewById(R.id.centerBlock);
        if (previewClock != null) {
            if ("islands".equals(homeLayout())) {
                previewClock.setBackground(glassSurface(18, visualInt(KEY_GLASS_OPACITY, 78)));
                int pad = dpToPx(18);
                previewClock.setPadding(pad, pad, pad, pad);
            }
            previewClock.measure(View.MeasureSpec.makeMeasureSpec(previewW, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            placeHome(previewClock, HomeComposition.place(previewW, previewH, previewClock.getMeasuredWidth(),
                    previewClock.getMeasuredHeight(), 1f, homePosition(KEY_CLOCK_X), homePosition(KEY_CLOCK_Y)), true);
        }
        View w = mini.findViewById(R.id.wifiButton);
        if (w != null) w.setVisibility(visualBoolean(KEY_SHOW_WIFI, false) ? View.VISIBLE : View.GONE);
        View cp = mini.findViewById(R.id.settingsButton);
        if (cp != null) cp.setVisibility(visualBoolean(KEY_SHOW_CONTROL_PANEL, true) ? View.VISIBLE : View.GONE);
        View previewTop = mini.findViewById(R.id.topButtons);
        if (previewTop != null && "control_center".equals(homeLayout())) previewTop.setVisibility(View.GONE);
        View previewPanel = mini.findViewById(R.id.homeControlPanel);
        if (previewPanel != null && "control_center".equals(homeLayout())) {
            previewPanel.setVisibility(View.VISIBLE);
            int naturalW = Math.min(dpToPx(360), Math.max(dpToPx(320), Math.round(previewW * .36f)));
            int naturalH = measureHome(previewPanel, naturalW, true);
            placeHome(previewPanel, HomeComposition.fit(dpToPx(12), dpToPx(12), previewW - dpToPx(24),
                    previewH - dpToPx(24), naturalW, naturalH, 1f, 1f, 0f, 0, 0), true);
        }

        LinearLayout dock = (LinearLayout) mini.findViewById(R.id.favoritesContainer);
        if (dock != null) {
            float dens = getResources().getDisplayMetrics().density;
            dock.setForeground(new GlassEdgeDrawable(dens, 1, 80, Math.round(dens * 28.85f)));
            dock.removeAllViews();
            Map<String, AppInfo> byKey = new HashMap<String, AppInfo>();
            for (AppInfo app : apps) byKey.put(app.key, app);
            DockGeometry.Metrics metrics = dockMetrics(previewW, dockItemCount());
            for (String key : favorites) {
                AppInfo app = byKey.get(key);
                if (app == null) continue;
                View item = makeDockView(app, metrics.icon);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(metrics.icon, metrics.icon);
                ilp.setMargins(0, 0, metrics.gap, 0);
                item.setLayoutParams(ilp);
                dock.addView(item);
            }
            View all = makeAllAppsTile(metrics.icon);
            dock.addView(all, new LinearLayout.LayoutParams(metrics.icon, metrics.icon));
            dock.setPadding(metrics.horizontalPadding, metrics.verticalPadding,
                    metrics.horizontalPadding, metrics.verticalPadding);
            View previewDock = mini.findViewById(R.id.favoritesScroll);
            if (previewDock != null) placeHome(previewDock, DockGeometry.place(previewW, previewH,
                    metrics.viewport, metrics.height(),
                    homePosition(KEY_DOCK_X), homePosition(KEY_DOCK_Y),
                    dockLabelClearancePx(), dockBottomMarginPx()), false);
        }
    }

    private String[] settingsSections() {
        SettingsSection[] sections = SettingsSection.values();
        String[] result = new String[sections.length];
        for (int i = 0; i < sections.length; i++) result[i] = getString(sections[i].title);
        return result;
    }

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
        nav.setPadding(0, dpToPx(8), dpToPx(12), dpToPx(8));
        navScroll.addView(nav);
        shell.addView(navScroll, new LinearLayout.LayoutParams(dpToPx(228), -1));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dpToPx(22), dpToPx(8), 0, 0);
        shell.addView(right, new LinearLayout.LayoutParams(0, -1, 1f));
        TextView title = new TextView(this);
        title.setTextSize(24);
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(null, Typeface.BOLD);
        right.addView(title);
        TextView subtitle = new TextView(this);
        subtitle.setTextColor(0xCCFFFFFF);
        subtitle.setTextSize(13);
        subtitle.setPadding(0, dpToPx(4), 0, dpToPx(10));
        right.addView(subtitle);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        right.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        final AlertDialog dialog = launcherDialogs.builder(this).setView(shell).create();
        settingsDialogOpen = true;
        settingsPanelDialog = dialog;
        lastModalDialog = dialog;
        settingsTitleRef = title;
        settingsSubtitleRef = subtitle;
        settingsContentRef = body;
        String[] labels = settingsSections();
        final View[] rows = new View[labels.length];
        final int[] selected = {Math.max(0, Math.min(labels.length - 1, settingsSectionRef))};
        final int[] lastFocusedRow = new int[labels.length];
        final Runnable rememberRight = () -> {
            int at = body.getFocusables(View.FOCUS_FORWARD).indexOf(body.findFocus());
            if (at >= 0) lastFocusedRow[selected[0]] = at;
        };
        final Runnable focusRight = () -> {
            java.util.ArrayList<View> focusables = body.getFocusables(View.FOCUS_FORWARD);
            if (!focusables.isEmpty()) focusables.get(Math.min(lastFocusedRow[selected[0]], focusables.size() - 1)).requestFocus();
        };
        final Runnable update = () -> {
            for (int i = 0; i < rows.length; i++) rows[i].setSelected(i == selected[0]);
            renderSettingsSection(selected[0], title, subtitle, body, dialog);
            scroll.scrollTo(0, 0);
        };
        TextView heading = new TextView(this);
        heading.setText(R.string.settings_launcher_title);
        heading.setTextSize(20);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setTextColor(0xFFFFFFFF);
        heading.setPadding(dpToPx(8), 0, dpToPx(8), dpToPx(18));
        nav.addView(heading);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView item = new TextView(this);
            item.setText(labels[i]);
            item.setTextSize(16);
            item.setTextColor(0xFFFFFFFF);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setMaxLines(2);
            item.setPadding(dpToPx(12), 0, dpToPx(8), 0);
            item.setCompoundDrawablesWithIntrinsicBounds(SettingsSection.at(i).icon, 0, 0, 0);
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
                    focusRight.run();
                    return true;
                }
                return false;
            });
        }
        View spacer = new View(this);
        nav.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));
        LinearLayout restart = settingsRowBase(nav, getString(R.string.restart_launcher), null,
                R.drawable.ic_settings_restart, false);
        restart.setOnClickListener(v -> { dialog.dismiss(); recreate(); });
        update.run();
        dialog.setOnDismissListener(d -> {
            if (homePreview != null && homePreview.dialog == dialog) finishHomePreview(false, false);
            settingsDialogOpen = false;
            settingsPanelDialog = null;
            resumeEffectsAfterDialog();
            scheduleAmbient();
        });
        final boolean[] sidebarBack = {false};
        dialog.setOnKeyListener((d, code, event) -> {
            if (handleHomePreviewKey(event)) return true;
            if (handleInlineEditBack(event)) return true;
            if (sidebarBack[0] && code == KeyEvent.KEYCODE_BACK) {
                if (event.getAction() == KeyEvent.ACTION_UP) sidebarBack[0] = false;
                return true;
            }
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_HOME) { dismissActiveDialogs(); return true; }
            // Android's geometric FocusFinder can jump columns beyond the first/last row.
            // Keep each vertical direction in its own column, even after a section refresh.
            if (moveSettingsColumn(body, code) || moveSettingsColumn(nav, code)) return true;
            if ((code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_BACK)
                    && body.hasFocus() && inlineEditCancel == null) {
                rememberRight.run();
                if (code == KeyEvent.KEYCODE_BACK) sidebarBack[0] = true;
                rows[selected[0]].requestFocus();
                return true;
            }
            return false;
        });
        dialog.show();
        pauseEffectsForDialog();
        WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
        lp.gravity = Gravity.CENTER;
        dialog.getWindow().setAttributes(lp);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        dialog.getWindow().setLayout(Math.min(dpToPx(1000), getResources().getDisplayMetrics().widthPixels - dpToPx(32)),
                getResources().getDisplayMetrics().heightPixels - dpToPx(40));
        rows[selected[0]].requestFocus();
    }

    private void showLauncherSettingsPanel() {
        if (getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density >= 720f) {
            showWideLauncherSettingsPanel();
            return;
        }
        final View view = LayoutInflater.from(this).inflate(R.layout.dialog_launcher_settings, null);
        final LinearLayout content = (LinearLayout) view.findViewById(R.id.settingsContent);
        final View panel = view.findViewById(R.id.settingsPanel);
        final ScrollView scroll = (ScrollView) view.findViewById(R.id.settingsScroll);
        final android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        final Runnable[] resize = new Runnable[1];
        final AlertDialog dialog = launcherDialogs.builder(this).setView(view).create();
        settingsDialogOpen = true;
        settingsPanelDialog = dialog;
        lastModalDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                if (homePreview != null && homePreview.dialog == dialog) finishHomePreview(false, false);
                settingsDialogOpen = false;
                settingsPanelDialog = null;
                resumeEffectsAfterDialog();
                scheduleAmbient();
            }
        });
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override public boolean onKey(DialogInterface d, int code, KeyEvent event) {
                if (handleHomePreviewKey(event)) return true;
                if (handleInlineEditBack(event)) return true;
                if (event.getAction() == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_HOME) {
                    dismissActiveDialogs();
                    return true;
                }
                // The compact accordion is one column, including section headers.
                return event.getAction() == KeyEvent.ACTION_DOWN && moveSettingsColumn(content, code);
            }
        });

        TextView title = new TextView(this);
        title.setText(getString(R.string.settings_launcher_title));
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
        final int[] open = {Math.max(0, Math.min(labels.length - 1, settingsSectionRef))};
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
            headText.setText(labels[i]);
            headText.setTextSize(16);
            headText.setTextColor(0xFFFFFFFF);
            headText.setCompoundDrawablesWithIntrinsicBounds(SettingsSection.at(i).icon, 0, 0, 0);
            headText.setCompoundDrawablePadding(dpToPx(10));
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

        LinearLayout restart = settingsRowBase(content, getString(R.string.restart_launcher), null,
                R.drawable.ic_settings_restart, false);
        restart.setOnClickListener(v -> { dialog.dismiss(); recreate(); });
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
        headers[open[0]].requestFocus();
        headers[open[0]].post(() -> headers[Math.max(0, open[0])].requestFocus());
    }

    
    private boolean moveSettingsColumn(ViewGroup column, int keyCode) {
        if (keyCode != KeyEvent.KEYCODE_DPAD_UP && keyCode != KeyEvent.KEYCODE_DPAD_DOWN) return false;
        if (!column.hasFocus()) return false;
        java.util.ArrayList<View> rows = column.getFocusables(View.FOCUS_FORWARD);
        int current = rows.indexOf(column.findFocus());
        int target = com.liquidglasstv.launcher.ui.VerticalSettingsFocus.target(current, rows.size(),
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1);
        if (target < 0) return false;
        if (target != current) rows.get(target).requestFocus();
        // Consume even at the boundary or when a transient layout prevents requestFocus().
        return true;
    }

    private void refreshSettingsSection() {
        if (homePreview != null) return;
        if (settingsPanelDialog != null && settingsPanelDialog.isShowing()
                && settingsTitleRef != null && settingsSubtitleRef != null && settingsContentRef != null) {
            // Keep the focused row on refresh (for example after choosing a preset).
            java.util.ArrayList<View> before = settingsContentRef.getFocusables(View.FOCUS_FORWARD);
            int focusIndex = before.indexOf(settingsContentRef.findFocus());
            renderSettingsSection(settingsSectionRef, settingsTitleRef, settingsSubtitleRef,
                    settingsContentRef, settingsPanelDialog);
            java.util.ArrayList<View> after = settingsContentRef.getFocusables(View.FOCUS_FORWARD);
            if (focusIndex >= 0 && !after.isEmpty()) after.get(Math.min(focusIndex, after.size() - 1)).requestFocus();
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

    private static final String PREVIEW_RESET_POSITIONS = "@reset_home_positions";

    private final class HomePreview {
        final VisualPreviewDraft draft;
        final AlertDialog dialog;
        final int section, rowIndex;
        final String name;
        final java.util.function.IntFunction<String> format;
        final java.util.function.IntConsumer commit;
        final DockMenuConfirm confirm = new DockMenuConfirm();
        final boolean vertical;
        LinearLayout hint;
        TextView value;
        boolean backDown;
        HomePreview(VisualPreviewDraft draft, AlertDialog dialog, int section, int rowIndex,
                    String name, java.util.function.IntFunction<String> format,
                    java.util.function.IntConsumer commit) {
            this.draft = draft;
            this.dialog = dialog;
            this.section = section;
            this.rowIndex = rowIndex;
            this.name = name;
            this.format = format;
            this.commit = commit;
            String key = draft.key();
            this.vertical = KEY_CLOCK_Y.equals(key) || KEY_WEATHER_Y_PERCENT.equals(key)
                    || KEY_DOCK_Y.equals(key);
        }
    }

    private HomePreview homePreview;

    private boolean homePositionKey(String key) {
        return KEY_CLOCK_X.equals(key) || KEY_CLOCK_Y.equals(key) || KEY_WEATHER_X.equals(key)
                || KEY_WEATHER_Y_PERCENT.equals(key) || KEY_DOCK_X.equals(key) || KEY_DOCK_Y.equals(key);
    }

    private boolean isHomeVisualKey(String key) {
        return homePositionKey(key) || KEY_HOME_LAYOUT.equals(key) || KEY_CLOCK_STYLE.equals(key)
                || KEY_CLOCK_WEIGHT.equals(key) || KEY_CLOCK_SIZE.equals(key) || KEY_CLOCK_24.equals(key)
                || KEY_WEATHER_STYLE.equals(key) || KEY_WEATHER_SIZE.equals(key) || KEY_DOCK_SIZE.equals(key)
                || KEY_DOCK_LABELS.equals(key) || KEY_GLASS_OPACITY.equals(key)
                || KEY_GLASS_ADAPTIVE.equals(key) || KEY_SHOW_CLOCK.equals(key)
                || KEY_SHOW_GREETING.equals(key) || KEY_SHOW_DATE.equals(key)
                || KEY_SHOW_WEATHER.equals(key) || KEY_SHOW_WIFI.equals(key)
                || KEY_SHOW_CONTROL_PANEL.equals(key) || KEY_GARLAND.equals(key) || KEY_TREE.equals(key);
    }

    /** Read actual home appearance without ever writing draft values to SharedPreferences. */
    private int visualInt(String key, int fallback) {
        HomePreview preview = homePreview;
        if (preview == null) return prefs.getInt(key, fallback);
        VisualPreviewDraft draft = preview.draft;
        boolean presetDefaults = draft.matches(KEY_HOME_LAYOUT) && draft.changed();
        boolean positionDefaults = presetDefaults
                || (draft.matches(PREVIEW_RESET_POSITIONS) && draft.changed());
        // Preset confirmation also resets custom clock/dock sizes; preview the same geometry.
        if ((positionDefaults && homePositionKey(key))
                || (presetDefaults && (KEY_CLOCK_SIZE.equals(key) || KEY_DOCK_SIZE.equals(key)))) {
            return fallback;
        }
        return (Integer) draft.resolve(key, prefs.getInt(key, fallback));
    }

    private boolean visualBoolean(String key, boolean fallback) {
        return homePreview == null ? prefs.getBoolean(key, fallback)
                : (Boolean) homePreview.draft.resolve(key, prefs.getBoolean(key, fallback));
    }

    private String visualString(String key, String fallback) {
        return homePreview == null ? prefs.getString(key, fallback)
                : (String) homePreview.draft.resolve(key, prefs.getString(key, fallback));
    }

    private String previewName(String key, String name) {
        if (KEY_CLOCK_X.equals(key) || KEY_CLOCK_Y.equals(key)) return getString(R.string.lgt_076) + " — " + name;
        if (KEY_WEATHER_X.equals(key) || KEY_WEATHER_Y_PERCENT.equals(key)) return getString(R.string.lgt_040) + " — " + name;
        if (KEY_DOCK_X.equals(key) || KEY_DOCK_Y.equals(key)) return getString(R.string.lgt_041) + " — " + name;
        return name;
    }

    private void beginHomePreview(View row, String name, String key, int selection,
                                  java.util.function.IntUnaryOperator previous, java.util.function.IntUnaryOperator next,
                                  java.util.function.IntFunction<String> format, java.util.function.IntFunction<Object> value,
                                  java.util.function.IntConsumer commit, boolean previewReset) {
        AlertDialog dialog = settingsPanelDialog;
        if (homePreview != null || dialog == null || !dialog.isShowing() || !activityResumed
                || !(rootView instanceof FrameLayout)) return;
        if (inlineEditCancel != null) inlineEditCancel.run();
        int rowIndex = settingsContentRef == null ? -1
                : settingsContentRef.getFocusables(View.FOCUS_FORWARD).indexOf(row);
        VisualPreviewDraft draft = new VisualPreviewDraft(key, selection, previous, next, value);
        if (previewReset) draft.move(1);
        HomePreview session = new HomePreview(draft, dialog, settingsSectionRef, rowIndex,
                previewName(key, name), format, commit);
        homePreview = session;
        // Keeping the existing dialog instance preserves section, scroll and navigation state.
        // hide() removes its entire window content including dimming, without dismissing it.
        dialog.hide();
        resumeEffectsAfterDialog();

        LinearLayout hint = new LinearLayout(this);
        hint.setOrientation(LinearLayout.VERTICAL);
        hint.setGravity(Gravity.CENTER_HORIZONTAL);
        hint.setPadding(dpToPx(18), dpToPx(10), dpToPx(18), dpToPx(9));
        hint.setBackground(glassSurface(18, 92));
        hint.setFocusable(false);
        hint.setClickable(false);
        hint.setElevation(dpToPx(64));
        TextView valueText = new TextView(this);
        valueText.setGravity(Gravity.CENTER);
        valueText.setTextSize(17);
        valueText.setTextColor(0xFFF9FCFF);
        valueText.setTypeface(null, Typeface.BOLD);
        valueText.setMaxWidth(Math.min(dpToPx(560), Math.max(dpToPx(150), contentWidthPx() - dpToPx(40))));
        hint.addView(valueText, new LinearLayout.LayoutParams(-2, -2));
        TextView controls = new TextView(this);
        controls.setGravity(Gravity.CENTER);
        controls.setTextColor(0xFFD8E6F3);
        controls.setTextSize(12);
        controls.setMaxWidth(valueText.getMaxWidth());
        controls.setPadding(0, dpToPx(4), 0, 0);
        controls.setText(session.vertical ? R.string.home_preview_controls_vertical : R.string.home_preview_controls);
        hint.addView(controls, new LinearLayout.LayoutParams(-2, -2));
        session.hint = hint;
        session.value = valueText;
        int gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        // Clock/weather often occupy the upper area; keep their hint away from it.
        if (KEY_CLOCK_X.equals(key) || KEY_CLOCK_Y.equals(key) || KEY_CLOCK_SIZE.equals(key)
                || KEY_CLOCK_STYLE.equals(key) || KEY_CLOCK_WEIGHT.equals(key) || KEY_CLOCK_24.equals(key)
                || KEY_WEATHER_X.equals(key) || KEY_WEATHER_Y_PERCENT.equals(key)
                || KEY_WEATHER_SIZE.equals(key) || KEY_WEATHER_STYLE.equals(key)) {
            gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, gravity);
        lp.setMargins(dpToPx(12), dpToPx(20), dpToPx(12), dpToPx(20));
        ((FrameLayout) rootView).addView(hint, lp);
        redrawHomePreview(session);
        if (KEY_DOCK_LABELS.equals(key) && favoritesContainer != null) {
            // The label is intentionally focus-only; make one dock app focused in this preview.
            rootView.post(() -> {
                if (homePreview == session && favoritesContainer.getChildCount() > 0
                        && !favoritesContainer.hasFocus()) favoritesContainer.getChildAt(0).requestFocus();
            });
        }
    }

    private void redrawHomePreview(HomePreview session) {
        if (homePreview != session) return;
        applyPreviewAppearance(session.draft.key());
        session.value.setText(VisibleText.normalize(session.name + " — " + session.format.apply(session.draft.selection())));
    }

    /** The same actual rendering paths used for persisted settings read a temporary value. */
    private void applyPreviewAppearance(String key) {
        if (KEY_HOME_LAYOUT.equals(key)) {
            applyHomeLayout();
        } else if (KEY_DOCK_SIZE.equals(key) || KEY_DOCK_LABELS.equals(key)) {
            renderFavorites();
        } else if (KEY_GLASS_OPACITY.equals(key) || KEY_GLASS_ADAPTIVE.equals(key)) {
            applyAdaptiveGlass();
        } else if (KEY_GARLAND.equals(key)) {
            applyGarland();
        } else if (KEY_TREE.equals(key)) {
            applyTree();
        } else if (homePositionKey(key) || PREVIEW_RESET_POSITIONS.equals(key) || KEY_WEATHER_SIZE.equals(key)) {
            requestHomeLayout();
        } else {
            applyHomeVisibility();
            if (KEY_WEATHER_STYLE.equals(key)) {
                applyWeatherStyle();
                applyWeatherFx();
            }
            if (activityResumed) clockTick.run();
            requestHomeLayout();
        }
    }

    private boolean handleHomePreviewKey(KeyEvent event) {
        HomePreview session = homePreview;
        if (session == null) return false;
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_POWER || code == KeyEvent.KEYCODE_TV_POWER
                || code == KeyEvent.KEYCODE_SLEEP || code == KeyEvent.KEYCODE_WAKEUP
                || code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN
                || code == KeyEvent.KEYCODE_VOLUME_MUTE) return false;
        if (code == KeyEvent.KEYCODE_HOME) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) dismissActiveDialogs();
            return true;
        }
        if (code == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) session.backDown = true;
            else if (event.getAction() == KeyEvent.ACTION_UP && session.backDown && !event.isCanceled())
                finishHomePreview(false, true);
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) session.confirm.down(event.getDownTime(), event.getRepeatCount());
            else if (event.getAction() == KeyEvent.ACTION_UP
                    && session.confirm.up(event.getDownTime(), event.isCanceled())) finishHomePreview(true, true);
            return true;
        }
        int direction = code == KeyEvent.KEYCODE_DPAD_LEFT || (session.vertical && code == KeyEvent.KEYCODE_DPAD_UP) ? -1
                : code == KeyEvent.KEYCODE_DPAD_RIGHT || (session.vertical && code == KeyEvent.KEYCODE_DPAD_DOWN) ? 1 : 0;
        if (event.getAction() == KeyEvent.ACTION_DOWN && direction != 0 && session.draft.move(direction))
            redrawHomePreview(session);
        // No TV app/action can be launched by a stray key while an edit is active.
        return true;
    }

    /** Every persisted TV-side settings edit gets a recoverable, filtered pre-change snapshot.
     * Abort the edit on storage failure; never advertise a backup that was not written. */
    private boolean captureBeforeUiChange() {
        try {
            com.liquidglasstv.launcher.web.WebBackupStore.captureBefore(this, prefs);
            return true;
        } catch (RuntimeException unavailable) {
            GlassToast.makeText(this, R.string.auto_backup_failed, Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private void finishHomePreview(boolean apply, boolean returnToSettings) {
        HomePreview session = homePreview;
        if (session == null) return;
        Integer changed = session.draft.finish(apply);
        // Clear the overlay before committing: rendering now reads saved values.
        homePreview = null;
        if (session.hint != null && session.hint.getParent() instanceof ViewGroup)
            ((ViewGroup) session.hint.getParent()).removeView(session.hint);
        if (changed != null && captureBeforeUiChange()) session.commit.accept(changed);
        if (!isDestroyed()) applyPreviewAppearance(session.draft.key());

        if (!returnToSettings || !activityResumed || isFinishing() || isDestroyed()
                || settingsPanelDialog != session.dialog) {
            // A hidden Dialog may report !isShowing(); explicitly dismiss it on Home/pause.
            session.dialog.dismiss();
            return;
        }
        session.dialog.show();
        pauseEffectsForDialog();
        if (settingsContentRef != null && settingsTitleRef != null && settingsSubtitleRef != null) {
            renderSettingsSection(session.section, settingsTitleRef, settingsSubtitleRef,
                    settingsContentRef, session.dialog);
            java.util.ArrayList<View> rows = settingsContentRef.getFocusables(View.FOCUS_FORWARD);
            if (session.rowIndex >= 0 && !rows.isEmpty()) {
                View target = rows.get(Math.min(session.rowIndex, rows.size() - 1));
                target.requestFocus();
                target.post(() -> {
                    if (homePreview == null && settingsPanelDialog == session.dialog && session.dialog.isShowing())
                        target.requestFocus();
                });
            }
        }
        scheduleAmbient();
    }

    /** Visual choices move out of the dialog; nonvisual choices retain inline draft editing. */
    private void bindValueEdit(LinearLayout row, TextView label, String name, String key,
                               java.util.function.IntSupplier read,
                               java.util.function.IntUnaryOperator previous, java.util.function.IntUnaryOperator next,
                               java.util.function.IntFunction<String> format, java.util.function.IntFunction<Object> value,
                               java.util.function.IntConsumer commit, java.util.function.IntConsumer sample) {
        if (!isHomeVisualKey(key)) {
            bindInlineEdit(row, label, read, previous, next, format, commit, sample);
            return;
        }
        label.setText(VisibleText.normalize(format.apply(read.getAsInt()) + "  ·  " + getString(R.string.home_preview_start)));
        if (sample != null) sample.accept(read.getAsInt());
        row.setOnClickListener(v -> beginHomePreview(row, name, key, read.getAsInt(), previous, next,
                format, value, commit, false));
    }

    private Runnable inlineEditCancel;
    private boolean inlineBackConsumed;

    private boolean handleInlineEditBack(KeyEvent event) {
        if (event.getKeyCode() != KeyEvent.KEYCODE_BACK) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN && inlineEditCancel != null) {
            inlineEditCancel.run();
            inlineBackConsumed = true;
            return true;
        }
        if (event.getAction() == KeyEvent.ACTION_UP && inlineBackConsumed) {
            inlineBackConsumed = false;
            return true;
        }
        return inlineBackConsumed;
    }

    /** OK enters edit; arrows change a draft; OK commits; Back or focus loss discards. */
    private void bindInlineEdit(LinearLayout row, TextView label, java.util.function.IntSupplier read,
                                java.util.function.IntUnaryOperator previous, java.util.function.IntUnaryOperator next,
                                java.util.function.IntFunction<String> format, java.util.function.IntConsumer commit,
                                java.util.function.IntConsumer preview) {
        final com.liquidglasstv.launcher.ui.InlineEdit edit = new com.liquidglasstv.launcher.ui.InlineEdit();
        final Runnable update = () -> {
            int value = edit.isEditing() ? edit.draft() : read.getAsInt();
            label.setText(VisibleText.normalize(edit.isEditing()
                    ? "‹ " + format.apply(value) + " ›\n" + getString(R.string.inline_edit_save)
                    : format.apply(value) + "  ·  " + getString(R.string.inline_edit_start)));
            label.setTextColor(edit.isEditing() ? 0xFFE5F5FF : 0xFFFFFFFF);
            if (preview != null) preview.accept(value);
        };
        final Runnable cancel = () -> {
            edit.cancel();
            inlineEditCancel = null;
            update.run();
        };
        row.setOnFocusChangeListener((v, focused) -> {
            if (!focused && edit.isEditing()) cancel.run();
        });
        row.setOnClickListener(v -> {
            if (!edit.isEditing()) {
                if (inlineEditCancel != null) inlineEditCancel.run();
                edit.begin(read.getAsInt());
                inlineEditCancel = cancel;
                update.run();
            } else {
                int value = edit.commit();
                inlineEditCancel = null;
                if (value != read.getAsInt() && captureBeforeUiChange()) commit.accept(value);
                update.run();
            }
        });
        row.setOnKeyListener((v, key, event) -> {
            if (!edit.isEditing()) return false;
            if (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    edit.change(key == KeyEvent.KEYCODE_DPAD_LEFT ? previous : next);
                    update.run();
                }
                return true;
            }
            return false;
        });
        row.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) {
                if (edit.isEditing()) cancel.run();
            }
        });
        update.run();
    }

    private TextView inlineValue(LinearLayout row) {
        TextView value = new TextView(this);
        value.setTextSize(14);
        value.setTextColor(0xFFFFFFFF);
        value.setIncludeFontPadding(false);
        value.setMaxWidth(dpToPx(190));
        value.setSingleLine(false);
        value.setGravity(Gravity.END);
        row.addView(value, new LinearLayout.LayoutParams(-2, -2));
        return value;
    }

    private void settingsStepper(LinearLayout card, final String name, final String suffix,
                                 final String prefKey, final int def, final int min, final int max, final int step,
                                 final Runnable onChange) {
        LinearLayout row = settingsRowBase(card, name, null, 0, false);
        TextView val = inlineValue(row);
        View preview = null;
        if (KEY_GLASS_OPACITY.equals(prefKey)) {
            preview = new View(this);
            preview.setContentDescription(getString(R.string.glass_opacity));
            LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(dpToPx(64), dpToPx(34));
            previewLp.setMargins(dpToPx(12), 0, dpToPx(4), 0);
            row.addView(preview, previewLp);
            glassPreviewView = preview;
        }
        final View glassPreview = preview;
        bindValueEdit(row, val, name, prefKey, () -> Math.max(min, Math.min(max, prefs.getInt(prefKey, def))),
                v -> Math.max(min, v - step), v -> Math.min(max, v + step),
                v -> VisibleText.number(v) + suffix, v -> v, v -> {
                    prefs.edit().putInt(prefKey, v).apply();
                    applyHomeVisibility();
                    if (onChange != null) onChange.run();
                }, glassPreview == null ? null : v -> glassPreview.setBackground(glassSurface(10, v)));
    }

    private int namedSizeValue(String key, int fallback, int minimum, int maximum) {
        int[] values = com.liquidglasstv.launcher.ui.InlineEdit.sizeLevels(minimum, maximum);
        return values[com.liquidglasstv.launcher.ui.InlineEdit.nearestLevel(values, visualInt(key, fallback))];
    }

    private void settingsSizeChooser(LinearLayout card, String name, String key, int fallback,
                                     int minimum, int maximum, Runnable onChange) {
        int[] values = com.liquidglasstv.launcher.ui.InlineEdit.sizeLevels(minimum, maximum);
        String[] fullLabels = getResources().getStringArray(R.array.size_level_labels);
        String[] labels = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            labels[i] = fullLabels[values.length == 1 ? 2 : Math.round(i * 4f / (values.length - 1))];
        }
        LinearLayout row = settingsRowBase(card, name, null, 0, false);
        bindValueEdit(row, inlineValue(row), name, key, () -> com.liquidglasstv.launcher.ui.InlineEdit.nearestLevel(
                        values, prefs.getInt(key, fallback)),
                v -> Math.max(0, v - 1), v -> Math.min(values.length - 1, v + 1),
                v -> labels[v], v -> values[v], v -> {
                    prefs.edit().putInt(key, values[v]).apply();
                    applyHomeVisibility();
                    if (onChange != null) onChange.run();
                }, null);
    }

    private int choiceIndex(int[] values, int current, int fallback) {
        for (int i = 0; i < values.length; i++) if (values[i] == current) return i;
        for (int i = 0; i < values.length; i++) if (values[i] == fallback) return i;
        return 0;
    }

    private void settingsChooser(LinearLayout card, final String name, final String prefKey, final int def,
                                 final int[] values, final String[] labels) {
        settingsChooser(card, name, prefKey, def, values, labels, null);
    }

    private void settingsChooser(LinearLayout card, final String name, final String prefKey, final int def,
                                 final int[] values, final String[] labels, final Runnable onChange) {
        LinearLayout row = settingsRowBase(card, name, null, 0, false);
        bindValueEdit(row, inlineValue(row), name, prefKey, () -> choiceIndex(values, prefs.getInt(prefKey, def), def),
                v -> (v + values.length - 1) % values.length, v -> (v + 1) % values.length,
                v -> labels[v], v -> values[v], v -> {
                    prefs.edit().putInt(prefKey, values[v]).apply();
                    applyHomeVisibility();
                    if (onChange != null) onChange.run();
                }, null);
    }

    private void settingsBoolChooser(LinearLayout card, final String name, final String prefKey,
                                     final String[] labels) {
        LinearLayout row = settingsRowBase(card, name, null, 0, false);
        bindValueEdit(row, inlineValue(row), name, prefKey, () -> prefs.getBoolean(prefKey, false) ? 0 : 1,
                v -> 1 - v, v -> 1 - v, v -> labels[v], v -> v == 0, v -> {
                    prefs.edit().putBoolean(prefKey, v == 0).apply();
                    renderFavorites();
                }, null);
    }

    private int stringChoiceIndex(String[] values, String current, String fallback) {
        for (int i = 0; i < values.length; i++) if (values[i].equals(current)) return i;
        for (int i = 0; i < values.length; i++) if (values[i].equals(fallback)) return i;
        return 0;
    }

    private void settingsStringChooser(LinearLayout card, final String name, final String prefKey,
                                       final String def, final String[] values, final String[] labels,
                                       final Runnable onChange) {
        LinearLayout row = settingsRowBase(card, name, null, 0, false);
        bindValueEdit(row, inlineValue(row), name, prefKey, () -> stringChoiceIndex(values, prefs.getString(prefKey, def), def),
                v -> (v + values.length - 1) % values.length, v -> (v + 1) % values.length,
                v -> labels[v], v -> values[v], v -> {
                    prefs.edit().putString(prefKey, values[v]).apply();
                    if (onChange != null) onChange.run();
                }, null);
    }

    private String weatherStyleLabel() {
        String style = visualString(KEY_WEATHER_STYLE, "card");
        if ("line".equals(style)) return getString(R.string.lgt_056);
        if ("strip".equals(style)) return getString(R.string.lgt_057);
        return getString(R.string.lgt_058);
    }

    private void openSettingsIntent(String action) {
        try { startActivity(new Intent(action)); } catch (Exception ignored) {}
    }

    private LinearLayout settingsGroup(LinearLayout content, String titleText) {
        TextView head = new TextView(this);
        head.setText(VisibleText.normalize(titleText));
        head.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
        head.setTypeface(null, Typeface.BOLD);
        head.setTextColor(0xEFFFFFFF);
        head.setIncludeFontPadding(false);
        head.setPadding(dpToPx(4), dpToPx(14), dpToPx(4), dpToPx(6));
        content.addView(head);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(0, 0, 0, 0);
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
        row.setPadding(dpToPx(16), dpToPx(12), dpToPx(16), dpToPx(12));
        row.setMinimumHeight(dpToPx(50));
        row.setBackgroundResource(R.drawable.home_settings_row);
        row.setFocusable(true);
        row.setClickable(true);
        row.setDefaultFocusHighlightEnabled(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dpToPx(4);
        row.setLayoutParams(lp);
        if (iconRes != 0) {
            ImageView glyph = new ImageView(this);
            glyph.setImageResource(iconRes);
            glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams glyphLp = new LinearLayout.LayoutParams(dpToPx(23), dpToPx(23));
            glyphLp.rightMargin = dpToPx(11);
            row.addView(glyph, glyphLp);
        }
        TextView tv = new TextView(this);
        tv.setText(VisibleText.normalize(name));
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setTextColor(0xE6FFFFFF);
        tv.setSingleLine(false);
        tv.setMaxLines(4);
        tv.setIncludeFontPadding(false);
        row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (value != null && value.length() > 0) {
            TextView val = new TextView(this);
            val.setText(VisibleText.normalize(value));
            val.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
            val.setTextColor(0xFFFFFFFF);
            val.setMaxWidth(dpToPx(180));
        val.setSingleLine(false);
        val.setGravity(Gravity.END);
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

    private void settingsNote(LinearLayout card, String message) {
        TextView note = new TextView(this);
        note.setText(VisibleText.normalize(message));
        note.setTextSize(13);
        note.setTextColor(0xCCFFFFFF);
        note.setPadding(dpToPx(12), dpToPx(4), dpToPx(12), dpToPx(10));
        card.addView(note);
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
        if (isHomeVisualKey(prefKey)) {
            row.setOnClickListener(v -> beginHomePreview(row, name, prefKey, prefs.getBoolean(prefKey, def) ? 1 : 0,
                    n -> 1 - n, n -> 1 - n,
                    n -> getString(n == 1 ? R.string.lgt_033 : R.string.lgt_034), n -> n == 1,
                    n -> prefs.edit().putBoolean(prefKey, n == 1).apply(), false));
            return;
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!captureBeforeUiChange()) return;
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

    private void settingsPositionPair(LinearLayout card, String xKey, String yKey) {
        settingsStepper(card, getString(R.string.settings_position_x), "%", xKey,
                homePositionDefault(xKey), 0, 100, 1, this::requestHomeLayout);
        settingsStepper(card, getString(R.string.settings_position_y), "%", yKey,
                homePositionDefault(yKey), 0, 100, 1, this::requestHomeLayout);
    }

    private void renderSettingsSection(int section, TextView title, TextView subtitle,
                                       final LinearLayout content, final AlertDialog dialog) {
        settingsSectionRef = section;
        SettingsSection currentSection = SettingsSection.at(section);
        title.setText(currentSection.title);
        subtitle.setText(currentSection.subtitle);
        content.removeAllViews();
        content.setAlpha(0f);
        content.setTranslationX(dpToPx(24));
        content.animate().alpha(1f).translationX(0f).setDuration(AnimPolicy.duration(this, 220L)).start();

        if (currentSection == SettingsSection.HOME) {
            LinearLayout layout = settingsGroup(content, getString(R.string.home_layout_title));
            settingsStringChooser(layout, getString(R.string.home_layout_title), KEY_HOME_LAYOUT, "cinematic",
                    new String[]{"cinematic", "control_center", "islands", "classic", "compact", "focus"},
                    new String[]{getString(R.string.home_layout_cinematic), getString(R.string.home_layout_control_center),
                        getString(R.string.home_layout_islands), getString(R.string.home_layout_classic),
                        getString(R.string.home_layout_compact), getString(R.string.home_layout_focus)},
                    () -> {
                        // Explicitly choosing a ready-made layout applies that layout's geometry.
                        resetHomePositions();
                        prefs.edit().remove(KEY_CLOCK_SIZE).remove(KEY_DOCK_SIZE).apply();
                        applyHomeLayout();
                        refreshSettingsSection();
                    });
            settingsNote(layout, getString(R.string.settings_position_hint));
            String resetName = getString(R.string.settings_reset_positions);
            LinearLayout reset = settingsRowBase(layout, resetName, null, R.drawable.ic_tab_home, false);
            reset.setOnClickListener(v -> beginHomePreview(reset, resetName, PREVIEW_RESET_POSITIONS, 0,
                    n -> 0, n -> 1, n -> getString(n == 1 ? R.string.home_preview_reset_default : R.string.home_preview_reset_current),
                    n -> n, n -> resetHomePositions(), true));

            LinearLayout gc = settingsGroup(content, getString(R.string.lgt_076));
            settingsSwitch(gc, getString(R.string.lgt_077), R.drawable.ic_tab_clock, KEY_SHOW_CLOCK, true);
            settingsSwitch(gc, getString(R.string.lgt_078), R.drawable.ic_tab_clock, KEY_SHOW_DATE, true);
            settingsSwitch(gc, getString(R.string.lgt_079), R.drawable.ic_tab_clock, KEY_SHOW_GREETING, true);
            settingsSwitch(gc, getString(R.string.clock_format_24), R.drawable.ic_tab_clock, KEY_CLOCK_24, true);
            settingsStringChooser(gc, getString(R.string.clock_style_title), KEY_CLOCK_STYLE, "classic",
                    new String[]{"classic", "minimal", "cinematic", "compact"},
                    new String[]{getString(R.string.clock_classic), getString(R.string.clock_minimal),
                        getString(R.string.clock_cinematic), getString(R.string.clock_compact)},
                    () -> { applyHomeVisibility(); requestHomeLayout(); refreshSettingsSection(); });
            settingsChooser(gc, getString(R.string.lgt_082), KEY_CLOCK_WEIGHT, Typeface.BOLD,
                    new int[]{Typeface.NORMAL, Typeface.BOLD},
                    new String[]{getString(R.string.lgt_083), getString(R.string.lgt_084)});
            settingsSizeChooser(gc, getString(R.string.lgt_080),
                    KEY_CLOCK_SIZE, clockSizeDefaultSp(), clockSizeMinSp(), clockSizeMaxSp(), () -> requestHomeLayout());
            settingsPositionPair(gc, KEY_CLOCK_X, KEY_CLOCK_Y);

            LinearLayout gw = settingsGroup(content, getString(R.string.lgt_040));
            settingsSwitch(gw, getString(R.string.lgt_069), R.drawable.ic_tab_clock, KEY_SHOW_WEATHER, true);
            settingsStringChooser(gw, getString(R.string.lgt_070), KEY_WEATHER_STYLE, "card",
                    new String[]{"line", "card", "strip"},
                    new String[]{getString(R.string.lgt_056), getString(R.string.lgt_058), getString(R.string.lgt_057)},
                    () -> applyWeatherStyle());
            settingsSizeChooser(gw, getString(R.string.lgt_071),
                    KEY_WEATHER_SIZE, WEATHER_SIZE_DEFAULT, WEATHER_SIZE_MIN, WEATHER_SIZE_MAX, () -> requestHomeLayout());
            settingsPositionPair(gw, KEY_WEATHER_X, KEY_WEATHER_Y_PERCENT);
            settingsRow(gw, getString(R.string.lgt_074), weatherLocation.getText().toString(),
                    R.drawable.ic_tab_clock, true, dialog, this::showWeatherDialog);

            LinearLayout gv = settingsGroup(content, getString(R.string.settings_quick_controls));
            settingsSwitch(gv, getString(R.string.settings_wifi_shortcut), R.drawable.ic_tab_home, KEY_SHOW_WIFI, false);
            settingsSwitch(gv, getString(R.string.lgt_068), R.drawable.ic_tab_home, KEY_SHOW_CONTROL_PANEL, true);

            LinearLayout media = settingsGroup(content, getString(R.string.settings_media_island));
            boolean mediaAllowed = MediaIslandListener.hasNotificationAccess(this);
            settingsRow(media, getString(mediaAllowed ? R.string.di_media_access : R.string.di_grant_access),
                    getString(mediaAllowed ? R.string.di_permission_on : R.string.di_permission_off),
                    R.drawable.ic_cc_settings, true, dialog, this::openNotificationListenerSettings);
            settingsNote(media, getString(R.string.di_access_note));
            Set<String> historyApps = MediaHistoryStore.selected(this);
            settingsRow(media, getString(R.string.di_history_select),
                    historyApps.isEmpty() ? getString(R.string.di_history_disabled)
                            : getString(R.string.di_history_count, historyApps.size()),
                    R.drawable.ic_tab_apps, true, dialog, this::showMediaHistoryApps);
            settingsNote(media, getString(R.string.di_history_description));
            if (MediaHistoryStore.read(this) != null || MediaHistoryStore.readOpened(this) != null) {
                settingsRow(media, getString(R.string.di_history_clear), null, 0, false, dialog, () -> {
                    MediaIslandListener.clearHistory(this);
                    if (dynamicIsland != null) dynamicIsland.refresh();
                    refreshSettingsSection();
                    GlassToast.makeText(this, R.string.di_history_cleared, Toast.LENGTH_SHORT).show();
                });
            }

        } else if (currentSection == SettingsSection.DOCK) {
            LinearLayout gd = settingsGroup(content, getString(R.string.lgt_041));
            settingsRow(gd, getString(R.string.lgt_059), favorites.size() + " " + getString(R.string.lgt_060).trim(),
                    R.drawable.ic_tab_apps, true, dialog, this::showFavoritesDialog);
            settingsSizeChooser(gd, getString(R.string.lgt_086), KEY_DOCK_SIZE,
                    dockSizeDefaultDp(), Math.min(48, dockSizeMaxDp()), dockSizeMaxDp(), this::renderFavorites);
            settingsPositionPair(gd, KEY_DOCK_X, KEY_DOCK_Y);
            settingsBoolChooser(gd, getString(R.string.lgt_088), KEY_DOCK_LABELS,
                    new String[]{getString(R.string.lgt_089), getString(R.string.lgt_090)});

        } else if (currentSection == SettingsSection.APPEARANCE) {
            LinearLayout glass = settingsGroup(content, getString(R.string.glass_title));
            settingsSwitch(glass, getString(R.string.glass_adaptive), R.drawable.ic_tab_image, KEY_GLASS_ADAPTIVE, true);
            settingsStepper(glass, getString(R.string.glass_opacity), "%", KEY_GLASS_OPACITY, 78, 0, 100, 5,
                    this::applyAdaptiveGlass);
            LinearLayout g1 = settingsGroup(content, getString(R.string.lgt_099));
            settingsRow(g1, getString(R.string.lgt_100), String.valueOf(WALLPAPER_COUNT), R.drawable.ic_tab_image, true,
                    dialog, () -> showWallpaperCollection(dialog));
            LinearLayout g2 = settingsGroup(content, getString(R.string.lgt_102));
            settingsSwitch(g2, getString(R.string.lgt_103), R.drawable.ic_tab_image, KEY_SLIDESHOW, false);
            String[] intervals = getResources().getStringArray(R.array.slideshow_intervals);
            int[] intervalValues = new int[intervals.length];
            for (int i = 0; i < intervals.length; i++) intervalValues[i] = i;
            settingsChooser(g2, getString(R.string.lgt_104), KEY_SLIDESHOW_INTERVAL, 1, intervalValues, intervals, this::scheduleSlideshow);
            settingsRow(g2, getString(R.string.slideshow_pick), slideshowCountLabel(), R.drawable.ic_tab_image, true,
                    dialog, this::showSlideshowPicker);
            LinearLayout effects = settingsGroup(content, getString(R.string.lgt_091));
            settingsSwitch(effects, getString(R.string.lgt_092), R.drawable.ic_tab_home, KEY_GARLAND, true);
            settingsSwitch(effects, getString(R.string.lgt_093), R.drawable.ic_tab_home, KEY_TREE, true);
        } else if (currentSection == SettingsSection.APPS) {
            LinearLayout appsGroup = settingsGroup(content, getString(R.string.lgt_044));
            settingsRow(appsGroup, getString(R.string.lgt_064), null, R.drawable.ic_tab_apps, true,
                    dialog, this::showAppsGrid);
            settingsRow(appsGroup, getString(R.string.lgt_061), currentSortLabel(), R.drawable.ic_tab_apps, true,
                    dialog, this::showSortDialog);
            settingsRow(appsGroup, getString(R.string.lgt_065), null, R.drawable.ic_tab_apps, true,
                    dialog, () -> openSettingsIntent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS));
            // Old settings remain recoverable without advertising a redundant hiding tool.
            if (!hidden.isEmpty()) settingsRow(appsGroup, getString(R.string.settings_restore_hidden),
                    hiddenCountLabel(), R.drawable.ic_tab_apps, true, dialog, this::showRestoreHiddenDialog);
        } else if (currentSection == SettingsSection.PERFORMANCE) {
            LinearLayout performance = settingsGroup(content, getString(R.string.performance_title));
            settingsStringChooser(performance, getString(R.string.performance_mode), KEY_PERFORMANCE_MODE,
                    "balanced", new String[]{"lite", "balanced", "ultra"},
                    remoteStrings(R.string.performance_lite, R.string.performance_balanced, R.string.performance_ultra),
                    this::applyGraphicsMode);
            settingsRow(performance, getString(R.string.phone_optimizer_title), null, R.drawable.ic_cc_memory, true, dialog,
                    () -> showOptimizerGuide(0));

        } else if (currentSection == SettingsSection.GENERAL) {
            LinearLayout screensaver = settingsGroup(content, getString(R.string.settings_screensaver));
            settingsSwitch(screensaver, getString(R.string.settings_screensaver), R.drawable.ic_tab_clock, KEY_AMBIENT, true);
            settingsStringChooser(screensaver, getString(R.string.ambient_behavior_title), KEY_AMBIENT_BEHAVIOR,
                    AmbientBehavior.ANIMATED,
                    new String[]{AmbientBehavior.STATIC,
                            AmbientBehavior.ANIMATED},
                    remoteStrings(R.string.ambient_behavior_static, R.string.ambient_behavior_animated),
                    this::applyAmbientBehavior);
            settingsNote(screensaver, getString(R.string.ambient_behavior_explanation));
            settingsRow(screensaver, getString(R.string.settings_screensaver_delay), ambientDelayLabel(),
                    R.drawable.ic_tab_clock, true, dialog, this::showAmbientDelayDialog);
            settingsSwitch(screensaver, getString(R.string.lgt_095), R.drawable.ic_tab_home, KEY_NIGHT_DIM, false);

            LinearLayout basic = settingsGroup(content, getString(R.string.settings_general));
            settingsRow(basic, getString(R.string.web_settings), webSettingsSession != null && webSettingsSession.isOpen()
                            ? getString(R.string.web_active) : null, R.drawable.ic_tab_home, true, dialog, this::showWebSettings);
            settingsStringChooser(basic, getString(R.string.lang_title), KEY_LANG, "system",
                    new String[]{"system", "ru", "en"},
                    new String[]{getString(R.string.lang_system), getString(R.string.lang_ru), getString(R.string.lang_en)},
                    this::recreate);
            settingsRow(basic, getString(R.string.lgt_107), receiverName(), R.drawable.ic_cc_airplay, true,
                    dialog, this::showReceiverNameDialog);
            settingsRow(basic, getString(R.string.lgt_110), null, R.drawable.ic_cc_settings, true, dialog, () -> {
                try {
                    Intent info = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    info.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(info);
                } catch (Exception ignored) {}
            });
            LinearLayout data = settingsGroup(content, getString(R.string.settings_data));
            settingsNote(data, getString(R.string.auto_backup_note));
            settingsRow(data, getString(R.string.settings_backup), null, R.drawable.ic_tab_info, false, dialog, this::backupSettings);
            settingsRow(data, getString(R.string.settings_restore), null, R.drawable.ic_tab_info, false, dialog, this::restoreSettings);
        } else {
            LinearLayout g1 = settingsGroup(content, getString(R.string.lgt_105));
            settingsRow(g1, getString(R.string.lgt_106), APP_VERSION, R.drawable.ic_tab_info, false, dialog,
                    () -> GlassToast.makeText(MainActivity.this, getString(R.string.app_name) + " " + APP_VERSION + " — by AquaMonolith", Toast.LENGTH_SHORT).show());
            settingsRow(g1, getString(R.string.lgt_108), getString(R.string.lgt_109), R.drawable.ic_tab_info, true, dialog, this::showQrDialog);
            settingsRow(g1, getString(R.string.check_update), null, R.drawable.ic_cc_updates, false, dialog, this::showUpdateCheck);
            settingsRow(g1, getString(R.string.companion_title),
                    getString(companionStatusText()),
                    R.drawable.ic_cc_updates, true, dialog, this::showCompanionInstall);
        }
    }




    private void showAmbientDelayDialog() {
        long cur = ambientDelay();
        int checked = 1;
        for (int i = 0; i < AMBIENT_DELAYS.length; i++) if (AMBIENT_DELAYS[i] == cur) checked = i;
        final String[] labels = {
                getString(R.string.lgt_023), getString(R.string.lgt_024), getString(R.string.lgt_025),
                getString(R.string.lgt_026), getString(R.string.lgt_027), getString(R.string.lgt_028)
        };
        launcherDialogs.builder(this)
                .setTitle(getString(R.string.lgt_097))
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (!captureBeforeUiChange()) return;
                        prefs.edit().putLong(KEY_AMBIENT_DELAY, AMBIENT_DELAYS[which]).apply();
                        d.dismiss();
                        scheduleAmbient();
                        refreshSettingsSection();
                    }
                })
                .show();
    }

    

    /**
     * TV-side optimizer is a compact guide, never a package selection or a root command.
     * Each optional ADB instruction is one step; the QR-based manual mode works without ADB.
     */
    private void showOptimizerGuide(int step) {
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundResource(R.drawable.home_settings_panel);
        shell.setPadding(dpToPx(18), dpToPx(14), dpToPx(18), dpToPx(16));
        int[] titles = {R.string.phone_optimizer_title, R.string.phone_optimizer_developer_title,
                R.string.phone_optimizer_wireless_title, R.string.phone_optimizer_pair_title};
        int[] messages = {R.string.phone_optimizer_intro, R.string.phone_optimizer_developer_text,
                R.string.phone_optimizer_wireless_text, R.string.phone_optimizer_pair_text};
        step = Math.max(0, Math.min(3, step));
        final int current = step;
        TextView heading = new TextView(this);
        heading.setText(titles[step]);
        heading.setTextSize(22);
        heading.setTextColor(Color.WHITE);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setPadding(dpToPx(8), dpToPx(4), dpToPx(8), dpToPx(12));
        shell.addView(heading);
        if (step > 0) settingsNote(shell, getString(R.string.phone_optimizer_step, step));
        settingsNote(shell, getString(messages[step]));
        if (step == 0) settingsNote(shell, getString(R.string.phone_optimizer_no_adb));
        AlertDialog guide = launcherDialogs.builder(this).setView(shell).create();
        LinearLayout next = settingsRowBase(shell, getString(step == 0 || step == 3
                        ? R.string.phone_optimizer_qr : R.string.phone_optimizer_next),
                null, R.drawable.ic_tab_home, true);
        next.setOnClickListener(v -> {
            guide.dismiss();
            if (current == 0 || current == 3) showWebSettings();
            else showOptimizerGuide(current + 1);
        });
        if (step == 0) {
            LinearLayout optional = settingsRowBase(shell, getString(R.string.phone_optimizer_adb_guide), null,
                    R.drawable.ic_cc_settings, true);
            optional.setOnClickListener(v -> { guide.dismiss(); showOptimizerGuide(1); });
        } else {
            // Back returns to the preceding instruction instead of opening any technical list.
            guide.setOnKeyListener((d, key, event) -> {
                if (key == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_DOWN) {
                    guide.dismiss(); showOptimizerGuide(current - 1); return true;
                }
                return false;
            });
        }
        lastModalDialog = guide;
        guide.show();
        if (guide.getWindow() != null) {
            guide.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            guide.getWindow().setLayout(Math.min(dpToPx(640), getResources().getDisplayMetrics().widthPixels - dpToPx(32)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        next.requestFocus();
    }

    private Set<String> visualHiddenPackages() {
        try {
            Set<String> values = prefs.getStringSet(KEY_VISUALLY_HIDDEN_PACKAGES, null);
            if (values == null) return null;
            Set<String> safe = new HashSet<>();
            for (String pkg : values) if (SystemOptimizer.isBloat(pkg)) safe.add(pkg);
            return safe;
        } catch (ClassCastException invalidBackup) {
            return new HashSet<>();
        }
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

        final AlertDialog dialog = launcherDialogs.builder(this)
                .setTitle(R.string.receiver_name_title)
                .setView(box)
                .setPositiveButton(getString(R.string.lgt_142), null)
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
                    dismissActiveDialogs();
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
                if (!captureBeforeUiChange()) return;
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
                        GlassToast.makeText(MainActivity.this, applied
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
        View shortcut = findViewById(R.id.settingsButton);
        if (shortcut != null) shortcut.setContentDescription(available
                ? getString(R.string.control_center) + " — " + getString(R.string.lgt_191)
                : getString(R.string.control_center));
        if (ccUpdatesBadge != null) ccUpdatesBadge.setVisibility(vis);
        if (homeControlPanel != null) {
            View badge = homeControlPanel.findViewById(R.id.ccUpdatesBadge);
            if (badge != null) badge.setVisibility(vis);
        }
    }

    private boolean confirmedUpdateAvailable() {
        return prefs.getBoolean(KEY_UPDATE_AVAILABLE, false)
                && UpdateCheckPolicy.isNewer(prefs.getString(KEY_UPDATE_VERSION, ""),
                    prefs.getInt(KEY_UPDATE_CODE, -1), APP_VERSION, APP_VERSION_CODE)
                && UpdateCheckPolicy.validDownload(prefs.getString(KEY_UPDATE_APK_URL, ""),
                    prefs.getString(KEY_UPDATE_SHA256, ""));
    }

    private SharedPreferences.Editor removeConfirmedUpdate(SharedPreferences.Editor edit) {
        return edit.putBoolean(KEY_UPDATE_AVAILABLE, false).remove(KEY_UPDATE_VERSION)
                .remove(KEY_UPDATE_CODE).remove(KEY_UPDATE_CHANGELOG)
                .remove(KEY_UPDATE_APK_URL).remove(KEY_UPDATE_SHA256).remove(KEY_UPDATE_SIZE);
    }

    private UpdateCheckPolicy.Status currentUpdateStatus() {
        if (UPDATE_DOWNLOAD_RUNNING.get()) return UpdateCheckPolicy.Status.DOWNLOADING;
        if (UPDATE_CHECK_RUNNING.get()) return UpdateCheckPolicy.Status.CHECKING;
        String result = prefs.getString(KEY_UPDATE_CHECK_RESULT, "");
        if (UpdateCheckPolicy.Status.ERROR.name().equals(result)) return UpdateCheckPolicy.Status.ERROR;
        if (confirmedUpdateAvailable()) return UpdateCheckPolicy.Status.AVAILABLE;
        if (UpdateCheckPolicy.Status.LATEST.name().equals(result)) return UpdateCheckPolicy.Status.LATEST;
        return UpdateCheckPolicy.Status.UNKNOWN;
    }

    private void refreshSoftwareUpdateScreen() {
        boolean confirmed = confirmedUpdateAvailable();
        applyUpdateBadge(confirmed);
        if (updateScreen != null && updateScreenDialog != null && updateScreenDialog.isShowing()) {
            updateScreen.render(currentUpdateStatus(),
                    confirmed ? prefs.getString(KEY_UPDATE_VERSION, "") : null);
        }
    }

    /** Foreground-only schedule; every hour from last attempted request, success or failure. */
    private void maybeAutoCheckUpdates() {
        handler.removeCallbacks(updateCheckTick);
        if (!activityResumed || isFinishing() || isDestroyed()) return;
        // A prior release may now be installed after the package was restarted.
        if (prefs.getBoolean(KEY_UPDATE_AVAILABLE, false) && !confirmedUpdateAvailable()) {
            removeConfirmedUpdate(prefs.edit()).putLong(KEY_UPDATE_LAST_CHECK, 0L)
                    .putLong(KEY_UPDATE_LAST_ATTEMPT, 0L).remove(KEY_UPDATE_CHECK_RESULT).apply();
        }
        refreshSoftwareUpdateScreen();
        if (UPDATE_CHECK_RUNNING.get() || UPDATE_DOWNLOAD_RUNNING.get()) {
            // Another Activity instance owns the request. Never duplicate it; reobserve the result.
            handler.postDelayed(updateCheckTick, 1000L);
            return;
        }
        long last = prefs.getLong(KEY_UPDATE_LAST_ATTEMPT, prefs.getLong(KEY_UPDATE_LAST_CHECK, 0L));
        // Upgrade from older check formats: get one authoritative status if no cached verified release.
        if (!prefs.contains(KEY_UPDATE_CHECK_RESULT) && !confirmedUpdateAvailable()) last = 0L;
        long delay = UpdateCheckPolicy.delayUntilDue(System.currentTimeMillis(), last);
        if (delay == 0L) checkForUpdates();
        else handler.postDelayed(updateCheckTick, delay);
    }

    private void checkForUpdates() {
        if (UPDATE_DOWNLOAD_RUNNING.get() || !UPDATE_CHECK_RUNNING.compareAndSet(false,true)) {
            maybeAutoCheckUpdates();
            return;
        }
        prefs.edit().putLong(KEY_UPDATE_LAST_ATTEMPT,System.currentTimeMillis()).apply();
        refreshSoftwareUpdateScreen();
        final SharedPreferences updatePrefs = prefs;
        new Thread(() -> {
            try {
                Updater.ReleaseInfo release = new Updater(getApplicationContext(),GITHUB_REPO).checkLatestRelease();
                UpdateCheckPolicy.Status status = UpdateCheckPolicy.classify(release.versionName,
                        release.versionCode, APP_VERSION, APP_VERSION_CODE, release.apkUrl, release.sha256);
                SharedPreferences.Editor edit = updatePrefs.edit().putString(KEY_UPDATE_CHECK_RESULT,status.name())
                        .putBoolean(KEY_UPDATE_AVAILABLE, UpdateCheckPolicy.badgeAfter(status,
                                updatePrefs.getBoolean(KEY_UPDATE_AVAILABLE,false)));
                if (status == UpdateCheckPolicy.Status.AVAILABLE) {
                    edit.putBoolean(KEY_UPDATE_AVAILABLE,true)
                            .putString(KEY_UPDATE_VERSION,release.versionName)
                            .putInt(KEY_UPDATE_CODE,release.versionCode)
                            .putString(KEY_UPDATE_APK_URL,release.apkUrl)
                            .putString(KEY_UPDATE_SHA256,release.sha256)
                            .putLong(KEY_UPDATE_SIZE,release.sizeBytes)
                            .putLong(KEY_UPDATE_LAST_CHECK,System.currentTimeMillis());
                } else if (status == UpdateCheckPolicy.Status.LATEST) {
                    removeConfirmedUpdate(edit).putLong(KEY_UPDATE_LAST_CHECK,System.currentTimeMillis());
                }
                // Failed/unusable release metadata must not erase a previously verified update.
                edit.apply();
            } catch (Exception networkOrInvalidResponse) {
                updatePrefs.edit().putString(KEY_UPDATE_CHECK_RESULT,UpdateCheckPolicy.Status.ERROR.name()).apply();
            } finally {
                UPDATE_CHECK_RUNNING.set(false);
            }
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                refreshSoftwareUpdateScreen();
                maybeAutoCheckUpdates();
            });
        },"software-update-check").start();
    }

    /** Starts only after explicit TV interaction. No ADB state is ever changed. */
    private void showWebSettings() {
        if (webSettingsSession != null && webSettingsSession.isOpen()) {
            showWebSettingsQr(webSettingsSession);
            return;
        }
        if (webSessionStarting || webProjectionPending) {
            GlassToast.makeText(this, R.string.web_starting, Toast.LENGTH_SHORT).show();
            return;
        }
        stopWebSettings();
        launcherDialogs.builder(this).setTitle(R.string.web_settings)
                .setMessage(getString(R.string.web_explanation) + "\n\n" + getString(R.string.web_projection_hint))
                .setPositiveButton(R.string.web_fullscreen, (d, w) -> requestWebProjection())
                .setNeutralButton(R.string.web_launcher_window, (d, w) -> startWebSettings(null))
                .show();
    }

    private void requestWebProjection() {
        try {
            android.media.projection.MediaProjectionManager manager =
                    getSystemService(android.media.projection.MediaProjectionManager.class);
            if (manager == null) throw new IllegalStateException();
            Intent permission = Build.VERSION.SDK_INT >= 34
                    ? manager.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay())
                    : manager.createScreenCaptureIntent();
            webProjectionPending = true;
            startActivityForResult(permission, WEB_SCREEN_CAPTURE_REQUEST);
        } catch (RuntimeException unavailable) {
            webProjectionPending = false;
            GlassToast.makeText(this, R.string.web_projection_denied, Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != WEB_SCREEN_CAPTURE_REQUEST || !webProjectionPending) return;
        webProjectionPending = false;
        if (resultCode == RESULT_OK && data != null && !isFinishing() && !isDestroyed()) startWebSettings(data);
        else GlassToast.makeText(this, R.string.web_projection_denied, Toast.LENGTH_LONG).show();
    }

    private void startWebSettings(Intent projectionGrant) {
        if (isFinishing() || isDestroyed() || webSessionStarting) return;
        stopWebSettings();
        webSessionStarting = true;
        final int generation = ++webSessionGeneration;
        final boolean fullScreen = projectionGrant != null;
        new Thread(() -> {
            try {
                WebSettingsSession session = new WebSettingsSession(this, this::remoteSettingsModel,
                        () -> activityResumed, WALLPAPERS, prefs, this::applyRestoredWebSettings,
                        fullScreen, this::onWebSettingsEnded);
                handler.post(() -> {
                    webSessionStarting = false;
                    if (generation != webSessionGeneration || isFinishing() || isDestroyed() || !activityResumed || !session.isOpen()) {
                        session.close(); return;
                    }
                    webSettingsSession = session;
                    try {
                        if (fullScreen) session.startProjection(projectionGrant);
                        showWebSettingsQr(session);
                    } catch (RuntimeException error) {
                        stopWebSettings();
                        GlassToast.makeText(this, R.string.web_projection_error, Toast.LENGTH_LONG).show();
                    }
                });
            } catch (java.io.IOException | RuntimeException error) {
                handler.post(() -> {
                    webSessionStarting = false;
                    if (generation == webSessionGeneration && !isFinishing() && !isDestroyed())
                        GlassToast.makeText(this, R.string.web_no_network, Toast.LENGTH_LONG).show();
                });
            }
        }, "web-settings-start").start();
    }

    private void onWebSettingsEnded(WebSettingsSession session) {
        if (webSettingsSession != session) return;
        stopWebSettings();
        if (!isFinishing() && !isDestroyed()) refreshSettingsSection();
    }

    private void stopWebSettings() {
        WebSettingsSession session = webSettingsSession;
        webSettingsSession = null;
        if (session != null) {
            session.stopProjection();
            session.close();
        }
        if (webSettingsQr != null) {
            webSettingsQr.dismiss();
            webSettingsQr = null;
        }
    }

    private void showWebSettingsQr(WebSettingsSession session) {
        if (webSettingsQr != null && webSettingsQr.isShowing()) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dpToPx(20), dpToPx(12), dpToPx(20), dpToPx(8));
        QrCodeView qr = new QrCodeView(this);
        qr.setQrText(session.pairingUrl());
        int size = Math.min(dpToPx(200), getResources().getDisplayMetrics().heightPixels / 3);
        box.addView(qr, new LinearLayout.LayoutParams(size, size));
        TextView address = new TextView(this);
        address.setText(session.addressUrl());
        address.setTextColor(0xFFF5FAFF);
        address.setTextSize(15);
        address.setGravity(Gravity.CENTER);
        box.addView(address);
        TextView hint = new TextView(this);
        hint.setText(R.string.web_qr_hint);
        hint.setTextColor(0xFFAFC1D2);
        hint.setTextSize(13);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dpToPx(8), 0, 0);
        box.addView(hint);
        webSettingsQr = launcherDialogs.builder(this).setTitle(R.string.web_settings)
                .setView(box)
                .setNegativeButton(R.string.web_stop, (d, w) -> stopWebSettings()).create();
        final AlertDialog qrDialog = webSettingsQr;
        lastModalDialog = qrDialog;
        qrDialog.setOnDismissListener(d -> { if (webSettingsQr == qrDialog) webSettingsQr = null; });
        qrDialog.show();
    }

    /** Apply a validated, atomically restored launcher-only snapshot; never re-run privileged operations. */
    private void applyRestoredWebSettings() {
        finishHomePreview(false, false);
        normalizeAmbientBehavior();
        favorites = loadFavorites();
        hidden = loadHidden();
        applyGraphicsMode();
        applyHomeLayout();
        applyWeatherStyle();
        applyHomeVisibility();
        applyAdaptiveGlass();
        renderFavorites();
        loadAppsAsync(null);
        applyGarland();
        applyTree();
        applyNightDim();
        scheduleSlideshow();
        applyAmbientBehavior();
        loadWeather();
        if (activityResumed) clockTick.run();
        refreshSettingsSection();
    }

    private void remoteHomeChanged() {
        applyHomeVisibility();
        requestHomeLayout();
        if (activityResumed) clockTick.run();
        refreshSettingsSection();
    }

    private void remotePosition(RemoteSettings model, String x, String y) {
        model.range(x, getString(R.string.settings_position_x), homePositionDefault(x), 0, 100, "%", this::requestHomeLayout)
                .range(y, getString(R.string.settings_position_y), homePositionDefault(y), 0, 100, "%", this::requestHomeLayout);
    }

    private void remoteSize(RemoteSettings model, String key, int label, int def, int min, int max, Runnable changed) {
        int[] levels = com.liquidglasstv.launcher.ui.InlineEdit.sizeLevels(min, max);
        String[] fullLabels = getResources().getStringArray(R.array.size_level_labels);
        Integer[] values = new Integer[levels.length];
        String[] labels = new String[levels.length];
        for (int i = 0; i < levels.length; i++) {
            values[i] = levels[i];
            labels[i] = fullLabels[levels.length == 1 ? 2 : Math.round(i * 4f / (levels.length - 1))];
        }
        model.choices(key, getString(label), namedSizeValue(key, def, min, max), values, labels, false, () -> {
            applyHomeVisibility();
            if (changed != null) changed.run();
        });
    }

    private String normalizeGraphicsPreference() {
        Object saved = prefs.getAll().get(KEY_PERFORMANCE_MODE);
        String normalized = DeviceProfile.normalizeMode(saved instanceof String ? (String) saved : null);
        if (!normalized.equals(saved)) prefs.edit().putString(KEY_PERFORMANCE_MODE, normalized).apply();
        return normalized;
    }

    private void applyGraphicsMode() {
        DeviceProfile.get(this).selectMode(normalizeGraphicsPreference());
        staticWallpaperView.animate().cancel();
        staticWallpaperView.setTranslationX(0f);
        applyDockNeighborWave(-1);
        applyBackground();
        applyWeatherFx();
    }

    private String[] remoteStrings(int... ids) {
        String[] labels = new String[ids.length];
        for (int i = 0; i < ids.length; i++) labels[i] = getString(ids[i]);
        return labels;
    }

    /** Explicit allowlist for safe personalisation. No shell, root optimizer, package install or TV power API. */
    private RemoteSettings remoteSettingsModel() {
        RemoteSettings model = new RemoteSettings(prefs);
        model.category(getString(SettingsSection.HOME.title));
        model.group(getString(R.string.home_layout_title))
                .choices(KEY_HOME_LAYOUT, getString(R.string.home_layout_title), "cinematic",
                        new String[]{"cinematic", "control_center", "islands", "classic", "compact", "focus"},
                        remoteStrings(R.string.home_layout_cinematic, R.string.home_layout_control_center,
                                R.string.home_layout_islands, R.string.home_layout_classic,
                                R.string.home_layout_compact, R.string.home_layout_focus), false, () -> {
                            resetHomePositions();
                            prefs.edit().remove(KEY_CLOCK_SIZE).remove(KEY_DOCK_SIZE).apply();
                            applyHomeLayout();
                            refreshSettingsSection();
                        });
        model.group(getString(R.string.lgt_076))
                .toggle(KEY_SHOW_CLOCK, getString(R.string.lgt_077), true, this::remoteHomeChanged)
                .toggle(KEY_SHOW_DATE, getString(R.string.lgt_078), true, this::remoteHomeChanged)
                .toggle(KEY_SHOW_GREETING, getString(R.string.lgt_079), true, this::remoteHomeChanged)
                .toggle(KEY_CLOCK_24, getString(R.string.clock_format_24), true, this::remoteHomeChanged)
                .choices(KEY_CLOCK_STYLE, getString(R.string.clock_style_title), "classic",
                        new String[]{"classic", "minimal", "cinematic", "compact"},
                        remoteStrings(R.string.clock_classic, R.string.clock_minimal, R.string.clock_cinematic,
                                R.string.clock_compact), false, this::remoteHomeChanged)
                .choices(KEY_CLOCK_WEIGHT, getString(R.string.lgt_082), Typeface.BOLD,
                        new Integer[]{Typeface.NORMAL, Typeface.BOLD}, remoteStrings(R.string.lgt_083, R.string.lgt_084),
                        false, this::remoteHomeChanged);
        remoteSize(model, KEY_CLOCK_SIZE, R.string.lgt_080, clockSizeDefaultSp(), clockSizeMinSp(),
                clockSizeMaxSp(), this::requestHomeLayout);
        remotePosition(model, KEY_CLOCK_X, KEY_CLOCK_Y);
        model.group(getString(R.string.lgt_040))
                .toggle(KEY_SHOW_WEATHER, getString(R.string.lgt_069), true, this::remoteHomeChanged)
                .choices(KEY_WEATHER_STYLE, getString(R.string.lgt_070), "card",
                        new String[]{"line", "card", "strip"},
                        remoteStrings(R.string.lgt_056, R.string.lgt_058, R.string.lgt_057),
                        false, this::applyWeatherStyle);
        remoteSize(model, KEY_WEATHER_SIZE, R.string.lgt_071, WEATHER_SIZE_DEFAULT, WEATHER_SIZE_MIN, WEATHER_SIZE_MAX, this::requestHomeLayout);
        remotePosition(model, KEY_WEATHER_X, KEY_WEATHER_Y_PERCENT);
        model.group(getString(R.string.settings_quick_controls))
                .toggle(KEY_SHOW_WIFI, getString(R.string.settings_wifi_shortcut), false, this::remoteHomeChanged)
                .toggle(KEY_SHOW_CONTROL_PANEL, getString(R.string.lgt_068), true, this::remoteHomeChanged);
        model.category(getString(SettingsSection.DOCK.title));
        model.group(getString(R.string.lgt_041))
                .toggle(KEY_DOCK_LABELS, getString(R.string.lgt_088), false, this::renderFavorites);
        if (!apps.isEmpty()) {
            String[] keys = new String[apps.size()], labels = new String[apps.size()];
            List<String> selected = new ArrayList<>();
            for (int i = 0; i < apps.size(); i++) { keys[i] = apps.get(i).key; labels[i] = apps.get(i).label; }
            for (String favorite : favorites) if (java.util.Arrays.asList(keys).contains(favorite)) selected.add(favorite);
            model.multiple(KEY_FAVORITES, getString(R.string.lgt_059), selected, keys, labels, false, newFavorites -> {
                // Keep unavailable app entries recoverable, as in the TV's own favorites picker.
                favorites.removeAll(java.util.Arrays.asList(keys));
                favorites.addAll(newFavorites);
                saveFavorites();
                renderFavorites();
            });
        }
        remoteSize(model, KEY_DOCK_SIZE, R.string.lgt_086, dockSizeDefaultDp(), Math.min(48, dockSizeMaxDp()),
                dockSizeMaxDp(), this::renderFavorites);
        remotePosition(model, KEY_DOCK_X, KEY_DOCK_Y);
        model.category(getString(SettingsSection.APPEARANCE.title));
        model.group(getString(R.string.glass_title))
                .toggle(KEY_GLASS_ADAPTIVE, getString(R.string.glass_adaptive), true, this::applyAdaptiveGlass)
                .range(KEY_GLASS_OPACITY, getString(R.string.glass_opacity), 78, 0, 100, 5, "%", this::applyAdaptiveGlass);
        String[] names = getResources().getStringArray(R.array.wallpaper_names);
        Integer[] indexes = new Integer[WALLPAPER_COUNT];
        for (int i = 0; i < indexes.length; i++) indexes[i] = i;
        model.group(getString(R.string.lgt_099))
                .choices(KEY_WALLPAPER, getString(R.string.lgt_100), WallpaperSelection.FALLBACK, indexes,
                        names, true, () -> {
                            prefs.edit().putString(KEY_BG_TYPE, "wallpaper").apply();
                            applyBackground(); applyWeatherStyle(); scheduleSlideshow();
                        });
        String[] intervals = getResources().getStringArray(R.array.slideshow_intervals);
        Integer[] intervalIndexes = new Integer[intervals.length];
        for (int i = 0; i < intervalIndexes.length; i++) intervalIndexes[i] = i;
        model.group(getString(R.string.lgt_102))
                .toggle(KEY_SLIDESHOW, getString(R.string.lgt_103), false, this::scheduleSlideshow)
                .choices(KEY_SLIDESHOW_INTERVAL, getString(R.string.lgt_104), 1,
                        intervalIndexes, intervals, false, this::scheduleSlideshow)
                .multiple(KEY_SLIDESHOW_SET, getString(R.string.slideshow_pick), slideshowSelection(),
                        indexes, names, true, selected -> {
                            prefs.edit().putString(KEY_SLIDESHOW_SET, WallpaperSelection.encodeSlideshow(selected)).apply();
                            scheduleSlideshow();
                        });
        model.group(getString(R.string.lgt_091))
                .toggle(KEY_GARLAND, getString(R.string.lgt_092), true, this::applyGarland)
                .toggle(KEY_TREE, getString(R.string.lgt_093), true, this::applyTree);
        model.category(getString(SettingsSection.PERFORMANCE.title));
        model.group(getString(R.string.performance_title))
                .choices(KEY_PERFORMANCE_MODE, getString(R.string.performance_mode), "balanced",
                        new String[]{"lite", "balanced", "ultra"},
                        remoteStrings(R.string.performance_lite, R.string.performance_balanced, R.string.performance_ultra),
                        false, this::applyGraphicsMode);
        model.category(getString(SettingsSection.GENERAL.title));
        model.group(getString(R.string.settings_screensaver))
                .toggle(KEY_AMBIENT, getString(R.string.settings_screensaver), true, this::scheduleAmbient)
                .choices(KEY_AMBIENT_BEHAVIOR, getString(R.string.ambient_behavior_title),
                        AmbientBehavior.ANIMATED,
                        new String[]{AmbientBehavior.STATIC,
                                AmbientBehavior.ANIMATED},
                        remoteStrings(R.string.ambient_behavior_static, R.string.ambient_behavior_animated),
                        false, this::applyAmbientBehavior)
                .hint(KEY_AMBIENT_BEHAVIOR, getString(R.string.ambient_behavior_explanation))
                .toggle(KEY_NIGHT_DIM, getString(R.string.lgt_095), false, this::applyNightDim);
        return model;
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

        final AlertDialog d = launcherDialogs.builder(this)
                .setTitle(getString(R.string.lgt_147))
                .setView(box)
                .create();
        lastModalDialog = d;
        d.show();
    }

    private View postUpdateOverlay;
    private void showPostUpdateInitialization() {
        if (!(rootView instanceof ViewGroup) || !UpdateCompletionReceiver.pending(this)) return;
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setGravity(Gravity.CENTER);
        shell.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF080B14,0xFF182A3A,0xFF090D15}));
        shell.addView(new com.liquidglasstv.launcher.ui.BrandEmblemView(this,true),
                new LinearLayout.LayoutParams(dpToPx(156),dpToPx(156)));
        TextView message = new TextView(this);
        message.setText(R.string.companion_almost_done);
        message.setTextColor(Color.WHITE);
        message.setTextSize(25);
        message.setTypeface(null,Typeface.BOLD);
        message.setGravity(Gravity.CENTER);
        shell.addView(message);
        shell.setClickable(true);
        shell.setFocusable(true);
        ((ViewGroup)rootView).addView(shell,new ViewGroup.LayoutParams(-1,-1));
        postUpdateOverlay=shell;
        shell.requestFocus();
        // Fail open to the real Home if an OEM prevents the normal app-list callback.
        handler.postDelayed(this::finishPostUpdateInitialization,12000L);
    }
    private void finishPostUpdateInitialization() {
        if (postUpdateOverlay == null || isFinishing() || isDestroyed()) return;
        View overlay=postUpdateOverlay;postUpdateOverlay=null;
        if(overlay.getParent() instanceof ViewGroup)((ViewGroup)overlay.getParent()).removeView(overlay);
        if (appsLoaded) UpdateCompletionReceiver.initialized(this);
        if(favoritesContainer!=null&&favoritesContainer.getChildCount()>0)favoritesContainer.getChildAt(0).requestFocus();
    }

    private boolean companionBootstrapRunning;
    private int companionStatusText() {
        switch (CompanionBridge.status(this)) {
            case READY: return R.string.companion_installed;
            case OUTDATED: return R.string.companion_update_available;
            case UNAVAILABLE: return R.string.companion_incompatible;
            default: return R.string.companion_missing;
        }
    }
    private void showCompanionInstall() {
        CompanionBridge.Status status=CompanionBridge.status(this);
        if(status==CompanionBridge.Status.READY){
            GlassToast.makeText(this,R.string.companion_installed,Toast.LENGTH_SHORT).show();return;
        }
        if(status==CompanionBridge.Status.UNAVAILABLE){
            GlassToast.makeText(this,R.string.companion_incompatible,Toast.LENGTH_LONG).show();return;
        }
        if(companionBootstrapRunning)return;
        boolean update=status==CompanionBridge.Status.OUTDATED;
        launcherDialogs.builder(this).setTitle(R.string.companion_title)
                .setMessage(update?R.string.companion_update_description:R.string.companion_description)
                .setPositiveButton(update?R.string.companion_update:R.string.companion_install,
                        (d,which)->installCompanion()).show();
    }
    private void installCompanion() {
        if(companionBootstrapRunning)return;
        CompanionBridge.Status status=CompanionBridge.status(this);
        if(status!=CompanionBridge.Status.MISSING && status!=CompanionBridge.Status.OUTDATED)return;
        if(!getPackageManager().canRequestPackageInstalls()){
            try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}
            catch(RuntimeException ignored){}
            GlassToast.makeText(this,R.string.companion_permission,Toast.LENGTH_LONG).show();
            return;
        }
        companionBootstrapRunning=true;
        com.liquidglasstv.launcher.ui.GlassProgress box=new com.liquidglasstv.launcher.ui.GlassProgress(
                this,R.string.companion_loading,R.drawable.ic_cc_updates);
        AlertDialog loading=launcherDialogs.builder(this).setView(box).create();
        if(loading.getWindow()!=null)loading.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        java.util.concurrent.atomic.AtomicBoolean stop=new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean done=new java.util.concurrent.atomic.AtomicBoolean(false);
        loading.setOnDismissListener(d->{if(!done.get())stop.set(true);});
        loading.show();
        new Thread(()->{
            boolean installed;
            try{
                installed=CompanionBootstrap.install(this,new com.liquidglasstv.updatecore.VerifiedPayload.Listener(){
                    public boolean cancelled(){return stop.get();}
                    public void percent(int n){handler.post(()->{if(loading.isShowing())box.setPercent(n);});}
                });
            }catch(Exception error){installed=false;}
            final boolean started=installed;
            done.set(true);
            handler.post(()->{
                companionBootstrapRunning=false;
                if(isFinishing()||isDestroyed())return;
                loading.dismiss();
                if(!stop.get())GlassToast.makeText(this,started?R.string.lgt_151:R.string.companion_failed,Toast.LENGTH_LONG).show();
            });
        },"install-update-companion").start();
    }

    private void showUpdateCheck() {
        if (updateScreenDialog != null && updateScreenDialog.isShowing()) {
            refreshSoftwareUpdateScreen();
            return;
        }
        SoftwareUpdateView screen = new SoftwareUpdateView(this, APP_VERSION, () -> {
            UpdateCheckPolicy.Status status = currentUpdateStatus();
            if (status == UpdateCheckPolicy.Status.AVAILABLE && confirmedUpdateAvailable()) {
                if (updateScreenDialog != null) updateScreenDialog.dismiss();
                downloadAndInstallUpdate();
            } else if (status != UpdateCheckPolicy.Status.CHECKING && status != UpdateCheckPolicy.Status.DOWNLOADING) {
                checkForUpdates();
            }
        });
        AlertDialog dialog = launcherDialogs.builder(this).setView(screen).create();
        updateScreen = screen;
        updateScreenDialog = dialog;
        lastModalDialog = dialog;
        dialog.setOnDismissListener(d -> {
            if (updateScreenDialog == dialog) {
                updateScreenDialog = null;
                updateScreen = null;
            }
            if (lastModalDialog == dialog) lastModalDialog = null;
        });
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(Math.min(dpToPx(480),
                    getResources().getDisplayMetrics().widthPixels - dpToPx(32)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        refreshSoftwareUpdateScreen();
        screen.focusAction();
        maybeAutoCheckUpdates();
    }

    private void downloadAndInstallUpdate() {
        if (!confirmedUpdateAvailable() || !UPDATE_DOWNLOAD_RUNNING.compareAndSet(false,true)) return;
        // Snapshot the verified version shown to the user. Do not fetch a different release at install time.
        final String version = prefs.getString(KEY_UPDATE_VERSION, "");
        final int versionCode = prefs.getInt(KEY_UPDATE_CODE, -1);
        final String url = prefs.getString(KEY_UPDATE_APK_URL, "");
        final String sha256 = prefs.getString(KEY_UPDATE_SHA256, "");
        final long sizeBytes = prefs.getLong(KEY_UPDATE_SIZE,-1L);
        UpdateCompletionReceiver.expect(this,version,versionCode);
        CompanionBridge.Result handoff=CompanionBridge.launch(this,version,versionCode,url,sha256,sizeBytes,APP_VERSION_CODE);
        if (handoff != CompanionBridge.Result.UNAVAILABLE) {
            UPDATE_DOWNLOAD_RUNNING.set(false);
            if(handoff==CompanionBridge.Result.FAILED)
                GlassToast.makeText(this,R.string.companion_handoff_failed,Toast.LENGTH_LONG).show();
            // The trusted companion may already own an installer session; never race it with a fallback.
            return;
        }
        final com.liquidglasstv.launcher.ui.GlassProgress box = new com.liquidglasstv.launcher.ui.GlassProgress(
                this, R.string.update_download_title, R.drawable.ic_cc_updates);
        final AlertDialog progress = launcherDialogs.builder(this).setView(box).setCancelable(true).create();
        if (progress.getWindow() != null) progress.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        final Updater updater = new Updater(this, GITHUB_REPO);
        final java.util.concurrent.atomic.AtomicBoolean updateFinished = new java.util.concurrent.atomic.AtomicBoolean(false);
        progress.setOnCancelListener(d -> updater.cancel());
        progress.setOnDismissListener(d -> { if (!updateFinished.get()) updater.cancel(); });
        lastModalDialog = progress;
        progress.show();

        new Thread(() -> {
            Updater.Outcome outcome;
            try {
                outcome = updater.updateConfirmed(version,versionCode,url,sha256,sizeBytes,percent ->
                        handler.post(() -> { if (progress.isShowing()) box.setPercent(percent); }));
            } catch (RuntimeException error) {
                outcome = Updater.Outcome.FAILED_INSTALL;
            }
            final Updater.Outcome result = outcome;
            updateFinished.set(true);
            UPDATE_DOWNLOAD_RUNNING.set(false);
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                try { progress.dismiss(); } catch (Exception ignored) {}
                if (lastModalDialog == progress) lastModalDialog = null;
                if (result == Updater.Outcome.INSTALL_STARTED) {
                    // Android only opened its installer; the user may still cancel. Keep the badge
                    // until the package's new version actually starts.
                    GlassToast.makeText(this, R.string.lgt_151, Toast.LENGTH_LONG).show();
                } else if (result == Updater.Outcome.UP_TO_DATE) {
                    removeConfirmedUpdate(prefs.edit()).putString(KEY_UPDATE_CHECK_RESULT,
                            UpdateCheckPolicy.Status.LATEST.name()).apply();
                    GlassToast.makeText(this, getString(R.string.update_up_to_date, APP_VERSION), Toast.LENGTH_LONG).show();
                } else if (result == Updater.Outcome.FAILED_NO_DIGEST) {
                    GlassToast.makeText(this, R.string.lgt_143, Toast.LENGTH_LONG).show();
                } else if (result == Updater.Outcome.FAILED_HASH) {
                    GlassToast.makeText(this, R.string.update_hash_failed, Toast.LENGTH_LONG).show();
                } else if (result == Updater.Outcome.FAILED_SIGNATURE) {
                    GlassToast.makeText(this, R.string.lgt_152, Toast.LENGTH_LONG).show();
                } else if (result == Updater.Outcome.CANCELLED) {
                    GlassToast.makeText(this, R.string.update_cancelled, Toast.LENGTH_SHORT).show();
                } else {
                    GlassToast.makeText(this, R.string.update_failed, Toast.LENGTH_LONG).show();
                }
                refreshSoftwareUpdateScreen();
                maybeAutoCheckUpdates();
            });
        },"software-update-download").start();
    }

    private void backupSettings() {
        if (captureBeforeUiChange())
            GlassToast.makeText(this, R.string.settings_backup_done, Toast.LENGTH_SHORT).show();
    }

    /** Restore the latest validated automatic snapshot; all earlier snapshots and files
     * remain accessible in the paired phone panel. Never clear unrelated preferences. */
    private void restoreSettings() {
        final JSONObject snapshot;
        try {
            snapshot = com.liquidglasstv.launcher.web.WebBackupStore.latest(this);
            if (snapshot == null) {
                GlassToast.makeText(this, R.string.settings_no_backup, Toast.LENGTH_SHORT).show();
                return;
            }
            com.liquidglasstv.launcher.web.WebBackupStore.validate(snapshot);
        } catch (RuntimeException invalid) {
            GlassToast.makeText(this, R.string.settings_no_backup, Toast.LENGTH_SHORT).show();
            return;
        }
        String created = java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.SHORT, java.text.DateFormat.SHORT, L.locale())
                .format(new java.util.Date(snapshot.optLong("createdAt", 0L)));
        launcherDialogs.builder(this)
                .setTitle(R.string.settings_restore)
                .setMessage(getString(R.string.auto_backup_restore_confirm, created))
                .setPositiveButton(R.string.settings_restore, (d, w) -> {
                    try {
                        com.liquidglasstv.launcher.web.WebBackupStore.restoreSnapshot(
                                this, prefs, snapshot, () -> {
                                    GlassToast.makeText(this, R.string.settings_restore_done, Toast.LENGTH_SHORT).show();
                                    recreate();
                                });
                    } catch (Exception failed) {
                        GlassToast.makeText(this, R.string.auto_backup_failed, Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null).show();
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

    /** History is explicit, per application, off by default, stored on the TV only. */
    private void showMediaHistoryApps() {
        java.util.LinkedHashMap<String, String> packages = new java.util.LinkedHashMap<>();
        for (AppInfo app : apps) {
            String key = app.key;
            if (key == null) continue;
            String pkg = key.contains("/") ? key.substring(0, key.indexOf('/')) : key;
            if (!pkg.isEmpty() && !pkg.equals(getPackageName())) packages.putIfAbsent(pkg,
                    app.label == null || app.label.trim().isEmpty() ? pkg : app.label);
        }
        Set<String> selected = MediaHistoryStore.selected(this);
        for (String pkg : selected) packages.putIfAbsent(pkg, pkg);
        if (packages.isEmpty()) {
            GlassToast.makeText(this, R.string.di_history_no_apps, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] ids = packages.keySet().toArray(new String[0]);
        String[] names = packages.values().toArray(new String[0]);
        boolean[] checked = new boolean[ids.length];
        for (int i = 0; i < ids.length; i++) checked[i] = selected.contains(ids[i]);
        final AlertDialog picker = launcherDialogs.builder(this)
                .setTitle(R.string.di_history_select)
                .setMultiChoiceItems(names, checked, (d, which, enabled) -> {
                    MediaHistoryStore.setSelected(this, ids[which], enabled);
                }).create();
        picker.setOnDismissListener(d -> {
            if (dynamicIsland != null) dynamicIsland.refresh();
            refreshSettingsSection();
        });
        picker.show();
    }

    private void maybeAskDynamicIslandPermission() {
        if (MediaIslandListener.hasNotificationAccess(this)) return;
        if (prefs.getBoolean(KEY_DI_PROMPTED, false)) return;
        if (isFinishing() || isDestroyed()) return;
        prefs.edit().putBoolean(KEY_DI_PROMPTED, true).commit();
        final AlertDialog d = launcherDialogs.builder(this)
                .setTitle(R.string.di_permission_title)
                .setMessage(R.string.di_permission_msg)
                .setPositiveButton(R.string.di_permission_open, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        openNotificationListenerSettings();
                    }
                })
                .create();
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dialog) { resumeEffectsAfterDialog(); }
        });
        d.show();
        pauseEffectsForDialog();
    }

    private void openNotificationListenerSettings() {
        // Package visibility can make resolveActivity() return null even when startActivity succeeds.
        if (Build.VERSION.SDK_INT >= 30 && tryOpenNotificationSettings(
                new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                new ComponentName(this, MediaIslandListener.class).flattenToString()))) return;
        if (tryOpenNotificationSettings(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) return;
        // Some TV firmwares omit dedicated screens. Explain the manual route instead of silently doing nothing.
        GlassToast.makeText(this, R.string.di_settings_manual, Toast.LENGTH_LONG).show();
        tryOpenNotificationSettings(new Intent(Settings.ACTION_SETTINGS));
    }

    private boolean tryOpenNotificationSettings(Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            notificationSettingsPending = true;
            return true;
        } catch (RuntimeException unavailable) {
            return false;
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

    private void showControlCenter() {
        if (hubDialog != null && hubDialog.isShowing()) return;
        if (isFinishing() || isDestroyed()) return;
        hubOpen = true;
        hubHome.clear();
        handler.removeCallbacks(hubBackgroundCleanup);
        hubReturnFocus = false;
        hubCloseHome = false;
        final View previousFocus = getCurrentFocus();
        final View shortcut = findViewById(R.id.settingsButton);
        // A full-window transparent host permits drawing between the real capsule and panel.
        // A small popup-sized Window would clip the entire originating part of the animation.
        FrameLayout host = new FrameLayout(this);
        host.setBackgroundColor(Color.TRANSPARENT);
        host.setClipChildren(false);
        host.setClipToPadding(false);
        host.setFocusable(false);
        host.setOnClickListener(v -> closeControlCenter(false));
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_control_center, host, false);
        view.setClickable(true);
        updateWifiChip();
        TextView ccWifiStatus = view.findViewById(R.id.ccWifiStatus);
        ControlCenterSsid.bind(ccWifiStatus);
        ControlCenterSsid.set(ccWifiStatus, wifiText != null && !android.text.TextUtils.isEmpty(wifiText.getText())
                && !"Wi-Fi".contentEquals(wifiText.getText()) ? wifiText.getText()
                : getString(R.string.cc_wifi_settings));
        if (!DeviceQuirks.hasWifiDirect(this)) {
            View castTile = view.findViewById(R.id.ccAirPlay);
            if (castTile != null) castTile.setVisibility(View.GONE);
        }
        TextView memoryStatus = (TextView) view.findViewById(R.id.ccMemoryStatus);
        ccUpdatesBadge = (TextView) view.findViewById(R.id.ccUpdatesBadge);
        applyUpdateBadge(confirmedUpdateAvailable());

        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            memoryStatus.setText(getString(R.string.lgt_160) + formatBytes(mi.availMem) + " · "+ (int)(100L * mi.availMem / Math.max(1L, mi.totalMem)) + getString(R.string.lgt_161));
        }

        final AlertDialog dialog = launcherDialogs.builder(this).setView(host).create();
        dialog.setCanceledOnTouchOutside(false);
        hubDialog = dialog;
        lastModalDialog = dialog;
        dialog.setOnDismissListener(d -> {
            if (hubDialog != dialog) return;
            if (hubReveal != null) hubReveal.dispose();
            boolean returnFocus = hubReturnFocus;
            hubReveal = null;
            hubDialog = null;
            hubHome.clear();
            handler.removeCallbacks(hubBackgroundCleanup);
            hubOpen = false;
            hubCloseHome = false;
            hubReturnFocus = false;
            ccUpdatesBadge = null;
            if (lastModalDialog == dialog) lastModalDialog = null;
            if (!settingsDialogOpen) resumeEffectsAfterDialog();
            if (returnFocus && activityResumed && rootView != null) {
                rootView.post(() -> {
                    if (hubDialog != null || settingsDialogOpen || !activityResumed) return;
                    View target = previousFocus != null && previousFocus.isShown() ? previousFocus : shortcut;
                    if (target != null && target.isShown()) target.requestFocus();
                });
            }
        });
        dialog.setOnKeyListener((d, code, event) -> {
            if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_HOME) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    if (code == KeyEvent.KEYCODE_HOME) dismissActiveDialogs();
                    else closeControlCenter(false);
                }
                return true;
            }
            // Prevent starting an action from a held remote key while the popup is flowing shut.
            return hubReveal != null && hubReveal.isClosing();
        });

        bindControlCenterTile(view, R.id.ccWifi, R.id.ccGlyphWifi, ControlCenterMotion.Motion.WIFI, ccWifiStatus.getText());
        bindControlCenterTile(view, R.id.ccBluetooth, R.id.ccGlyphBluetooth, ControlCenterMotion.Motion.BLUETOOTH, null);
        bindControlCenterTile(view, R.id.ccSound, R.id.ccGlyphSound, ControlCenterMotion.Motion.SOUND, null);
        bindControlCenterTile(view, R.id.ccMemory, R.id.ccGlyphMemory, ControlCenterMotion.Motion.MEMORY, memoryStatus.getText());
        bindControlCenterTile(view, R.id.ccChannels, R.id.ccGlyphChannels, ControlCenterMotion.Motion.CHANNELS, getString(R.string.cc_inputs_sub));
        bindControlCenterTile(view, R.id.ccLauncher, R.id.ccGlyphLauncher, ControlCenterMotion.Motion.LAUNCHER, getString(R.string.cc_launcher_sub));
        bindControlCenterTile(view, R.id.ccUpdates, R.id.ccGlyphUpdates, ControlCenterMotion.Motion.UPDATE, getString(R.string.cc_updates_sub));
        bindControlCenterTile(view, R.id.ccSystem, R.id.ccGlyphSystem, ControlCenterMotion.Motion.GEAR, getString(R.string.cc_system_sub));
        bindControlCenterTile(view, R.id.ccSleep, R.id.ccGlyphSleep, ControlCenterMotion.Motion.SLEEP, null);
        bindControlCenterTile(view, R.id.ccAirPlay, R.id.ccGlyphAirPlay, ControlCenterMotion.Motion.AIRPLAY, getString(R.string.cc_airplay_sub));

        setControlAction(view, R.id.ccWifi, dialog, Settings.ACTION_WIFI_SETTINGS);
        view.findViewById(R.id.ccBluetooth).setOnClickListener(v -> openBluetoothSettings(dialog));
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
        view.findViewById(R.id.ccSleep).setOnClickListener(v -> {
            dialog.dismiss();
            openScreensaverSettings();
        });
        View airPlayCard = view.findViewById(R.id.ccAirPlay);
        airPlayCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); openAirPlay(); }
        });
        int visibleWidth = rootView != null && rootView.getWidth() > 0
                ? rootView.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int visibleHeight = rootView != null && rootView.getHeight() > 0
                ? rootView.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int panelTop = dpToPx(16);
        // Keep the popup below the actual visible home shortcuts, not on top of them.
        if (rootView != null && topButtons != null && topButtons.isShown()
                && topButtons.getHeight() > 0) {
            int[] homeLocation = new int[2];
            int[] buttonLocation = new int[2];
            rootView.getLocationOnScreen(homeLocation);
            topButtons.getLocationOnScreen(buttonLocation);
            panelTop = Math.max(panelTop, buttonLocation[1] - homeLocation[1]
                    + topButtons.getHeight() + dpToPx(8));
        }
        panelTop = Math.min(panelTop, Math.max(dpToPx(16), visibleHeight - dpToPx(150)));
        int panelWidth = Math.max(1, Math.min(dpToPx(340), visibleWidth - dpToPx(32)));
        int maxPanelHeight = Math.max(1, visibleHeight - panelTop - dpToPx(16));
        // Scale the round controls to fit even compact / low-density TV displays.
        int circleSize = Math.max(1, Math.min(dpToPx(52), (panelWidth - dpToPx(52)) / 5));
        for (int id : new int[]{R.id.ccSystem, R.id.ccMemory, R.id.ccChannels, R.id.ccUpdates, R.id.ccAirPlay}) {
            View button = view.findViewById(id);
            ViewGroup.LayoutParams lp = button.getLayoutParams();
            lp.width = circleSize;
            lp.height = circleSize;
            button.setLayoutParams(lp);
        }
        view.measure(View.MeasureSpec.makeMeasureSpec(panelWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxPanelHeight, View.MeasureSpec.AT_MOST));
        int panelHeight = Math.max(1, Math.min(maxPanelHeight, view.getMeasuredHeight()));
        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(panelWidth, panelHeight,
                Gravity.TOP | Gravity.END);
        panelLp.topMargin = panelTop;
        panelLp.setMarginEnd(dpToPx(16));
        host.addView(view, panelLp);
        hubReveal = new ControlCenterReveal(host, view, shortcut);
        android.view.Window w = dialog.getWindow();
        if (w != null) {
            // Keep each mosaic tile frosted and leave the rest of the TV completely transparent.
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setFormat(android.graphics.PixelFormat.TRANSLUCENT);
            w.setWindowAnimations(0);
            w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.gravity = Gravity.TOP | Gravity.START;
            wlp.x = 0;
            wlp.y = 0;
            wlp.width = visibleWidth;
            wlp.height = visibleHeight;
            wlp.dimAmount = 0f;
            ((ViewGroup) view).setClipChildren(false);
            ((ViewGroup) view).setClipToPadding(false);
            w.setAttributes(wlp);
        }
        dialog.show();
        if (dialog.getWindow() != null) dialog.getWindow().setLayout(visibleWidth, visibleHeight);
        ControlCenterBackdrop.attach(getWindow(), rootView, view,
                new int[]{R.id.ccLauncher, R.id.ccWifi, R.id.ccBluetooth, R.id.ccSound, R.id.ccSleep},
                new int[]{R.id.ccSystem, R.id.ccMemory, R.id.ccChannels, R.id.ccUpdates, R.id.ccAirPlay});
        hubReveal.open();
        android.view.Window shownWindow = dialog.getWindow();
        if (shownWindow != null && shownWindow.getDecorView() instanceof ViewGroup) {
            disableClippingRecursively((ViewGroup) shownWindow.getDecorView());
        }
        pauseEffectsForDialog();
        View first = view.findViewById(R.id.ccLauncher);
        if (first != null) {
            first.requestFocus();
            first.post(new Runnable() {
                @Override public void run() {
                    if (hubDialog == dialog && (hubReveal == null || !hubReveal.isClosing())) first.requestFocus();
                }
            });
        }
    }

    /**
     * Back animates the popup into its capsule. Home also closes the entire dialog stack,
     * but defers physical dismissal of this window until its reverse animation ends.
     * Tile actions still dismiss immediately before launching another screen.
     */
    private boolean closeControlCenter(boolean home) {
        final AlertDialog dialog = hubDialog;
        if (dialog == null || !dialog.isShowing()) return false;
        hubReturnFocus = true;
        hubCloseHome |= home;
        if (home) hubHome.requestHome();
        // onNewIntent may execute before onResume. Defer touching the window until
        // Android has actually returned the launcher to its foreground lifecycle.
        if (!activityResumed && !isFinishing() && !isDestroyed()) return true;
        if (hubReveal != null && hubReveal.isClosing()) return true;
        Runnable dismiss = () -> {
            if (hubDialog != dialog) return;
            if (hubCloseHome) {
                launcherDialogs.dismissAll();
                if (ambientView != null && ambientView.getVisibility() == View.VISIBLE) hideAmbient();
            } else dialog.dismiss();
        };
        if (hubReveal == null || !activityResumed || isFinishing() || isDestroyed()) dismiss.run();
        else hubReveal.close(dismiss);
        return true;
    }

    private void openBluetoothSettings(AlertDialog dialog) {
        com.liquidglasstv.launcher.ui.TvSettingsLauncher.Result opened =
                com.liquidglasstv.launcher.ui.TvSettingsLauncher.openBluetooth(this);
        if (opened == com.liquidglasstv.launcher.ui.TvSettingsLauncher.Result.UNAVAILABLE) {
            GlassToast.makeText(this, R.string.bluetooth_settings_unavailable, Toast.LENGTH_LONG).show();
            return;
        }
        if (dialog != null) dialog.dismiss();
        if (opened == com.liquidglasstv.launcher.ui.TvSettingsLauncher.Result.GENERAL) {
            GlassToast.makeText(this, R.string.bluetooth_settings_manual, Toast.LENGTH_LONG).show();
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
                GlassToast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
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
        if (!android.text.TextUtils.equals(wifiText.getText(), label)) wifiText.setText(label);
        CharSequence status = "Wi-Fi".equals(label) ? getString(R.string.cc_wifi_settings) : label;
        if (inlineControlCenterVisible()) ControlCenterSsid.set(homeControlPanel.findViewById(R.id.ccWifiStatus), status);
        if (hubDialog != null && hubDialog.isShowing()) ControlCenterSsid.set(hubDialog.findViewById(R.id.ccWifiStatus), status);
    }

    private String formatBytes(long bytes) {
        if (bytes >= 1024L * 1024L * 1024L) {
            return String.format(L.locale(), getString(R.string.lgt_164), bytes / (1024.0 * 1024.0 * 1024.0));
        }
        return String.format(L.locale(), getString(R.string.lgt_165), bytes / (1024.0 * 1024.0));
    }

    private void showColorDialog() {
        launcherDialogs.builder(this).setTitle(R.string.solid_background)
                .setSingleChoiceItems(R.array.background_names, prefs.getInt(KEY_COLOR, 0),
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                if (!captureBeforeUiChange()) return;
                                prefs.edit().putString(KEY_BG_TYPE, "color").putInt(KEY_COLOR, which).apply();
                                applyBackground();
                                dialog.dismiss();
                            }
                        }).show();
    }

    private void showSlideshowPicker() {
        com.liquidglasstv.launcher.ui.WallpaperGallery.show(this, launcherDialogs.builder(this), WALLPAPERS,
                getResources().getStringArray(R.array.wallpaper_names), slideshowSelection(), true,
                R.string.slideshow_pick, this::refreshSettingsSection, selected -> {
                    if (!captureBeforeUiChange()) return;
                    prefs.edit().putString(KEY_SLIDESHOW_SET, WallpaperSelection.encodeSlideshow(selected)).apply();
                    scheduleSlideshow();
                });
    }

    private void showWeatherDialog() {
        CharSequence[] items = new CharSequence[]{
                getString(R.string.weather_auto), getString(R.string.weather_city),
                getString(R.string.weather_coords), getString(R.string.weather_refresh)
        };
        launcherDialogs.builder(this).setTitle(R.string.weather_settings)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            if (!captureBeforeUiChange()) return;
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
        launcherDialogs.builder(this).setTitle(R.string.weather_city)
                .setItems(R.array.weather_cities, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        String[] coords = getResources().getStringArray(R.array.weather_city_slugs);
                        String[] cities = getResources().getStringArray(R.array.weather_cities);
                        if (!captureBeforeUiChange()) return;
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
        launcherDialogs.builder(this).setTitle(R.string.weather_coords).setView(input)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (!captureBeforeUiChange()) return;
                        prefs.edit().putString(KEY_WEATHER_MODE, "coords")
                                .putString(KEY_WEATHER_VALUE, input.getText().toString().trim())
                                .putString(KEY_WEATHER_LABEL, getString(R.string.lgt_166)).apply();
                        loadWeather(true);
                    }
                }).show();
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

    /** Show a recent, same-city observation while waiting for the network response. */
    private void restoreRecentWeather() {
        String coords = prefs.getString(KEY_WEATHER_VALUE, "");
        String label = prefs.getString(KEY_WEATHER_LABEL, "");
        if (!validCoords(coords)) {
            coords = "59.9311,30.3609";
            label = getString(R.string.lgt_167);
        }
        if (!WeatherEffectPolicy.canUseCache(coords,
                prefs.getString(KEY_WEATHER_CACHE_COORDS, ""), System.currentTimeMillis(),
                prefs.getLong(KEY_WEATHER_CACHE_TIME, 0L))) return;
        if (label.isEmpty()) label = autoLabelForCoords(coords);
        WeatherData cached = parseWeather(prefs.getString(KEY_WEATHER_CACHE, ""), localizeCity(label));
        if (cached.valid) {
            cached.condition += " · " + getString(R.string.weather_cached_marker);
            updateWeatherViews(cached);
        }
    }

    private void loadWeather() {
        loadWeather(false);
    }

    private void loadWeather(final boolean force) {
        lastWeatherFetchMs = System.currentTimeMillis();
        final int request = weatherFetchGeneration.incrementAndGet();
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
                        if (request != weatherFetchGeneration.get()) return;
                        prefs.edit().putString(KEY_WEATHER_VALUE, coords)
                                .putString(KEY_WEATHER_LABEL, label).apply();
                    }
                }
                if (!validCoords(coords)) {
                    // This is the explicitly shown forecast city, not invented local weather.
                    coords = "59.9311,30.3609";
                    label = getString(R.string.lgt_167);
                }
                if (label.length() == 0) label = autoLabelForCoords(coords);
                label = localizeCity(label);

                String json = fetchUrl(buildWeatherUrl(coords));
                if (request != weatherFetchGeneration.get()) return;
                WeatherData data = json != null && json.length() > 50
                        ? parseWeather(json, label) : null;
                long now = System.currentTimeMillis();
                if (data != null && data.valid) {
                    prefs.edit().putString(KEY_WEATHER_CACHE, json)
                            .putString(KEY_WEATHER_CACHE_COORDS, coords)
                            .putLong(KEY_WEATHER_CACHE_TIME, now).apply();
                } else {
                    if (force) {
                        handler.post(() -> {
                            if (request == weatherFetchGeneration.get() && !isDestroyed())
                                GlassToast.makeText(MainActivity.this, getString(R.string.lgt_168), Toast.LENGTH_SHORT).show();
                        });
                    }
                    // Losing connectivity once must not erase a still-recent real observation.
                    // Never attach a cached condition to a different forecast city.
                    if (WeatherEffectPolicy.canUseCache(coords,
                            prefs.getString(KEY_WEATHER_CACHE_COORDS, ""), now,
                            prefs.getLong(KEY_WEATHER_CACHE_TIME, 0L))) {
                        data = parseWeather(prefs.getString(KEY_WEATHER_CACHE, ""), label);
                        if (data.valid) data.condition += " · " + getString(R.string.weather_cached_marker);
                    }
                }

                final WeatherData resolved = data;
                handler.post(() -> {
                    if (request != weatherFetchGeneration.get() || isFinishing() || isDestroyed()) return;
                    if (resolved != null && resolved.valid) {
                        updateWeatherViews(resolved);
                    } else {
                        // Do not continue to show an old temperature or animate fabricated weather.
                        WeatherData unavailable = new WeatherData();
                        unavailable.icon = "—";
                        unavailable.condition = getString(R.string.weather_unknown);
                        updateWeatherViews(unavailable);
                        lastWeather = null;
                        applyWeatherFx();
                        updateAmbientWeather();
                    }
                });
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
                + "&current=temperature_2m,weather_code,apparent_temperature,is_day"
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
            int nowCode = current.optInt("weather_code", -1);
            int daylight = current.optInt("is_day", -1);
            d.kind = WeatherEffectPolicy.modeForCode(nowCode, daylight == 1);
            if ((nowCode == 0 || nowCode == 1) && daylight < 0) d.kind = WeatherFxView.CLEAR;
            // Do not treat unknown or malformed observations as real conditions.
            d.valid = WeatherEffectPolicy.modeForCode(nowCode, true) != WeatherFxView.CLEAR
                    && current.has("temperature_2m") && !current.isNull("temperature_2m")
                    && Double.isFinite(current.optDouble("temperature_2m"));
            d.kind = WeatherEffectPolicy.modeForObservation(d.kind, d.valid, true);
            d.icon = d.kind == WeatherFxView.NIGHT ? "☾" : weatherIcon(nowCode);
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
            d.valid = false;
            d.kind = WeatherFxView.CLEAR;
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
        String layout = visualString(KEY_HOME_LAYOUT, "cinematic");
        if ("classic".equals(layout) || "compact".equals(layout) || "focus".equals(layout)
                || "islands".equals(layout) || "control_center".equals(layout)) return layout;
        return "cinematic";
    }

    private void applyHomeLayout() {
        String nextLayout = homeLayout();
        boolean changed = appliedHomeLayout != null && !appliedHomeLayout.equals(nextLayout);
        applyHomeVisibility();
        applyWeatherStyle();
        applyAdaptiveGlass();
        requestHomeLayout();
        appliedHomeLayout = nextLayout;
        if (changed && favoritesContainer != null) renderFavorites();
        if (changed && homePreview == null && AnimPolicy.enabled(this) && rootView != null) {
            rootView.post(() -> { if (homePreview == null && nextLayout.equals(homeLayout())) animateHomeLayoutTransition(nextLayout); });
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
            // The dock can be flush to the lower edge; fade it without a slide off-screen.
            view.setTranslationY(view == favoritesScroll ? 0f : dpToPx(12));
            view.setAlpha(.72f);
            view.animate().translationY(0f).alpha(1f).setDuration(duration)
                    .setStartDelay("islands".equals(layout) ? i * 55L : 0L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
    }

    private int measureHome(View view, int width, boolean exactWidth) {
        if (view == null || view.getVisibility() == View.GONE) return 0;
        view.measure(View.MeasureSpec.makeMeasureSpec(Math.max(1, width),
                        exactWidth ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return view.getMeasuredHeight();
    }

    private void placeHome(View view, HomeComposition.Box box, boolean scale) {
        if (view == null || view.getVisibility() == View.GONE) return;
        if (box.width <= 0 || box.height <= 0) {
            // If available space is exhausted, suppress the scaled card instead of leaving stale bounds.
            if (scale) {
                view.setScaleX(0f);
                view.setScaleY(0f);
            }
            return;
        }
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
        if (width != lastHomeWidth || height != lastHomeHeight) {
            lastHomeWidth = width;
            lastHomeHeight = height;
            applyClockTypography();
        }
        String layout = homeLayout();

        // Ready presets establish independent anchors. Overlap between manually placed cards is intentional.
        // No dock, weather, clock, or panel reserves another card's movement area.
        int headerInset = Math.min(dpToPx(12), Math.min(width, height) / 12);
        int usableW = Math.max(1, width - headerInset * 2);
        int controlsH = measureHome(topButtons, usableW, false);
        if (controlsH > 0) {
            placeHome(topButtons, HomeComposition.fit(headerInset, headerInset, usableW,
                    height - headerInset, topButtons.getMeasuredWidth(), controlsH,
                    1f, 1f, 0f, 0, 0), true);
        }
        int islandH = measureHome(dynamicIsland, usableW, false);
        if (islandH > 0) {
            // Dynamic Island stays near the center, independently from user-positioned home cards.
            int islandW = dynamicIsland.getMeasuredWidth();
            int islandY = headerInset;
            if (controlsH > 0 && islandW + 2 * topButtons.getMeasuredWidth() + dpToPx(8) > usableW) {
                islandY += controlsH + dpToPx(8);
            }
            placeHome(dynamicIsland, HomeComposition.fit(headerInset, islandY, usableW,
                    Math.max(0, height - islandY), islandW, islandH, 1f, .5f, 0f, 0, 0), false);
        }

        int clockGravity = Gravity.TOP | (("cinematic".equals(layout) || "focus".equals(layout)
                || "islands".equals(layout)) ? Gravity.CENTER_HORIZONTAL : Gravity.START);
        LinearLayout clockBlock = (LinearLayout) centerBlock;
        if (clockBlock.getGravity() != clockGravity) clockBlock.setGravity(clockGravity);
        int clockH = 0, clockW = 0;
        if (centerBlock.getVisibility() != View.GONE) {
            centerBlock.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            clockH = centerBlock.getMeasuredHeight();
            clockW = centerBlock.getMeasuredWidth();
        }
        String weatherStyle = visualString(KEY_WEATHER_STYLE, "card");
        int weatherW = dpToPx("line".equals(weatherStyle) ? 340 : 280);
        int weatherH = measureHome(weatherPanel, weatherW, true);
        float preferredWeatherScale = namedSizeValue(KEY_WEATHER_SIZE, WEATHER_SIZE_DEFAULT, WEATHER_SIZE_MIN, WEATHER_SIZE_MAX) / 100f;
        float actualWeatherScale = HomeComposition.scaleToFit(width, height, weatherW,
                weatherH, preferredWeatherScale);

        // Recompute for the actual measured shelf width, including a display-size
        // change after the initial fallback metrics from onCreate.
        DockGeometry.Metrics measuredDock = dockMetrics(width, dockItemCount());
        if (!measuredDock.sameLayout(renderedDockMetrics) && favoritesContainer != null) {
            renderFavorites();
        }
        int dockW = measuredDock.viewport;
        int dockH = Math.min(height, Math.max(1, measuredDock.height()));
        int oldDockH = !prefs.getBoolean(KEY_DOCK_Y_BASELINE, false)
                ? legacyDockHeightPx(height) : dockH;

        migrateHomePositions(width, height, clockW, clockH, weatherW, weatherH,
                actualWeatherScale, dockW, oldDockH);
        migrateDockBaseline(height, oldDockH, dockH);

        placeHome(centerBlock, HomeComposition.place(width, height, clockW, clockH, 1f,
                homePosition(KEY_CLOCK_X), homePosition(KEY_CLOCK_Y)), true);
        placeHome(weatherPanel, HomeComposition.place(width, height, weatherW, weatherH,
                preferredWeatherScale, homePosition(KEY_WEATHER_X), homePosition(KEY_WEATHER_Y_PERCENT)), true);
        placeHome(favoritesScroll, DockGeometry.place(width, height, dockW, dockH,
                homePosition(KEY_DOCK_X), homePosition(KEY_DOCK_Y),
                dockLabelClearancePx(), dockBottomMarginPx()), false);
        if (favoritesScroll.getPaddingLeft() != 0 || favoritesScroll.getPaddingRight() != 0
                || favoritesScroll.getPaddingTop() != 0 || favoritesScroll.getPaddingBottom() != 0) {
            favoritesScroll.setPadding(0, 0, 0, 0);
        }
        if (favoritesScroll instanceof android.widget.HorizontalScrollView) {
            ((android.widget.HorizontalScrollView) favoritesScroll).setFillViewport(false);
        }

        if (inlineControlCenterVisible()) {
            int panelW = Math.min(dpToPx(360), Math.max(dpToPx(320), Math.round(width * .36f)));
            int panelH = measureHome(homeControlPanel, panelW, true);
            int panelY = headerInset;
            if (islandH > 0 && dynamicIsland.getMeasuredWidth() + 2 * panelW > usableW) {
                panelY += islandH + dpToPx(8);
            }
            placeHome(homeControlPanel, HomeComposition.fit(headerInset, panelY,
                    usableW, Math.max(0, height - panelY - headerInset), panelW, panelH,
                    1f, 1f, 0f, 0, 0), true);
        }
        refreshHomeFocusLinks();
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
        String style = visualString(KEY_WEATHER_STYLE, "card");
        if (weatherLine == null || weatherCard == null || weatherStrip == null) return;
        weatherLine.setVisibility("line".equals(style) ? View.VISIBLE : View.GONE);
        weatherCard.setVisibility("card".equals(style) ? View.VISIBLE : View.GONE);
        weatherStrip.setVisibility("strip".equals(style) ? View.VISIBLE : View.GONE);
        
        applyWeatherLayout();

    }

    private void showWeatherStyleDialog() {
        final String[] values = {"line", "card", "strip"};
        final String[] labels = {getString(R.string.lgt_056), getString(R.string.lgt_058), getString(R.string.lgt_057)};
        String cur = visualString(KEY_WEATHER_STYLE, "card");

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
                    if (!captureBeforeUiChange()) return;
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

        final AlertDialog dialog = launcherDialogs.builder(this).setView(root).create();
        holder[0] = dialog;
        lastModalDialog = dialog;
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
        String temp = d != null ? VisibleText.temperature(d.temp) + "°" : "−3°";
        String cond = d != null ? d.condition : getString(R.string.lgt_180);
        String loc = d != null ? d.location : getString(R.string.lgt_167);
        String high = d != null ? VisibleText.temperature(d.high) : "0";
        String low = d != null ? VisibleText.temperature(d.low) : "−5";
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
            String[] temps = {high + "°", "−1°", "−2°", low + "°"};
            if (d != null && !d.days.isEmpty()) {
                for (int i = 0; i < Math.min(4, d.days.size()); i++) {
                    days[i] = d.days.get(i);
                    if (i < d.icons.size()) icons[i] = d.icons.get(i);
                    if (i < d.highs.size()) temps[i] = VisibleText.temperature(d.highs.get(i)) + "°";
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
        weatherTemp.setText(VisibleText.temperature(d.temp) + "°");
        weatherCondition.setText(d.condition);
        weatherHighLow.setText(getString(R.string.lgt_181) + VisibleText.temperature(d.high) + getString(R.string.lgt_182) + VisibleText.temperature(d.low) + "°");
        weatherLocation.setText(d.location);
        lineIcon.setText(d.icon);
        lineTemp.setText(VisibleText.temperature(d.temp) + "°");
        lineText.setText(d.condition);
        lineLocation.setText(d.location + getString(R.string.lgt_178) + VisibleText.temperature(d.high) + getString(R.string.lgt_179) + VisibleText.temperature(d.low) + "°");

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
            hi.setText(VisibleText.temperature(i < d.highs.size() ? d.highs.get(i) : d.high) + "°");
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

        final AlertDialog dialog = launcherDialogs.builder(this).setView(view).create();
        for (int i = 0; i < apps.size(); i++) {
            final AppInfo app = apps.get(i);
            View row = LayoutInflater.from(this).inflate(R.layout.fav_manager_item, null);
            ((ImageView) row.findViewById(R.id.favItemIcon)).setImageDrawable(app.icon);
            ((TextView) row.findViewById(R.id.favItemLabel)).setText(VisibleText.normalize(app.label));
            final CheckBox check = (CheckBox) row.findViewById(R.id.favItemCheck);
            check.setChecked(favorites.contains(app.key));
            check.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton button, boolean isChecked) {
                    boolean was = favorites.contains(app.key);
                    if (was == isChecked) return;
                    if (!captureBeforeUiChange()) { button.setChecked(was); return; }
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
        launcherDialogs.builder(this).setTitle(R.string.hide_app)
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        AppInfo app = visible.get(which);
                        if (!captureBeforeUiChange()) return;
                        hidden.add(app.key);
                        saveHidden();
                        GlassToast.makeText(MainActivity.this, R.string.app_hidden, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void showRestoreHiddenDialog() {
        final List<AppInfo> hiddenApps = new ArrayList<AppInfo>();
        for (AppInfo app : apps) {
            if (hidden.contains(app.key)) hiddenApps.add(app);
        }
        if (hiddenApps.isEmpty()) {
            GlassToast.makeText(this, R.string.no_hidden_apps, Toast.LENGTH_SHORT).show();
            return;
        }
        final CharSequence[] names = new CharSequence[hiddenApps.size()];
        for (int i = 0; i < hiddenApps.size(); i++) names[i] = hiddenApps.get(i).label;
        launcherDialogs.builder(this).setTitle(R.string.restore_hidden)
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        AppInfo app = hiddenApps.get(which);
                        if (!captureBeforeUiChange()) return;
                        hidden.remove(app.key);
                        saveHidden();
                        GlassToast.makeText(MainActivity.this, R.string.app_restored, Toast.LENGTH_SHORT).show();
                    }
                })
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
                ((TextView) tile.findViewById(R.id.appTileLabel)).setText(VisibleText.normalize(app.label));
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

        AlertDialog dialog = launcherDialogs.builder(this).setView(view).create();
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
