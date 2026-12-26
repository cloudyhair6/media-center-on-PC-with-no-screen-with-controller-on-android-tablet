package com.mediacentre.kiosk;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.ToggleButton;
import android.widget.ArrayAdapter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {

    private SharedPreferences prefs;
    private String currentIp = "";
    private ApiClient api;

    private LinearLayout screenConnection;
    private LinearLayout screenMain;
    private LinearLayout ipListContainer;
    private LinearLayout loadingOverlay;
    private TextView loadingText;
    private TextView statusToast;

    // Connection Status Indicator
    public static final int STATUS_ONLINE = 0;
    public static final int STATUS_CONNECTING = 1;
    public static final int STATUS_OFFLINE = 2;
    private LinearLayout connectionStatusContainer;
    private View connectionStatusDot;
    private TextView connectionStatusText;
    private int currentConnectionStatus = STATUS_OFFLINE;
    private int consecutiveConnectionFailures = 0;

    // Tabs
    public static final int TAB_SPOTIFY = 0;
    public static final int TAB_LOCAL_MUSIC = 1;
    public static final int TAB_SETTINGS = 2;
    public static final int TAB_POWER = 3;

    private LinearLayout tabMusic;
    private FrameLayout tabLocalMusic;
    private ScrollView tabSettings;
    private LinearLayout tabPower;
    private Button[] tabButtons;

    // Local Music Sub-screens & Controls
    private LinearLayout localScreenFolders;
    private LinearLayout localScreenIndexing;
    private LinearLayout localScreenFingerprint;
    private LinearLayout localScreenLibrary;

    private TextView localFolderCurrentPath;
    private Button btnLocalFolderUp;
    private Button btnLocalFolderSet;
    private LinearLayout localBrowserItemsContainer;
    private LinearLayout localSelectedFoldersContainer;
    private Button btnLocalFoldersDone;
    private String currentBrowsedPath = "";

    private ProgressBar localIdxBar;
    private TextView localIdxPercent;
    private TextView localIdxFile;
    private TextView localIdxCount;
    private Button btnLocalIdxBackground;
    private boolean isLocalIndexingPolling = false;

    private TextView localFpTitle;
    private TextView localFpSubtitle;
    private Button btnLocalReviewIncomplete;
    private Button btnLocalReviewUnindexed;
    private LinearLayout localFpStatsContainer;
    private TextView localFpStatsText;
    private TextView localFpStatsSub;
    private LinearLayout localFpActionsContainer;
    private LinearLayout localFpFilterContainer;
    private Button btnLocalFilterAll;
    private Button btnLocalFilterWorked;
    private Button btnLocalFilterFailed;
    private Button btnLocalFilterMissingArt;
    private int currentReviewFilter = 2; // Default to Needs Fix (missing tags or missing art)
    private int currentReviewOffset = 0;
    private int currentReviewUnindexedOffset = 0;
    private JSONArray cachedReviewWorked = null;
    private JSONArray cachedReviewFailed = null;
    private int currentReviewTab = 0;
    private Button btnLocalFpVerifyAll;
    private LinearLayout localFpLiveCard;
    private TextView localFpPhase;
    private TextView localFpCounters;
    private ProgressBar localFpProgressBar;
    private TextView localFpStatus;
    private LinearLayout localFpItemsContainer;
    private Button btnLocalFpDone;

    private EditText localSearchInput;
    private Button btnLocalSearch;
    private Button btnLocalSearchClear;
    private Button btnLocalRescan;
    private Button btnLocalFoldersManage;
    private Button btnLocalReviewManage;
    private Button btnLocalSubSongs;
    private Button btnLocalSubArtists;
    private Button btnLocalSubAlbums;
    private Button btnLocalSubQueue;
    private Button btnLocalSubUnindexed;
    private LinearLayout localLibraryItemsContainer;
    private int currentLocalSubTab = 0;
    private String currentLocalCommittedQuery = "";
    private String currentLocalFilterArtist = null;
    private String currentLocalFilterAlbum = null;
    private String currentLocalFilterAlbumArtist = null;
    private static final int LOCAL_SONGS_LIMIT = 50;
    private int currentLocalSongsOffset = 0;
    private int currentLocalSongsTotal = 0;
    private int currentLocalArtistsOffset = 0;
    private int currentLocalAlbumsOffset = 0;
    private int currentLocalUnindexedOffset = 0;
    private String currentLocalNpPath = "";
    private String lastLocalNpArtUrl = "";
    private int localArtLoadGeneration = 0;
    private final java.util.concurrent.ExecutorService localArtExecutor = java.util.concurrent.Executors.newFixedThreadPool(4);
    private boolean localSearchIgnoreTextChange = false;
    private Runnable localSearchDebounceRunnable = null;
    private boolean isLocalPlayerPolling = false;

    private ImageView localNpThumb;
    private TextView localNpTitle;
    private TextView localNpArtist;
    private Button btnLocalNpPlayPause;
    private Button btnLocalNpNext;
    private Button btnLocalNpStop;
    private boolean isLocalPlaying = false;

    // Settings quality & stats buttons
    private Button btnRefreshStats;
    private Button btnLocalQualityDefault;
    private TextView localQualitySongsSummary;
    private Button btnLocalQualityManageSongs;

    // Music Sub-tabs
    private FrameLayout musicNowPlayingContainer;
    private ScrollView musicNowPlaying;
    private LinearLayout npLoadingOverlay;
    private TextView npLoadingText;
    private LinearLayout musicSearch;
    private ScrollView musicLibrary;
    private ScrollView musicQueue;
    private ScrollView musicLyrics;
    private LinearLayout lyricsContent;
    private String currentLyricsTrack = "";
    private String currentLyricsArtist = "";
    private String currentLyricsUri = "";
    private String currentlyFetchingLyricsTrack = "";
    private String currentlyFetchingLyricsArtist = "";
    private String currentlyFetchingLyricsUri = "";
    private boolean currentLyricsFailed = false;
    private int lyricsSearchGeneration = 0;
    private int currentLyricsLoadId = -1;
    private java.util.List<LyricLine> currentLyrics = new java.util.ArrayList<>();
    private int currentLyricLineIndex = -1;
    private String currentNpUri = "";
    private String lastNpTitle = "";
    private String lastNpArtist = "";
    private boolean lastIsAd = false;
    private boolean hasInitialNpLoaded = false;
    private String currentContextUri = "";
    private TextView npContext;
    private TextView npAdLabel;
    private boolean isLiked = false;
    private Button[] musicSubTabButtons;

    // UI Elements - Now Playing
    private TextView npTitle, npArtist, npAlbum, volLabel, npTimeCurrent, npTimeTotal;
    private SeekBar npProgress;
    private int currentPositionS = 0;
    private int currentLengthS = 0;
    private int currentPositionMs = 0;
    private int currentLengthMs = 0;
    private int lastDisplayedSecondS = -1;
    private long lastSyncElapsedMs = 0;
    private long lastPollDispatchElapsedMs = 0L;
    private boolean isNpPlaying = false;
    private boolean isTrackingNpProgress = false;
    private long lastSeekRequestElapsedMs = 0;
    private int seekGeneration = 0;
    private static final long SEEK_IGNORE_POLL_MS = 1800;

    // End-to-end latency calibration (Tablet + Wi-Fi/Ethernet + PC)
    private long smoothedWireRttMs = -1L;
    private long minWireRttMs = -1L;
    private long smoothedTabletPreMs = 0L;
    private long smoothedTabletPostMs = 0L;
    private long smoothedPcCliMs = 60L;
    private long lastMeasuredWireRttMs = 0L;
    private long lastMeasuredTcpRttMs = 0L;
    private long lastMeasuredDownlinkMs = 0L;
    private long lastMeasuredTabletPreMs = 0L;
    private long lastMeasuredTabletPostMs = 0L;
    private long lastMeasuredServerProcMs = 0L;
    private int pcAudioDelayMs = 0;

    private int getLivePositionMs() {
        long posMs = currentPositionMs;
        if (isNpPlaying && lastSyncElapsedMs > 0) {
            long elapsed = SystemClock.elapsedRealtime() - lastSyncElapsedMs;
            if (elapsed > 0) {
                posMs += elapsed;
            }
            posMs -= pcAudioDelayMs;
        }
        int maxMs = currentLengthMs > 0 ? currentLengthMs : (currentLengthS > 0 ? currentLengthS * 1000 : 0);
        if (posMs < 0) posMs = 0;
        if (maxMs > 0 && posMs > maxMs) posMs = maxMs;
        return (int) posMs;
    }

    private long getEstimateSeekUplinkMs() {
        long wire = smoothedWireRttMs >= 0L ? smoothedWireRttMs : 12L;
        long pre = Math.min(180L, Math.max(0L, smoothedTabletPreMs));
        // HTTP/1.0 performs TCP connect (1.0*wire) + GET send (0.5*wire) across Wi-Fi & Ethernet
        long netUp = Math.round(wire * 1.5);
        return Math.min(500L, pre + netUp);
    }

    private long updateLatencyMetricsAndAnchor(JSONObject json, ApiClient.RequestMetrics metrics) {
        if (metrics == null) {
            return SystemClock.elapsedRealtime();
        }
        long tabletPreMs = metrics.getTabletPreNetMs();
        long tabletPostMs = metrics.getTabletPostNetMs();
        long tcpRttMs = metrics.getTcpRttMs();
        long serverProcMs = json != null ? Math.max(0L, json.optLong("server_proc_ms", 0L)) : 0L;
        long httpNetRttMs = Math.max(0L, metrics.getHttpRoundTripMs() - serverProcMs);
        long rawSampleRtt = (tcpRttMs >= 2L)
                ? Math.min(800L, (tcpRttMs + httpNetRttMs) / 2L)
                : Math.min(800L, httpNetRttMs);

        if (smoothedWireRttMs < 0L) {
            smoothedWireRttMs = rawSampleRtt;
            minWireRttMs = rawSampleRtt;
            smoothedTabletPreMs = Math.min(250L, tabletPreMs);
            smoothedTabletPostMs = Math.min(250L, tabletPostMs);
        } else {
            if (rawSampleRtt < minWireRttMs) {
                minWireRttMs = rawSampleRtt;
            } else {
                minWireRttMs = (minWireRttMs * 19L + rawSampleRtt) / 20L;
            }
            long cappedRtt = Math.min(rawSampleRtt, Math.max(120L, smoothedWireRttMs * 3L));
            smoothedWireRttMs = (smoothedWireRttMs * 7L + cappedRtt * 3L) / 10L;
            smoothedTabletPreMs = (smoothedTabletPreMs * 7L + Math.min(250L, tabletPreMs) * 3L) / 10L;
            smoothedTabletPostMs = (smoothedTabletPostMs * 7L + Math.min(250L, tabletPostMs) * 3L) / 10L;
        }

        if (json != null) {
            long cliMs = json.optLong("pc_cli_ms", 0L);
            if (cliMs > 0L) {
                smoothedPcCliMs = (smoothedPcCliMs * 6L + Math.min(500L, cliMs) * 4L) / 10L;
            }
        }

        long baseRtt = (tcpRttMs >= 2L) ? tcpRttMs : smoothedWireRttMs;
        long expectedUplinkMs = Math.max(0L, baseRtt / 2L);
        long symDownMs = httpNetRttMs / 2L;
        long asymDownMs = Math.max(0L, httpNetRttMs - expectedUplinkMs);
        long oneWayDownlinkMs = Math.min(500L, (symDownMs + asymDownMs) / 2L);

        lastMeasuredWireRttMs = rawSampleRtt;
        lastMeasuredTcpRttMs = tcpRttMs;
        lastMeasuredDownlinkMs = oneWayDownlinkMs;
        lastMeasuredTabletPreMs = tabletPreMs;
        lastMeasuredTabletPostMs = tabletPostMs;
        lastMeasuredServerProcMs = serverProcMs;
        updateLatencyUi();

        long anchorBase = (metrics.bgNetDoneMs > 0L) ? metrics.bgNetDoneMs : metrics.uiRespEndMs;
        return anchorBase - oneWayDownlinkMs;
    }

    private void updateLatencyUi() {
        if (latencyInfoText != null) {
            long rttDisp = smoothedWireRttMs >= 0L ? smoothedWireRttMs : lastMeasuredWireRttMs;
            String info = "Net RTT (Wi-Fi+Eth): " + rttDisp + "ms (down " + lastMeasuredDownlinkMs + "ms)"
                    + " | Tablet: +" + lastMeasuredTabletPreMs + "/-" + lastMeasuredTabletPostMs + "ms"
                    + " | PC: " + lastMeasuredServerProcMs + "ms (CLI ~" + smoothedPcCliMs + "ms)";
            latencyInfoText.setText(info);
        }
        if (audioOffsetText != null) {
            audioOffsetText.setText("PC Speaker/Audio Delay: " + pcAudioDelayMs + " ms");
        }
    }

    private void probeLatencyBurst(final int remaining) {
        if (api == null || remaining <= 0) return;
        api.getTimed("/api/ping", new ApiClient.TimedCallback() {
            @Override
            public void onSuccess(String response, ApiClient.RequestMetrics metrics) {
                try {
                    JSONObject json = new JSONObject(response);
                    updateLatencyMetricsAndAnchor(json, metrics);
                } catch (Exception ignored) {
                    updateLatencyMetricsAndAnchor(null, metrics);
                }
                if (remaining > 1) {
                    handler.postDelayed(new Runnable() {
                        @Override public void run() { probeLatencyBurst(remaining - 1); }
                    }, 80);
                }
            }
            @Override
            public void onError(String error, ApiClient.RequestMetrics metrics) {}
        });
    }

    private void scheduleNextSecondTick() {
        scheduleNextSecondTick(true);
    }

    private void scheduleNextSecondTick(boolean immediate) {
        handler.removeCallbacks(progressExtrapolator);
        if (immediate) {
            handler.post(progressExtrapolator);
            return;
        }
        int liveMs = getLivePositionMs();
        if (isNpPlaying && lastSyncElapsedMs > 0) {
            long msIntoSecond = liveMs % 1000L;
            long delayMs = (1000L - msIntoSecond) + 15L;
            handler.postDelayed(progressExtrapolator, delayMs);
        } else {
            handler.postDelayed(progressExtrapolator, 500L);
        }
    }
    private ImageView npArtwork;
    private String currentLibraryFolderUri = null;
    private JSONArray cachedLibraryItems = null;
    private String lastSearchResponseJson = null;
    private static class CollectionNavEntry {
        final String uri;
        final String name;
        final String type;
        int offset;
        CollectionNavEntry(String uri, String name, String type, int offset) {
            this.uri = uri;
            this.name = name;
            this.type = type;
            this.offset = offset;
        }
    }
    private final java.util.List<CollectionNavEntry> searchNavStack = new java.util.ArrayList<CollectionNavEntry>();
    // UI Elements - Settings
    private ToggleButton toggleAlbumArt;
    private ToggleButton togglePixelPerfectArt;
    private Button btnTheme;
    private TextView cpuText, ramText, diskText, gpuText, lastUpdatedText;
    private TextView latencyInfoText, audioOffsetText;
    private ProgressBar cpuBar, ramBar, diskBar, gpuBar;
    
    private SeekBar seekBarVolume;
    private boolean isTrackingVolume = false;

    private Handler handler = new Handler();
    private boolean allowSettings = false;
    private int testUnlockCounter = 0;
    private boolean shuffleOn = false;
    private String repeatState = "off";

    private void updateConnectionStatus(final int status) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                currentConnectionStatus = status;
                if (connectionStatusDot == null || connectionStatusText == null) return;
                switch (status) {
                    case STATUS_ONLINE:
                        connectionStatusDot.setBackgroundResource(R.drawable.dot_online);
                        connectionStatusText.setText("Online");
                        connectionStatusText.setTextColor(0xFF00E676);
                        break;
                    case STATUS_CONNECTING:
                        connectionStatusDot.setBackgroundResource(R.drawable.dot_connecting);
                        connectionStatusText.setText("Connecting...");
                        connectionStatusText.setTextColor(0xFFFFA726);
                        break;
                    case STATUS_OFFLINE:
                    default:
                        connectionStatusDot.setBackgroundResource(R.drawable.dot_offline);
                        connectionStatusText.setText("Offline");
                        connectionStatusText.setTextColor(0xFFFF5252);
                        break;
                }
            }
        });
    }

    private void onConnectionSuccess() {
        consecutiveConnectionFailures = 0;
        if (currentConnectionStatus != STATUS_ONLINE) {
            updateConnectionStatus(STATUS_ONLINE);
        }
    }

    private void onConnectionFailure() {
        consecutiveConnectionFailures++;
        if (consecutiveConnectionFailures >= 2) {
            if (currentConnectionStatus != STATUS_OFFLINE) {
                updateConnectionStatus(STATUS_OFFLINE);
            }
        } else {
            if (currentConnectionStatus != STATUS_CONNECTING) {
                updateConnectionStatus(STATUS_CONNECTING);
            }
        }
    }

    private void showNpLoading(final String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (npLoadingOverlay != null) {
                    if (npLoadingText != null && message != null) {
                        npLoadingText.setText(message);
                    }
                    npLoadingOverlay.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    private void hideNpLoading() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (npLoadingOverlay != null) {
                    npLoadingOverlay.setVisibility(View.GONE);
                }
            }
        });
    }

    // =========================================================================
    // UNIVERSAL INLINE BUTTON LOADING SPINNERS & NO-ART PLACEHOLDER (API 10)
    // =========================================================================

    private static class ButtonSpinnerDrawable extends Drawable {
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private final int sizePx;
        private float angle = 0f;

        ButtonSpinnerDrawable(int sizePx, int accentColor) {
            this.sizePx = sizePx;
            float stroke = Math.max(2f, sizePx * 0.16f);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(stroke);
            ringPaint.setColor(0x44FFFFFF);

            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeWidth(stroke);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setColor(accentColor);
        }

        void stepAngle() {
            angle = (angle + 28f) % 360f;
        }

        @Override
        public int getIntrinsicWidth() {
            return sizePx;
        }

        @Override
        public int getIntrinsicHeight() {
            return sizePx;
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float pad = Math.max(2f, sizePx * 0.18f);
            oval.set(b.left + pad, b.top + pad, b.right - pad, b.bottom - pad);
            canvas.drawOval(oval, ringPaint);
            canvas.drawArc(oval, angle, 250f, false, arcPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            ringPaint.setAlpha(alpha / 3);
            arcPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            ringPaint.setColorFilter(cf);
            arcPaint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static class NoArtPlaceholderDrawable extends Drawable {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean compact;

        NoArtPlaceholderDrawable(boolean compact) {
            this.compact = compact;
            bgPaint.setStyle(Paint.Style.FILL);
            bgPaint.setColor(0xFF161F33);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(2f);
            borderPaint.setColor(0xFF2D3A56);
            textPaint.setColor(0xFF8892B0);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            canvas.drawRect(b, bgPaint);
            canvas.drawRect(b.left + 1, b.top + 1, b.right - 1, b.bottom - 1, borderPaint);
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            if (compact || b.width() < 55) {
                textPaint.setTextSize(Math.max(9f, b.height() * 0.34f));
                canvas.drawText("♪", cx, cy + textPaint.getTextSize() * 0.35f, textPaint);
            } else {
                textPaint.setTextSize(Math.max(18f, b.height() * 0.28f));
                canvas.drawText("♪", cx, cy - 4f, textPaint);
                textPaint.setTextSize(Math.max(9f, b.height() * 0.13f));
                canvas.drawText("NO ART", cx, cy + b.height() * 0.26f, textPaint);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    private final java.util.LinkedHashMap<Button, Integer> activeButtonSpinnerCounts = new java.util.LinkedHashMap<Button, Integer>();
    private final java.util.LinkedHashMap<Button, ButtonSpinnerDrawable> activeButtonSpinners = new java.util.LinkedHashMap<Button, ButtonSpinnerDrawable>();
    private final java.util.LinkedHashMap<Integer, Button> loadingIdToButton = new java.util.LinkedHashMap<Integer, Button>();
    private boolean isButtonSpinnerLoopRunning = false;
    private Button lastTouchedButton = null;
    private long lastTouchedButtonElapsedMs = 0L;

    private final Runnable buttonSpinnerLoop = new Runnable() {
        @Override
        public void run() {
            if (activeButtonSpinners.isEmpty()) {
                isButtonSpinnerLoopRunning = false;
                return;
            }
            java.util.Iterator<java.util.Map.Entry<Button, ButtonSpinnerDrawable>> it = activeButtonSpinners.entrySet().iterator();
            while (it.hasNext()) {
                java.util.Map.Entry<Button, ButtonSpinnerDrawable> entry = it.next();
                Button btn = entry.getKey();
                ButtonSpinnerDrawable d = entry.getValue();
                if (btn == null || d == null || btn.getWindowToken() == null) {
                    if (btn != null) {
                        btn.setCompoundDrawables(null, null, null, null);
                        activeButtonSpinnerCounts.remove(btn);
                    }
                    it.remove();
                    continue;
                }
                d.stepAngle();
                d.invalidateSelf();
                btn.invalidate();
            }
            if (!activeButtonSpinners.isEmpty()) {
                handler.postDelayed(this, 45);
            } else {
                isButtonSpinnerLoopRunning = false;
            }
        }
    };

    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.max(1, (int) Math.round(dp * density));
    }

    private Button resolveRecentTappedButton() {
        if (lastTouchedButton != null && (SystemClock.elapsedRealtime() - lastTouchedButtonElapsedMs) < 1200L) {
            return lastTouchedButton;
        }
        return null;
    }

    private void startButtonSpinner(final Button btn) {
        if (btn == null) return;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Integer prev = activeButtonSpinnerCounts.get(btn);
                int nextCount = (prev != null ? prev.intValue() : 0) + 1;
                activeButtonSpinnerCounts.put(btn, Integer.valueOf(nextCount));
                if (!activeButtonSpinners.containsKey(btn)) {
                    int sizePx = dpToPx(14);
                    int color = (btn.getId() == R.id.btn_play_pause || btn.getId() == R.id.btn_shutdown || btn.getId() == R.id.btn_restart)
                        ? 0xFFFFFFFF : 0xFF00d4ff;
                    ButtonSpinnerDrawable d = new ButtonSpinnerDrawable(sizePx, color);
                    d.setBounds(0, 0, sizePx, sizePx);
                    activeButtonSpinners.put(btn, d);
                    btn.setCompoundDrawablePadding(dpToPx(6));
                    btn.setCompoundDrawables(d, null, null, null);
                }
                if (!isButtonSpinnerLoopRunning) {
                    isButtonSpinnerLoopRunning = true;
                    handler.post(buttonSpinnerLoop);
                }
            }
        });
    }

    private void stopButtonSpinner(final Button btn) {
        if (btn == null) return;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Integer prev = activeButtonSpinnerCounts.get(btn);
                int nextCount = (prev != null ? prev.intValue() : 0) - 1;
                if (nextCount <= 0) {
                    activeButtonSpinnerCounts.remove(btn);
                    activeButtonSpinners.remove(btn);
                    btn.setCompoundDrawables(null, null, null, null);
                    btn.invalidate();
                } else {
                    activeButtonSpinnerCounts.put(btn, Integer.valueOf(nextCount));
                }
            }
        });
    }

    private void pulseButtonSpinnerBriefly(final Button btn, int durationMs) {
        if (btn == null) return;
        startButtonSpinner(btn);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                stopButtonSpinner(btn);
            }
        }, Math.max(180, durationMs));
    }

    private static Button findTouchedButton(View root, float rawX, float rawY) {
        if (root == null || root.getVisibility() != View.VISIBLE) return null;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = vg.getChildCount() - 1; i >= 0; i--) {
                Button found = findTouchedButton(vg.getChildAt(i), rawX, rawY);
                if (found != null) return found;
            }
        }
        if (root instanceof Button) {
            int[] loc = new int[2];
            root.getLocationOnScreen(loc);
            if (rawX >= loc[0] && rawX <= loc[0] + root.getWidth() &&
                rawY >= loc[1] && rawY <= loc[1] + root.getHeight()) {
                return (Button) root;
            }
        }
        return null;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev != null) {
            int action = ev.getAction();
            if (action == MotionEvent.ACTION_DOWN) {
                View content = getWindow() != null ? getWindow().getDecorView() : null;
                Button hit = findTouchedButton(content, ev.getRawX(), ev.getRawY());
                if (hit != null && hit.isEnabled()) {
                    lastTouchedButton = hit;
                    lastTouchedButtonElapsedMs = SystemClock.elapsedRealtime();
                } else {
                    lastTouchedButton = null;
                }
            } else if (action == MotionEvent.ACTION_UP) {
                if (lastTouchedButton != null && lastTouchedButton.isEnabled()) {
                    View content = getWindow() != null ? getWindow().getDecorView() : null;
                    Button hit = findTouchedButton(content, ev.getRawX(), ev.getRawY());
                    if (hit == lastTouchedButton) {
                        pulseButtonSpinnerBriefly(hit, 260);
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private void styleDynamicButton(Button b) {
        if (b == null) return;
        String currentTheme = prefs != null ? prefs.getString("theme", "dark") : "dark";
        if ("native".equals(currentTheme)) {
            b.setBackgroundResource(android.R.drawable.btn_default);
            b.setTextColor(android.graphics.Color.BLACK);
        } else if ("light".equals(currentTheme)) {
            b.setBackgroundResource(android.R.drawable.btn_default);
            b.setTextColor(android.graphics.Color.parseColor("#1a1a2e"));
        } else {
            b.setBackgroundResource(R.drawable.btn_dark);
            try {
                b.setTextColor(getResources().getColorStateList(R.color.btn_dark_text));
            } catch (Exception e) {
                b.setTextColor(0xFFffffff);
            }
        }
    }

    private void styleDynamicToggleButton(ToggleButton tb) {
        if (tb == null) return;
        String currentTheme = prefs != null ? prefs.getString("theme", "dark") : "dark";
        if ("native".equals(currentTheme)) {
            tb.setBackgroundResource(android.R.drawable.btn_default);
            tb.setTextColor(android.graphics.Color.BLACK);
        } else if ("light".equals(currentTheme)) {
            tb.setBackgroundResource(android.R.drawable.btn_default);
            tb.setTextColor(android.graphics.Color.parseColor("#1a1a2e"));
        } else {
            tb.setBackgroundResource(R.drawable.btn_toggle_dark);
            try {
                tb.setTextColor(getResources().getColorStateList(R.color.toggle_dark_text));
            } catch (Exception e) {
                tb.setTextColor(0xFFffffff);
            }
        }
    }

    // Loading Stack & Background Poll Coordination
    private static class LoadingEntry {
        final int id;
        String text;
        LoadingEntry(int id, String text) {
            this.id = id;
            this.text = text;
        }
    }

    private final java.util.ArrayList<LoadingEntry> activeLoadings = new java.util.ArrayList<LoadingEntry>();
    private int nextLoadingId = 1;
    private int activeTaskCount = 0;
    private int spotifyPollGeneration = 0;
    private int currentPollLoadingId = -1;
    private Runnable currentPollFallback = null;

    private boolean isBusyWithOtherTasks() {
        if (activeTaskCount > 0) return true;
        for (int i = 0; i < activeLoadings.size(); i++) {
            if (activeLoadings.get(i).id != currentPollLoadingId) {
                return true;
            }
        }
        return false;
    }

    private void pauseSpotifyPolling(final boolean cancelInFlight) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                handler.removeCallbacks(pollSpotify);
                if (cancelInFlight) {
                    spotifyPollGeneration++;
                    isSpotifyPolling = false;
                    if (currentPollFallback != null) {
                        handler.removeCallbacks(currentPollFallback);
                        currentPollFallback = null;
                    }
                    if (currentPollLoadingId != -1) {
                        int oldId = currentPollLoadingId;
                        currentPollLoadingId = -1;
                        stopLoading(oldId);
                    }
                }
            }
        });
    }

    private void resumeSpotifyPollingIfIdle(final int delayMs) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (!isSpotifyPolling) {
                    handler.removeCallbacks(pollSpotify);
                    handler.postDelayed(pollSpotify, delayMs);
                }
            }
        });
    }

    private void beginTask(final boolean cancelInFlightPoll) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                activeTaskCount++;
                pauseSpotifyPolling(cancelInFlightPoll);
            }
        });
    }

    private void endTask(final int resumeDelayMs) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                activeTaskCount = Math.max(0, activeTaskCount - 1);
                resumeSpotifyPollingIfIdle(resumeDelayMs);
            }
        });
    }

    private int startLoading(final String text) {
        return startLoadingInternal(text, false, false);
    }

    private int startLoading(final String text, final boolean cancelInFlightPoll) {
        return startLoadingInternal(text, false, cancelInFlightPoll);
    }

    private int startBackgroundLoading(final String text) {
        return startLoadingInternal(text, true, false);
    }

    private int startLoadingInternal(final String text, final boolean insertAtBottom, final boolean cancelInFlightPoll) {
        final int id = nextLoadingId++;
        final Button triggerBtn = resolveRecentTappedButton();
        if (triggerBtn != null) {
            loadingIdToButton.put(Integer.valueOf(id), triggerBtn);
            startButtonSpinner(triggerBtn);
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (!insertAtBottom) {
                    pauseSpotifyPolling(cancelInFlightPoll);
                    activeLoadings.add(new LoadingEntry(id, text));
                } else {
                    activeLoadings.add(0, new LoadingEntry(id, text));
                }
                if (!activeLoadings.isEmpty()) {
                    LoadingEntry top = activeLoadings.get(activeLoadings.size() - 1);
                    if (loadingText != null) loadingText.setText(top.text);
                    if (loadingOverlay != null) loadingOverlay.setVisibility(View.VISIBLE);
                }
            }
        });
        return id;
    }

    private void updateLoadingText(final int id, final String newText) {
        if (id <= 0) return;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                for (int i = activeLoadings.size() - 1; i >= 0; i--) {
                    if (activeLoadings.get(i).id == id) {
                        activeLoadings.get(i).text = newText;
                        break;
                    }
                }
                if (!activeLoadings.isEmpty()) {
                    LoadingEntry top = activeLoadings.get(activeLoadings.size() - 1);
                    if (loadingText != null) loadingText.setText(top.text);
                    if (loadingOverlay != null) loadingOverlay.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    private void stopLoading(final int id) {
        if (id <= 0) return;
        final Button mappedBtn = loadingIdToButton.remove(Integer.valueOf(id));
        if (mappedBtn != null) {
            stopButtonSpinner(mappedBtn);
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                for (int i = activeLoadings.size() - 1; i >= 0; i--) {
                    if (activeLoadings.get(i).id == id) {
                        activeLoadings.remove(i);
                        break;
                    }
                }
                if (activeLoadings.isEmpty()) {
                    if (loadingOverlay != null) loadingOverlay.setVisibility(View.GONE);
                    resumeSpotifyPollingIfIdle(1200);
                } else {
                    LoadingEntry top = activeLoadings.get(activeLoadings.size() - 1);
                    if (loadingText != null) loadingText.setText(top.text);
                    if (loadingOverlay != null) loadingOverlay.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    private void fetchSongInfoNow(final Button triggerBtn) {
        if (api == null) {
            if (triggerBtn != null) stopButtonSpinner(triggerBtn);
            return;
        }
        api.getTimed("/api/spotify/now_playing?force=true", new ApiClient.TimedCallback() {
            @Override
            public void onSuccess(String response, ApiClient.RequestMetrics metrics) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                onConnectionSuccess();
                try {
                    JSONObject json = new JSONObject(response);
                    updateNowPlayingFromJson(json, metrics);
                } catch (Exception e) {}
            }
            @Override
            public void onError(String error, ApiClient.RequestMetrics metrics) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                onConnectionFailure();
            }
        });
    }

    private void fetchSongInfoNow() {
        fetchSongInfoNow(null);
    }

    // Polling Runnables (auto-updates ONLY when viewing Now Playing or active Lyrics)
    private boolean isSpotifyPolling = false;
    private Runnable pollSpotify = new Runnable() {
        @Override
        public void run() {
            if (isBusyWithOtherTasks()) {
                handler.postDelayed(this, 800);
                return;
            }
            if (isSpotifyPolling) {
                if (lastPollDispatchElapsedMs > 0L && (SystemClock.elapsedRealtime() - lastPollDispatchElapsedMs) > 12000L) {
                    isSpotifyPolling = false;
                    spotifyPollGeneration++;
                    if (currentPollFallback != null) {
                        handler.removeCallbacks(currentPollFallback);
                        currentPollFallback = null;
                    }
                } else {
                    handler.postDelayed(this, 1000);
                    return;
                }
            }
            final boolean onNowPlaying = (musicNowPlayingContainer != null && musicNowPlayingContainer.getVisibility() == View.VISIBLE) ||
                                         (musicNowPlaying != null && musicNowPlaying.getVisibility() == View.VISIBLE);
            final boolean onLyrics = (musicLyrics != null && musicLyrics.getVisibility() == View.VISIBLE);

            if (screenMain != null && screenMain.getVisibility() == View.VISIBLE &&
                tabMusic != null && tabMusic.getVisibility() == View.VISIBLE &&
                (onNowPlaying || onLyrics) && api != null) {
                isSpotifyPolling = true;
                lastPollDispatchElapsedMs = SystemClock.elapsedRealtime();
                final int myPollGen = ++spotifyPollGeneration;

                if (!hasInitialNpLoaded && onNowPlaying) {
                    showNpLoading("Loading Now Playing...");
                }

                api.getTimed("/api/spotify/now_playing", new ApiClient.TimedCallback() {
                    @Override
                    public void onSuccess(String response, ApiClient.RequestMetrics metrics) {
                        if (myPollGen != spotifyPollGeneration) return;
                        isSpotifyPolling = false;
                        hasInitialNpLoaded = true;
                        onConnectionSuccess();
                        try {
                            JSONObject json = new JSONObject(response);
                            updateNowPlayingFromJson(json, metrics);
                        } catch (Exception e) {}
                        handler.removeCallbacks(pollSpotify);
                        handler.postDelayed(pollSpotify, 2000);
                    }
                    @Override
                    public void onError(String error, ApiClient.RequestMetrics metrics) {
                        if (myPollGen != spotifyPollGeneration) return;
                        isSpotifyPolling = false;
                        hideNpLoading();
                        onConnectionFailure();
                        handler.removeCallbacks(pollSpotify);
                        handler.postDelayed(pollSpotify, 2000);
                    }
                });

                if (onNowPlaying) {
                    api.get("/api/volume/current", new ApiClient.Callback() {
                        @Override
                        public void onSuccess(String response) {
                            if (myPollGen != spotifyPollGeneration) return;
                            try {
                                JSONObject json = new JSONObject(response);
                                int v = json.getInt("volume");
                                if (v >= 0) {
                                    volLabel.setText(v + "%");
                                    if (seekBarVolume != null && !isTrackingVolume) {
                                        seekBarVolume.setProgress(v);
                                    }
                                }
                            } catch (Exception e) {}
                        }
                        @Override
                        public void onError(String error) {}
                    });
                }
            } else {
                handler.postDelayed(this, 2000);
            }
        }
    };

    private long lastSpotifyReinstallPrompt = 0;
    
    private void showSpotifyReinstallDialog() {
        if (System.currentTimeMillis() - lastSpotifyReinstallPrompt < 60000) {
            return; // Don't spam the dialog
        }
        lastSpotifyReinstallPrompt = System.currentTimeMillis();
        
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Spotify Error")
                    .setMessage("Spotify connection failed. Do you want to reinstall Spotify automatically? This will uninstall and download the latest version.")
                    .setPositiveButton("Reinstall", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dialog, int which) {
                            sendCommand("/api/system/spotify_reinstall");
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            }
        });
    }

    private void updateNowPlayingFromJson(JSONObject json) {
        updateNowPlayingFromJson(json, (ApiClient.RequestMetrics) null);
    }

    private void updateNowPlayingFromJson(JSONObject json, long reqStartElapsedMs, long respEndElapsedMs) {
        ApiClient.RequestMetrics m = new ApiClient.RequestMetrics();
        m.uiReqStartMs = reqStartElapsedMs;
        m.bgStartMs = reqStartElapsedMs;
        m.sockStartMs = reqStartElapsedMs;
        m.sockConnectedMs = reqStartElapsedMs;
        m.bgNetDoneMs = respEndElapsedMs;
        m.uiRespEndMs = respEndElapsedMs;
        updateNowPlayingFromJson(json, m);
    }

    private void updateNowPlayingFromJson(JSONObject json, ApiClient.RequestMetrics metrics) {
        hideNpLoading();
        if (json == null) return;
        try {
            String title = json.optString("title", "Not Playing");
            String artist = json.optString("artist", "");
            String album = json.optString("album", "");
            String uriPeek = json.optString("uri", "");
            boolean newIsPlaying = json.optBoolean("playing", false);
            boolean isAd = json.optBoolean("is_ad", false) ||
                           uriPeek.startsWith("spotify:ad:") ||
                           "Advertisement".equalsIgnoreCase(title) ||
                           "Advertisement".equalsIgnoreCase(artist);
            hasInitialNpLoaded = true;
            
            // Check for Spotify CLI crash / connection failure
            if (title.toLowerCase().contains("failed to connect") || title.toLowerCase().contains("client connection failed")) {
                if (npTitle != null) npTitle.setText("Spotify Connection Failed");
                if (npArtist != null) npArtist.setText("Tap here or use reinstall dialog");
                if (npAdLabel != null) npAdLabel.setVisibility(View.GONE);
                showSpotifyReinstallDialog();
                return;
            }

            boolean wasPlaying = isNpPlaying;
            isNpPlaying = newIsPlaying;

            if (isAd) {
                // Show ad description in title, Windows/CLI artist in artist, and move "Advertisement" to album
                // (or below album into npAdLabel if the advertisement itself has an album name)
                String adTitle = title != null && !title.trim().isEmpty() ? title.trim() : "Advertisement";
                String adArtist = artist != null ? artist.trim() : "";
                if ("Advertisement".equalsIgnoreCase(adArtist)) adArtist = "";
                String adAlbum = album != null ? album.trim() : "";
                if ("Advertisement".equalsIgnoreCase(adAlbum)) adAlbum = "";

                if (npTitle != null) npTitle.setText(adTitle);
                if (npArtist != null) {
                    npArtist.setText(adArtist);
                    npArtist.setVisibility(adArtist.isEmpty() ? View.GONE : View.VISIBLE);
                }
                if (adAlbum.isEmpty()) {
                    if (npAlbum != null) {
                        npAlbum.setText("Advertisement");
                        npAlbum.setTextColor(0xFFFFA726);
                        npAlbum.setVisibility(View.VISIBLE);
                    }
                    if (npAdLabel != null) npAdLabel.setVisibility(View.GONE);
                } else {
                    if (npAlbum != null) {
                        npAlbum.setText(adAlbum);
                        npAlbum.setTextColor(0xFF8892b0);
                        npAlbum.setVisibility(View.VISIBLE);
                    }
                    if (npAdLabel != null) {
                        npAdLabel.setText("Advertisement");
                        npAdLabel.setVisibility(View.VISIBLE);
                    }
                }
                if (npArtwork != null) {
                    npArtwork.clearColorFilter();
                }
            } else {
                if (npTitle != null) npTitle.setText(title);
                if (npArtist != null) {
                    npArtist.setText(artist);
                    npArtist.setVisibility(View.VISIBLE);
                }
                if (npAlbum != null) {
                    npAlbum.setText(album);
                    npAlbum.setTextColor(0xFF8892b0);
                    npAlbum.setVisibility(View.VISIBLE);
                }
                if (npAdLabel != null) npAdLabel.setVisibility(View.GONE);
                if (npArtwork != null) {
                    npArtwork.clearColorFilter();
                }
            }

            String uri = json.optString("uri", "");
            String ctxUri = json.optString("context_uri", "");
            String ctxDesc = json.optString("context", "");

            boolean trackChanged = false;
            if (isAd != lastIsAd) {
                trackChanged = true;
            } else if (!uri.isEmpty() && !currentNpUri.isEmpty()) {
                if (!uri.equals(currentNpUri)) {
                    trackChanged = true;
                }
            } else if (!isSameLyricsSong(title, artist, uri, lastNpTitle, lastNpArtist, currentNpUri)) {
                trackChanged = true;
            }
            boolean uriPopulatedLate = !trackChanged && !uri.isEmpty() && currentNpUri.isEmpty();

            int incomingPosS = json.optInt("position_s", 0);
            int incomingLenS = json.optInt("length_s", 0);
            int incomingPosMs;
            if (json.has("position_ms")) {
                incomingPosMs = json.optInt("position_ms", incomingPosS * 1000);
            } else if (json.has("ms_into_second")) {
                incomingPosMs = incomingPosS * 1000 + Math.max(0, Math.min(999, json.optInt("ms_into_second", 0)));
            } else if (json.has("ms_to_next_second")) {
                incomingPosMs = incomingPosS * 1000 + Math.max(0, Math.min(999, 1000 - json.optInt("ms_to_next_second", 1000)));
            } else {
                incomingPosMs = incomingPosS * 1000;
            }
            int incomingLenMs = json.optInt("length_ms", incomingLenS * 1000);
            if (incomingLenMs <= 0 && incomingLenS > 0) incomingLenMs = incomingLenS * 1000;
            if (incomingLenS <= 0 && incomingLenMs > 0) incomingLenS = incomingLenMs / 1000;

            int prevLengthMs = currentLengthMs;
            currentLengthS = incomingLenS;
            currentLengthMs = incomingLenMs;
            if (npTimeTotal != null) npTimeTotal.setText(formatTime(currentLengthS));
            int maxProgressMs = currentLengthMs > 0 ? currentLengthMs : currentLengthS * 1000;
            if (npProgress != null && npProgress.getMax() != maxProgressMs) {
                npProgress.setMax(maxProgressMs);
            }

            long reqStartElapsedMs = (metrics != null && metrics.uiReqStartMs > 0L) ? metrics.uiReqStartMs : SystemClock.elapsedRealtime();
            long respEndElapsedMs = (metrics != null && metrics.uiRespEndMs > 0L) ? metrics.uiRespEndMs : SystemClock.elapsedRealtime();
            long timeSinceSeek = respEndElapsedMs - lastSeekRequestElapsedMs;
            boolean startedBeforeSeek = (lastSeekRequestElapsedMs > 0) && (reqStartElapsedMs < lastSeekRequestElapsedMs);
            boolean withinSeekGuard = (lastSeekRequestElapsedMs > 0) && (timeSinceSeek < SEEK_IGNORE_POLL_MS);

            if (trackChanged || (!startedBeforeSeek && !withinSeekGuard)) {
                long syncElapsedMs = updateLatencyMetricsAndAnchor(json, metrics);

                int targetSyncMs = incomingPosMs;
                if (maxProgressMs > 0) {
                    targetSyncMs = Math.max(0, Math.min(targetSyncMs, maxProgressMs));
                } else {
                    targetSyncMs = Math.max(0, targetSyncMs);
                }

                boolean forceImmediateTick = trackChanged || (wasPlaying != isNpPlaying);
                if (trackChanged) {
                    lastDisplayedSecondS = -1;
                }

                boolean continuousSameTrack = !trackChanged && wasPlaying && isNpPlaying
                        && lastSyncElapsedMs > 0 && prevLengthMs == currentLengthMs;

                if (continuousSameTrack) {
                    long elapsedAtSync = Math.max(0L, syncElapsedMs - lastSyncElapsedMs);
                    long expectedLong = (long) currentPositionMs + elapsedAtSync;
                    if (maxProgressMs > 0 && expectedLong > maxProgressMs) expectedLong = maxProgressMs;
                    int expectedAtSyncMs = (int) expectedLong;
                    int driftMs = targetSyncMs - expectedAtSyncMs;

                    if (Math.abs(driftMs) <= 150) {
                        // Ignore minor SMTC/Wi-Fi jitter so second transitions remain rock-steady
                    } else if (Math.abs(driftMs) < 1500) {
                        // Smoothly steer phase with bounded per-poll slew so seconds never double-tick or pause
                        int stepMs = (int) Math.round(driftMs * 0.25);
                        if (stepMs > 120) stepMs = 120;
                        if (stepMs < -120) stepMs = -120;
                        int blendedMs = expectedAtSyncMs + stepMs;
                        if (lastDisplayedSecondS >= 0) {
                            long sinceSync = Math.max(0L, SystemClock.elapsedRealtime() - syncElapsedMs);
                            long minAllowedRaw = (long) lastDisplayedSecondS * 1000L + (long) pcAudioDelayMs - sinceSync;
                            if (blendedMs < minAllowedRaw) {
                                blendedMs = (int) Math.max(0L, minAllowedRaw);
                            }
                        }
                        if (maxProgressMs > 0) blendedMs = Math.min(blendedMs, maxProgressMs);
                        currentPositionMs = Math.max(0, blendedMs);
                        lastSyncElapsedMs = syncElapsedMs;
                    } else {
                        currentPositionMs = targetSyncMs;
                        lastSyncElapsedMs = syncElapsedMs;
                        lastDisplayedSecondS = -1;
                        forceImmediateTick = true;
                    }
                } else {
                    currentPositionMs = targetSyncMs;
                    lastSyncElapsedMs = syncElapsedMs;
                    forceImmediateTick = true;
                }

                int liveMs = getLivePositionMs();
                int liveSecondS = liveMs / 1000;
                if (currentLengthS > 0 && liveSecondS > currentLengthS) liveSecondS = currentLengthS;
                if (forceImmediateTick || lastDisplayedSecondS < 0 || liveSecondS > lastDisplayedSecondS) {
                    currentPositionS = liveSecondS;
                    lastDisplayedSecondS = liveSecondS;
                    if (npTimeCurrent != null && !isTrackingNpProgress) {
                        npTimeCurrent.setText(formatTime(currentPositionS));
                    }
                }
                if (npProgress != null && !isTrackingNpProgress) {
                    npProgress.setProgress(liveMs);
                }
                scheduleNextSecondTick(forceImmediateTick);
                if (musicLyrics != null && musicLyrics.getVisibility() == View.VISIBLE && !isTrackingNpProgress) {
                    updateLyricsSync(liveMs);
                }
            }

            if (npContext != null) {
                if (ctxDesc != null && !ctxDesc.isEmpty()) {
                    npContext.setText("Playing from: " + ctxDesc);
                    npContext.setVisibility(View.VISIBLE);
                } else {
                    npContext.setVisibility(View.GONE);
                }
            }

            if (!ctxUri.equals(currentContextUri)) {
                currentContextUri = ctxUri;
                if (musicLibrary != null && musicLibrary.getVisibility() == View.VISIBLE) {
                    renderLibraryFolder();
                }
            }

            currentNpUri = (!uri.isEmpty() || trackChanged) ? uri : currentNpUri;
            lastNpTitle = title;
            lastNpArtist = artist;
            lastIsAd = isAd;

            String artKey = buildNowPlayingArtKey(currentNpUri, title, artist, isAd);
            if (trackChanged || uriPopulatedLate || !artKey.equals(lastArtUri)) {
                if (prefs.getBoolean("show_album_art", true) && !"Not Playing".equals(title) && !"Refreshing...".equals(title)) {
                    loadAlbumArt(currentNpUri, artKey);
                }
                if (!currentNpUri.isEmpty() && !isAd && (trackChanged || uriPopulatedLate)) {
                    checkIfLiked(currentNpUri);
                }
            }

            if (musicLyrics != null && musicLyrics.getVisibility() == View.VISIBLE) {
                if (isAd) {
                    if (!"__AD__".equals(currentLyricsTrack)) {
                        cancelLyricsSearch();
                        currentLyricsTrack = "__AD__";
                        currentLyricsArtist = "";
                        currentLyricsUri = "";
                        currentLyricsFailed = false;
                        currentLyrics.clear();
                        currentLyricLineIndex = -1;
                        if (lyricsContent != null) {
                            clearContainerViews(lyricsContent);
                            TextView tv = new TextView(MainActivity.this);
                            tv.setText("Advertisement playing");
                            tv.setTextColor(0xFF8892b0);
                            tv.setTextSize(18);
                            tv.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                            tv.setPadding(0, 40, 0, 0);
                            lyricsContent.addView(tv);
                        }
                    }
                } else if (title.isEmpty() || title.equals("Not Playing") || title.equals("Spotify") || title.equals("Refreshing...")) {
                    if (!"__NONE__".equals(currentLyricsTrack)) {
                        cancelLyricsSearch();
                        currentLyricsTrack = "__NONE__";
                        currentLyricsArtist = "";
                        currentLyricsUri = "";
                        currentLyricsFailed = false;
                        currentLyrics.clear();
                        currentLyricLineIndex = -1;
                        if (lyricsContent != null) {
                            clearContainerViews(lyricsContent);
                            TextView tv = new TextView(MainActivity.this);
                            tv.setText("No song currently playing");
                            tv.setTextColor(0xFF8892b0);
                            tv.setTextSize(18);
                            tv.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                            tv.setPadding(0, 40, 0, 0);
                            lyricsContent.addView(tv);
                        }
                    }
                } else {
                    fetchLyrics(title, artist, currentNpUri, false);
                }
            }

            // Sync shuffle and repeat states
            if (json.has("shuffle")) {
                shuffleOn = json.optBoolean("shuffle", false);
                Button btnShuf = (Button) findViewById(R.id.btn_shuffle);
                if (btnShuf != null) {
                    btnShuf.setText("Shuffle: " + (shuffleOn ? "ON" : "OFF"));
                    btnShuf.setTextColor(shuffleOn ? 0xFF00d4ff : 0xFFffffff);
                }
            }
            if (json.has("repeat")) {
                int rep = json.optInt("repeat", 0);
                if (rep == 1) repeatState = "track";
                else if (rep == 2) repeatState = "context";
                else repeatState = "off";

                Button btnRep = (Button) findViewById(R.id.btn_repeat);
                if (btnRep != null) {
                    String label = "OFF";
                    if (repeatState.equals("context")) label = "ALL";
                    if (repeatState.equals("track")) label = "ONE";
                    btnRep.setText("Repeat: " + label);
                    btnRep.setTextColor(repeatState.equals("off") ? 0xFFffffff : 0xFF00d4ff);
                }
            }
        } catch (Exception e) {
            android.util.Log.e("DEBUG", "updateNowPlayingFromJson failed", e);
        }
    }

    private void seekTo(int positionMs, boolean isAbsolute) {
        int maxMs = currentLengthMs > 0 ? currentLengthMs : (currentLengthS > 0 ? currentLengthS * 1000 : 0);
        int baseLiveMs = isAbsolute ? 0 : getLivePositionMs();
        int targetMs = isAbsolute ? Math.max(0, positionMs) : Math.max(0, baseLiveMs + positionMs);
        if (maxMs > 0) {
            targetMs = Math.min(targetMs, maxMs);
        }

        final int mySeekGen = ++seekGeneration;
        final int optimisticTargetMs = targetMs;
        long nowElapsedMs = SystemClock.elapsedRealtime();
        long uplinkEstMs = getEstimateSeekUplinkMs();
        long pcExecEstMs = Math.min(250L, Math.max(20L, smoothedPcCliMs / 2L));
        long optimisticInFlightDelayMs = isNpPlaying ? (uplinkEstMs + pcExecEstMs) : 0L;

        currentPositionMs = targetMs;
        currentPositionS = targetMs / 1000;
        lastSyncElapsedMs = nowElapsedMs + optimisticInFlightDelayMs;
        lastSeekRequestElapsedMs = nowElapsedMs;

        if (npTimeCurrent != null) {
            npTimeCurrent.setText(formatTime(currentPositionS));
        }
        if (npProgress != null && !isTrackingNpProgress) {
            if (maxMs > 0 && npProgress.getMax() != maxMs) {
                npProgress.setMax(maxMs);
            }
            npProgress.setProgress(targetMs);
        }
        scheduleNextSecondTick();
        updateLyricsSync(targetMs);

        String url = isAbsolute ?
            ("/api/spotify/seek?ms=" + targetMs + "&type=absolute&uplink_ms=" + uplinkEstMs) :
            ("/api/spotify/seek?ms=" + positionMs + "&type=relative&uplink_ms=" + uplinkEstMs);

        if (api != null) {
            beginTask(true);
            api.getTimed(url, new ApiClient.TimedCallback() {
                @Override
                public void onSuccess(String response, ApiClient.RequestMetrics metrics) {
                    if (mySeekGen == seekGeneration) {
                        try {
                            JSONObject json = new JSONObject(response);
                            if (json.has("position_ms")) {
                                int confirmedMs = Math.max(0, json.optInt("position_ms", optimisticTargetMs));
                                int respLenMs = json.optInt("length_ms", currentLengthMs);
                                int respLenS = json.optInt("length_s", currentLengthS);
                                if (respLenMs > 0) {
                                    currentLengthMs = respLenMs;
                                    currentLengthS = respLenS > 0 ? respLenS : (respLenMs / 1000);
                                    if (npTimeTotal != null) npTimeTotal.setText(formatTime(currentLengthS));
                                }
                                if (json.has("playing")) {
                                    isNpPlaying = json.optBoolean("playing", isNpPlaying);
                                }
                                long syncAt = updateLatencyMetricsAndAnchor(json, metrics);

                                int clampMax = currentLengthMs > 0 ? currentLengthMs : (currentLengthS > 0 ? currentLengthS * 1000 : 0);
                                if (clampMax > 0) confirmedMs = Math.min(confirmedMs, clampMax);

                                currentPositionMs = confirmedMs;
                                lastSyncElapsedMs = syncAt;
                                if (!json.optBoolean("seek_confirmed", false)) {
                                    lastSeekRequestElapsedMs = metrics.uiRespEndMs;
                                }

                                int liveMs = getLivePositionMs();
                                currentPositionS = liveMs / 1000;
                                if (npTimeCurrent != null && !isTrackingNpProgress) {
                                    npTimeCurrent.setText(formatTime(currentPositionS));
                                }
                                if (npProgress != null && !isTrackingNpProgress) {
                                    if (clampMax > 0 && npProgress.getMax() != clampMax) {
                                        npProgress.setMax(clampMax);
                                    }
                                    npProgress.setProgress(liveMs);
                                }
                                scheduleNextSecondTick();
                                updateLyricsSync(liveMs);
                            }
                        } catch (Exception ignored) {}
                    }
                    endTask(2000);
                }
                @Override public void onError(String error, ApiClient.RequestMetrics metrics) { endTask(2000); }
            });
        }
    }

    private void refreshLyricsOnOpen() {
        if (api == null) {
            if (lyricsContent != null) {
                clearContainerViews(lyricsContent);
                TextView tv = new TextView(MainActivity.this);
                tv.setText("Not connected to PC");
                tv.setTextColor(0xFF8892b0);
                tv.setTextSize(18);
                tv.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                tv.setPadding(0, 40, 0, 0);
                lyricsContent.addView(tv);
            }
            return;
        }

        // If previous search found no lyrics (and no search is active), allow manual tab open to retry
        boolean searchAlreadyActive = !currentlyFetchingLyricsTrack.isEmpty();
        if (currentLyrics.isEmpty() && currentLyricsFailed && !searchAlreadyActive && !"__AD__".equals(currentLyricsTrack)) {
            currentLyricsTrack = "";
            currentLyricsArtist = "";
            currentLyricsUri = "";
            currentLyricsFailed = false;
        }

        if (!searchAlreadyActive && (currentLyrics.isEmpty() || (npTitle != null && !normalizeSongPart(npTitle.getText().toString()).equals(normalizeSongPart(currentLyricsTrack))))) {
            if (lyricsContent != null) {
                clearContainerViews(lyricsContent);
                TextView loadingTv = new TextView(MainActivity.this);
                loadingTv.setText("Checking current song...");
                loadingTv.setTextColor(0xFF8892b0);
                loadingTv.setTextSize(18);
                loadingTv.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                loadingTv.setPadding(0, 40, 0, 0);
                lyricsContent.addView(loadingTv);
            }
        }

        // First connect to PC and update current song info, then fetchLyrics will step through 1/8..8/8
        final int checkLoadId = startLoading("Loading song info...");
        api.getTimed("/api/spotify/now_playing?force=true", new ApiClient.TimedCallback() {
            @Override
            public void onSuccess(final String response, final ApiClient.RequestMetrics metrics) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            updateNowPlayingFromJson(json, metrics);

                            String title = json.optString("title", "");
                            String artist = json.optString("artist", "");
                            String uri = json.optString("uri", "");
                            boolean isAd = json.optBoolean("is_ad", false) ||
                                           "Advertisement".equalsIgnoreCase(title) ||
                                           "Advertisement".equalsIgnoreCase(artist);

                            if (!isAd && !title.isEmpty() && !title.equals("Not Playing") && !title.equals("Spotify") && !title.equals("Refreshing...")) {
                                if (!currentLyrics.isEmpty() && isSameLyricsSong(title, artist, uri, currentLyricsTrack, currentLyricsArtist, currentLyricsUri)) {
                                    updateLyricsSync(getLivePositionMs());
                                } else {
                                    fetchLyrics(title, artist, uri.isEmpty() ? currentNpUri : uri, false);
                                }
                            }
                        } catch (Exception e) {
                            String fbTitle = npTitle != null ? npTitle.getText().toString() : "";
                            String fbArtist = npArtist != null ? npArtist.getText().toString() : "";
                            if (currentLyrics.isEmpty() || !isSameLyricsSong(fbTitle, fbArtist, currentNpUri, currentLyricsTrack, currentLyricsArtist, currentLyricsUri)) {
                                fetchLyrics(fbTitle, fbArtist, currentNpUri, false);
                            }
                        } finally {
                            stopLoading(checkLoadId);
                        }
                    }
                });
            }

            @Override
            public void onError(final String error, final ApiClient.RequestMetrics metrics) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            String fbTitle = npTitle != null ? npTitle.getText().toString() : "";
                            String fbArtist = npArtist != null ? npArtist.getText().toString() : "";
                            if (!currentLyrics.isEmpty() && isSameLyricsSong(fbTitle, fbArtist, currentNpUri, currentLyricsTrack, currentLyricsArtist, currentLyricsUri)) {
                                updateLyricsSync(getLivePositionMs());
                            } else if (!fbTitle.isEmpty() && !fbTitle.equals("Not Playing") && !fbTitle.equals("Refreshing...") && !fbTitle.equals("Spotify")) {
                                fetchLyrics(fbTitle, fbArtist, currentNpUri, false);
                            } else if (lyricsContent != null) {
                                clearContainerViews(lyricsContent);
                                TextView tv = new TextView(MainActivity.this);
                                tv.setText("Unable to sync now playing with PC");
                                tv.setTextColor(0xFF8892b0);
                                tv.setTextSize(18);
                                tv.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                                tv.setPadding(0, 40, 0, 0);
                                lyricsContent.addView(tv);
                            }
                        } finally {
                            stopLoading(checkLoadId);
                        }
                    }
                });
            }
        });
    }

    private Runnable progressExtrapolator = new Runnable() {
        @Override
        public void run() {
            int maxMs = currentLengthMs > 0 ? currentLengthMs : (currentLengthS > 0 ? currentLengthS * 1000 : 0);
            int liveMs = getLivePositionMs();
            if (maxMs > 0 && !isTrackingNpProgress) {
                int estS = liveMs / 1000;
                if (currentLengthS > 0 && estS > currentLengthS) estS = currentLengthS;
                if (estS != lastDisplayedSecondS) {
                    currentPositionS = estS;
                    lastDisplayedSecondS = estS;
                    if (npTimeCurrent != null) npTimeCurrent.setText(formatTime(currentPositionS));
                }
                if (npProgress != null) {
                    if (npProgress.getMax() != maxMs) npProgress.setMax(maxMs);
                    npProgress.setProgress(liveMs);
                }
            }
            if (isNpPlaying && lastSyncElapsedMs > 0) {
                long msIntoSecond = liveMs % 1000L;
                long delayMs = (1000L - msIntoSecond) + 15L;
                handler.postDelayed(this, delayMs);
            } else {
                handler.postDelayed(this, 500L);
            }
        }
    };

    private Runnable lyricsSyncRunnable = new Runnable() {
        @Override
        public void run() {
            if (isNpPlaying && musicLyrics != null && musicLyrics.getVisibility() == View.VISIBLE && !isTrackingNpProgress) {
                updateLyricsSync(getLivePositionMs());
            }
            handler.postDelayed(this, 50);
        }
    };


    private boolean isSysStatsPolling = false;
    private void refreshSystemStats(final Button triggerBtn) {
        if (isSysStatsPolling || api == null) {
            if (triggerBtn != null) stopButtonSpinner(triggerBtn);
            return;
        }
        isSysStatsPolling = true;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        api.get("/api/system/stats", new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                isSysStatsPolling = false;
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                onConnectionSuccess();
                try {
                    JSONObject json = new JSONObject(response);
                    int cpu = json.optInt("cpu", 0);
                    int ram = json.optInt("ram", 0);
                    int disk = json.optInt("disk", 0);
                    int gpu = json.optInt("gpu", 0);
                    String lastUpdated = json.optString("last_updated", "--");

                    if (cpuText != null) cpuText.setText("CPU: " + cpu + "%");
                    if (cpuBar != null) cpuBar.setProgress(cpu);
                    if (ramText != null) ramText.setText("RAM: " + ram + "%");
                    if (ramBar != null) ramBar.setProgress(ram);
                    if (diskText != null) diskText.setText("Disk RW: " + disk + "%");
                    if (diskBar != null) diskBar.setProgress(disk);
                    if (gpuText != null) gpuText.setText("GPU: " + gpu + "%");
                    if (gpuBar != null) gpuBar.setProgress(gpu);
                    if (lastUpdatedText != null) lastUpdatedText.setText("Last Updated: " + lastUpdated);
                } catch (Exception e) {}
            }
            @Override
            public void onError(String error) {
                isSysStatsPolling = false;
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                onConnectionFailure();
            }
        });
    }

    private Runnable pollSystemStats = new Runnable() {
        @Override
        public void run() {
            // Only load once on demand (no continuous background auto-polling outside Now Playing)
            if (screenMain != null && screenMain.getVisibility() == View.VISIBLE &&
                tabSettings != null && tabSettings.getVisibility() == View.VISIBLE) {
                refreshSystemStats(null);
            }
        }
    };

    // Bitmap Cache & OOM Optimization for Dalvik on legacy ARMv7 hardware (Kindle Fire)
    private static class BitmapCache {
        private static final int MAX_SIZE_BYTES = 4 * 1024 * 1024; // 4MB cache cap
        private final java.util.LinkedHashMap<String, Bitmap> cache;
        private int currentSizeBytes = 0;

        public BitmapCache() {
            this.cache = new java.util.LinkedHashMap<String, Bitmap>(16, 0.75f, true);
        }

        public synchronized Bitmap get(String key) {
            if (key == null) return null;
            return cache.get(key);
        }

        public synchronized void put(String key, Bitmap bitmap) {
            if (key == null || bitmap == null || bitmap.isRecycled()) return;
            int size = getBitmapSize(bitmap);
            if (size > MAX_SIZE_BYTES) return;

            Bitmap existing = cache.put(key, bitmap);
            if (existing != null) {
                currentSizeBytes -= getBitmapSize(existing);
            }
            currentSizeBytes += size;

            while (currentSizeBytes > MAX_SIZE_BYTES && !cache.isEmpty()) {
                java.util.Map.Entry<String, Bitmap> entry = cache.entrySet().iterator().next();
                Bitmap removed = entry.getValue();
                cache.remove(entry.getKey());
                if (removed != null) {
                    currentSizeBytes -= getBitmapSize(removed);
                }
            }
        }

        public synchronized void clear() {
            cache.clear();
            currentSizeBytes = 0;
        }

        private int getBitmapSize(Bitmap bitmap) {
            if (bitmap == null || bitmap.isRecycled()) return 0;
            return bitmap.getRowBytes() * bitmap.getHeight();
        }
    }

    private BitmapCache bitmapCache = new BitmapCache();

    private static Bitmap decodeSampledBitmapFromBytes(byte[] data, int reqWidth, int reqHeight) {
        return decodeSampledBitmapFromBytes(data, reqWidth, reqHeight, false);
    }

    private static Bitmap decodeSampledBitmapFromBytes(byte[] data, int reqWidth, int reqHeight, boolean pixelPerfect) {
        if (data == null || data.length == 0) return null;
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            options.inScaled = false;
            if (!pixelPerfect && reqWidth > 0 && reqHeight > 0) {
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, options);
                options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight);
                options.inJustDecodeBounds = false;
            } else {
                options.inSampleSize = 1;
            }
            return BitmapFactory.decodeByteArray(data, 0, data.length, options);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int calculateInSampleSize(BitmapFactory.Options options, int reqWidth, int reqHeight) {
        int height = options.outHeight;
        int width = options.outWidth;
        int inSampleSize = 1;
        if (height > reqHeight || width > reqWidth) {
            int halfHeight = height / 2;
            int halfWidth = width / 2;
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2;
            }
        }
        return Math.max(1, inSampleSize);
    }

    private static javax.net.ssl.SSLSocketFactory trustAllSocketFactory = null;
    private static javax.net.ssl.HostnameVerifier trustAllHostnameVerifier = null;

    private static synchronized void ensureTrustAllSsl() {
        if (trustAllSocketFactory != null && trustAllHostnameVerifier != null) {
            return;
        }
        try {
            javax.net.ssl.TrustManager[] trustAllCerts = new javax.net.ssl.TrustManager[]{
                new javax.net.ssl.X509TrustManager() {
                    @Override
                    public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                        return new java.security.cert.X509Certificate[0];
                    }
                    @Override
                    public void checkClientTrusted(java.security.cert.X509Certificate[] certs, String authType) {}
                    @Override
                    public void checkServerTrusted(java.security.cert.X509Certificate[] certs, String authType) {}
                }
            };
            javax.net.ssl.SSLContext sc = javax.net.ssl.SSLContext.getInstance("TLS");
            sc.init(null, trustAllCerts, new java.security.SecureRandom());
            trustAllSocketFactory = sc.getSocketFactory();
            trustAllHostnameVerifier = new javax.net.ssl.HostnameVerifier() {
                @Override
                public boolean verify(String hostname, javax.net.ssl.SSLSession session) {
                    return true;
                }
            };
            javax.net.ssl.HttpsURLConnection.setDefaultSSLSocketFactory(trustAllSocketFactory);
            javax.net.ssl.HttpsURLConnection.setDefaultHostnameVerifier(trustAllHostnameVerifier);
        } catch (Exception ignored) {}
    }

    private static byte[] downloadUrlToBytesRaw(String urlStr) {
        ensureTrustAllSsl();
        InputStream is = null;
        ByteArrayOutputStream baos = null;
        HttpURLConnection conn = null;
        try {
            String currentUrl = urlStr;
            for (int redirectCount = 0; redirectCount < 5; redirectCount++) {
                URL url = new URL(currentUrl);
                conn = (HttpURLConnection) url.openConnection();
                if (conn instanceof javax.net.ssl.HttpsURLConnection) {
                    javax.net.ssl.HttpsURLConnection httpsConn = (javax.net.ssl.HttpsURLConnection) conn;
                    if (trustAllSocketFactory != null) {
                        httpsConn.setSSLSocketFactory(trustAllSocketFactory);
                    }
                    if (trustAllHostnameVerifier != null) {
                        httpsConn.setHostnameVerifier(trustAllHostnameVerifier);
                    }
                }
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                conn.setRequestProperty("Accept", "image/jpeg,image/png,image/*,*/*;q=0.8");

                int responseCode = conn.getResponseCode();
                if (responseCode == HttpURLConnection.HTTP_MOVED_PERM ||
                    responseCode == HttpURLConnection.HTTP_MOVED_TEMP ||
                    responseCode == HttpURLConnection.HTTP_SEE_OTHER ||
                    responseCode == 307 || responseCode == 308) {
                    String location = conn.getHeaderField("Location");
                    conn.disconnect();
                    conn = null;
                    if (location == null || location.isEmpty()) {
                        break;
                    }
                    currentUrl = new URL(url, location).toString();
                    continue;
                }
                break;
            }
            if (conn == null) return null;
            is = conn.getInputStream();
            baos = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int len;
            while ((len = is.read(buf)) != -1) {
                baos.write(buf, 0, len);
            }
            return baos.toByteArray();
        } catch (Exception e) {
            return null;
        } finally {
            if (baos != null) try { baos.close(); } catch (Exception ignored) {}
            if (is != null) try { is.close(); } catch (Exception ignored) {}
            if (conn != null) try { conn.disconnect(); } catch (Exception ignored) {}
        }
    }

    private byte[] downloadUrlToBytes(String urlStr) {
        byte[] data = downloadUrlToBytesRaw(urlStr);
        if (data != null && data.length > 0) {
            return data;
        }
        // Fallback: proxy image download through the PC server if direct download failed
        if (currentIp != null && !currentIp.isEmpty() && urlStr != null && !urlStr.contains("/api/image_download")) {
            try {
                String proxyUrl = "http://" + currentIp + ":8080/api/image_download?url=" + java.net.URLEncoder.encode(urlStr, "UTF-8");
                return downloadUrlToBytesRaw(proxyUrl);
            } catch (Exception ignored) {}
        }
        return null;
    }

    private Bitmap downloadAndDecodeBitmap(String urlStr, int reqWidth, int reqHeight, boolean pixelPerfect) {
        byte[] data = downloadUrlToBytesRaw(urlStr);
        Bitmap b = decodeSampledBitmapFromBytes(data, reqWidth, reqHeight, pixelPerfect);
        if (b != null) {
            return b;
        }
        if (currentIp != null && !currentIp.isEmpty() && urlStr != null && !urlStr.contains("/api/image_download")) {
            try {
                String proxyUrl = "http://" + currentIp + ":8080/api/image_download?url=" + java.net.URLEncoder.encode(urlStr, "UTF-8");
                byte[] proxyData = downloadUrlToBytesRaw(proxyUrl);
                return decodeSampledBitmapFromBytes(proxyData, reqWidth, reqHeight, pixelPerfect);
            } catch (Exception ignored) {}
        }
        return null;
    }

    private void clearContainerViews(ViewGroup container) {
        if (container == null) return;
        for (int i = 0; i < container.getChildCount(); i++) {
            releaseViewBitmaps(container.getChildAt(i));
        }
        container.removeAllViews();
    }

    private void releaseViewBitmaps(View v) {
        if (v == null) return;
        if (v instanceof ImageView) {
            ImageView iv = (ImageView) v;
            iv.setTag(null);
            iv.setImageBitmap(null);
            iv.setImageDrawable(null);
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                releaseViewBitmaps(vg.getChildAt(i));
            }
        }
    }

    private Runnable pollUnlock = new Runnable() {
        @Override
        public void run() {
            if (api != null) {
                api.get("/api/unlock_status", new ApiClient.Callback() {
                    @Override
                    public void onSuccess(String response) {
                        try {
                            JSONObject json = new JSONObject(response);
                            if (json.optBoolean("unlock", false)) {
                                allowSettings = true;
                                handler.removeCallbacks(blockSettings);
                                getApplicationContext().getSharedPreferences("MediaCentre", MODE_PRIVATE)
                                    .edit().putBoolean("unlocked", true).commit();
                                
                                try {
                                    getPackageManager().clearPackagePreferredActivities(getPackageName());
                                } catch (Exception ignored) {}

                                final String[] launchers = {"Kindle Launcher", "ADW Launcher", "Android Settings"};
                                final String[] packages = {"com.amazon.kindle.otter.launcher", "org.adw.launcher", "com.android.settings"};
                                
                                if (!isFinishing()) {
                                    new AlertDialog.Builder(MainActivity.this)
                                        .setTitle("Unlocked - Choose App")
                                        .setItems(launchers, new DialogInterface.OnClickListener() {
                                            @Override
                                            public void onClick(DialogInterface dialog, int which) {
                                                try {
                                                    Intent launchIntent = getPackageManager().getLaunchIntentForPackage(packages[which]);
                                                    if (launchIntent != null) {
                                                        startActivity(launchIntent);
                                                    } else {
                                                        // Fallback for settings
                                                        Intent intent = new Intent(android.provider.Settings.ACTION_SETTINGS);
                                                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                                        startActivity(intent);
                                                    }
                                                } catch (Exception e) {}
                                                finish();
                                            }
                                        })
                                        .setCancelable(false)
                                        .show();
                                }
                            } else {
                                getApplicationContext().getSharedPreferences("MediaCentre", MODE_PRIVATE)
                                    .edit().putBoolean("unlocked", false).commit();
                                allowSettings = false;
                            }
                        } catch (Exception e) {}
                    }
                    @Override
                    public void onError(String error) {}
                });
            }
            handler.postDelayed(this, 3000);
        }
    };
    private Runnable blockSettings = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || allowSettings || prefs.getBoolean("unlocked", false)) {
                return;
            }
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                try {
                    String topPackage = am.getRunningTasks(1).get(0).topActivity.getPackageName();
                    if (topPackage.equals("com.android.settings") || topPackage.equals("com.amazon.kindle.otter.settings")) {
                        Intent i = new Intent(MainActivity.this, MainActivity.class);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        startActivity(i);
                    }
                } catch (Exception e) {}
            }
            handler.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("MediaCentre", MODE_PRIVATE);
        allowSettings = prefs.getBoolean("unlocked", false);

        initViews();
        setupConnectionScreen();
        setupTabs();
        setupMusicControls();
        setupSettings();
        setupAudioControls();
        setupPowerControls();

        // Auto-connect
        String lastIp = prefs.getString("last_ip", "");
        if (!lastIp.isEmpty()) {
            connectToIp(lastIp);
        }
        
        // Apply theme on startup
        applyTheme(prefs.getString("theme", "dark"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        allowSettings = prefs.getBoolean("unlocked", false);

        handler.removeCallbacks(pollSpotify);
        handler.removeCallbacks(pollLocalPlayer);
        handler.removeCallbacks(progressExtrapolator);
        handler.removeCallbacks(lyricsSyncRunnable);
        handler.removeCallbacks(pollSystemStats);
        handler.removeCallbacks(pollUnlock);
        handler.removeCallbacks(blockSettings);

        handler.post(pollSpotify);
        handler.post(pollLocalPlayer);
        handler.post(progressExtrapolator);
        handler.post(lyricsSyncRunnable);
        handler.post(pollSystemStats);
        handler.post(pollUnlock);
        if (!allowSettings) {
            handler.post(blockSettings);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(pollSpotify);
        handler.removeCallbacks(pollLocalPlayer);
        handler.removeCallbacks(progressExtrapolator);
        handler.removeCallbacks(lyricsSyncRunnable);
        handler.removeCallbacks(pollSystemStats);
        handler.removeCallbacks(pollUnlock);
        // deliberately leaving blockSettings running to ensure it constantly blocks escaping
    }

    private void initViews() {
        try { screenConnection = (LinearLayout) findViewById(R.id.screen_connection); } catch (Exception e) { android.util.Log.e("DEBUG", "screen_connection failed", e); }
        try { screenMain = (LinearLayout) findViewById(R.id.screen_main); } catch (Exception e) { android.util.Log.e("DEBUG", "screen_main failed", e); }
        try { ipListContainer = (LinearLayout) findViewById(R.id.ip_list_container); } catch (Exception e) { android.util.Log.e("DEBUG", "ip_list_container failed", e); }
        try { loadingOverlay = (LinearLayout) findViewById(R.id.loading_overlay); } catch (Exception e) { android.util.Log.e("DEBUG", "loading_overlay failed", e); }
        try { loadingText = (TextView) findViewById(R.id.loading_text); } catch (Exception e) { android.util.Log.e("DEBUG", "loading_text failed", e); }
        try { statusToast = (TextView) findViewById(R.id.status_toast); } catch (Exception e) { android.util.Log.e("DEBUG", "status_toast failed", e); }

        try { connectionStatusContainer = (LinearLayout) findViewById(R.id.connection_status_container); } catch (Exception e) { android.util.Log.e("DEBUG", "connectionStatusContainer failed", e); }
        try { connectionStatusDot = (View) findViewById(R.id.connection_status_dot); } catch (Exception e) { android.util.Log.e("DEBUG", "connectionStatusDot failed", e); }
        try { connectionStatusText = (TextView) findViewById(R.id.connection_status_text); } catch (Exception e) { android.util.Log.e("DEBUG", "connectionStatusText failed", e); }
        updateConnectionStatus(STATUS_OFFLINE);

        try { tabMusic = (LinearLayout) findViewById(R.id.tab_music); } catch (Exception e) { android.util.Log.e("DEBUG", "tab_music failed", e); }
        try { tabLocalMusic = (FrameLayout) findViewById(R.id.tab_local_music); } catch (Exception e) { android.util.Log.e("DEBUG", "tab_local_music failed", e); }
        try { tabSettings = (ScrollView) findViewById(R.id.tab_settings); } catch (Exception e) { android.util.Log.e("DEBUG", "tab_settings failed", e); }
        try { tabPower = (LinearLayout) findViewById(R.id.tab_power); } catch (Exception e) { android.util.Log.e("DEBUG", "tab_power failed", e); }

        try { tabButtons = new Button[]{
            (Button) findViewById(R.id.tab_btn_music),
            (Button) findViewById(R.id.tab_btn_local_music),
            (Button) findViewById(R.id.tab_btn_settings),
            (Button) findViewById(R.id.tab_btn_power)
        }; } catch (Exception e) { android.util.Log.e("DEBUG", "tabButtons failed", e); }

        // Setup Local Music Views
        try {
            localScreenFolders = (LinearLayout) findViewById(R.id.local_screen_folders);
            localScreenIndexing = (LinearLayout) findViewById(R.id.local_screen_indexing);
            localScreenFingerprint = (LinearLayout) findViewById(R.id.local_screen_fingerprint);
            localScreenLibrary = (LinearLayout) findViewById(R.id.local_screen_library);

            localFolderCurrentPath = (TextView) findViewById(R.id.local_folder_current_path);
            btnLocalFolderUp = (Button) findViewById(R.id.btn_local_folder_up);
            btnLocalFolderSet = (Button) findViewById(R.id.btn_local_folder_set);
            localBrowserItemsContainer = (LinearLayout) findViewById(R.id.local_browser_items_container);
            localSelectedFoldersContainer = (LinearLayout) findViewById(R.id.local_selected_folders_container);
            btnLocalFoldersDone = (Button) findViewById(R.id.btn_local_folders_done);

            if (btnLocalFolderSet != null) {
                btnLocalFolderSet.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (currentBrowsedPath != null && !currentBrowsedPath.isEmpty()) {
                            addConfiguredFolder(currentBrowsedPath, (Button) v);
                        } else {
                            showToast("Select a valid folder first", false);
                        }
                    }
                });
            }

            if (btnLocalFoldersDone != null) {
                btnLocalFoldersDone.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startLocalScanAndShowProgress((Button) v);
                    }
                });
            }

            localIdxBar = (ProgressBar) findViewById(R.id.local_idx_bar);
            localIdxPercent = (TextView) findViewById(R.id.local_idx_percent);
            localIdxFile = (TextView) findViewById(R.id.local_idx_file);
            localIdxCount = (TextView) findViewById(R.id.local_idx_count);
            btnLocalIdxBackground = (Button) findViewById(R.id.btn_local_idx_background);
            if (btnLocalIdxBackground != null) {
                btnLocalIdxBackground.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        switchTab(TAB_SPOTIFY);
                    }
                });
            }

            localFpTitle = (TextView) findViewById(R.id.local_fp_title);
            localFpSubtitle = (TextView) findViewById(R.id.local_fp_subtitle);
            btnLocalReviewIncomplete = (Button) findViewById(R.id.btn_local_review_incomplete);
            btnLocalReviewUnindexed = (Button) findViewById(R.id.btn_local_review_unindexed);
            localFpStatsContainer = (LinearLayout) findViewById(R.id.local_fp_stats_container);
            localFpStatsText = (TextView) findViewById(R.id.local_fp_stats_text);
            localFpStatsSub = (TextView) findViewById(R.id.local_fp_stats_sub);
            localFpActionsContainer = (LinearLayout) findViewById(R.id.local_fp_actions_container);
            localFpFilterContainer = (LinearLayout) findViewById(R.id.local_fp_filter_container);
            btnLocalFilterAll = (Button) findViewById(R.id.btn_local_filter_all);
            btnLocalFilterWorked = (Button) findViewById(R.id.btn_local_filter_worked);
            btnLocalFilterFailed = (Button) findViewById(R.id.btn_local_filter_failed);
            btnLocalFilterMissingArt = (Button) findViewById(R.id.btn_local_filter_missing_art);

            if (btnLocalFilterFailed != null) {
                btnLocalFilterFailed.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchReviewFilter(2, (Button) v); }
                });
            }
            if (btnLocalFilterMissingArt != null) {
                btnLocalFilterMissingArt.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchReviewFilter(3, (Button) v); }
                });
            }
            if (btnLocalFilterWorked != null) {
                btnLocalFilterWorked.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchReviewFilter(1, (Button) v); }
                });
            }
            if (btnLocalFilterAll != null) {
                btnLocalFilterAll.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchReviewFilter(0, (Button) v); }
                });
            }

            if (btnLocalReviewIncomplete != null) {
                btnLocalReviewIncomplete.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchReviewTab(0, (Button) v); }
                });
            }
            if (btnLocalReviewUnindexed != null) {
                btnLocalReviewUnindexed.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchReviewTab(1, (Button) v); }
                });
            }

            btnLocalFpVerifyAll = (Button) findViewById(R.id.btn_local_fp_verify_all);
            localFpLiveCard = (LinearLayout) findViewById(R.id.local_fp_live_card);
            localFpPhase = (TextView) findViewById(R.id.local_fp_phase);
            localFpCounters = (TextView) findViewById(R.id.local_fp_counters);
            localFpProgressBar = (ProgressBar) findViewById(R.id.local_fp_progress_bar);
            localFpStatus = (TextView) findViewById(R.id.local_fp_status);
            localFpItemsContainer = (LinearLayout) findViewById(R.id.local_fp_items_container);
            btnLocalFpDone = (Button) findViewById(R.id.btn_local_fp_done);

            if (btnLocalFpVerifyAll != null) {
                btnLocalFpVerifyAll.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { runUnifiedVerifyAndArt((Button) v); }
                });
            }
            if (btnLocalFpDone != null) {
                btnLocalFpDone.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showLocalScreen(4);
                        switchLocalLibrarySubTab(currentLocalSubTab, (Button) v);
                    }
                });
            }

            localSearchInput = (EditText) findViewById(R.id.local_search_input);
            btnLocalSearch = (Button) findViewById(R.id.btn_local_search);
            btnLocalSearchClear = (Button) findViewById(R.id.btn_local_search_clear);
            btnLocalRescan = (Button) findViewById(R.id.btn_local_rescan);
            btnLocalFoldersManage = (Button) findViewById(R.id.btn_local_folders_manage);
            btnLocalReviewManage = (Button) findViewById(R.id.btn_local_review_manage);
            btnLocalSubSongs = (Button) findViewById(R.id.btn_local_sub_songs);
            btnLocalSubArtists = (Button) findViewById(R.id.btn_local_sub_artists);
            btnLocalSubAlbums = (Button) findViewById(R.id.btn_local_sub_albums);
            btnLocalSubQueue = (Button) findViewById(R.id.btn_local_sub_queue);
            btnLocalSubUnindexed = (Button) findViewById(R.id.btn_local_sub_unindexed);
            localLibraryItemsContainer = (LinearLayout) findViewById(R.id.local_library_items_container);

            if (btnLocalReviewManage != null) {
                btnLocalReviewManage.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showLocalScreen(3);
                        currentReviewOffset = 0;
                        currentReviewUnindexedOffset = 0;
                        switchReviewTab(0, (Button) v);
                    }
                });
            }

            if (btnLocalSubSongs != null) {
                btnLocalSubSongs.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchLocalLibrarySubTab(0, (Button) v); }
                });
            }
            if (btnLocalSubArtists != null) {
                btnLocalSubArtists.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchLocalLibrarySubTab(1, (Button) v); }
                });
            }
            if (btnLocalSubAlbums != null) {
                btnLocalSubAlbums.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchLocalLibrarySubTab(2, (Button) v); }
                });
            }
            if (btnLocalSubQueue != null) {
                btnLocalSubQueue.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchLocalLibrarySubTab(3, (Button) v); }
                });
            }
            if (btnLocalSubUnindexed != null) {
                btnLocalSubUnindexed.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchLocalLibrarySubTab(4, (Button) v); }
                });
            }

            if (btnLocalSearch != null) {
                btnLocalSearch.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        executeLocalSearch((Button) v);
                    }
                });
            }

            if (localSearchInput != null) {
                // Explicit Search only (matching Spotify: never contact PC on every keystroke)
                localSearchInput.setOnKeyListener(new View.OnKeyListener() {
                    @Override
                    public boolean onKey(View v, int keyCode, KeyEvent event) {
                        if (event != null && event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                            executeLocalSearch(btnLocalSearch);
                            return true;
                        }
                        return false;
                    }
                });
            }

            if (btnLocalSearchClear != null) {
                btnLocalSearchClear.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (localSearchInput != null) {
                            localSearchInput.setText("");
                        }
                        currentLocalCommittedQuery = "";
                        currentLocalFilterArtist = null;
                        currentLocalFilterAlbum = null;
                        currentLocalFilterAlbumArtist = null;
                        currentLocalSongsOffset = 0;
                        currentLocalArtistsOffset = 0;
                        currentLocalAlbumsOffset = 0;
                        currentLocalUnindexedOffset = 0;
                        Button trig = (Button) v;
                        if (currentLocalSubTab == 1) {
                            loadLocalArtists(trig);
                        } else if (currentLocalSubTab == 2) {
                            loadLocalAlbums(trig);
                        } else if (currentLocalSubTab == 4) {
                            loadLocalUnindexed("", trig);
                        } else {
                            if (currentLocalSubTab != 0) {
                                switchLocalLibrarySubTab(0, trig);
                            } else {
                                loadLocalSongs("", trig);
                            }
                        }
                    }
                });
            }

            if (btnLocalRescan != null) {
                btnLocalRescan.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startLocalScanAndShowProgress((Button) v);
                    }
                });
            }

            if (btnLocalFoldersManage != null) {
                btnLocalFoldersManage.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showLocalScreen(1);
                        loadLocalFolderBrowser("", (Button) v);
                        loadConfiguredFolders();
                    }
                });
            }

            localNpThumb = (ImageView) findViewById(R.id.local_np_thumb);
            if (localNpThumb != null) {
                localNpThumb.setImageDrawable(new NoArtPlaceholderDrawable(true));
            }
            localNpTitle = (TextView) findViewById(R.id.local_np_title);
            localNpArtist = (TextView) findViewById(R.id.local_np_artist);
            btnLocalNpPlayPause = (Button) findViewById(R.id.btn_local_np_play_pause);
            btnLocalNpNext = (Button) findViewById(R.id.btn_local_np_next);
            btnLocalNpStop = (Button) findViewById(R.id.btn_local_np_stop);

            if (btnLocalNpPlayPause != null) {
                btnLocalNpPlayPause.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        final Button btn = (Button) v;
                        startButtonSpinner(btn);
                        ApiClient.Callback cb = new ApiClient.Callback() {
                            @Override public void onSuccess(String r) { stopButtonSpinner(btn); }
                            @Override public void onError(String e) { stopButtonSpinner(btn); }
                        };
                        if (isLocalPlaying) {
                            if (api != null) api.get("/api/indexer/pause", cb);
                            else stopButtonSpinner(btn);
                            isLocalPlaying = false;
                            btnLocalNpPlayPause.setText("Play");
                        } else {
                            isNpPlaying = false;
                            if (api != null) api.get("/api/indexer/resume", cb);
                            else stopButtonSpinner(btn);
                            isLocalPlaying = true;
                            btnLocalNpPlayPause.setText("Pause");
                            handler.removeCallbacks(pollLocalPlayer);
                            handler.postDelayed(pollLocalPlayer, 2500);
                        }
                    }
                });
            }

            if (btnLocalNpNext != null) {
                btnLocalNpNext.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        playNextLocalTrack((Button) v);
                    }
                });
            }

            if (btnLocalNpStop != null) {
                btnLocalNpStop.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        final Button btn = (Button) v;
                        startButtonSpinner(btn);
                        if (api != null) {
                            api.get("/api/indexer/stop", new ApiClient.Callback() {
                                @Override public void onSuccess(String r) { stopButtonSpinner(btn); }
                                @Override public void onError(String e) { stopButtonSpinner(btn); }
                            });
                        } else {
                            stopButtonSpinner(btn);
                        }
                        isLocalPlaying = false;
                        currentLocalNpPath = "";
                        lastLocalNpArtUrl = "";
                        if (btnLocalNpPlayPause != null) btnLocalNpPlayPause.setText("Play");
                        if (localNpTitle != null) localNpTitle.setText("Not Playing");
                        if (localNpArtist != null) localNpArtist.setText("");
                        if (localNpThumb != null) localNpThumb.setImageDrawable(new NoArtPlaceholderDrawable(true));
                        updateLocalSongTitleHighlights();
                    }
                });
            }
        } catch (Exception e) {
            android.util.Log.e("DEBUG", "Local music setup failed", e);
        }

        try { musicNowPlayingContainer = (FrameLayout) findViewById(R.id.music_now_playing_container); } catch (Exception e) { android.util.Log.e("DEBUG", "musicNowPlayingContainer failed", e); }
        try { musicNowPlaying = (ScrollView) findViewById(R.id.music_now_playing); } catch (Exception e) { android.util.Log.e("DEBUG", "musicNowPlaying failed", e); }
        try { npLoadingOverlay = (LinearLayout) findViewById(R.id.np_loading_overlay); } catch (Exception e) { android.util.Log.e("DEBUG", "npLoadingOverlay failed", e); }
        try { npLoadingText = (TextView) findViewById(R.id.np_loading_text); } catch (Exception e) { android.util.Log.e("DEBUG", "npLoadingText failed", e); }
        try { musicSearch = (LinearLayout) findViewById(R.id.music_search); } catch (Exception e) { android.util.Log.e("DEBUG", "musicSearch failed", e); }
        try { musicLibrary = (ScrollView) findViewById(R.id.music_library); } catch (Exception e) { android.util.Log.e("DEBUG", "musicLibrary failed", e); }
        try { musicQueue = (ScrollView) findViewById(R.id.music_queue); } catch (Exception e) { android.util.Log.e("DEBUG", "musicQueue failed", e); }
        try { musicLyrics = (ScrollView) findViewById(R.id.music_lyrics); } catch (Exception e) {}
        try { lyricsContent = (LinearLayout) findViewById(R.id.lyrics_content); } catch (Exception e) {}

        try { musicSubTabButtons = new Button[]{
            (Button) findViewById(R.id.btn_music_playing),
            (Button) findViewById(R.id.btn_music_search),
            (Button) findViewById(R.id.btn_music_library),
            (Button) findViewById(R.id.btn_music_queue),
            (Button) findViewById(R.id.btn_music_lyrics)
        }; } catch (Exception e) { android.util.Log.e("DEBUG", "musicSubTabButtons failed", e); }

        try { npTitle = (TextView) findViewById(R.id.np_title); } catch (Exception e) { android.util.Log.e("DEBUG", "npTitle failed", e); }
        try { npContext = (TextView) findViewById(R.id.np_context); } catch (Exception e) { android.util.Log.e("DEBUG", "npContext failed", e); }
        try { npArtist = (TextView) findViewById(R.id.np_artist); } catch (Exception e) { android.util.Log.e("DEBUG", "npArtist failed", e); }
        try { npAlbum = (TextView) findViewById(R.id.np_album); } catch (Exception e) { android.util.Log.e("DEBUG", "npAlbum failed", e); }
        try { npAdLabel = (TextView) findViewById(R.id.np_ad_label); } catch (Exception e) {}
        try { volLabel = (TextView) findViewById(R.id.vol_label); } catch (Exception e) { android.util.Log.e("DEBUG", "volLabel failed", e); }
        try { 
            npArtwork = (ImageView) findViewById(R.id.np_artwork); 
            if (npArtwork != null) {
                boolean pixelPerfect = prefs.getBoolean("pixel_perfect_art", false);
                npArtwork.setScaleType(pixelPerfect ? ImageView.ScaleType.CENTER : ImageView.ScaleType.FIT_CENTER);
            }
        } catch (Exception e) { android.util.Log.e("DEBUG", "npArtwork failed", e); }
        try { npTimeCurrent = (TextView) findViewById(R.id.np_time_current); } catch (Exception e) {}
        try { npTimeTotal = (TextView) findViewById(R.id.np_time_total); } catch (Exception e) {}
        try { 
            npProgress = (SeekBar) findViewById(R.id.np_progress); 
            if (npProgress != null) {
                npProgress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                        if (fromUser) {
                            if (npTimeCurrent != null) {
                                npTimeCurrent.setText(formatTime(progress / 1000));
                            }
                            updateLyricsSync(progress);
                        }
                    }
                    @Override
                    public void onStartTrackingTouch(SeekBar seekBar) {
                        isTrackingNpProgress = true;
                    }
                    @Override
                    public void onStopTrackingTouch(SeekBar seekBar) {
                        isTrackingNpProgress = false;
                        seekTo(seekBar.getProgress(), true);
                    }
                });
            }
        } catch (Exception e) {}

        try { toggleAlbumArt = (ToggleButton) findViewById(R.id.toggle_album_art); } catch (Exception e) { android.util.Log.e("DEBUG", "toggleAlbumArt failed", e); }
        try { togglePixelPerfectArt = (ToggleButton) findViewById(R.id.toggle_pixel_perfect_art); } catch (Exception e) { android.util.Log.e("DEBUG", "togglePixelPerfectArt failed", e); }
        try { btnTheme = (Button) findViewById(R.id.btn_theme); } catch (Exception e) { android.util.Log.e("DEBUG", "btnTheme failed", e); }
        try { cpuText = (TextView) findViewById(R.id.cpu_text); } catch (Exception e) {}
        try { ramText = (TextView) findViewById(R.id.ram_text); } catch (Exception e) {}
        try { diskText = (TextView) findViewById(R.id.disk_text); } catch (Exception e) {}
        try { gpuText = (TextView) findViewById(R.id.gpu_text); } catch (Exception e) {}
        try { lastUpdatedText = (TextView) findViewById(R.id.last_updated_text); } catch (Exception e) {}
        try { cpuBar = (ProgressBar) findViewById(R.id.cpu_bar); } catch (Exception e) {}
        try { latencyInfoText = (TextView) findViewById(R.id.latency_info_text); } catch (Exception e) {}
        try { audioOffsetText = (TextView) findViewById(R.id.audio_offset_text); } catch (Exception e) {}
        pcAudioDelayMs = prefs.getInt("pc_audio_delay_ms", 0);
        updateLatencyUi();
        try { ramBar = (ProgressBar) findViewById(R.id.ram_bar); } catch (Exception e) {}
        try { diskBar = (ProgressBar) findViewById(R.id.disk_bar); } catch (Exception e) {}
        try { gpuBar = (ProgressBar) findViewById(R.id.gpu_bar); } catch (Exception e) {}

        try { seekBarVolume = (SeekBar) findViewById(R.id.seekBar_volume); } catch (Exception e) { android.util.Log.e("DEBUG", "seekBarVolume failed", e); }
        try { volLabel = (TextView) findViewById(R.id.vol_label); } catch (Exception e) {}    
        if (toggleAlbumArt != null) toggleAlbumArt.setChecked(prefs.getBoolean("show_album_art", true));
        if (togglePixelPerfectArt != null) togglePixelPerfectArt.setChecked(prefs.getBoolean("pixel_perfect_art", false));
        
        ((Button) findViewById(R.id.btn_disconnect)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                screenMain.setVisibility(View.GONE);
                screenConnection.setVisibility(View.VISIBLE);
                api = null;
                consecutiveConnectionFailures = 2;
                updateConnectionStatus(STATUS_OFFLINE);
            }
        });

        ((Button) findViewById(R.id.btn_refresh)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final Button refreshBtn = (Button) v;
                startButtonSpinner(refreshBtn);
                hasInitialNpLoaded = false;
                showNpLoading("Refreshing...");
                updateConnectionStatus(STATUS_CONNECTING);
                npTitle.setText("Refreshing...");
                npArtist.setText("");
                npAlbum.setText("");
                if (npAdLabel != null) npAdLabel.setVisibility(View.GONE);
                npArtwork.setImageBitmap(null);
                ProgressBar npArtProgress = (ProgressBar) findViewById(R.id.np_art_progress);
                if (npArtProgress != null) {
                    npArtProgress.setVisibility(View.GONE);
                    npArtProgress.setIndeterminate(false);
                    npArtProgress.setIndeterminate(true);
                }
                LinearLayout npArtErrorLayout = (LinearLayout) findViewById(R.id.np_art_error_layout);
                if (npArtErrorLayout != null) npArtErrorLayout.setVisibility(View.GONE);
                
                currentNpUri = "";
                lastArtUri = "";
                currentPositionMs = 0;
                currentPositionS = 0;
                currentLengthMs = 0;
                currentLengthS = 0;
                lastDisplayedSecondS = -1;
                lastSyncElapsedMs = 0;
                lastSeekRequestElapsedMs = 0;
                isNpPlaying = false;
                handler.removeCallbacks(progressExtrapolator);
                
                if (npTimeCurrent != null) npTimeCurrent.setText("--:--");
                if (npTimeTotal != null) npTimeTotal.setText("--:--");
                if (npProgress != null) npProgress.setProgress(0);
                
                volLabel.setText("--%");
                
                Button btnShuf = (Button) findViewById(R.id.btn_shuffle);
                if (btnShuf != null) { btnShuf.setText("Shuffle"); btnShuf.setTextColor(0xFFffffff); }
                
                Button btnRep = (Button) findViewById(R.id.btn_repeat);
                if (btnRep != null) { btnRep.setText("Repeat"); btnRep.setTextColor(0xFFffffff); }
                
                Button btnLike = (Button) findViewById(R.id.btn_np_like);
                if (btnLike != null) { btnLike.setText("Like"); btnLike.setTextColor(0xFFffffff); }

                if (tabLocalMusic != null && tabLocalMusic.getVisibility() == View.VISIBLE) {
                    refreshLocalMusicState();
                } else if (tabSettings != null && tabSettings.getVisibility() == View.VISIBLE) {
                    refreshSystemStats(null);
                }
                fetchSongInfoNow(refreshBtn);
                handler.removeCallbacks(pollSpotify);
                handler.postDelayed(pollSpotify, 2000);
            }
        });
    }

    private void setupConnectionScreen() {
        ipListContainer.removeAllViews();
        for (int i = 0; i < 5; i++) {
            final String ip = prefs.getString("ip_" + i, "");
            if (!ip.isEmpty()) {
                Button btn = new Button(this);
                btn.setText(ip);
                styleDynamicButton(btn);
                btn.setPadding(15, 15, 15, 15);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.FILL_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, 0, 10);
                btn.setLayoutParams(lp);
                btn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        connectToIp(ip);
                    }
                });
                ipListContainer.addView(btn);
            }
        }

        ((Button) findViewById(R.id.btn_add_pc)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final EditText input = new EditText(MainActivity.this);
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Add New PC")
                    .setMessage("Enter IP address:")
                    .setView(input)
                    .setPositiveButton("Connect", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dialog, int whichButton) {
                            String newIp = input.getText().toString().trim();
                            if ("test".equalsIgnoreCase(newIp)) {
                                testUnlockCounter++;
                                if (testUnlockCounter >= 4) {
                                    allowSettings = !allowSettings;
                                    if (allowSettings) {
                                        handler.removeCallbacks(blockSettings);
                                        getApplicationContext().getSharedPreferences("MediaCentre", MODE_PRIVATE)
                                                .edit().putBoolean("unlocked", true).commit();
                                        android.widget.Toast.makeText(MainActivity.this, "Developer Mode Unlocked", android.widget.Toast.LENGTH_SHORT).show();
                                    } else {
                                        handler.post(blockSettings);
                                        getApplicationContext().getSharedPreferences("MediaCentre", MODE_PRIVATE)
                                                .edit().putBoolean("unlocked", false).commit();
                                        android.widget.Toast.makeText(MainActivity.this, "Developer Mode Locked", android.widget.Toast.LENGTH_SHORT).show();
                                    }
                                    testUnlockCounter = 0;
                                }
                            } else {
                                testUnlockCounter = 0;
                                if (!newIp.isEmpty()) {
                                    saveIp(newIp);
                                    connectToIp(newIp);
                                }
                            }
                        }
                    }).setNegativeButton("Cancel", null).show();
            }
        });

        ((Button) findViewById(R.id.btn_remove_pc)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final java.util.ArrayList<String> savedIps = new java.util.ArrayList<String>();
                for (int i = 0; i < 5; i++) {
                    String ip = prefs.getString("ip_" + i, "");
                    if (!ip.isEmpty()) savedIps.add(ip);
                }
                
                if (savedIps.isEmpty()) {
                    showToast("No PCs saved", false);
                    return;
                }
                
                String[] ipArray = savedIps.toArray(new String[0]);
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Remove PC")
                    .setItems(ipArray, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dialog, int which) {
                            String ipToRemove = savedIps.get(which);
                            removeIp(ipToRemove);
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            }
        });
    }

    private void showPlaylistSelector(final String trackUri) {
        final int loadId = startLoading("Loading Playlists...");
        api.get("/api/spotify/library/hierarchy", new ApiClient.Callback() {
            @Override public void onSuccess(String response) {
                stopLoading(loadId);
                try {
                    JSONObject json = new JSONObject(response);
                    JSONArray items = json.optJSONArray("items");
                    if (items == null) return;
                    
                    final java.util.ArrayList<String> names = new java.util.ArrayList<String>();
                    final java.util.ArrayList<String> uris = new java.util.ArrayList<String>();
                    
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject item = items.getJSONObject(i);
                        if ("playlist".equals(item.optString("type"))) {
                            names.add(item.optString("name"));
                            uris.add(item.optString("uri"));
                        }
                    }
                    
                    String[] nameArray = names.toArray(new String[0]);
                    new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Add to Playlist")
                        .setItems(nameArray, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dialog, int which) {
                                String playlistUri = uris.get(which);
                                sendCommand("/api/spotify/playlist/add?playlist_uri=" + 
                                    java.net.URLEncoder.encode(playlistUri) + 
                                    "&track_uri=" + java.net.URLEncoder.encode(trackUri));
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
                } catch (Exception e) {}
            }
            @Override public void onError(String error) {
                stopLoading(loadId);
                showToast("Failed to load playlists", false);
            }
        });
    }

    private void saveIp(String ip) {
        for (int i = 0; i < 5; i++) {
            if (prefs.getString("ip_" + i, "").equals(ip)) return; // Already exists
        }
        for (int i = 4; i > 0; i--) {
            prefs.edit().putString("ip_" + i, prefs.getString("ip_" + (i - 1), "")).commit();
        }
        prefs.edit().putString("ip_0", ip).commit();
        setupConnectionScreen();
    }

    private void removeIp(String ip) {
        java.util.ArrayList<String> newIps = new java.util.ArrayList<String>();
        for (int i = 0; i < 5; i++) {
            String savedIp = prefs.getString("ip_" + i, "");
            if (!savedIp.isEmpty() && !savedIp.equals(ip)) {
                newIps.add(savedIp);
            }
        }
        
        for (int i = 0; i < 5; i++) {
            if (i < newIps.size()) {
                prefs.edit().putString("ip_" + i, newIps.get(i)).commit();
            } else {
                prefs.edit().remove("ip_" + i).commit();
            }
        }
        setupConnectionScreen();
    }
    private ProgressDialog updateDialog = null;

    private void pollUpdateStatus() {
        api.get("/api/system/tablet_update_status", new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                try {
                    org.json.JSONObject json = new org.json.JSONObject(response);
                    final String status = json.optString("status", "idle");
                    final String message = json.optString("message", "");
                    final String error = json.optString("error", "");
                    
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if ("error".equals(status)) {
                                if (updateDialog != null) { updateDialog.dismiss(); updateDialog = null; }
                                new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("Update Failed")
                                    .setMessage(error)
                                    .setPositiveButton("OK", null)
                                    .show();
                            } else if ("manual_install".equals(status)) {
                                if (updateDialog != null) { updateDialog.setMessage("Downloading APK directly to tablet..."); }
                                downloadAndInstallApkManually();
                            } else if ("success".equals(status)) {
                                if (updateDialog != null) {
                                    updateDialog.setMessage(message);
                                }
                            } else if ("running".equals(status)) {
                                if (updateDialog != null) {
                                    updateDialog.setMessage(message);
                                }
                                handler.postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        pollUpdateStatus();
                                    }
                                }, 1500);
                            }
                        }
                    });
                } catch (Exception e) {}
            }
            @Override
            public void onError(String error) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        handler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                pollUpdateStatus();
                            }
                        }, 1500);
                    }
                });
            }
        });
    }

    private void downloadAndInstallApkManually() {
        new android.os.AsyncTask<Void, Void, java.io.File>() {
            @Override
            protected java.io.File doInBackground(Void... voids) {
                try {
                    java.net.URL url = new java.net.URL("http://" + currentIp + ":8080/api/system/tablet_apk");
                    java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
                    conn.connect();
                    if (conn.getResponseCode() != 200) return null;
                    java.io.File sdcard = android.os.Environment.getExternalStorageDirectory();
                    java.io.File apkFile = new java.io.File(sdcard, "mediacentre_update.apk");
                    java.io.InputStream in = conn.getInputStream();
                    java.io.FileOutputStream out = new java.io.FileOutputStream(apkFile);
                    byte[] buffer = new byte[4096];
                    int len;
                    while ((len = in.read(buffer)) > 0) {
                        out.write(buffer, 0, len);
                    }
                    out.close();
                    in.close();
                    return apkFile;
                } catch (Exception e) {
                    return null;
                }
            }
            @Override
            protected void onPostExecute(java.io.File apkFile) {
                if (updateDialog != null) { updateDialog.dismiss(); updateDialog = null; }
                if (apkFile != null) {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(android.net.Uri.fromFile(apkFile), "application/vnd.android.package-archive");
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                } else {
                    showToast("Failed to download APK directly.", false);
                }
            }
        }.execute();
    }

    private String getCurrentTabletVersion() {
        String appVersion = "v1.8";
        try {
            appVersion = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {}
        return appVersion != null ? appVersion.trim() : "v1.8";
    }

    private int estimateVersionsBehind(String currentVer, String latestVer) {
        try {
            String c = currentVer != null ? currentVer.trim().replaceAll("^[vV]", "") : "";
            String l = latestVer != null ? latestVer.trim().replaceAll("^[vV]", "") : "";
            if (c.length() == 0 || l.length() == 0 || c.equalsIgnoreCase(l)) return 0;
            String[] cParts = c.split("\\.");
            String[] lParts = l.split("\\.");
            if (cParts.length >= 2 && lParts.length >= 2) {
                int cMaj = Integer.parseInt(cParts[0].replaceAll("[^0-9]", ""));
                int lMaj = Integer.parseInt(lParts[0].replaceAll("[^0-9]", ""));
                int cMin = Integer.parseInt(cParts[1].replaceAll("[^0-9]", ""));
                int lMin = Integer.parseInt(lParts[1].replaceAll("[^0-9]", ""));
                if (cMaj == lMaj && lMin > cMin) {
                    return lMin - cMin;
                }
            }
        } catch (Exception e) {}
        return 1;
    }

    private void showTabletUpdateDialog(final String currentVer, final String latestVer, final int releasesBehind, final String commitsSummary) {
        int count = releasesBehind > 0 ? releasesBehind : estimateVersionsBehind(currentVer, latestVer);
        StringBuilder msg = new StringBuilder();
        msg.append("An update is available for this tablet.\n");
        msg.append("You are ").append(count).append(count == 1 ? " version" : " versions").append(" out of date.\n\n");
        msg.append("Current Version on Tablet: ").append(currentVer).append("\n");
        msg.append("Latest Version: ").append(latestVer).append("\n");
        if (commitsSummary != null && commitsSummary.trim().length() > 0) {
            msg.append("\nChanges between ").append(currentVer).append(" and ").append(latestVer).append(":\n");
            msg.append("----------------------------------------\n");
            msg.append(commitsSummary.trim()).append("\n");
            msg.append("----------------------------------------\n");
        }
        msg.append("\nDo you want to update this tablet app now?");

        new AlertDialog.Builder(MainActivity.this)
            .setTitle("Update Available (" + currentVer + " -> " + latestVer + ")")
            .setMessage(msg.toString())
            .setPositiveButton("Update", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dialog, int which) {
                    updateDialog = new ProgressDialog(MainActivity.this);
                    updateDialog.setTitle("Updating Tablet");
                    updateDialog.setMessage("Starting update to " + latestVer + "...");
                    updateDialog.setCancelable(false);
                    updateDialog.show();

                    api.get("/api/system/tablet_update_install?version=" + android.net.Uri.encode(latestVer), new ApiClient.Callback() {
                        @Override
                        public void onSuccess(String response) {
                            pollUpdateStatus();
                        }
                        @Override
                        public void onError(final String error) {
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    if (updateDialog != null) { updateDialog.dismiss(); updateDialog = null; }
                                    showToast("Failed to start update: " + error, false);
                                }
                            });
                        }
                    });
                }
            })
            .setNegativeButton("Ignore", null)
            .show();
    }

    private void checkForTabletUpdate(final String appVersion, final String fallbackServerVersion) {
        api.get("/api/system/tablet_update_check?version=" + android.net.Uri.encode(appVersion), new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                try {
                    org.json.JSONObject upd = new org.json.JSONObject(response);
                    boolean updateAvailable = upd.optBoolean("update_available", false);
                    final String currentVer = upd.optString("current_version", appVersion);
                    final String latestVer = upd.optString("latest_version", fallbackServerVersion);
                    final int releasesBehind = upd.optInt("releases_behind", 0);

                    StringBuilder commitsBuilder = new StringBuilder();
                    String changelog = upd.optString("changelog", "").trim();
                    if (changelog.length() > 0) {
                        commitsBuilder.append(changelog);
                    } else {
                        org.json.JSONArray commitsArr = upd.optJSONArray("commits");
                        if (commitsArr != null && commitsArr.length() > 0) {
                            for (int i = 0; i < commitsArr.length(); i++) {
                                String c = commitsArr.optString(i, "").trim();
                                if (c.length() > 0) {
                                    if (commitsBuilder.length() > 0) commitsBuilder.append("\n\n");
                                    commitsBuilder.append("- ").append(c);
                                }
                            }
                        }
                    }
                    final String commitsSummary = commitsBuilder.toString();

                    if (updateAvailable || (!appVersion.equalsIgnoreCase(latestVer) && latestVer.length() > 0)) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                showTabletUpdateDialog(currentVer, latestVer, releasesBehind, commitsSummary);
                            }
                        });
                    } else {
                        showToast("Up-to-date (" + appVersion + ")", true);
                    }
                } catch (Exception e) {
                    if (!appVersion.equalsIgnoreCase(fallbackServerVersion)) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                showTabletUpdateDialog(appVersion, fallbackServerVersion, 0, "");
                            }
                        });
                    } else {
                        showToast("Up-to-date", true);
                    }
                }
            }
            @Override
            public void onError(String error) {
                if (fallbackServerVersion != null && fallbackServerVersion.length() > 0 && !appVersion.equalsIgnoreCase(fallbackServerVersion)) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            showTabletUpdateDialog(appVersion, fallbackServerVersion, 0, "");
                        }
                    });
                } else {
                    showToast("Connected", true);
                }
            }
        });
    }

    private void connectToIp(String ip) {
        currentIp = ip;
        prefs.edit().putString("last_ip", ip).commit();
        api = new ApiClient(ip);
        hasInitialNpLoaded = false;

        final Button clickedIpBtn = resolveRecentTappedButton();
        if (clickedIpBtn != null) startButtonSpinner(clickedIpBtn);
        updateConnectionStatus(STATUS_CONNECTING);
        final int loadId = startLoading("Connecting to " + ip + "...");
        final String appVersion = getCurrentTabletVersion();
        api.get("/api/status", new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                if (clickedIpBtn != null) stopButtonSpinner(clickedIpBtn);
                stopLoading(loadId);
                onConnectionSuccess();
                String serverVer = appVersion;
                try {
                    org.json.JSONObject json = new org.json.JSONObject(response);
                    serverVer = json.optString("version", appVersion);
                } catch (Exception e) {
                    showToast("Connected", true);
                }
                final String finalServerVer = serverVer;

                screenConnection.setVisibility(View.GONE);
                screenMain.setVisibility(View.VISIBLE);

                // Immediately load Now Playing, Volume, Audio State, and Quality Config without a 2s stall!
                switchTab(TAB_SPOTIFY);
                switchMusicSubTab(0);
                syncQualityPrefsFromServer();
                setupAudioControls();
                api.get("/api/volume/current", new ApiClient.Callback() {
                    @Override
                    public void onSuccess(String volResp) {
                        try {
                            JSONObject vJson = new JSONObject(volResp);
                            int v = vJson.optInt("volume", -1);
                            if (v >= 0) {
                                if (volLabel != null) volLabel.setText(v + "%");
                                if (seekBarVolume != null && !isTrackingVolume) seekBarVolume.setProgress(v);
                            }
                        } catch (Exception ignored) {}
                    }
                    @Override public void onError(String err) {}
                });
                handler.removeCallbacks(pollSpotify);
                handler.postDelayed(pollSpotify, 2000);
                probeLatencyBurst(2);

                // Run tablet update check asynchronously after Now Playing load has already dispatched
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        checkForTabletUpdate(appVersion, finalServerVer);
                    }
                }, 400);
            }
            @Override
            public void onError(String error) {
                if (clickedIpBtn != null) stopButtonSpinner(clickedIpBtn);
                stopLoading(loadId);
                consecutiveConnectionFailures = 2;
                updateConnectionStatus(STATUS_OFFLINE);
                showToast("Failed to connect", false);
            }
        });
    }

    /**
     * Initializes the main navigation tabs (Music, System, Settings) and handles 
     * sub-tab navigation. Critically, this includes aggressive memory management: 
     * when navigating away from the 'Library' or 'Queue' tabs, all dynamically 
     * generated ImageViews are completely removed via `removeAllViews()` to 
     * prevent OutOfMemory crashes on older hardware (like the Amazon Fire HD 10).
     */
    private void setupTabs() {
        for (int i = 0; i < tabButtons.length; i++) {
            final int index = i;
            tabButtons[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchTab(index);
                }
            });
        }
        for (int i = 0; i < musicSubTabButtons.length; i++) {
            final int index = i;
            musicSubTabButtons[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchMusicSubTab(index);
                }
            });
        }
    }

    private void switchTab(int index) {
        if (tabMusic != null) tabMusic.setVisibility(index == TAB_SPOTIFY ? View.VISIBLE : View.GONE);
        if (tabLocalMusic != null) tabLocalMusic.setVisibility(index == TAB_LOCAL_MUSIC ? View.VISIBLE : View.GONE);
        if (tabSettings != null) tabSettings.setVisibility(index == TAB_SETTINGS ? View.VISIBLE : View.GONE);
        if (tabPower != null) tabPower.setVisibility(index == TAB_POWER ? View.VISIBLE : View.GONE);

        for (int i = 0; i < tabButtons.length; i++) {
            if (tabButtons[i] != null) {
                tabButtons[i].setTextColor(i == index ? 0xFF00d4ff : 0xFF8892b0);
                tabButtons[i].setBackgroundColor(i == index ? 0xFF1a1f36 : 0xFF111827);
            }
        }

        TextView title = (TextView) findViewById(R.id.tab_title);
        if (title != null) {
            if (index == TAB_SPOTIFY) title.setText("Spotify");
            else if (index == TAB_LOCAL_MUSIC) title.setText("Local Music");
            else if (index == TAB_SETTINGS) title.setText("Settings");
            else if (index == TAB_POWER) title.setText("Power");
        }

        if (index == TAB_LOCAL_MUSIC) {
            refreshLocalMusicState();
            handler.removeCallbacks(pollLocalPlayer);
            handler.postDelayed(pollLocalPlayer, 2500);
        } else {
            localArtLoadGeneration++;
            clearContainerViews(localLibraryItemsContainer);
            handler.removeCallbacks(pollLocalPlayer);
        }

        if (index == TAB_SETTINGS) {
            updateLocalQualitySettingsUi();
            refreshSystemStats(null);
        }

        if (index == TAB_SPOTIFY) {
            handler.removeCallbacks(pollSpotify);
            handler.postDelayed(pollSpotify, 500);
        }
    }

    private void switchMusicSubTab(int index) {
        final Button subBtn = (musicSubTabButtons != null && index >= 0 && index < musicSubTabButtons.length) ? musicSubTabButtons[index] : null;
        if (musicNowPlayingContainer != null) {
            musicNowPlayingContainer.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        } else if (musicNowPlaying != null) {
            musicNowPlaying.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        }
        musicSearch.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        musicLibrary.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        if (musicQueue != null) musicQueue.setVisibility(index == 3 ? View.VISIBLE : View.GONE);
        if (musicLyrics != null) musicLyrics.setVisibility(index == 4 ? View.VISIBLE : View.GONE);

        for (int i = 0; i < musicSubTabButtons.length; i++) {
            musicSubTabButtons[i].setTextColor(i == index ? 0xFF00d4ff : 0xFF8892b0);
            musicSubTabButtons[i].setBackgroundColor(i == index ? 0xFF1a1f36 : 0xFF111827);
        }
        
        if (index == 0) {
            if (!hasInitialNpLoaded) {
                showNpLoading("Loading Now Playing...");
            }
            if (api != null) {
                if (subBtn != null) startButtonSpinner(subBtn);
                api.getTimed("/api/spotify/now_playing", new ApiClient.TimedCallback() {
                    @Override
                    public void onSuccess(final String response, final ApiClient.RequestMetrics metrics) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (subBtn != null) stopButtonSpinner(subBtn);
                                hideNpLoading();
                                onConnectionSuccess();
                                try {
                                    JSONObject json = new JSONObject(response);
                                    updateNowPlayingFromJson(json, metrics);
                                } catch (Exception e) {}
                                handler.removeCallbacks(pollSpotify);
                                handler.postDelayed(pollSpotify, 2000);
                            }
                        });
                    }
                    @Override
                    public void onError(final String error, final ApiClient.RequestMetrics metrics) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (subBtn != null) stopButtonSpinner(subBtn);
                                hideNpLoading();
                                onConnectionFailure();
                                handler.removeCallbacks(pollSpotify);
                                handler.postDelayed(pollSpotify, 2000);
                            }
                        });
                    }
                });
            } else {
                hideNpLoading();
            }
        }
        
        if (index == 2) {
            loadLibrary();
        } else {
            LinearLayout libContainer = (LinearLayout) findViewById(R.id.library_content);
            if (libContainer != null) clearContainerViews(libContainer);
        }
        
        if (index == 3) {
            loadQueue();
        } else {
            LinearLayout queueContainer = (LinearLayout) findViewById(R.id.queue_content);
            if (queueContainer != null) clearContainerViews(queueContainer);
        }
        
        if (index != 1) {
            LinearLayout searchContainer = (LinearLayout) findViewById(R.id.search_results);
            if (searchContainer != null) clearContainerViews(searchContainer);
        } else {
            LinearLayout searchContainer = (LinearLayout) findViewById(R.id.search_results);
            if (searchContainer != null && searchContainer.getChildCount() == 0 && lastSearchResponseJson != null) {
                if (!searchNavStack.isEmpty()) {
                    CollectionNavEntry top = searchNavStack.get(searchNavStack.size() - 1);
                    openSearchCollection(top.uri, top.name, top.type, top.offset, false);
                } else {
                    renderSearchResults(lastSearchResponseJson);
                }
            }
        }
        
        if (index == 4) {
            refreshLyricsOnOpen();
        }
    }

    private void setupMusicControls() {
        ((Button) findViewById(R.id.btn_play_pause)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sendCommand((Button) v, "/api/command/spotify_play_pause"); }
        });
        ((Button) findViewById(R.id.btn_next)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sendCommand((Button) v, "/api/command/spotify_next"); }
        });
        ((Button) findViewById(R.id.btn_prev)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sendCommand((Button) v, "/api/command/spotify_prev"); }
        });
        ((Button) findViewById(R.id.btn_seek_fwd)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pulseButtonSpinnerBriefly((Button) v, 350); seekTo(15000, false); }
        });
        ((Button) findViewById(R.id.btn_seek_back)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pulseButtonSpinnerBriefly((Button) v, 350); seekTo(-15000, false); }
        });
        final Button btnNpLike = (Button) findViewById(R.id.btn_np_like);
        if (btnNpLike != null) {
            btnNpLike.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (!currentNpUri.isEmpty()) {
                        isLiked = !isLiked;
                        btnNpLike.setText("Like: " + (isLiked ? "YES" : "NO"));
                        btnNpLike.setTextColor(isLiked ? 0xFF00d4ff : 0xFFffffff);
                        if (isLiked) {
                            sendCommand(btnNpLike, "/api/spotify/library/add?uri=" + java.net.URLEncoder.encode(currentNpUri));
                        } else {
                            sendCommand(btnNpLike, "/api/spotify/library/remove?uri=" + java.net.URLEncoder.encode(currentNpUri));
                        }
                    }
                }
            });
        }
        ((Button) findViewById(R.id.btn_np_playlist)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!currentNpUri.isEmpty()) {
                    showPlaylistSelector(currentNpUri);
                }
            }
        });
        if (seekBarVolume != null) {
            seekBarVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser && volLabel != null) {
                        volLabel.setText(progress + "%");
                    }
                }
                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                    isTrackingVolume = true;
                }
                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    isTrackingVolume = false;
                    if (api != null) api.get("/api/volume/set?vol=" + seekBar.getProgress(), null);
                }
            });

            final Button btnVolDown = (Button) findViewById(R.id.btn_vol_down);
            if (btnVolDown != null) {
                btnVolDown.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        int current = seekBarVolume.getProgress();
                        int newVol = Math.max(0, current - 5);
                        seekBarVolume.setProgress(newVol);
                        if (volLabel != null) volLabel.setText(newVol + "%");
                        if (api != null) {
                            startButtonSpinner(btnVolDown);
                            api.get("/api/volume/set?vol=" + newVol, new ApiClient.Callback() {
                                @Override public void onSuccess(String r) { stopButtonSpinner(btnVolDown); }
                                @Override public void onError(String e) { stopButtonSpinner(btnVolDown); }
                            });
                        }
                    }
                });
            }

            final Button btnVolUp = (Button) findViewById(R.id.btn_vol_up);
            if (btnVolUp != null) {
                btnVolUp.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        int current = seekBarVolume.getProgress();
                        int newVol = Math.min(100, current + 5);
                        seekBarVolume.setProgress(newVol);
                        if (volLabel != null) volLabel.setText(newVol + "%");
                        if (api != null) {
                            startButtonSpinner(btnVolUp);
                            api.get("/api/volume/set?vol=" + newVol, new ApiClient.Callback() {
                                @Override public void onSuccess(String r) { stopButtonSpinner(btnVolUp); }
                                @Override public void onError(String e) { stopButtonSpinner(btnVolUp); }
                            });
                        }
                    }
                });
            }
        }
        
        // Shuffle button
        final Button btnShuffle = (Button) findViewById(R.id.btn_shuffle);
        if (btnShuffle != null) {
            btnShuffle.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    shuffleOn = !shuffleOn;
                    btnShuffle.setText("Shuffle: " + (shuffleOn ? "ON" : "OFF"));
                    btnShuffle.setTextColor(shuffleOn ? 0xFF00d4ff : 0xFFffffff);
                    startButtonSpinner(btnShuffle);
                    beginTask(true);
                    api.get("/api/spotify/shuffle?state=" + (shuffleOn ? "true" : "false"), new ApiClient.Callback() {
                        @Override public void onSuccess(String r) { stopButtonSpinner(btnShuffle); endTask(2000); showToast("Shuffle " + (shuffleOn ? "ON" : "OFF"), true); }
                        @Override public void onError(String error) { stopButtonSpinner(btnShuffle); endTask(2000); showToast("Shuffle failed", false); }
                    });
                }
            });
        }
        
        // Repeat button (cycles: off -> context -> track -> off)
        final Button btnRepeat = (Button) findViewById(R.id.btn_repeat);
        if (btnRepeat != null) {
            btnRepeat.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (repeatState.equals("off")) repeatState = "context";
                    else if (repeatState.equals("context")) repeatState = "track";
                    else repeatState = "off";
                    String label = "OFF";
                    if (repeatState.equals("context")) label = "ALL";
                    if (repeatState.equals("track")) label = "ONE";
                    btnRepeat.setText("Repeat: " + label);
                    btnRepeat.setTextColor(repeatState.equals("off") ? 0xFFffffff : 0xFF00d4ff);
                    final String st = repeatState;
                    startButtonSpinner(btnRepeat);
                    beginTask(true);
                    api.get("/api/spotify/repeat?state=" + st, new ApiClient.Callback() {
                        @Override public void onSuccess(String r) { stopButtonSpinner(btnRepeat); endTask(2000); showToast("Repeat: " + st, true); }
                        @Override public void onError(String e) { stopButtonSpinner(btnRepeat); endTask(2000); showToast("Repeat failed", false); }
                    });
                }
            });
        }
        
        // Search setup
        Spinner typeSpinner = (Spinner) findViewById(R.id.search_type_spinner);
        String[] types = new String[]{"track", "album", "artist", "playlist"};
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, R.layout.spinner_item, types);
        adapter.setDropDownViewResource(R.layout.spinner_dropdown_item);
        typeSpinner.setAdapter(adapter);
        
        ((Button) findViewById(R.id.btn_search)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                EditText input = (EditText) findViewById(R.id.search_input);
                EditText limitInput = (EditText) findViewById(R.id.search_limit);
                Spinner sp = (Spinner) findViewById(R.id.search_type_spinner);
                String q = input.getText().toString();
                String l = limitInput.getText().toString();
                if (l.isEmpty()) l = "10";
                String t = sp.getSelectedItem().toString();
                if (!q.isEmpty()) {
                    searchNavStack.clear();
                    final int loadId = startLoading("Searching...");
                    api.get("/api/spotify/search?q=" + java.net.URLEncoder.encode(q) + "&type=" + t + "&limit=" + l, new ApiClient.Callback() {
                        @Override public void onSuccess(String response) {
                            stopLoading(loadId);
                            lastSearchResponseJson = response;
                            renderSearchResults(response);
                        }
                        @Override public void onError(String error) {
                            stopLoading(loadId);
                            showToast("Search failed", false);
                        }
                    });
                }
            }
        });
    }

    private String formatMediaSubLabel(String rawType, String ownerOrArtist, String extraDetail) {
        String safeType = (rawType == null || rawType.trim().isEmpty()) ? "playlist" : rawType.trim().toLowerCase();
        String displayType = safeType.substring(0, 1).toUpperCase() + safeType.substring(1);
        String detail = ownerOrArtist != null ? ownerOrArtist.trim() : "";
        String extra = extraDetail != null ? extraDetail.trim() : "";
        if ("playlist".equals(safeType)) {
            return detail.isEmpty() ? displayType : (displayType + "  •  Owner: " + detail);
        }
        StringBuilder sb = new StringBuilder(displayType);
        if (!detail.isEmpty()) {
            sb.append("  •  ").append(detail);
        }
        if (!extra.isEmpty() && !extra.equalsIgnoreCase(detail)) {
            sb.append("  •  ").append(extra);
        }
        return sb.toString();
    }

    private void attachArtworkThumbnail(LinearLayout row, final String artUri, final String directImgUrl, final boolean isFolderPlaceholder) {
        if (!prefs.getBoolean("show_album_art", true)) return;

        final RelativeLayout artContainer = new RelativeLayout(MainActivity.this);
        artContainer.setLayoutParams(new LinearLayout.LayoutParams(100, 100));
        artContainer.setPadding(0, 0, 15, 0);
        row.addView(artContainer);

        final ImageView img = new ImageView(MainActivity.this);
        img.setLayoutParams(new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.FILL_PARENT, RelativeLayout.LayoutParams.FILL_PARENT));
        artContainer.addView(img);

        final ProgressBar pb = new ProgressBar(MainActivity.this);
        RelativeLayout.LayoutParams pbParams = new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.WRAP_CONTENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
        pbParams.addRule(RelativeLayout.CENTER_IN_PARENT);
        pb.setLayoutParams(pbParams);
        pb.setVisibility(View.GONE);
        artContainer.addView(pb);

        final LinearLayout errLayout = new LinearLayout(MainActivity.this);
        errLayout.setOrientation(LinearLayout.VERTICAL);
        errLayout.setGravity(android.view.Gravity.CENTER);
        RelativeLayout.LayoutParams errParams = new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.WRAP_CONTENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
        errParams.addRule(RelativeLayout.CENTER_IN_PARENT);
        errLayout.setLayoutParams(errParams);
        errLayout.setVisibility(View.GONE);

        final TextView errText = new TextView(MainActivity.this);
        errText.setTextColor(0xFFFFFFFF);
        errText.setTextSize(10);
        errText.setGravity(android.view.Gravity.CENTER);
        errLayout.addView(errText);

        final Button retryBtn = new Button(MainActivity.this);
        retryBtn.setText("Retry");
        retryBtn.setTextSize(10);
        retryBtn.setPadding(2, 2, 2, 2);
        styleDynamicButton(retryBtn);
        errLayout.addView(retryBtn);

        artContainer.addView(errLayout);

        final Runnable fetchImage = new Runnable() {
            private void showError(String msg) {
                pb.setVisibility(View.GONE);
                img.setImageResource(R.drawable.ic_error);
                errText.setText(msg);
                errLayout.setVisibility(View.VISIBLE);
            }

            private void loadUrl(final String rawUrl) {
                final String imgUrl = rawUrl != null ? rawUrl.replace("https://", "http://").trim() : "";
                if (imgUrl.isEmpty()) {
                    showError("URL missing");
                    return;
                }
                img.setTag(imgUrl);
                Bitmap cached = bitmapCache.get(imgUrl);
                if (cached != null) {
                    pb.setVisibility(View.GONE);
                    img.setImageBitmap(cached);
                    return;
                }
                pb.setVisibility(View.VISIBLE);
                new AsyncTask<Void, Void, Bitmap>() {
                    @Override protected Bitmap doInBackground(Void... voids) {
                        return downloadAndDecodeBitmap(imgUrl, 100, 100, false);
                    }
                    @Override protected void onPostExecute(Bitmap b) {
                        pb.setVisibility(View.GONE);
                        if (b != null) {
                            bitmapCache.put(imgUrl, b);
                            if (imgUrl.equals(img.getTag())) {
                                img.setImageBitmap(b);
                            }
                        } else if (imgUrl.equals(img.getTag())) {
                            showError("Download failed");
                        }
                    }
                }.execute();
            }

            @Override
            public void run() {
                img.setTag(null);
                img.setImageBitmap(null);
                errLayout.setVisibility(View.GONE);

                if (isFolderPlaceholder) {
                    pb.setVisibility(View.GONE);
                    img.setImageResource(R.drawable.ic_folder);
                    return;
                }
                if (directImgUrl != null && !directImgUrl.trim().isEmpty()) {
                    loadUrl(directImgUrl);
                    return;
                }
                if (artUri == null || artUri.isEmpty() || api == null) {
                    showError("URL missing");
                    return;
                }

                pb.setVisibility(View.VISIBLE);
                api.get("/api/proxy_art?uri=" + java.net.URLEncoder.encode(artUri), new ApiClient.Callback() {
                    @Override public void onSuccess(String response) {
                        try {
                            JSONObject j = new JSONObject(response);
                            loadUrl(j.optString("thumbnail_url", ""));
                        } catch (Exception e) {
                            showError("URL missing");
                        }
                    }
                    @Override public void onError(String error) {
                        showError("URL missing");
                    }
                });
            }
        };

        retryBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { fetchImage.run(); }
        });
        fetchImage.run();
    }

    private void renderSearchResults(String jsonStr) {
        LinearLayout container = (LinearLayout) findViewById(R.id.search_results);
        if (container == null) return;
        clearContainerViews(container);
        try {
            JSONObject json = new JSONObject(jsonStr);
            JSONArray items = json.optJSONArray("items");
            if (items == null || items.length() == 0) {
                TextView emptyTv = new TextView(MainActivity.this);
                emptyTv.setText("No results found");
                emptyTv.setTextColor(0xFF8892b0);
                emptyTv.setTextSize(16);
                emptyTv.setPadding(16, 30, 16, 30);
                container.addView(emptyTv);
                return;
            }
            for (int i = 0; i < items.length(); i++) {
                final JSONObject item = items.getJSONObject(i);
                final String uri = item.optString("uri", "");
                final String itemName = item.optString("name", "Unknown");
                final String rawType = item.optString("type", "track");
                final String type = rawType != null ? rawType.trim().toLowerCase() : "track";
                final String itemImg = item.optString("image", "");
                final String itemOwner = item.optString("owner", "");
                final String itemArtist = item.optString("artist", "");
                final String itemAlbum = item.optString("album", "");
                final boolean canBrowseSongs = "album".equals(type) || "artist".equals(type) || "playlist".equals(type);

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(10, 15, 10, 15);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);

                attachArtworkThumbnail(row, uri, itemImg, false);

                // Text (Middle - matching Library layout & typography)
                LinearLayout textCol = new LinearLayout(MainActivity.this);
                textCol.setOrientation(LinearLayout.VERTICAL);
                textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

                TextView tvName = new TextView(MainActivity.this);
                tvName.setText(itemName);
                boolean isActiveItem = (!uri.isEmpty()) && (
                    ("track".equals(type) && uri.equals(currentNpUri)) ||
                    (!"track".equals(type) && uri.equals(currentContextUri))
                );
                if (isActiveItem) {
                    tvName.setTextColor(0xFF00FFaa);
                    tvName.setTypeface(null, android.graphics.Typeface.BOLD);
                } else {
                    tvName.setTextColor(0xFFFFFFFF);
                    tvName.setTypeface(null, android.graphics.Typeface.NORMAL);
                }
                tvName.setTextSize(18);
                tvName.setSingleLine(true);
                tvName.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(tvName);

                TextView tvSub = new TextView(MainActivity.this);
                String ownerOrArtist = "playlist".equals(type)
                    ? (!itemOwner.isEmpty() ? itemOwner : itemArtist)
                    : itemArtist;
                tvSub.setText(formatMediaSubLabel(type, ownerOrArtist, "track".equals(type) ? itemAlbum : ""));
                tvSub.setTextSize(14);
                tvSub.setTextColor(0xFF8892b0);
                tvSub.setSingleLine(true);
                tvSub.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(tvSub);

                if (canBrowseSongs && !uri.isEmpty()) {
                    textCol.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            openSearchCollection(uri, itemName, type, 0, true);
                        }
                    });
                }

                row.addView(textCol);

                // Buttons (Right - matching Library controls for browseable collections)
                LinearLayout btns = new LinearLayout(MainActivity.this);
                btns.setOrientation(LinearLayout.HORIZONTAL);

                if (!uri.isEmpty()) {
                    if (canBrowseSongs) {
                        Button songsBtn = new Button(MainActivity.this);
                        songsBtn.setText("Songs");
                        styleDynamicButton(songsBtn);
                        songsBtn.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                openSearchCollection(uri, itemName, type, 0, true);
                            }
                        });
                        btns.addView(songsBtn);
                    }

                    Button playBtn = new Button(MainActivity.this);
                    playBtn.setText("Play");
                    styleDynamicButton(playBtn);
                    playBtn.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if ("track".equals(type)) {
                                currentContextUri = "";
                                if (npContext != null) npContext.setVisibility(View.GONE);
                            }
                            sendCommand("/api/spotify/play?uri=" + java.net.URLEncoder.encode(uri));
                        }
                    });
                    btns.addView(playBtn);

                    if ("track".equals(type)) {
                        Button queueBtn = new Button(MainActivity.this);
                        queueBtn.setText("Queue");
                        styleDynamicButton(queueBtn);
                        queueBtn.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                sendCommand("/api/spotify/queue/add?uri=" + java.net.URLEncoder.encode(uri));
                            }
                        });
                        btns.addView(queueBtn);
                    }

                    Button libBtn = new Button(MainActivity.this);
                    libBtn.setText(canBrowseSongs ? "Add to Library" : "Like");
                    styleDynamicButton(libBtn);
                    libBtn.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            sendCommand("/api/spotify/library/add?uri=" + java.net.URLEncoder.encode(uri));
                        }
                    });
                    btns.addView(libBtn);

                    if ("track".equals(type)) {
                        Button playlistBtn = new Button(MainActivity.this);
                        playlistBtn.setText("Add to Playlist");
                        styleDynamicButton(playlistBtn);
                        playlistBtn.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) { showPlaylistSelector(uri); }
                        });
                        btns.addView(playlistBtn);
                    }
                }

                row.addView(btns);
                container.addView(row);
            }
        } catch (Exception e) {}
    }

    private void loadLibrary() {
        final int loadId = startLoading("Loading Library...");
        api.get("/api/spotify/library/hierarchy", new ApiClient.Callback() {
            @Override public void onSuccess(String response) {
                stopLoading(loadId);
                try {
                    JSONObject json = new JSONObject(response);
                    cachedLibraryItems = json.optJSONArray("items");
                    currentLibraryFolderUri = null;
                    renderLibraryFolder();
                } catch (Exception e) {}
            }
            @Override public void onError(String error) {
                stopLoading(loadId);
                showToast("Failed to load library", false);
            }
        });
    }

    private java.util.Set<String> expandedFolders = new java.util.HashSet<>();

    private boolean isItemVisible(String parentUri) {
        if (parentUri == null || parentUri.isEmpty()) return true;
        if (!expandedFolders.contains(parentUri)) return false;
        // Check parent's parent
        try {
            for (int i = 0; i < cachedLibraryItems.length(); i++) {
                JSONObject p = cachedLibraryItems.getJSONObject(i);
                if (parentUri.equals(p.optString("uri", ""))) {
                    return isItemVisible(p.optString("parent_uri", null));
                }
            }
        } catch (Exception e) {}
        return true;
    }

    private String getFolderArtUri(String folderUri) {
        try {
            for (int i = 0; i < cachedLibraryItems.length(); i++) {
                JSONObject item = cachedLibraryItems.getJSONObject(i);
                if (folderUri.equals(item.optString("parent_uri", null))) {
                    if (item.optString("type", "playlist").equals("playlist")) {
                        return item.optString("uri", "");
                    } else {
                        String childArt = getFolderArtUri(item.optString("uri", ""));
                        if (childArt != null) return childArt;
                    }
                }
            }
        } catch (Exception e) {}
        return null;
    }

    private void showCreatePlaylistDialog() {
        LinearLayout layout = new LinearLayout(MainActivity.this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 16, 24, 16);

        final EditText nameInput = new EditText(MainActivity.this);
        nameInput.setHint("Playlist Name");
        nameInput.setSingleLine(true);
        layout.addView(nameInput);

        final EditText descInput = new EditText(MainActivity.this);
        descInput.setHint("Description (optional)");
        descInput.setSingleLine(true);
        layout.addView(descInput);

        new AlertDialog.Builder(MainActivity.this)
            .setTitle("Create New Playlist")
            .setView(layout)
            .setPositiveButton("Create", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    String name = nameInput.getText().toString().trim();
                    String desc = descInput.getText().toString().trim();
                    if (name.length() == 0) {
                        showToast("Please enter a playlist name", false);
                        return;
                    }
                    final int loadId = startLoading("Creating playlist...");
                    String url = "/api/spotify/playlist/create?name=" + java.net.URLEncoder.encode(name)
                        + "&description=" + java.net.URLEncoder.encode(desc);
                    api.get(url, new ApiClient.Callback() {
                        @Override
                        public void onSuccess(String response) {
                            stopLoading(loadId);
                            showToast("Playlist created!", true);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    loadLibrary();
                                }
                            });
                        }
                        @Override
                        public void onError(String error) {
                            stopLoading(loadId);
                            showToast("Failed to create playlist", false);
                        }
                    });
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void openSearchCollection(final String uri, final String fallbackName, final String itemType, final int offset, final boolean pushNav) {
        if (api == null || uri == null || uri.isEmpty()) return;
        final int limit = 50;
        final int loadId = startLoading("Loading songs...");
        String url = "/api/spotify/collection/get?uri=" + java.net.URLEncoder.encode(uri)
            + "&name=" + java.net.URLEncoder.encode(fallbackName != null ? fallbackName : "")
            + "&limit=" + limit + "&offset=" + offset;
        api.get(url, new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                stopLoading(loadId);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (pushNav) {
                            searchNavStack.add(new CollectionNavEntry(uri, fallbackName, itemType, offset));
                        } else if (!searchNavStack.isEmpty()) {
                            CollectionNavEntry top = searchNavStack.get(searchNavStack.size() - 1);
                            if (uri.equals(top.uri)) {
                                top.offset = offset;
                            }
                        }
                        renderCollectionTracksView(R.id.search_results, uri, fallbackName, itemType, offset, limit, response, true);
                    }
                });
            }
            @Override
            public void onError(String error) {
                stopLoading(loadId);
                showToast("Failed to load songs", false);
            }
        });
    }

    private void navigateBackInSearch() {
        if (!searchNavStack.isEmpty()) {
            searchNavStack.remove(searchNavStack.size() - 1);
        }
        if (!searchNavStack.isEmpty()) {
            CollectionNavEntry prev = searchNavStack.get(searchNavStack.size() - 1);
            openSearchCollection(prev.uri, prev.name, prev.type, prev.offset, false);
        } else if (lastSearchResponseJson != null) {
            renderSearchResults(lastSearchResponseJson);
        } else {
            LinearLayout container = (LinearLayout) findViewById(R.id.search_results);
            if (container != null) clearContainerViews(container);
        }
    }

    private void openPlaylistTracks(final String playlistUri, final String fallbackName, final int offset) {
        final int limit = 50;
        final int loadId = startLoading("Loading playlist tracks...");
        String url = "/api/spotify/playlist/get?uri=" + java.net.URLEncoder.encode(playlistUri)
            + "&limit=" + limit + "&offset=" + offset;
        api.get(url, new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                stopLoading(loadId);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        renderCollectionTracksView(R.id.library_content, playlistUri, fallbackName, "playlist", offset, limit, response, false);
                    }
                });
            }
            @Override
            public void onError(String error) {
                stopLoading(loadId);
                showToast("Failed to load playlist songs", false);
            }
        });
    }

    private void renderCollectionTracksView(
            final int targetContainerId,
            final String collectionUri,
            final String fallbackName,
            final String fallbackType,
            final int offset,
            final int limit,
            String jsonStr,
            final boolean isSearchMode) {
        LinearLayout container = (LinearLayout) findViewById(targetContainerId);
        if (container == null) return;
        clearContainerViews(container);

        try {
            JSONObject data = new JSONObject(jsonStr);
            if (data.has("error") && !data.has("tracks") && !data.has("albums")) {
                showToast("Error: " + data.optString("error"), false);
                if (isSearchMode) {
                    navigateBackInSearch();
                } else {
                    renderLibraryFolder();
                }
                return;
            }

            final String itemType = data.optString("type", fallbackType != null ? fallbackType : "playlist").toLowerCase();
            final String itemName = data.optString("name", fallbackName != null ? fallbackName : "Songs");
            final String subCreator = data.optString("artist", data.optString("owner", ""));
            final int totalTracks = data.optInt("track_count", 0);
            JSONArray tracks = data.optJSONArray("tracks");
            if (tracks == null) tracks = new JSONArray();
            JSONArray albums = data.optJSONArray("albums");

            // Header Row: Back Button + Title/Subtitle + Play Context Button
            LinearLayout headerRow = new LinearLayout(MainActivity.this);
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setPadding(10, 14, 10, 14);
            headerRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

            Button backBtn = new Button(MainActivity.this);
            if (isSearchMode) {
                if (searchNavStack.size() > 1) {
                    CollectionNavEntry prev = searchNavStack.get(searchNavStack.size() - 2);
                    String prevName = prev.name != null && prev.name.length() > 18 ? prev.name.substring(0, 18) + "..." : prev.name;
                    backBtn.setText("< Back to " + (prevName != null && !prevName.isEmpty() ? prevName : "Previous"));
                } else {
                    backBtn.setText("< Back to Search");
                }
            } else {
                backBtn.setText("< Back to Library");
            }
            styleDynamicButton(backBtn);
            backBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (isSearchMode) {
                        navigateBackInSearch();
                    } else {
                        renderLibraryFolder();
                    }
                }
            });
            headerRow.addView(backBtn);

            LinearLayout titleCol = new LinearLayout(MainActivity.this);
            titleCol.setOrientation(LinearLayout.VERTICAL);
            titleCol.setPadding(12, 0, 12, 0);
            titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

            TextView titleTv = new TextView(MainActivity.this);
            if ("artist".equals(itemType)) {
                titleTv.setText(itemName + " (Top Songs)");
            } else {
                titleTv.setText(itemName + " (" + totalTracks + " songs)");
            }
            titleTv.setTextSize(18);
            titleTv.setTextColor(0xFF00d4ff);
            titleTv.setTypeface(null, android.graphics.Typeface.BOLD);
            titleTv.setSingleLine(true);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            titleCol.addView(titleTv);

            if (!subCreator.isEmpty() || !"playlist".equals(itemType)) {
                TextView subHeaderTv = new TextView(MainActivity.this);
                subHeaderTv.setText(formatMediaSubLabel(itemType, subCreator, ""));
                subHeaderTv.setTextSize(13);
                subHeaderTv.setTextColor(0xFF8892b0);
                subHeaderTv.setSingleLine(true);
                subHeaderTv.setEllipsize(TextUtils.TruncateAt.END);
                titleCol.addView(subHeaderTv);
            }
            headerRow.addView(titleCol);

            Button playAllBtn = new Button(MainActivity.this);
            if ("album".equals(itemType)) playAllBtn.setText("Play Album");
            else if ("artist".equals(itemType)) playAllBtn.setText("Play Artist");
            else playAllBtn.setText("Play Playlist");
            styleDynamicButton(playAllBtn);
            playAllBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    sendCommand("/api/spotify/play?uri=" + java.net.URLEncoder.encode(collectionUri));
                }
            });
            headerRow.addView(playAllBtn);

            if (isSearchMode) {
                Button saveCollectionBtn = new Button(MainActivity.this);
                saveCollectionBtn.setText("Add to Library");
                styleDynamicButton(saveCollectionBtn);
                saveCollectionBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        sendCommand("/api/spotify/library/add?uri=" + java.net.URLEncoder.encode(collectionUri));
                    }
                });
                headerRow.addView(saveCollectionBtn);
            }
            container.addView(headerRow);

            // Pagination Bar if totalTracks > limit or offset > 0
            if (totalTracks > limit || offset > 0) {
                LinearLayout pageRow = new LinearLayout(MainActivity.this);
                pageRow.setOrientation(LinearLayout.HORIZONTAL);
                pageRow.setPadding(10, 6, 10, 12);
                pageRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

                Button prevBtn = new Button(MainActivity.this);
                prevBtn.setText("< Prev " + limit);
                styleDynamicButton(prevBtn);
                prevBtn.setEnabled(offset > 0);
                prevBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int prevOffset = Math.max(0, offset - limit);
                        if (isSearchMode) {
                            openSearchCollection(collectionUri, itemName, itemType, prevOffset, false);
                        } else {
                            openPlaylistTracks(collectionUri, itemName, prevOffset);
                        }
                    }
                });
                pageRow.addView(prevBtn);

                int startNum = totalTracks > 0 ? (offset + 1) : 0;
                int endNum = Math.min(offset + tracks.length(), totalTracks > 0 ? totalTracks : offset + tracks.length());
                TextView pageInfo = new TextView(MainActivity.this);
                pageInfo.setText("Showing " + startNum + " - " + endNum + " of " + totalTracks);
                pageInfo.setTextColor(0xFF8892b0);
                pageInfo.setTextSize(14);
                pageInfo.setGravity(android.view.Gravity.CENTER);
                pageInfo.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
                pageRow.addView(pageInfo);

                Button nextBtn = new Button(MainActivity.this);
                nextBtn.setText("Next " + limit + " >");
                styleDynamicButton(nextBtn);
                nextBtn.setEnabled(offset + limit < totalTracks);
                nextBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int nextOffset = offset + limit;
                        if (isSearchMode) {
                            openSearchCollection(collectionUri, itemName, itemType, nextOffset, false);
                        } else {
                            openPlaylistTracks(collectionUri, itemName, nextOffset);
                        }
                    }
                });
                pageRow.addView(nextBtn);
                container.addView(pageRow);
            }

            if ("artist".equals(itemType) && tracks.length() > 0) {
                TextView secHdr = new TextView(MainActivity.this);
                secHdr.setText("Popular Songs");
                secHdr.setTextColor(0xFF00d4ff);
                secHdr.setTextSize(16);
                secHdr.setTypeface(null, android.graphics.Typeface.BOLD);
                secHdr.setPadding(10, 10, 10, 6);
                container.addView(secHdr);
            }

            final boolean isLikedCollection = "spotify:collection:tracks".equals(collectionUri) || collectionUri.endsWith(":collection");

            for (int i = 0; i < tracks.length(); i++) {
                final JSONObject tr = tracks.getJSONObject(i);
                final String trackUri = tr.optString("uri", "");
                final String trackName = tr.optString("name", "Unknown");
                final String trackArtist = tr.optString("artist", "");
                final String trackAlbum = tr.optString("album", "");
                final String trackImg = tr.optString("image", "");
                final int pos = tr.optInt("position", offset + i);

                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(10, 15, 10, 15);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);

                attachArtworkThumbnail(row, trackUri, trackImg, false);

                TextView num = new TextView(MainActivity.this);
                num.setText((pos + 1) + ". ");
                num.setTextColor(0xFF8892b0);
                num.setTextSize(16);
                row.addView(num);

                LinearLayout textCol = new LinearLayout(MainActivity.this);
                textCol.setOrientation(LinearLayout.VERTICAL);
                textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

                TextView tvTitle = new TextView(MainActivity.this);
                tvTitle.setText(trackName);
                tvTitle.setTextSize(16);
                if (!trackUri.isEmpty() && trackUri.equals(currentNpUri)) {
                    tvTitle.setTextColor(0xFF00FFaa);
                    tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
                } else {
                    tvTitle.setTextColor(0xFFFFFFFF);
                    tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
                }
                tvTitle.setSingleLine(true);
                tvTitle.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(tvTitle);

                TextView tvSub = new TextView(MainActivity.this);
                String subText = trackArtist;
                if (trackAlbum != null && trackAlbum.length() > 0) {
                    subText = subText.length() > 0 ? (subText + "  •  " + trackAlbum) : trackAlbum;
                }
                tvSub.setText(subText);
                tvSub.setTextSize(13);
                tvSub.setTextColor(0xFF8892b0);
                tvSub.setSingleLine(true);
                tvSub.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(tvSub);

                row.addView(textCol);

                LinearLayout btns = new LinearLayout(MainActivity.this);
                btns.setOrientation(LinearLayout.HORIZONTAL);

                // Play Song button (plays song directly without claiming playlist/album context)
                Button playSongBtn = new Button(MainActivity.this);
                playSongBtn.setText("Play");
                styleDynamicButton(playSongBtn);
                playSongBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        currentContextUri = "";
                        if (npContext != null) npContext.setVisibility(View.GONE);
                        sendCommand("/api/spotify/play?uri=" + java.net.URLEncoder.encode(trackUri));
                    }
                });
                btns.addView(playSongBtn);

                // Queue Song button
                Button queueSongBtn = new Button(MainActivity.this);
                queueSongBtn.setText("Queue");
                styleDynamicButton(queueSongBtn);
                queueSongBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        sendCommand("/api/spotify/queue/add?uri=" + java.net.URLEncoder.encode(trackUri));
                    }
                });
                btns.addView(queueSongBtn);

                if (isSearchMode) {
                    Button likeSongBtn = new Button(MainActivity.this);
                    likeSongBtn.setText("Like");
                    styleDynamicButton(likeSongBtn);
                    likeSongBtn.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            sendCommand("/api/spotify/library/add?uri=" + java.net.URLEncoder.encode(trackUri));
                        }
                    });
                    btns.addView(likeSongBtn);

                    Button addPlBtn = new Button(MainActivity.this);
                    addPlBtn.setText("Add to Playlist");
                    styleDynamicButton(addPlBtn);
                    addPlBtn.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            showPlaylistSelector(trackUri);
                        }
                    });
                    btns.addView(addPlBtn);
                } else {
                    Button remSongBtn = new Button(MainActivity.this);
                    remSongBtn.setText(isLikedCollection ? "Unlike" : "Remove");
                    styleDynamicButton(remSongBtn);
                    remSongBtn.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            String remUrl;
                            if (isLikedCollection) {
                                remUrl = "/api/spotify/library/remove?uri=" + java.net.URLEncoder.encode(trackUri);
                            } else {
                                remUrl = "/api/spotify/playlist/remove?playlist_uri=" + java.net.URLEncoder.encode(collectionUri)
                                    + "&positions=" + pos;
                            }
                            final int remLoad = startLoading("Removing track...");
                            api.get(remUrl, new ApiClient.Callback() {
                                @Override
                                public void onSuccess(String r) {
                                    stopLoading(remLoad);
                                    showToast("Removed " + trackName, true);
                                    openPlaylistTracks(collectionUri, itemName, offset);
                                }
                                @Override
                                public void onError(String e) {
                                    stopLoading(remLoad);
                                    showToast("Failed to remove track", false);
                                }
                            });
                        }
                    });
                    btns.addView(remSongBtn);
                }

                row.addView(btns);
                container.addView(row);
            }

            // For Artist views, also display their Albums / Singles / Compilations in Library row format
            if ("artist".equals(itemType) && albums != null && albums.length() > 0) {
                TextView albHdr = new TextView(MainActivity.this);
                albHdr.setText("Albums & Releases");
                albHdr.setTextColor(0xFF00d4ff);
                albHdr.setTextSize(16);
                albHdr.setTypeface(null, android.graphics.Typeface.BOLD);
                albHdr.setPadding(10, 20, 10, 8);
                container.addView(albHdr);

                for (int j = 0; j < albums.length(); j++) {
                    final JSONObject alb = albums.getJSONObject(j);
                    final String aUri = alb.optString("uri", "");
                    final String aName = alb.optString("name", "Unknown Album");
                    final String aArtist = alb.optString("artist", itemName);
                    final String aYear = alb.optString("year", "");
                    final String aType = alb.optString("type", "album");
                    final String aImg = alb.optString("image", "");

                    LinearLayout aRow = new LinearLayout(MainActivity.this);
                    aRow.setOrientation(LinearLayout.HORIZONTAL);
                    aRow.setPadding(10, 15, 10, 15);
                    aRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

                    attachArtworkThumbnail(aRow, aUri, aImg, false);

                    LinearLayout aTextCol = new LinearLayout(MainActivity.this);
                    aTextCol.setOrientation(LinearLayout.VERTICAL);
                    aTextCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

                    TextView aTvName = new TextView(MainActivity.this);
                    aTvName.setText(aName);
                    if (!aUri.isEmpty() && aUri.equals(currentContextUri)) {
                        aTvName.setTextColor(0xFF00FFaa);
                        aTvName.setTypeface(null, android.graphics.Typeface.BOLD);
                    } else {
                        aTvName.setTextColor(0xFFFFFFFF);
                        aTvName.setTypeface(null, android.graphics.Typeface.NORMAL);
                    }
                    aTvName.setTextSize(18);
                    aTvName.setSingleLine(true);
                    aTvName.setEllipsize(TextUtils.TruncateAt.END);
                    aTextCol.addView(aTvName);

                    TextView aTvSub = new TextView(MainActivity.this);
                    aTvSub.setText(formatMediaSubLabel(aType, aArtist, aYear));
                    aTvSub.setTextSize(14);
                    aTvSub.setTextColor(0xFF8892b0);
                    aTvSub.setSingleLine(true);
                    aTvSub.setEllipsize(TextUtils.TruncateAt.END);
                    aTextCol.addView(aTvSub);

                    if (!aUri.isEmpty()) {
                        aTextCol.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                openSearchCollection(aUri, aName, "album", 0, true);
                            }
                        });
                    }
                    aRow.addView(aTextCol);

                    LinearLayout aBtns = new LinearLayout(MainActivity.this);
                    aBtns.setOrientation(LinearLayout.HORIZONTAL);

                    Button aSongsBtn = new Button(MainActivity.this);
                    aSongsBtn.setText("Songs");
                    styleDynamicButton(aSongsBtn);
                    aSongsBtn.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            openSearchCollection(aUri, aName, "album", 0, true);
                        }
                    });
                    aBtns.addView(aSongsBtn);

                    Button aPlayBtn = new Button(MainActivity.this);
                    aPlayBtn.setText("Play");
                    styleDynamicButton(aPlayBtn);
                    aPlayBtn.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            sendCommand("/api/spotify/play?uri=" + java.net.URLEncoder.encode(aUri));
                        }
                    });
                    aBtns.addView(aPlayBtn);

                    Button aLibBtn = new Button(MainActivity.this);
                    aLibBtn.setText("Add to Library");
                    styleDynamicButton(aLibBtn);
                    aLibBtn.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            sendCommand("/api/spotify/library/add?uri=" + java.net.URLEncoder.encode(aUri));
                        }
                    });
                    aBtns.addView(aLibBtn);

                    aRow.addView(aBtns);
                    container.addView(aRow);
                }
            }
        } catch (Exception e) {
            showToast("Failed to render songs", false);
        }
    }

    private void renderLibraryFolder() {
        if (cachedLibraryItems == null) return;
        LinearLayout container = (LinearLayout) findViewById(R.id.library_content);
        clearContainerViews(container);
        
        LinearLayout topActionsRow = new LinearLayout(MainActivity.this);
        topActionsRow.setOrientation(LinearLayout.HORIZONTAL);
        topActionsRow.setPadding(6, 6, 6, 12);
        topActionsRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

        Button createPlBtn = new Button(MainActivity.this);
        createPlBtn.setText("+ New Playlist");
        createPlBtn.setTextSize(17);
        createPlBtn.setPadding(16, 20, 16, 20);
        createPlBtn.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.FILL_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        styleDynamicButton(createPlBtn);
        createPlBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showCreatePlaylistDialog();
            }
        });
        topActionsRow.addView(createPlBtn);

        container.addView(topActionsRow);

        try {
            JSONArray itemsToRender = new JSONArray();
            boolean hasLiked = false;
            for (int k = 0; k < cachedLibraryItems.length(); k++) {
                JSONObject it = cachedLibraryItems.optJSONObject(k);
                if (it != null && ("spotify:collection:tracks".equals(it.optString("uri")) || it.optBoolean("is_liked", false))) {
                    hasLiked = true;
                    break;
                }
            }
            if (!hasLiked) {
                JSONObject likedObj = new JSONObject();
                likedObj.put("uri", "spotify:collection:tracks");
                likedObj.put("name", "Liked Songs");
                likedObj.put("type", "playlist");
                likedObj.put("depth", 1);
                likedObj.put("is_liked", true);
                itemsToRender.put(likedObj);
            }
            for (int k = 0; k < cachedLibraryItems.length(); k++) {
                itemsToRender.put(cachedLibraryItems.getJSONObject(k));
            }

            for (int i = 0; i < itemsToRender.length(); i++) {
                final JSONObject item = itemsToRender.getJSONObject(i);
                final String uri = item.optString("uri", "");
                final String parentUri = item.optString("parent_uri", null);
                final String type = item.optString("type", "playlist");
                final int depth = item.optInt("depth", 1);
                final boolean isLikedItem = item.optBoolean("is_liked", false) || "spotify:collection:tracks".equals(uri);
                
                if (!isItemVisible(parentUri)) continue;
                
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                int leftPadding = 10 + ((depth - 1) * 60);
                row.setPadding(leftPadding, 15, 10, 15);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                
                String artUriToLoad = item.optString("art_uri", uri);
                if (artUriToLoad == null || artUriToLoad.isEmpty()) artUriToLoad = uri;
                if (type.equals("folder")) {
                    artUriToLoad = getFolderArtUri(uri);
                    if (artUriToLoad == null) artUriToLoad = "";
                }
                
                if (prefs.getBoolean("show_album_art", true)) {
                    final RelativeLayout artContainer = new RelativeLayout(MainActivity.this);
                    artContainer.setLayoutParams(new LinearLayout.LayoutParams(100, 100));
                    artContainer.setPadding(0, 0, 15, 0);
                    row.addView(artContainer);
                    
                    final ImageView img = new ImageView(MainActivity.this);
                    img.setLayoutParams(new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.FILL_PARENT, RelativeLayout.LayoutParams.FILL_PARENT));
                    artContainer.addView(img);
                    
                    final ProgressBar pb = new ProgressBar(MainActivity.this);
                    RelativeLayout.LayoutParams pbParams = new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.WRAP_CONTENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
                    pbParams.addRule(RelativeLayout.CENTER_IN_PARENT);
                    pb.setLayoutParams(pbParams);
                    pb.setVisibility(View.GONE);
                    artContainer.addView(pb);
                    
                    final LinearLayout errLayout = new LinearLayout(MainActivity.this);
                    errLayout.setOrientation(LinearLayout.VERTICAL);
                    errLayout.setGravity(android.view.Gravity.CENTER);
                    RelativeLayout.LayoutParams errParams = new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.WRAP_CONTENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
                    errParams.addRule(RelativeLayout.CENTER_IN_PARENT);
                    errLayout.setLayoutParams(errParams);
                    errLayout.setVisibility(View.GONE);
                    
                    final TextView errText = new TextView(MainActivity.this);
                    errText.setTextColor(0xFFFFFFFF);
                    errText.setTextSize(10);
                    errText.setGravity(android.view.Gravity.CENTER);
                    errLayout.addView(errText);
                    
                    final Button retryBtn = new Button(MainActivity.this);
                    retryBtn.setText("Retry");
                    retryBtn.setTextSize(10);
                    retryBtn.setPadding(2, 2, 2, 2);
                    styleDynamicButton(retryBtn);
                    errLayout.addView(retryBtn);
                    
                    artContainer.addView(errLayout);
                    
                    final String finalArtUriToLoad = artUriToLoad;
                    
                    final Runnable fetchImage = new Runnable() {
                        @Override
                        public void run() {
                            img.setTag(null);
                            img.setImageBitmap(null);
                            errLayout.setVisibility(View.GONE);
                            
                            if (type.equals("folder") && finalArtUriToLoad.isEmpty()) {
                                pb.setVisibility(View.GONE);
                                img.setImageResource(R.drawable.ic_folder);
                                return;
                            }
                            
                            if (finalArtUriToLoad.isEmpty()) {
                                pb.setVisibility(View.GONE);
                                img.setImageResource(R.drawable.ic_error);
                                errText.setText("URL missing");
                                errLayout.setVisibility(View.VISIBLE);
                                return;
                            }
                            
                            pb.setVisibility(View.VISIBLE);
                            api.get("/api/proxy_art?uri=" + java.net.URLEncoder.encode(finalArtUriToLoad), new ApiClient.Callback() {
                                @Override public void onSuccess(String response) {
                                    try {
                                        JSONObject j = new JSONObject(response);
                                        final String imgUrl = j.optString("thumbnail_url", "");
                                        if (!imgUrl.isEmpty()) {
                                            img.setTag(imgUrl);
                                            Bitmap cached = bitmapCache.get(imgUrl);
                                            if (cached != null) {
                                                pb.setVisibility(View.GONE);
                                                img.setImageBitmap(cached);
                                                return;
                                            }
                                            new AsyncTask<Void, Void, Bitmap>() {
                                                @Override protected Bitmap doInBackground(Void... voids) {
                                                    return downloadAndDecodeBitmap(imgUrl, 100, 100, false);
                                                }
                                                @Override protected void onPostExecute(Bitmap b) {
                                                    pb.setVisibility(View.GONE);
                                                    if (b != null) {
                                                        bitmapCache.put(imgUrl, b);
                                                        if (imgUrl.equals(img.getTag())) {
                                                            img.setImageBitmap(b);
                                                        }
                                                    } else {
                                                        if (imgUrl.equals(img.getTag())) {
                                                            showError("Download failed");
                                                        }
                                                    }
                                                }
                                            }.execute();
                                        } else showError("URL missing");
                                    } catch (Exception e) { showError("URL missing"); }
                                }
                                @Override public void onError(String error) { showError("URL missing"); }
                                
                                private void showError(String msg) {
                                    pb.setVisibility(View.GONE);
                                    img.setImageResource(R.drawable.ic_error);
                                    errText.setText(msg);
                                    errLayout.setVisibility(View.VISIBLE);
                                }
                            });
                        }
                    };
                    
                    retryBtn.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { fetchImage.run(); }
                    });
                    
                    fetchImage.run();
                }
                
                LinearLayout textCol = new LinearLayout(MainActivity.this);
                textCol.setOrientation(LinearLayout.VERTICAL);
                textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

                final String itemName = item.optString("name", "Unknown");
                final String artUriForCheck = item.optString("art_uri", "");
                TextView tvName = new TextView(MainActivity.this);
                String namePrefix = "";
                if (type.equals("folder")) {
                    namePrefix = expandedFolders.contains(uri) ? "[Open] " : "[Folder] ";
                }
                tvName.setText(namePrefix + itemName);
                boolean isCurrentContext = (!uri.isEmpty() && uri.equals(currentContextUri))
                    || (!artUriForCheck.isEmpty() && artUriForCheck.equals(currentContextUri));
                if (isCurrentContext) {
                    tvName.setTextColor(0xFF00FFaa); // Glowing green-blue
                    tvName.setTypeface(null, android.graphics.Typeface.BOLD);
                } else {
                    tvName.setTextColor(type.equals("folder") ? 0xFF00d4ff : 0xFFFFFFFF);
                    tvName.setTypeface(null, android.graphics.Typeface.NORMAL);
                }
                tvName.setTextSize(18);
                tvName.setSingleLine(true);
                tvName.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(tvName);
                
                TextView tvArtist = new TextView(MainActivity.this);
                String rawType = (type == null || type.isEmpty()) ? "playlist" : type;
                String displayType = rawType.substring(0, 1).toUpperCase() + rawType.substring(1);
                String owner = item.optString("owner", "");
                if (owner == null || owner.isEmpty()) {
                    owner = item.optString("artist", "");
                }
                String subLabel = displayType;
                if (owner != null && !owner.isEmpty()) {
                    subLabel = displayType + "  •  Owner: " + owner;
                }
                tvArtist.setText(subLabel);
                tvArtist.setTextSize(14);
                tvArtist.setTextColor(0xFF8892b0);
                tvArtist.setSingleLine(true);
                tvArtist.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(tvArtist);

                if (!type.equals("folder") && !uri.isEmpty()) {
                    textCol.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            openPlaylistTracks(uri, itemName, 0);
                        }
                    });
                }
                
                row.addView(textCol);
                
                LinearLayout btns = new LinearLayout(MainActivity.this);
                btns.setOrientation(LinearLayout.HORIZONTAL);
                
                if (type.equals("folder")) {
                    Button openBtn = new Button(MainActivity.this);
                    openBtn.setText(expandedFolders.contains(uri) ? "Close folder" : "Open folder");
                    styleDynamicButton(openBtn);
                    openBtn.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if (expandedFolders.contains(uri)) expandedFolders.remove(uri);
                            else expandedFolders.add(uri);
                            renderLibraryFolder();
                        }
                    });
                    btns.addView(openBtn);
                }
                
                if (!uri.isEmpty()) {
                    if (!type.equals("folder")) {
                        Button songsBtn = new Button(MainActivity.this);
                        songsBtn.setText("Songs");
                        styleDynamicButton(songsBtn);
                        songsBtn.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                openPlaylistTracks(uri, itemName, 0);
                            }
                        });
                        btns.addView(songsBtn);
                    }

                    Button playBtn = new Button(MainActivity.this);
                    playBtn.setText("Play");
                    styleDynamicButton(playBtn);
                    playBtn.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            sendCommand("/api/spotify/play?uri=" + java.net.URLEncoder.encode(uri));
                        }
                    });
                    btns.addView(playBtn);
                    
                    if (!isLikedItem && !type.equals("folder")) {
                        Button removeBtn = new Button(MainActivity.this);
                        removeBtn.setText("Remove from library");
                        styleDynamicButton(removeBtn);
                        removeBtn.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                final int remLoadId = startLoading("Removing from Library...");
                                api.get("/api/spotify/library/remove?uri=" + java.net.URLEncoder.encode(uri), new ApiClient.Callback() {
                                    @Override public void onSuccess(String response) {
                                        stopLoading(remLoadId);
                                        runOnUiThread(new Runnable() {
                                            @Override public void run() { loadLibrary(); }
                                        });
                                    }
                                    @Override public void onError(String error) {
                                        stopLoading(remLoadId);
                                    }
                                });
                            }
                        });
                        btns.addView(removeBtn);
                    }
                }
                
                row.addView(btns);
                container.addView(row);
            }
        } catch (Exception e) {}
    }

    private void loadQueue() {
        final int loadId = startLoading("Loading Queue...");
        api.get("/api/spotify/queue", new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                stopLoading(loadId);
                LinearLayout container = (LinearLayout) findViewById(R.id.queue_content);
                if (container == null) return;
                clearContainerViews(container);
                try {
                    JSONObject json = new JSONObject(response);
                    JSONArray items = json.optJSONArray("next_tracks");
                    if (items == null) items = json.optJSONArray("queue");
                    if (items == null) items = json.optJSONArray("items");
                    if (items != null) {
                        for (int i = 0; i < items.length(); i++) {
                            final JSONObject item = items.getJSONObject(i);
                            final String uri = item.optString("uri", "");
                            final String name = item.optString("name", item.optString("title", "Unknown"));
                            String artist = item.optString("artist", "");
                            if (artist.isEmpty()) {
                                JSONArray arrA = item.optJSONArray("artists");
                                if (arrA != null && arrA.length() > 0) {
                                    StringBuilder sbA = new StringBuilder();
                                    for (int ai = 0; ai < arrA.length(); ai++) {
                                        JSONObject ao = arrA.optJSONObject(ai);
                                        String an = ao != null ? ao.optString("name", "") : arrA.optString(ai, "");
                                        if (an != null && !an.trim().isEmpty()) {
                                            if (sbA.length() > 0) sbA.append(", ");
                                            sbA.append(an.trim());
                                        }
                                    }
                                    artist = sbA.toString();
                                }
                            }
                            JSONObject albObj = item.optJSONObject("album");
                            final String album = albObj != null ? albObj.optString("name", "") : item.optString("album", "");
                            final String imgDirect = item.optString("image", item.optString("image_url", ""));

                            LinearLayout row = new LinearLayout(MainActivity.this);
                            row.setOrientation(LinearLayout.HORIZONTAL);
                            row.setPadding(10, 15, 10, 15);
                            row.setGravity(android.view.Gravity.CENTER_VERTICAL);

                            attachArtworkThumbnail(row, uri, imgDirect, false);

                            TextView num = new TextView(MainActivity.this);
                            num.setText((i + 1) + ". ");
                            num.setTextColor(0xFF8892b0);
                            num.setTextSize(16);
                            row.addView(num);

                            LinearLayout textCol = new LinearLayout(MainActivity.this);
                            textCol.setOrientation(LinearLayout.VERTICAL);
                            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

                            TextView tvTitle = new TextView(MainActivity.this);
                            tvTitle.setText(name);
                            tvTitle.setTextSize(16);
                            if (!uri.isEmpty() && uri.equals(currentNpUri)) {
                                tvTitle.setTextColor(0xFF00FFaa);
                            } else {
                                tvTitle.setTextColor(0xFFFFFFFF);
                            }
                            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
                            tvTitle.setSingleLine(true);
                            tvTitle.setEllipsize(TextUtils.TruncateAt.END);
                            textCol.addView(tvTitle);

                            TextView tvSub = new TextView(MainActivity.this);
                            tvSub.setText(formatMediaSubLabel("track", artist, album));
                            tvSub.setTextSize(13);
                            tvSub.setTextColor(0xFF8892b0);
                            tvSub.setSingleLine(true);
                            tvSub.setEllipsize(TextUtils.TruncateAt.END);
                            textCol.addView(tvSub);

                            row.addView(textCol);

                            final int queuePos = i;
                            final int totalQueueItems = items.length();
                            final String trackDisplayName = name;

                            LinearLayout btns = new LinearLayout(MainActivity.this);
                            btns.setOrientation(LinearLayout.HORIZONTAL);

                            if (!uri.isEmpty()) {
                                Button btnPlay = new Button(MainActivity.this);
                                btnPlay.setText("Play");
                                styleDynamicButton(btnPlay);
                                btnPlay.setOnClickListener(new View.OnClickListener() {
                                    @Override public void onClick(View v) {
                                        currentContextUri = "";
                                        if (npContext != null) npContext.setVisibility(View.GONE);
                                        sendCommand((Button) v, "/api/spotify/play?uri=" + java.net.URLEncoder.encode(uri));
                                    }
                                });
                                btns.addView(btnPlay);
                            }

                            if (queuePos > 0) {
                                Button btnUp = new Button(MainActivity.this);
                                btnUp.setText("Up");
                                styleDynamicButton(btnUp);
                                btnUp.setOnClickListener(new View.OnClickListener() {
                                    @Override public void onClick(View v) {
                                        moveQueueItem(queuePos, queuePos - 1);
                                    }
                                });
                                btns.addView(btnUp);
                            }

                            if (queuePos < totalQueueItems - 1) {
                                Button btnDown = new Button(MainActivity.this);
                                btnDown.setText("Down");
                                styleDynamicButton(btnDown);
                                btnDown.setOnClickListener(new View.OnClickListener() {
                                    @Override public void onClick(View v) {
                                        moveQueueItem(queuePos, queuePos + 1);
                                    }
                                });
                                btns.addView(btnDown);
                            }

                            if (totalQueueItems > 1) {
                                Button btnMove = new Button(MainActivity.this);
                                btnMove.setText("Move");
                                styleDynamicButton(btnMove);
                                btnMove.setOnClickListener(new View.OnClickListener() {
                                    @Override public void onClick(View v) {
                                        showMoveQueueItemDialog(queuePos, totalQueueItems, trackDisplayName);
                                    }
                                });
                                btns.addView(btnMove);
                            }

                            Button btnRemove = new Button(MainActivity.this);
                            btnRemove.setText("Remove");
                            styleDynamicButton(btnRemove);
                            btnRemove.setOnClickListener(new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    removeQueueItem(queuePos, trackDisplayName);
                                }
                            });
                            btns.addView(btnRemove);

                            row.addView(btns);
                            container.addView(row);
                        }
                    }
                    if (container.getChildCount() == 0) {
                        TextView empty = new TextView(MainActivity.this);
                        empty.setText("Queue is empty");
                        empty.setTextColor(0xFF8892b0);
                        empty.setTextSize(18);
                        empty.setPadding(20, 40, 20, 40);
                        empty.setGravity(android.view.Gravity.CENTER);
                        container.addView(empty);
                    }
                } catch (Exception e) {
                    TextView err = new TextView(MainActivity.this);
                    err.setText("Could not load queue");
                    err.setTextColor(0xFF8892b0);
                    container.addView(err);
                }
            }
            @Override public void onError(String error) { stopLoading(loadId); showToast("Queue load failed", false); }
        });
    }

    private void removeQueueItem(final int position, final String trackName) {
        final int loadId = startLoading("Removing from Queue...");
        api.get("/api/spotify/queue/remove?position=" + position, new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                stopLoading(loadId);
                showToast("Removed " + trackName, true);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        loadQueue();
                    }
                });
            }
            @Override
            public void onError(String error) {
                stopLoading(loadId);
                showToast("Failed to remove from queue", false);
            }
        });
    }

    private void moveQueueItem(final int fromPos, final int toPos) {
        final int loadId = startLoading("Reordering Queue...");
        api.get("/api/spotify/queue/move?from=" + fromPos + "&to=" + toPos, new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                stopLoading(loadId);
                showToast("Moved to #" + (toPos + 1), true);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        loadQueue();
                    }
                });
            }
            @Override
            public void onError(String error) {
                stopLoading(loadId);
                showToast("Failed to move track in queue", false);
            }
        });
    }

    private void showMoveQueueItemDialog(final int fromPos, final int totalItems, final String trackName) {
        LinearLayout layout = new LinearLayout(MainActivity.this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 16, 24, 16);

        TextView label = new TextView(MainActivity.this);
        label.setText("Move \"" + trackName + "\" (currently #" + (fromPos + 1) + ") to position (1 - " + totalItems + "):");
        label.setTextSize(15);
        label.setPadding(0, 0, 0, 10);
        layout.addView(label);

        final EditText posInput = new EditText(MainActivity.this);
        posInput.setHint("1 - " + totalItems);
        posInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        posInput.setSingleLine(true);
        layout.addView(posInput);

        new AlertDialog.Builder(MainActivity.this)
            .setTitle("Move in Queue")
            .setView(layout)
            .setPositiveButton("Move", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    String val = posInput.getText().toString().trim();
                    try {
                        int targetOneBased = Integer.parseInt(val);
                        int targetZeroBased = targetOneBased - 1;
                        if (targetZeroBased < 0 || targetZeroBased >= totalItems) {
                            showToast("Enter a number between 1 and " + totalItems, false);
                            return;
                        }
                        if (targetZeroBased == fromPos) return;
                        moveQueueItem(fromPos, targetZeroBased);
                    } catch (Exception e) {
                        showToast("Invalid position number", false);
                    }
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }


    private void setupSettings() {
        try {
            final android.widget.ToggleButton toggleAlbumArt = (android.widget.ToggleButton) findViewById(R.id.toggle_album_art);
            if (toggleAlbumArt != null) {
                toggleAlbumArt.setChecked(prefs.getBoolean("show_album_art", true));
                toggleAlbumArt.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                        prefs.edit().putBoolean("show_album_art", isChecked).apply();
                        if (api != null) {
                            api.get("/api/config/set?key=show_album_art&value=" + isChecked, new ApiClient.Callback() {
                                @Override public void onSuccess(String response) {}
                                @Override public void onError(String error) {}
                            });
                        }
                    }
                });
            }

            final android.widget.ToggleButton togglePixelPerfectArt = (android.widget.ToggleButton) findViewById(R.id.toggle_pixel_perfect_art);
            if (togglePixelPerfectArt != null) {
                togglePixelPerfectArt.setChecked(prefs.getBoolean("pixel_perfect_art", false));
                togglePixelPerfectArt.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                        prefs.edit().putBoolean("pixel_perfect_art", isChecked).apply();
                        if (npArtwork != null) {
                            npArtwork.setScaleType(isChecked ? ImageView.ScaleType.CENTER : ImageView.ScaleType.FIT_CENTER);
                            npArtwork.invalidate();
                        }
                        if (api != null) {
                            api.get("/api/config/set?key=pixel_perfect_art&value=" + isChecked, new ApiClient.Callback() {
                                @Override public void onSuccess(String response) {}
                                @Override public void onError(String error) {}
                            });
                        }
                    }
                });
            }

            final Button btnTheme = (Button) findViewById(R.id.btn_theme);
            if (btnTheme != null) {
                btnTheme.setText(prefs.getString("theme", "dark").substring(0, 1).toUpperCase() + prefs.getString("theme", "dark").substring(1));
                btnTheme.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String cur = prefs.getString("theme", "dark");
                        String next = cur.equals("dark") ? "light" : (cur.equals("light") ? "native" : "dark");
                        prefs.edit().putString("theme", next).apply();
                        btnTheme.setText(next.substring(0, 1).toUpperCase() + next.substring(1));
                        applyTheme(next);
                        if (api != null) {
                            api.get("/api/config/set?key=theme&value=" + next, new ApiClient.Callback() {
                                @Override public void onSuccess(String response) {}
                                @Override public void onError(String error) {}
                            });
                        }
                    }
                });
            }

            pcAudioDelayMs = prefs.getInt("pc_audio_delay_ms", 0);
            updateLatencyUi();

            final View.OnClickListener offsetAdjustListener = new View.OnClickListener() {
                @Override public void onClick(View v) {
                    int id = v.getId();
                    if (id == R.id.btn_offset_reset) {
                        pcAudioDelayMs = 0;
                    } else if (id == R.id.btn_offset_minus50) {
                        pcAudioDelayMs -= 50;
                    } else if (id == R.id.btn_offset_minus10) {
                        pcAudioDelayMs -= 10;
                    } else if (id == R.id.btn_offset_plus10) {
                        pcAudioDelayMs += 10;
                    } else if (id == R.id.btn_offset_plus50) {
                        pcAudioDelayMs += 50;
                    }
                    if (pcAudioDelayMs < -500) pcAudioDelayMs = -500;
                    if (pcAudioDelayMs > 1000) pcAudioDelayMs = 1000;
                    prefs.edit().putInt("pc_audio_delay_ms", pcAudioDelayMs).apply();
                    updateLatencyUi();
                    scheduleNextSecondTick();
                    if (musicLyrics != null && musicLyrics.getVisibility() == View.VISIBLE) {
                        updateLyricsSync(getLivePositionMs());
                    }
                    if (api != null) {
                        api.get("/api/config/set?key=pc_audio_delay_ms&value=" + pcAudioDelayMs, new ApiClient.Callback() {
                            @Override public void onSuccess(String response) {}
                            @Override public void onError(String error) {}
                        });
                    }
                }
            };
            int[] offsetBtnIds = new int[]{
                R.id.btn_offset_minus50, R.id.btn_offset_minus10, R.id.btn_offset_reset,
                R.id.btn_offset_plus10, R.id.btn_offset_plus50
            };
            for (int btnId : offsetBtnIds) {
                Button b = (Button) findViewById(btnId);
                if (b != null) b.setOnClickListener(offsetAdjustListener);
            }
            Button btnTestLatency = (Button) findViewById(R.id.btn_test_latency);
            if (btnTestLatency != null) {
                btnTestLatency.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        pulseButtonSpinnerBriefly((Button) v, 500);
                        probeLatencyBurst(3);
                        showToast("Measured link & device latencies", true);
                    }
                });
            }

            btnRefreshStats = (Button) findViewById(R.id.btn_refresh_stats);
            if (btnRefreshStats != null) {
                btnRefreshStats.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        refreshSystemStats((Button) v);
                    }
                });
            }

            btnLocalQualityDefault = (Button) findViewById(R.id.btn_local_quality_default);
            localQualitySongsSummary = (TextView) findViewById(R.id.local_quality_songs_summary);
            btnLocalQualityManageSongs = (Button) findViewById(R.id.btn_local_quality_manage_songs);
            updateLocalQualitySettingsUi();

            if (btnLocalQualityDefault != null) {
                btnLocalQualityDefault.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        pulseButtonSpinnerBriefly((Button) v, 250);
                        final String[] labels = new String[]{
                            "Always Ask (Show Quality Popup)",
                            "Always Play Highest Quality",
                            "Always Play Lowest Quality"
                        };
                        final String[] vals = new String[]{"ask", "highest", "lowest"};
                        new AlertDialog.Builder(MainActivity.this)
                            .setTitle("All Songs Multi-Quality Rule")
                            .setItems(labels, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    setGlobalQualityPref(vals[which]);
                                    updateLocalQualitySettingsUi();
                                    showToast("Default quality rule: " + formatQualityRuleLabel(vals[which]), true);
                                }
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                    }
                });
            }

            if (btnLocalQualityManageSongs != null) {
                btnLocalQualityManageSongs.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        pulseButtonSpinnerBriefly((Button) v, 250);
                        showManagePerSongQualityRulesDialog();
                    }
                });
            }
        } catch (Exception e) {}
    }



    private void applyTheme(String theme) {
        View root = findViewById(android.R.id.content);
        if (root == null) return;
        
        int bgPrimary, bgSecondary, textPrimary, textSecondary;
        if (theme.equals("light")) {
            bgPrimary = android.graphics.Color.parseColor("#f0f2f5");
            bgSecondary = android.graphics.Color.parseColor("#ffffff");
            textPrimary = android.graphics.Color.parseColor("#1a1a2e");
            textSecondary = android.graphics.Color.parseColor("#5a6577");
        } else if (theme.equals("native")) {
            bgPrimary = android.graphics.Color.TRANSPARENT;
            bgSecondary = android.graphics.Color.TRANSPARENT;
            textPrimary = android.graphics.Color.BLACK;
            textSecondary = android.graphics.Color.DKGRAY;
        } else {
            // Dark
            bgPrimary = android.graphics.Color.parseColor("#0a0e1a");
            bgSecondary = android.graphics.Color.parseColor("#111827");
            textPrimary = android.graphics.Color.parseColor("#ffffff");
            textSecondary = android.graphics.Color.parseColor("#8892b0");
        }
        
        // Update root and main containers
        root.setBackgroundColor(bgPrimary);
        if (screenMain != null) screenMain.setBackgroundColor(bgPrimary);
        if (tabMusic != null) tabMusic.setBackgroundColor(bgPrimary);
        if (tabSettings != null) tabSettings.setBackgroundColor(bgPrimary);
        if (tabPower != null) tabPower.setBackgroundColor(bgPrimary);
        
        // Find all views and update them
        applyThemeToView(root, bgPrimary, bgSecondary, textPrimary, textSecondary, theme);
        
        // Restore tab highlights manually to avoid triggering loadLibrary() loops
        int currentMainTab = (tabMusic != null && tabMusic.getVisibility() == View.VISIBLE) ? TAB_SPOTIFY :
                             (tabLocalMusic != null && tabLocalMusic.getVisibility() == View.VISIBLE) ? TAB_LOCAL_MUSIC :
                             (tabSettings != null && tabSettings.getVisibility() == View.VISIBLE) ? TAB_SETTINGS : TAB_POWER;
        if (tabButtons != null) {
            for (int i = 0; i < tabButtons.length; i++) {
                if (tabButtons[i] != null) {
                    tabButtons[i].setTextColor(i == currentMainTab ? 0xFF00d4ff : 0xFF8892b0);
                    tabButtons[i].setBackgroundColor(i == currentMainTab ? 0xFF1a1f36 : 0xFF111827);
                }
            }
        }
        
        int currentSubTab = 0;
        if (musicSearch != null && musicSearch.getVisibility() == View.VISIBLE) currentSubTab = 1;
        if (musicLibrary != null && musicLibrary.getVisibility() == View.VISIBLE) currentSubTab = 2;
        if (musicQueue != null && musicQueue.getVisibility() == View.VISIBLE) currentSubTab = 3;
        if (musicLyrics != null && musicLyrics.getVisibility() == View.VISIBLE) currentSubTab = 4;
        
        if (musicSubTabButtons != null) {
            for (int i = 0; i < musicSubTabButtons.length; i++) {
                if (musicSubTabButtons[i] != null) {
                    musicSubTabButtons[i].setTextColor(i == currentSubTab ? 0xFF00d4ff : 0xFF8892b0);
                    musicSubTabButtons[i].setBackgroundColor(i == currentSubTab ? 0xFF1a1f36 : 0xFF111827);
                }
            }
        }

        Button[] localSubBtns = new Button[]{
            btnLocalSubSongs, btnLocalSubArtists, btnLocalSubAlbums, btnLocalSubQueue, btnLocalSubUnindexed
        };
        for (int i = 0; i < localSubBtns.length; i++) {
            if (localSubBtns[i] != null) {
                localSubBtns[i].setTextColor(i == currentLocalSubTab ? 0xFF00d4ff : 0xFF8892b0);
                localSubBtns[i].setBackgroundColor(i == currentLocalSubTab ? 0xFF1a1f36 : 0xFF111827);
            }
        }
    }
    
    private void applyThemeToView(View v, int bgP, int bgS, int textP, int textS, String theme) {
        if (v == null) return;
        
        int id = v.getId();
        if (id == R.id.lyrics_content || id == R.id.library_content || id == R.id.search_results || id == R.id.queue_content ||
            id == R.id.local_library_items_container || id == R.id.local_fp_items_container || id == R.id.local_fp_live_card ||
            id == R.id.local_np_bar ||
            id == R.id.connection_status_container || id == R.id.connection_status_dot || id == R.id.connection_status_text ||
            id == R.id.np_loading_overlay || id == R.id.np_loading_text) {
            return;
        }

        if (v instanceof ToggleButton) {
            ToggleButton tb = (ToggleButton) v;
            if ("native".equals(theme)) {
                tb.setBackgroundResource(android.R.drawable.btn_default);
                tb.setTextColor(android.graphics.Color.BLACK);
            } else if ("light".equals(theme)) {
                tb.setBackgroundResource(android.R.drawable.btn_default);
                tb.setTextColor(android.graphics.Color.parseColor("#1a1a2e"));
            } else {
                tb.setBackgroundResource(R.drawable.btn_toggle_dark);
                try {
                    tb.setTextColor(getResources().getColorStateList(R.color.toggle_dark_text));
                } catch (Exception e) {
                    tb.setTextColor(android.graphics.Color.WHITE);
                }
            }
            return;
        }
        
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyThemeToView(vg.getChildAt(i), bgP, bgS, textP, textS, theme);
            }
        }
        
        if (v instanceof TextView && !(v instanceof Button)) {
            ((TextView) v).setTextColor(textP);
        }
        
        if (v instanceof Button) {
            Button b = (Button) v;
            if ("native".equals(theme)) {
                b.setBackgroundResource(android.R.drawable.btn_default);
                b.setTextColor(android.graphics.Color.BLACK);
            } else if ("light".equals(theme)) {
                if (b.getId() == R.id.btn_play_pause || b.getId() == R.id.btn_local_fp_verify_all) {
                    b.setBackgroundColor(android.graphics.Color.parseColor("#00d4ff"));
                    b.setTextColor(b.getId() == R.id.btn_local_fp_verify_all ? 0xFF0a0e1a : android.graphics.Color.WHITE);
                } else if (b.getId() == R.id.btn_shutdown) {
                    b.setBackgroundColor(android.graphics.Color.parseColor("#ff5252"));
                    b.setTextColor(android.graphics.Color.WHITE);
                } else if (b.getId() == R.id.btn_restart) {
                    b.setBackgroundColor(android.graphics.Color.parseColor("#ffa726"));
                    b.setTextColor(android.graphics.Color.WHITE);
                } else if (b.getId() == R.id.btn_disconnect) {
                    b.setBackgroundResource(android.R.drawable.btn_default);
                    b.setTextColor(android.graphics.Color.parseColor("#ff5252"));
                } else {
                    b.setBackgroundResource(android.R.drawable.btn_default);
                    b.setTextColor(android.graphics.Color.parseColor("#1a1a2e"));
                }
            } else {
                // Dark theme
                if (b.getId() == R.id.btn_play_pause) {
                    b.setBackgroundColor(android.graphics.Color.parseColor("#00d4ff"));
                    b.setTextColor(android.graphics.Color.WHITE);
                } else if (b.getId() == R.id.btn_local_fp_verify_all) {
                    b.setBackgroundColor(android.graphics.Color.parseColor("#00d4ff"));
                    b.setTextColor(0xFF0a0e1a);
                } else if (b.getId() == R.id.btn_shutdown) {
                    b.setBackgroundColor(android.graphics.Color.parseColor("#ff5252"));
                    b.setTextColor(android.graphics.Color.WHITE);
                } else if (b.getId() == R.id.btn_restart) {
                    b.setBackgroundColor(android.graphics.Color.parseColor("#ffa726"));
                    b.setTextColor(android.graphics.Color.WHITE);
                } else if (b.getId() == R.id.btn_disconnect) {
                    b.setBackgroundResource(R.drawable.btn_dark);
                    b.setTextColor(android.graphics.Color.parseColor("#ff5252"));
                } else if (b.getId() == R.id.btn_add_pc) {
                    b.setBackgroundResource(R.drawable.btn_dark);
                    b.setTextColor(android.graphics.Color.parseColor("#00d4ff"));
                } else if (b.getId() == R.id.btn_remove_pc) {
                    b.setBackgroundResource(R.drawable.btn_dark);
                    b.setTextColor(android.graphics.Color.parseColor("#ff3333"));
                } else {
                    b.setBackgroundResource(R.drawable.btn_dark);
                    try {
                        b.setTextColor(getResources().getColorStateList(R.color.btn_dark_text));
                    } catch (Exception e) {
                        b.setTextColor(android.graphics.Color.WHITE);
                    }
                }
            }
        } else if (v instanceof EditText) {
            EditText e = (EditText) v;
            if ("native".equals(theme)) {
                e.setBackgroundResource(android.R.drawable.edit_text);
                e.setTextColor(android.graphics.Color.BLACK);
            } else {
                e.setBackgroundColor(bgS);
                e.setTextColor(textP);
            }
        }
    }

    private void setupAudioControls() {
        final ToggleButton toggleFill = (ToggleButton) findViewById(R.id.toggle_speaker_fill);
        if (toggleFill != null) {
            toggleFill.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    boolean on = toggleFill.isChecked();
                    sendCommand("/api/audio/speaker_fill?enabled=" + (on ? "true" : "false"));
                }
            });
        }
        
        Button btnConfig = (Button) findViewById(R.id.btn_speaker_config);
        if (btnConfig != null) {
            btnConfig.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    sendCommand("/api/audio/open_config");
                }
            });
        }
        
        // Load audio info
        if (api != null) {
            api.get("/api/audio/speaker_fill_state", new ApiClient.Callback() {
                @Override public void onSuccess(String response) {
                    try {
                        JSONObject json = new JSONObject(response);
                        if (toggleFill != null) toggleFill.setChecked(json.optBoolean("enabled", false));
                    } catch (Exception e) {}
                }
                @Override public void onError(String error) {}
            });
            api.get("/api/audio/info", new ApiClient.Callback() {
                @Override public void onSuccess(String response) {
                    try {
                        JSONObject json = new JSONObject(response);
                        TextView ch = (TextView) findViewById(R.id.audio_channel_text);
                        if (ch != null) {
                            ch.setText("Channels: " + json.optInt("channels", 2) + " (" + json.optString("config", "Stereo") + ")");
                        }
                    } catch (Exception e) {}
                }
                @Override public void onError(String error) {}
            });
        }
    }

    private void setupPowerControls() {
        ((Button) findViewById(R.id.btn_shutdown)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Confirm").setMessage("Shutdown PC?").setPositiveButton("Yes", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { 
                        sendCommand("/api/system/shutdown"); 
                        screenMain.setVisibility(View.GONE);
                        screenConnection.setVisibility(View.VISIBLE);
                        api = null;
                    }
                }).setNegativeButton("No", null).show();
            }
        });
        ((Button) findViewById(R.id.btn_restart)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Confirm").setMessage("Restart PC?").setPositiveButton("Yes", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { 
                        sendCommand("/api/system/restart"); 
                        screenMain.setVisibility(View.GONE);
                        screenConnection.setVisibility(View.VISIBLE);
                        api = null;
                    }
                }).setNegativeButton("No", null).show();
            }
        });
        ((Button) findViewById(R.id.btn_close_app)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Confirm").setMessage("Close PC App?").setPositiveButton("Yes", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { 
                        sendCommand("/api/system/close_app"); 
                        screenMain.setVisibility(View.GONE);
                        screenConnection.setVisibility(View.VISIBLE);
                        api = null;
                    }
                }).setNegativeButton("No", null).show();
            }
        });
    }

    private void sendCommand(final String endpoint) {
        sendCommand(resolveRecentTappedButton(), endpoint);
    }

    private void sendCommand(final Button triggerBtn, final String endpoint) {
        final boolean isPlaybackChange = endpoint.contains("spotify_next") ||
            endpoint.contains("spotify_prev") ||
            endpoint.contains("spotify_play_pause") ||
            endpoint.contains("/api/spotify/play");
        if (isPlaybackChange && api != null) {
            // Mutual Pause: Pause local playback when Spotify is triggered
            api.get("/api/indexer/pause", null);
            isLocalPlaying = false;
            if (btnLocalNpPlayPause != null) btnLocalNpPlayPause.setText("Play");
        }
        if (triggerBtn != null) {
            startButtonSpinner(triggerBtn);
        }
        if (api == null) {
            if (triggerBtn != null) stopButtonSpinner(triggerBtn);
            return;
        }
        beginTask(isPlaybackChange);
        api.get(endpoint, new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                endTask(1500);
                if (isPlaybackChange && api != null) {
                    fetchSongInfoNow(triggerBtn);
                } else if (triggerBtn != null) {
                    stopButtonSpinner(triggerBtn);
                }
                showToast("Successfully completed", true);
            }
            @Override
            public void onError(String error) {
                endTask(1500);
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed: " + error, false);
            }
        });
    }

    private void showToast(String text, boolean success) {
        statusToast.setText(text);
        statusToast.setBackgroundColor(success ? 0xFF4CAF50 : 0xFFF44336);
        statusToast.setVisibility(View.VISIBLE);
        handler.postDelayed(new Runnable() {
            @Override public void run() { statusToast.setVisibility(View.GONE); }
        }, 2000);
    }

    private String buildNowPlayingArtKey(String uri, String title, String artist, boolean isAd) {
        if (uri != null && !uri.isEmpty() && !isAd && !uri.startsWith("spotify:ad:")) {
            return uri;
        }
        return "smtc:" + (uri != null ? uri : "") + "|" + (title != null ? title : "") + "|" + (artist != null ? artist : "") + "|" + (isAd ? "1" : "0");
    }

    private String lastArtUri = "";
    private void loadAlbumArt(final String uri) {
        loadAlbumArt(uri, buildNowPlayingArtKey(uri, lastNpTitle, lastNpArtist, lastIsAd));
    }

    private void loadAlbumArt(final String uri, final String artCacheKey) {
        if (artCacheKey != null && !artCacheKey.isEmpty() && artCacheKey.equals(lastArtUri)) return;
        lastArtUri = artCacheKey != null ? artCacheKey : uri;
        
        final boolean pixelPerfect = prefs.getBoolean("pixel_perfect_art", false);
        if (npArtwork != null) {
            npArtwork.setScaleType(pixelPerfect ? ImageView.ScaleType.CENTER : ImageView.ScaleType.FIT_CENTER);
        }

        final ProgressBar npArtProgress = (ProgressBar) findViewById(R.id.np_art_progress);
        final LinearLayout npArtErrorLayout = (LinearLayout) findViewById(R.id.np_art_error_layout);
        final TextView npArtErrorText = (TextView) findViewById(R.id.np_art_error_text);
        final Button npArtRetryBtn = (Button) findViewById(R.id.np_art_retry_btn);

        npArtwork.setTag(null);
        npArtwork.setImageBitmap(null);
        npArtwork.setImageDrawable(null);
        if (npArtProgress != null) {
            npArtProgress.setVisibility(View.VISIBLE);
            npArtProgress.setIndeterminate(false);
            npArtProgress.setIndeterminate(true);
        }
        if (npArtErrorLayout != null) npArtErrorLayout.setVisibility(View.GONE);

        if (api == null) {
            if (npArtProgress != null) npArtProgress.setVisibility(View.GONE);
            npArtwork.setImageDrawable(new NoArtPlaceholderDrawable(false));
            return;
        }

        String safeUriParam = "";
        try { safeUriParam = java.net.URLEncoder.encode(uri != null ? uri : "", "UTF-8"); } catch (Exception ignored) {}
        api.get("/api/proxy_art?current=1&uri=" + safeUriParam, new ApiClient.Callback() {
            @Override public void onSuccess(String response) {
                try {
                    JSONObject json = new JSONObject(response);
                    final String imgUrl = json.optString("thumbnail_url", "");
                    final String highResUrl = json.optString("high_res_url", "");
                    if (!imgUrl.isEmpty()) {
                        npArtwork.setTag(imgUrl);
                        Bitmap cached = bitmapCache.get(imgUrl);
                        if (cached != null) {
                            if (npArtProgress != null) npArtProgress.setVisibility(View.GONE);
                            npArtwork.setImageBitmap(cached);
                            loadHighResIfNeeded(highResUrl, imgUrl);
                            return;
                        }
                        new AsyncTask<Void, Void, Bitmap>() {
                            @Override protected Bitmap doInBackground(Void... voids) {
                                Bitmap primary = downloadAndDecodeBitmap(imgUrl, 500, 500, pixelPerfect);
                                if (primary != null) return primary;
                                // Secondary fallback: try Windows Media Playback (SMTC) thumbnail directly if Spotify CDN failed
                                if (currentIp != null && !currentIp.isEmpty() && !imgUrl.contains("/api/spotify/smtc_art")) {
                                    String smtcFallbackUrl = "http://" + currentIp + ":8080/api/spotify/smtc_art?t=" + System.currentTimeMillis();
                                    return downloadAndDecodeBitmap(smtcFallbackUrl, 500, 500, pixelPerfect);
                                }
                                return null;
                            }
                            @Override protected void onPostExecute(Bitmap b) {
                                if (b != null) {
                                    bitmapCache.put(imgUrl, b);
                                    if (imgUrl.equals(npArtwork.getTag())) {
                                        if (npArtProgress != null) npArtProgress.setVisibility(View.GONE);
                                        npArtwork.setImageBitmap(b);
                                        loadHighResIfNeeded(highResUrl, imgUrl);
                                    }
                                } else {
                                    if (imgUrl.equals(npArtwork.getTag())) {
                                        showErrorState("No cover art available");
                                    }
                                }
                            }
                        }.execute();
                    } else {
                        showNoArtState();
                    }
                } catch (Exception e) { showErrorState("cannot get url"); }
            }
            @Override public void onError(String error) { showErrorState("cannot get url"); }
            
            private void loadHighResIfNeeded(final String highResUrl, final String currentImgUrl) {
                if (highResUrl != null && !highResUrl.isEmpty() && !highResUrl.equals(currentImgUrl)) {
                    npArtwork.setTag(highResUrl);
                    Bitmap highResCached = bitmapCache.get(highResUrl);
                    if (highResCached != null) {
                        npArtwork.setImageBitmap(highResCached);
                        return;
                    }
                    new AsyncTask<Void, Void, Bitmap>() {
                        @Override protected Bitmap doInBackground(Void... voids) {
                            return downloadAndDecodeBitmap(highResUrl, 500, 500, pixelPerfect);
                        }
                        @Override protected void onPostExecute(Bitmap hb) {
                            if (hb != null) {
                                bitmapCache.put(highResUrl, hb);
                                if (highResUrl.equals(npArtwork.getTag())) {
                                    npArtwork.setImageBitmap(hb);
                                }
                            }
                        }
                    }.execute();
                }
            }

            private void showNoArtState() {
                if (npArtProgress != null) npArtProgress.setVisibility(View.GONE);
                if (npArtErrorLayout != null) npArtErrorLayout.setVisibility(View.GONE);
                npArtwork.setImageDrawable(new NoArtPlaceholderDrawable(false));
            }

            private void showErrorState(String errorMsg) {
                if (npArtProgress != null) npArtProgress.setVisibility(View.GONE);
                npArtwork.setImageDrawable(new NoArtPlaceholderDrawable(false));
                if (npArtErrorLayout != null) npArtErrorLayout.setVisibility(View.VISIBLE);
                if (npArtErrorText != null) npArtErrorText.setText(errorMsg);
                if (npArtRetryBtn != null) {
                    npArtRetryBtn.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            pulseButtonSpinnerBriefly((Button) v, 400);
                            lastArtUri = "";
                            loadAlbumArt(currentNpUri);
                        }
                    });
                }
            }
        });
    }

    private void checkIfLiked(String uri) {
        api.get("/api/spotify/library/contains?uri=" + java.net.URLEncoder.encode(uri), new ApiClient.Callback() {
            @Override public void onSuccess(String response) {
                try {
                    JSONObject json = new JSONObject(response);
                    isLiked = json.optBoolean("contains", false);
                    Button btnNpLike = (Button) findViewById(R.id.btn_np_like);
                    if (btnNpLike != null) {
                        btnNpLike.setText("Like: " + (isLiked ? "YES" : "NO"));
                        btnNpLike.setTextColor(isLiked ? 0xFF00d4ff : 0xFFffffff);
                    }
                } catch (Exception e) {}
            }
            @Override public void onError(String error) {}
        });
    }

    private String formatTime(int seconds) {
        int m = seconds / 60;
        int s = seconds % 60;
        return String.format("%02d:%02d", m, s);
    }

    @Override
    public void onBackPressed() {
        if (screenMain.getVisibility() == View.VISIBLE) {
        } else {
            showToast("Device is locked", false);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus && !isFinishing() && !allowSettings) {
            Intent closeDialog = new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
            sendBroadcast(closeDialog);
        }
    }

    private static class LyricLine {
        public int timeMs;
        public String text;
        public TextView view;
        public LyricLine(int timeMs, String text) {
            this.timeMs = timeMs;
            this.text = text;
        }
    }

    private static final java.util.regex.Pattern LRC_LEADING_TAG_PATTERN =
        java.util.regex.Pattern.compile("^\\s*\\[([^\\]]+)\\]");
    private static final java.util.regex.Pattern LRC_INLINE_WORD_TAG_PATTERN =
        java.util.regex.Pattern.compile("<\\d{1,3}:\\d{2}(?:[.,:]\\d{1,3})?>");
    private static final java.util.regex.Pattern LRC_INLINE_BRACKET_TAG_PATTERN =
        java.util.regex.Pattern.compile("\\[\\d{1,3}:\\d{2}(?::\\d{2})?(?:[.,:]\\d{1,3})?\\]");
    private static final java.util.regex.Pattern LRC_OFFSET_PATTERN =
        java.util.regex.Pattern.compile("^\\s*offset\\s*:\\s*([+-]?\\d+)\\s*$", java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern LRC_META_PATTERN =
        java.util.regex.Pattern.compile("^\\s*(?:[a-zA-Z]{1,12}\\s*:.*|#.*)$");

    private static String normalizeSongPart(String s) {
        if (s == null) return "";
        return s.trim().toLowerCase(java.util.Locale.US).replaceAll("\\s+", " ");
    }

    private static String primaryArtistPart(String artist) {
        String norm = normalizeSongPart(artist);
        int comma = norm.indexOf(',');
        if (comma > 0) norm = norm.substring(0, comma).trim();
        return norm;
    }

    private static boolean isSameLyricsSong(
        String titleA, String artistA, String uriA,
        String titleB, String artistB, String uriB
    ) {
        String uA = uriA != null ? uriA.trim() : "";
        String uB = uriB != null ? uriB.trim() : "";
        if (!uA.isEmpty() && !uB.isEmpty()) {
            return uA.equals(uB);
        }
        String tA = normalizeSongPart(titleA);
        String tB = normalizeSongPart(titleB);
        if (tA.isEmpty() || !tA.equals(tB)) {
            return false;
        }
        String aA = normalizeSongPart(artistA);
        String aB = normalizeSongPart(artistB);
        if (aA.equals(aB)) {
            return true;
        }
        String pA = primaryArtistPart(aA);
        String pB = primaryArtistPart(aB);
        return !pA.isEmpty() && pA.equals(pB);
    }

    private void cancelLyricsSearch() {
        lyricsSearchGeneration++;
        currentlyFetchingLyricsTrack = "";
        currentlyFetchingLyricsArtist = "";
        currentlyFetchingLyricsUri = "";
        if (currentLyricsLoadId != -1) {
            int oldId = currentLyricsLoadId;
            currentLyricsLoadId = -1;
            stopLoading(oldId);
        }
    }

    private void showLyricsNotFound(final String track, final String artist) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (lyricsContent != null) {
                    clearContainerViews(lyricsContent);
                    TextView error = new TextView(MainActivity.this);
                    error.setText("Lyrics not found");
                    error.setTextColor(0xFF8892b0);
                    error.setTextSize(18);
                    error.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                    error.setPadding(0, 40, 0, 20);
                    lyricsContent.addView(error);

                    Button retryBtn = new Button(MainActivity.this);
                    retryBtn.setText("Retry");
                    styleDynamicButton(retryBtn);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    );
                    lp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
                    retryBtn.setLayoutParams(lp);
                    retryBtn.setPadding(35, 15, 35, 15);
                    retryBtn.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            currentLyricsTrack = "";
                            currentLyricsArtist = "";
                            currentLyricsUri = "";
                            currentLyricsFailed = false;
                            String curTitle = npTitle != null ? npTitle.getText().toString() : track;
                            String curArtist = npArtist != null ? npArtist.getText().toString() : artist;
                            fetchLyrics(curTitle, curArtist, currentNpUri, true);
                        }
                    });
                    lyricsContent.addView(retryBtn);
                }
            }
        });
    }

    private void fetchLyrics(final String track, final String artist) {
        fetchLyrics(track, artist, currentNpUri, false);
    }

    private void fetchLyrics(final String track, final String artist, final String uri, final boolean forceRetry) {
        final String cleanTrack = track != null ? track.trim() : "";
        final String cleanArtist = artist != null ? artist.trim() : "";
        final String cleanUri = uri != null ? uri.trim() : "";
        if (cleanTrack.isEmpty() || cleanArtist.isEmpty() ||
            cleanTrack.equalsIgnoreCase("Advertisement") || cleanArtist.equalsIgnoreCase("Advertisement") ||
            cleanTrack.equals("Not Playing") || cleanTrack.equals("Refreshing...") || cleanTrack.equals("Spotify")) {
            cancelLyricsSearch();
            currentLyricsTrack = "";
            currentLyricsArtist = "";
            currentLyricsUri = "";
            currentLyricsFailed = false;
            currentLyrics.clear();
            currentLyricLineIndex = -1;
            if (lyricsContent != null) {
                clearContainerViews(lyricsContent);
            }
            return;
        }
        if (!forceRetry) {
            if (isSameLyricsSong(cleanTrack, cleanArtist, cleanUri, currentLyricsTrack, currentLyricsArtist, currentLyricsUri)) {
                if (currentLyricsUri.isEmpty() && !cleanUri.isEmpty()) {
                    currentLyricsUri = cleanUri;
                }
                if (currentLyrics.size() > 0) {
                    updateLyricsSync(getLivePositionMs());
                    return;
                }
                if (currentLyricsFailed) {
                    return;
                }
            }
            if (isSameLyricsSong(cleanTrack, cleanArtist, cleanUri, currentlyFetchingLyricsTrack, currentlyFetchingLyricsArtist, currentlyFetchingLyricsUri)) {
                if (currentlyFetchingLyricsUri.isEmpty() && !cleanUri.isEmpty()) {
                    currentlyFetchingLyricsUri = cleanUri;
                }
                return;
            }
        }

        cancelLyricsSearch();
        final int myGen = ++lyricsSearchGeneration;
        currentlyFetchingLyricsTrack = cleanTrack;
        currentlyFetchingLyricsArtist = cleanArtist;
        currentlyFetchingLyricsUri = cleanUri;
        currentLyricsFailed = false;
        currentLyrics.clear();
        currentLyricLineIndex = -1;

        final int[] sourceIds = new int[]{2, 3, 4, 5, 6, 7, 1, 8};
        final String[] sourceNames = new String[]{"LRCLIB", "YouTube", "NetEase", "Megalobiz", "Musixmatch", "SimpMusic", "Genius", "Lyrics.ovh"};

        final TextView loadingTv = new TextView(MainActivity.this);
        loadingTv.setText("Searching for lyrics on " + sourceNames[0] + " 1/" + sourceNames.length + "...");
        loadingTv.setTextColor(0xFF8892b0);
        loadingTv.setTextSize(18);
        loadingTv.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        loadingTv.setPadding(0, 40, 0, 0);

        if (lyricsContent != null) {
            clearContainerViews(lyricsContent);
            lyricsContent.addView(loadingTv);
        }
        if (api == null) {
            currentlyFetchingLyricsTrack = "";
            currentlyFetchingLyricsArtist = "";
            currentlyFetchingLyricsUri = "";
            return;
        }

        final int loadId = startLoading("Searching for lyrics on " + sourceNames[0] + " 1/" + sourceNames.length + "...");
        currentLyricsLoadId = loadId;

        fetchLyricsFromSource(cleanTrack, cleanArtist, cleanUri, 0, sourceIds, sourceNames, loadId, myGen, loadingTv);
    }

    private void fetchLyricsFromSource(
        final String track,
        final String artist,
        final String uri,
        final int stepIndex,
        final int[] sourceIds,
        final String[] sourceNames,
        final int loadId,
        final int myGen,
        final TextView loadingTv
    ) {
        if (myGen != lyricsSearchGeneration || api == null) {
            return;
        }
        final String progressText = "Searching for lyrics on " + sourceNames[stepIndex] + " " + (stepIndex + 1) + "/" + sourceNames.length + "...";
        updateLoadingText(loadId, progressText);
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (loadingTv != null) {
                    loadingTv.setText(progressText);
                }
            }
        });

        String url = "/api/spotify/lyrics?track=" + java.net.URLEncoder.encode(track) +
                     "&artist=" + java.net.URLEncoder.encode(artist) +
                     "&source=" + sourceIds[stepIndex];

        api.get(url, new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                if (myGen != lyricsSearchGeneration) return;
                boolean found = false;
                try {
                    JSONObject json = new JSONObject(response);
                    if ("success".equals(json.optString("status"))) {
                        JSONObject data = json.optJSONObject("data");
                        if (data != null) {
                            JSONArray timedLyrics = data.optJSONArray("timed_lyrics");
                            if (timedLyrics != null && timedLyrics.length() > 0) {
                                java.util.List<LyricLine> parsedTimed = new java.util.ArrayList<LyricLine>();
                                for (int i = 0; i < timedLyrics.length(); i++) {
                                    JSONObject obj = timedLyrics.optJSONObject(i);
                                    if (obj != null) {
                                        int timeMs = obj.optInt("start_time", -1);
                                        String text = stripInlineLrcTags(obj.optString("text", "")).trim();
                                        if (!text.isEmpty() && timeMs >= 0) {
                                            parsedTimed.add(new LyricLine(timeMs, text));
                                        }
                                    }
                                }
                                if (!parsedTimed.isEmpty()) {
                                    sortLyricLines(parsedTimed);
                                    currentLyrics.clear();
                                    currentLyrics.addAll(parsedTimed);
                                    found = true;
                                    currentlyFetchingLyricsTrack = "";
                                    currentlyFetchingLyricsArtist = "";
                                    currentlyFetchingLyricsUri = "";
                                    currentLyricsTrack = track;
                                    currentLyricsArtist = artist;
                                    currentLyricsUri = !uri.isEmpty() ? uri : currentNpUri;
                                    currentLyricsFailed = false;
                                    if (currentLyricsLoadId == loadId) currentLyricsLoadId = -1;
                                    stopLoading(loadId);
                                    renderLyrics();
                                    return;
                                }
                            }
                            String synced = data.optString("lyrics", "");
                            boolean hasTimestamps = data.optBoolean("hasTimestamps", true);
                            if (!synced.trim().isEmpty()) {
                                java.util.List<LyricLine> parsedLines = parseLrcLines(synced, hasTimestamps, currentLengthMs);
                                if (!parsedLines.isEmpty()) {
                                    currentLyrics.clear();
                                    currentLyrics.addAll(parsedLines);
                                    found = true;
                                    currentlyFetchingLyricsTrack = "";
                                    currentlyFetchingLyricsArtist = "";
                                    currentlyFetchingLyricsUri = "";
                                    currentLyricsTrack = track;
                                    currentLyricsArtist = artist;
                                    currentLyricsUri = !uri.isEmpty() ? uri : currentNpUri;
                                    currentLyricsFailed = false;
                                    if (currentLyricsLoadId == loadId) currentLyricsLoadId = -1;
                                    stopLoading(loadId);
                                    renderLyrics();
                                    return;
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    android.util.Log.e("DEBUG", "Failed to parse lyrics step JSON", e);
                }

                if (!found) {
                    advanceOrFinish();
                }
            }

            @Override
            public void onError(String error) {
                if (myGen != lyricsSearchGeneration) return;
                advanceOrFinish();
            }

            private void advanceOrFinish() {
                if (myGen != lyricsSearchGeneration) return;
                if (stepIndex + 1 < sourceIds.length) {
                    fetchLyricsFromSource(track, artist, uri, stepIndex + 1, sourceIds, sourceNames, loadId, myGen, loadingTv);
                } else {
                    currentlyFetchingLyricsTrack = "";
                    currentlyFetchingLyricsArtist = "";
                    currentlyFetchingLyricsUri = "";
                    currentLyricsTrack = track;
                    currentLyricsArtist = artist;
                    currentLyricsUri = !uri.isEmpty() ? uri : currentNpUri;
                    currentLyricsFailed = true;
                    if (currentLyricsLoadId == loadId) currentLyricsLoadId = -1;
                    stopLoading(loadId);
                    showLyricsNotFound(track, artist);
                }
            }
        });
    }

    private static String stripInlineLrcTags(String text) {
        if (text == null || text.isEmpty()) return "";
        String cleaned = LRC_INLINE_WORD_TAG_PATTERN.matcher(text).replaceAll("");
        cleaned = LRC_INLINE_BRACKET_TAG_PATTERN.matcher(cleaned).replaceAll("");
        return cleaned.replaceAll("\\s+", " ").trim();
    }

    private static int parseLrcTimestampMs(String body, boolean preferHms) {
        if (body == null) return -1;
        String s = body.trim().replace("..", ".").replace(",", ".");
        if (s.isEmpty()) return -1;
        String[] parts = s.split(":");
        try {
            if (parts.length == 2) {
                int mins = Integer.parseInt(parts[0].trim());
                double secs = Double.parseDouble(parts[1].trim());
                if (mins < 0 || secs < 0) return -1;
                return (int) Math.round((mins * 60.0 + secs) * 1000.0);
            } else if (parts.length == 3) {
                String p0 = parts[0].trim();
                String p1 = parts[1].trim();
                String p2 = parts[2].trim();
                if (p2.indexOf('.') >= 0) {
                    int hrs = Integer.parseInt(p0);
                    int mins = Integer.parseInt(p1);
                    double secs = Double.parseDouble(p2);
                    if (hrs < 0 || mins < 0 || secs < 0) return -1;
                    return (int) Math.round((hrs * 3600.0 + mins * 60.0 + secs) * 1000.0);
                }
                int a = Integer.parseInt(p0);
                int b = Integer.parseInt(p1);
                int c = Integer.parseInt(p2);
                if (a < 0 || b < 0 || c < 0) return -1;
                if (!preferHms || c >= 60) {
                    double frac = p2.length() <= 3 ? Double.parseDouble("0." + p2) : (c / 1000.0);
                    return (int) Math.round((a * 60.0 + b + frac) * 1000.0);
                }
                return (a * 3600 + b * 60 + c) * 1000;
            }
        } catch (Exception ignored) {}
        return -1;
    }

    private static void sortLyricLines(java.util.List<LyricLine> list) {
        java.util.Collections.sort(list, new java.util.Comparator<LyricLine>() {
            @Override
            public int compare(LyricLine a, LyricLine b) {
                if (a.timeMs < b.timeMs) return -1;
                if (a.timeMs > b.timeMs) return 1;
                return 0;
            }
        });
    }

    private static java.util.List<LyricLine> parseLrcLines(String lrc, boolean hasTimestamps, int totalDurationMs) {
        java.util.List<LyricLine> result = new java.util.ArrayList<LyricLine>();
        if (lrc == null) return result;
        String clean = lrc;
        if (clean.startsWith("\uFEFF")) {
            clean = clean.substring(1);
        }
        String[] lines = clean.split("\\r?\\n");
        boolean preferHms = totalDurationMs >= 3600000;
        int offsetMs = 0;

        if (hasTimestamps) {
            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (line.isEmpty()) continue;
                java.util.List<Integer> timestamps = new java.util.ArrayList<Integer>();
                int pos = 0;
                boolean skipLine = false;
                while (pos < line.length()) {
                    java.util.regex.Matcher m = LRC_LEADING_TAG_PATTERN.matcher(line.substring(pos));
                    if (!m.find()) break;
                    String tagBody = m.group(1);
                    java.util.regex.Matcher offM = LRC_OFFSET_PATTERN.matcher(tagBody);
                    if (offM.matches()) {
                        try {
                            offsetMs = Integer.parseInt(offM.group(1));
                        } catch (Exception ignored) {}
                        pos += m.end();
                        if (line.substring(pos).trim().isEmpty()) {
                            skipLine = true;
                            break;
                        }
                        continue;
                    }
                    int tsMs = parseLrcTimestampMs(tagBody, preferHms);
                    if (tsMs >= 0) {
                        timestamps.add(tsMs);
                        pos += m.end();
                        continue;
                    }
                    if (timestamps.isEmpty() && LRC_META_PATTERN.matcher(tagBody).matches()) {
                        pos += m.end();
                        if (line.substring(pos).trim().isEmpty()) {
                            skipLine = true;
                            break;
                        }
                        continue;
                    }
                    break;
                }
                if (skipLine || timestamps.isEmpty()) continue;
                String text = stripInlineLrcTags(line.substring(pos));
                if (!text.isEmpty()) {
                    for (int tIdx = 0; tIdx < timestamps.size(); tIdx++) {
                        int adjustedMs = Math.max(0, timestamps.get(tIdx) - offsetMs);
                        result.add(new LyricLine(adjustedMs, text));
                    }
                }
            }
            if (!result.isEmpty()) {
                sortLyricLines(result);
                return result;
            }
        }

        // Plain/unsynced fallback (either hasTimestamps == false or source returned plain text)
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) continue;
            int pos = 0;
            boolean skipMeta = false;
            int tsCount = 0;
            while (pos < line.length()) {
                java.util.regex.Matcher m = LRC_LEADING_TAG_PATTERN.matcher(line.substring(pos));
                if (!m.find()) break;
                String tagBody = m.group(1);
                if (parseLrcTimestampMs(tagBody, preferHms) >= 0) {
                    tsCount++;
                    pos += m.end();
                } else if (tsCount == 0 && (LRC_OFFSET_PATTERN.matcher(tagBody).matches() || LRC_META_PATTERN.matcher(tagBody).matches())) {
                    pos += m.end();
                    if (line.substring(pos).trim().isEmpty()) {
                        skipMeta = true;
                        break;
                    }
                } else {
                    break;
                }
            }
            if (skipMeta) continue;
            String text = stripInlineLrcTags(line.substring(pos));
            if (!text.isEmpty()) {
                result.add(new LyricLine(-1, text));
            }
        }
        return result;
    }

    private void parseLrc(String lrc, boolean hasTimestamps) {
        currentLyrics.clear();
        currentLyrics.addAll(parseLrcLines(lrc, hasTimestamps, currentLengthMs));
        renderLyrics();
    }

    private void renderLyrics() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (lyricsContent != null) {
                    clearContainerViews(lyricsContent);
                    for (int i = 0; i < currentLyrics.size(); i++) {
                        LyricLine ll = currentLyrics.get(i);
                        TextView tv = new TextView(MainActivity.this);
                        tv.setText(ll.text.isEmpty() ? "..." : ll.text);
                        tv.setTextColor(0xFF8892b0); // Dim
                        tv.setTextSize(22);
                        tv.setTypeface(null, Typeface.NORMAL);
                        tv.setPadding(0, 20, 0, 20);
                        tv.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                        tv.setLayoutParams(new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
                        ll.view = tv;
                        final int index = i;
                        tv.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                int ms = currentLyrics.get(index).timeMs;
                                if (ms >= 0) {
                                    seekTo(ms, true);
                                }
                            }
                        });
                        lyricsContent.addView(tv);
                    }
                    // Force updateLyricsSync to apply colors immediately and after view layout pass
                    currentLyricLineIndex = -2;
                    updateLyricsSync(getLivePositionMs());
                    if (musicLyrics != null) {
                        musicLyrics.post(new Runnable() {
                            @Override
                            public void run() {
                                currentLyricLineIndex = -2;
                                updateLyricsSync(getLivePositionMs());
                            }
                        });
                    }
                }
            }
        });
    }

    private void updateLyricsSync(int positionMs) {
        if (currentLyrics.isEmpty() || lyricsContent == null || musicLyrics == null || musicLyrics.getVisibility() != View.VISIBLE) {
            return;
        }
        if (currentLyrics.get(0).timeMs < 0) {
            return;
        }
        int newIndex = -1;
        for (int i = 0; i < currentLyrics.size(); i++) {
            int lineTime = currentLyrics.get(i).timeMs;
            if (lineTime >= 0 && positionMs >= lineTime) {
                newIndex = i;
            } else if (lineTime >= 0 && positionMs < lineTime) {
                break;
            }
        }
        if (newIndex != currentLyricLineIndex) {
            // Un-highlight previous active line (if valid)
            if (currentLyricLineIndex >= 0 && currentLyricLineIndex < currentLyrics.size()) {
                LyricLine oldLine = currentLyrics.get(currentLyricLineIndex);
                if (oldLine != null && oldLine.view != null) {
                    oldLine.view.setTextColor(0xFF8892b0);
                    oldLine.view.setTypeface(null, Typeface.NORMAL);
                }
            }
            
            // Highlight new active line (if valid)
            if (newIndex >= 0 && newIndex < currentLyrics.size()) {
                LyricLine newLine = currentLyrics.get(newIndex);
                if (newLine != null && newLine.view != null) {
                    newLine.view.setTextColor(0xFF00d4ff);
                    newLine.view.setTypeface(null, Typeface.BOLD);
                    if (musicLyrics.getHeight() > 0) {
                        int scrollY = newLine.view.getTop() - (musicLyrics.getHeight() / 2) + (newLine.view.getHeight() / 2);
                        musicLyrics.smoothScrollTo(0, Math.max(0, scrollY));
                    }
                }
            }
            
            currentLyricLineIndex = newIndex;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        isLocalIndexingPolling = false;
        isLocalFpPolling = false;
        localArtLoadGeneration++;
        handler.removeCallbacksAndMessages(null);
        handler.removeCallbacks(pollLocalIndexingRunnable);
        handler.removeCallbacks(pollLocalFpRunnable);
        handler.removeCallbacks(pollLocalPlayer);
        try {
            localArtExecutor.shutdownNow();
        } catch (Exception ignored) {}
        if (bitmapCache != null) {
            bitmapCache.clear();
        }
    }

    // =========================================================================
    // LOCAL MUSIC AUDIO QUALITY PREFERENCES & POPUP
    // =========================================================================

    private String getGlobalQualityPref() {
        String val = prefs != null ? prefs.getString("local_quality_global", "ask") : "ask";
        if ("highest".equalsIgnoreCase(val)) return "highest";
        if ("lowest".equalsIgnoreCase(val)) return "lowest";
        return "ask";
    }

    private void setGlobalQualityPref(String rule) {
        String norm = "ask";
        if ("highest".equalsIgnoreCase(rule)) norm = "highest";
        else if ("lowest".equalsIgnoreCase(rule)) norm = "lowest";
        if (prefs != null) {
            prefs.edit().putString("local_quality_global", norm).commit();
        }
        if (api != null) {
            try {
                api.get("/api/config/set?key=local_quality_global&value=" + java.net.URLEncoder.encode(norm, "UTF-8"), null);
            } catch (Exception ignored) {}
        }
    }

    private JSONObject getPerSongQualityRulesJson() {
        if (prefs == null) return new JSONObject();
        String raw = prefs.getString("local_quality_songs", "{}");
        try {
            return new JSONObject(raw != null && !raw.isEmpty() ? raw : "{}");
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private JSONObject getPerSongQualityLabelsJson() {
        if (prefs == null) return new JSONObject();
        String raw = prefs.getString("local_quality_song_labels", "{}");
        try {
            return new JSONObject(raw != null && !raw.isEmpty() ? raw : "{}");
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private void savePerSongQualityRulesJson(JSONObject rules, JSONObject labels) {
        String rulesStr = rules != null ? rules.toString() : "{}";
        String labelsStr = labels != null ? labels.toString() : "{}";
        if (prefs != null) {
            prefs.edit()
                .putString("local_quality_songs", rulesStr)
                .putString("local_quality_song_labels", labelsStr)
                .commit();
        }
        if (api != null) {
            try {
                api.get("/api/config/set?key=local_quality_songs&value=" + java.net.URLEncoder.encode(rulesStr, "UTF-8"), null);
                api.get("/api/config/set?key=local_quality_song_labels&value=" + java.net.URLEncoder.encode(labelsStr, "UTF-8"), null);
            } catch (Exception ignored) {}
        }
    }

    private String getSongQualityPref(String groupKey) {
        if (groupKey == null || groupKey.isEmpty()) return "";
        JSONObject rules = getPerSongQualityRulesJson();
        String r = rules.optString(groupKey, "");
        if ("highest".equalsIgnoreCase(r)) return "highest";
        if ("lowest".equalsIgnoreCase(r)) return "lowest";
        return "";
    }

    private void setSongQualityPref(String groupKey, String songLabel, String rule) {
        if (groupKey == null || groupKey.isEmpty()) return;
        JSONObject rules = getPerSongQualityRulesJson();
        JSONObject labels = getPerSongQualityLabelsJson();
        try {
            if ("highest".equalsIgnoreCase(rule) || "lowest".equalsIgnoreCase(rule)) {
                rules.put(groupKey, rule.toLowerCase());
                if (songLabel != null && !songLabel.isEmpty()) {
                    labels.put(groupKey, songLabel);
                }
            } else {
                rules.remove(groupKey);
                labels.remove(groupKey);
            }
        } catch (Exception ignored) {}
        savePerSongQualityRulesJson(rules, labels);
    }

    private void removeSongQualityPref(String groupKey) {
        if (groupKey == null || groupKey.isEmpty()) return;
        JSONObject rules = getPerSongQualityRulesJson();
        JSONObject labels = getPerSongQualityLabelsJson();
        rules.remove(groupKey);
        labels.remove(groupKey);
        savePerSongQualityRulesJson(rules, labels);
    }

    private void clearAllSongQualityPrefs() {
        savePerSongQualityRulesJson(new JSONObject(), new JSONObject());
    }

    private void syncQualityPrefsFromServer() {
        if (api == null) return;
        api.get("/api/config", new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject cfg = new JSONObject(response);
                            if (cfg.has("local_quality_global")) {
                                String g = cfg.optString("local_quality_global", "");
                                if ("highest".equalsIgnoreCase(g) || "lowest".equalsIgnoreCase(g) || "ask".equalsIgnoreCase(g)) {
                                    if (prefs != null) prefs.edit().putString("local_quality_global", g.toLowerCase()).commit();
                                }
                            }
                            if (cfg.has("local_quality_songs")) {
                                Object rawSongs = cfg.opt("local_quality_songs");
                                JSONObject parsedRules = null;
                                if (rawSongs instanceof JSONObject) {
                                    parsedRules = (JSONObject) rawSongs;
                                } else if (rawSongs instanceof String && ((String) rawSongs).trim().startsWith("{")) {
                                    parsedRules = new JSONObject(((String) rawSongs).trim());
                                }
                                if (parsedRules != null && prefs != null) {
                                    prefs.edit().putString("local_quality_songs", parsedRules.toString()).commit();
                                }
                            }
                            if (cfg.has("local_quality_song_labels")) {
                                Object rawLabels = cfg.opt("local_quality_song_labels");
                                JSONObject parsedLabels = null;
                                if (rawLabels instanceof JSONObject) {
                                    parsedLabels = (JSONObject) rawLabels;
                                } else if (rawLabels instanceof String && ((String) rawLabels).trim().startsWith("{")) {
                                    parsedLabels = new JSONObject(((String) rawLabels).trim());
                                }
                                if (parsedLabels != null && prefs != null) {
                                    prefs.edit().putString("local_quality_song_labels", parsedLabels.toString()).commit();
                                }
                            }
                            updateLocalQualitySettingsUi();
                        } catch (Exception ignored) {}
                    }
                });
            }
            @Override
            public void onError(String error) {}
        });
    }

    private String formatQualityRuleLabel(String rule) {
        if ("highest".equalsIgnoreCase(rule)) return "Always Highest Quality";
        if ("lowest".equalsIgnoreCase(rule)) return "Always Lowest Quality";
        return "Always Ask (Popup)";
    }

    private void updateLocalQualitySettingsUi() {
        String globalRule = getGlobalQualityPref();
        if (btnLocalQualityDefault != null) {
            btnLocalQualityDefault.setText(formatQualityRuleLabel(globalRule));
        }
        JSONObject rules = getPerSongQualityRulesJson();
        int count = rules.length();
        if (localQualitySongsSummary != null) {
            localQualitySongsSummary.setText(count == 0
                ? "Per-Song Saved Quality Rules: None"
                : ("Per-Song Saved Quality Rules: " + count + (count == 1 ? " song" : " songs")));
        }
        if (btnLocalQualityManageSongs != null) {
            btnLocalQualityManageSongs.setText(count == 0 ? "Manage Song Rules" : ("Manage (" + count + ")"));
        }
    }

    private void showManagePerSongQualityRulesDialog() {
        final JSONObject rules = getPerSongQualityRulesJson();
        final JSONObject labels = getPerSongQualityLabelsJson();
        final java.util.ArrayList<String> keys = new java.util.ArrayList<String>();
        final java.util.ArrayList<String> displayItems = new java.util.ArrayList<String>();

        java.util.Iterator<?> it = rules.keys();
        while (it.hasNext()) {
            String k = String.valueOf(it.next());
            String r = rules.optString(k, "");
            if (r == null || r.isEmpty()) continue;
            String lbl = labels.optString(k, "");
            if (lbl == null || lbl.isEmpty()) {
                lbl = k.replace("|||", " — ");
            }
            String ruleTag = "highest".equalsIgnoreCase(r) ? "Always Highest" : "Always Lowest";
            keys.add(k);
            displayItems.add(lbl + "  [" + ruleTag + "]");
        }

        if (keys.isEmpty()) {
            new AlertDialog.Builder(MainActivity.this)
                .setTitle("Per-Song Quality Rules")
                .setMessage("No per-song audio quality rules saved yet.\n\nTap Play (or long-press Play) on any multi-quality song in Local Music to save a rule for that song.")
                .setPositiveButton("OK", null)
                .show();
            return;
        }

        String[] itemsArr = displayItems.toArray(new String[0]);
        new AlertDialog.Builder(MainActivity.this)
            .setTitle("Per-Song Quality Rules (Tap a song to change)")
            .setItems(itemsArr, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    final String selectedKey = keys.get(which);
                    final String selectedLabel = labels.optString(selectedKey, selectedKey.replace("|||", " — "));
                    String[] opts = new String[]{
                        "Always Play Highest Quality",
                        "Always Play Lowest Quality",
                        "Remove Rule (Use All-Songs Default / Ask)"
                    };
                    new AlertDialog.Builder(MainActivity.this)
                        .setTitle(selectedLabel)
                        .setItems(opts, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d2, int optIdx) {
                                if (optIdx == 0) {
                                    setSongQualityPref(selectedKey, selectedLabel, "highest");
                                    showToast("Set Highest Quality for " + selectedLabel, true);
                                } else if (optIdx == 1) {
                                    setSongQualityPref(selectedKey, selectedLabel, "lowest");
                                    showToast("Set Lowest Quality for " + selectedLabel, true);
                                } else {
                                    removeSongQualityPref(selectedKey);
                                    showToast("Removed custom rule for " + selectedLabel, true);
                                }
                                updateLocalQualitySettingsUi();
                                if (tabLocalMusic != null && tabLocalMusic.getVisibility() == View.VISIBLE && currentLocalSubTab == 0) {
                                    loadLocalSongs(currentLocalCommittedQuery, null);
                                }
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
                }
            })
            .setNeutralButton("Clear All Song Rules", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    clearAllSongQualityPrefs();
                    updateLocalQualitySettingsUi();
                    showToast("Cleared all per-song quality rules", true);
                    if (tabLocalMusic != null && tabLocalMusic.getVisibility() == View.VISIBLE && currentLocalSubTab == 0) {
                        loadLocalSongs(currentLocalCommittedQuery, null);
                    }
                }
            })
            .setNegativeButton("Close", null)
            .show();
    }

    private void executeVariantAction(JSONObject variant, JSONObject parentGroup, boolean isQueueAction, Button triggerBtn) {
        if (variant == null) return;
        String fp = variant.optString("file_path", "");
        String title = variant.optString("title", parentGroup != null ? parentGroup.optString("title", "Untitled") : "Untitled");
        String artist = variant.optString("artist", parentGroup != null ? parentGroup.optString("artist", "Unknown Artist") : "Unknown Artist");
        String album = variant.optString("album", parentGroup != null ? parentGroup.optString("album", "") : "");
        boolean hasArt = variant.optBoolean("has_art", parentGroup != null && parentGroup.optBoolean("has_art", false));
        String shortQ = variant.optString("short_quality", "");
        if (isQueueAction) {
            queueLocalSong(fp, title + (shortQ.isEmpty() ? "" : " (" + shortQ + ")"), triggerBtn);
        } else {
            playLocalSong(fp, title, artist, album, hasArt, shortQ, triggerBtn);
        }
    }

    private void handleLocalSongAction(final JSONObject songObj, final boolean isQueueAction, final boolean forcePopup, final Button triggerBtn) {
        if (songObj == null) return;
        JSONArray variants = songObj.optJSONArray("variants");
        int count = variants != null ? variants.length() : 0;
        String groupKey = songObj.optString("group_key", "");

        if (count <= 1 && !forcePopup) {
            if (count == 1) {
                executeVariantAction(variants.optJSONObject(0), songObj, isQueueAction, triggerBtn);
            } else {
                String fp = songObj.optString("file_path", "");
                String title = songObj.optString("title", songObj.optString("file_name", "Untitled"));
                String artist = songObj.optString("artist", "Unknown Artist");
                String album = songObj.optString("album", "");
                boolean hasArt = songObj.optBoolean("has_art", false);
                if (isQueueAction) {
                    queueLocalSong(fp, title, triggerBtn);
                } else {
                    playLocalSong(fp, title, artist, album, hasArt, songObj.optString("quality_summary", ""), triggerBtn);
                }
            }
            return;
        }

        if (!forcePopup) {
            String songRule = getSongQualityPref(groupKey);
            String effectiveRule = !songRule.isEmpty() ? songRule : getGlobalQualityPref();
            if ("highest".equalsIgnoreCase(effectiveRule) && count >= 1) {
                executeVariantAction(variants.optJSONObject(0), songObj, isQueueAction, triggerBtn);
                return;
            } else if ("lowest".equalsIgnoreCase(effectiveRule) && count >= 1) {
                executeVariantAction(variants.optJSONObject(count - 1), songObj, isQueueAction, triggerBtn);
                return;
            }
        }

        showAudioQualityPopup(songObj, isQueueAction, triggerBtn);
    }

    private void showAudioQualityPopup(final JSONObject songObj, final boolean isQueueAction, final Button triggerBtn) {
        if (songObj == null) return;
        JSONArray variants = songObj.optJSONArray("variants");
        if (variants == null || variants.length() == 0) {
            JSONObject single = new JSONObject();
            try {
                single.put("file_path", songObj.optString("file_path", ""));
                single.put("title", songObj.optString("title", "Untitled"));
                single.put("artist", songObj.optString("artist", "Unknown Artist"));
                single.put("album", songObj.optString("album", ""));
                single.put("has_art", songObj.optBoolean("has_art", false));
                single.put("quality_label", songObj.optString("quality_summary", "Standard Audio"));
                single.put("short_quality", songObj.optString("quality_summary", ""));
            } catch (Exception ignored) {}
            variants = new JSONArray();
            variants.put(single);
        }

        final String groupKey = songObj.optString("group_key", "");
        final String title = songObj.optString("title", songObj.optString("file_name", "Untitled"));
        final String artist = songObj.optString("artist", "Unknown Artist");
        final String songDisplayLabel = title + " — " + artist;
        final String existingSongRule = getSongQualityPref(groupKey);
        final String existingGlobalRule = getGlobalQualityPref();

        ScrollView scroll = new ScrollView(MainActivity.this);
        LinearLayout root = new LinearLayout(MainActivity.this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(22, 16, 22, 16);
        scroll.addView(root);

        TextView tvHeader = new TextView(MainActivity.this);
        tvHeader.setText(title + "  •  " + artist);
        tvHeader.setTextSize(15);
        tvHeader.setTypeface(null, Typeface.BOLD);
        tvHeader.setTextColor(0xFF00d4ff);
        tvHeader.setPadding(0, 0, 0, 10);
        root.addView(tvHeader);

        TextView tvPrompt = new TextView(MainActivity.this);
        tvPrompt.setText(isQueueAction
            ? "Select which audio quality version to add to queue:"
            : "Select which audio quality version to play:");
        tvPrompt.setTextSize(13);
        tvPrompt.setPadding(0, 0, 0, 8);
        root.addView(tvPrompt);

        final CheckBox cbSongHighest = new CheckBox(MainActivity.this);
        cbSongHighest.setText("Always play this song in the highest quality");
        cbSongHighest.setTextSize(13);
        cbSongHighest.setChecked("highest".equalsIgnoreCase(existingSongRule));
        root.addView(cbSongHighest);

        final CheckBox cbSongLowest = new CheckBox(MainActivity.this);
        cbSongLowest.setText("Always play this song in the lowest quality");
        cbSongLowest.setTextSize(13);
        cbSongLowest.setChecked("lowest".equalsIgnoreCase(existingSongRule));
        root.addView(cbSongLowest);

        final CheckBox cbAllHighest = new CheckBox(MainActivity.this);
        cbAllHighest.setText("Always play all songs in highest quality");
        cbAllHighest.setTextSize(13);
        cbAllHighest.setChecked("highest".equalsIgnoreCase(existingGlobalRule));
        root.addView(cbAllHighest);

        final CheckBox cbAllLowest = new CheckBox(MainActivity.this);
        cbAllLowest.setText("Always play all songs in lowest quality");
        cbAllLowest.setTextSize(13);
        cbAllLowest.setChecked("lowest".equalsIgnoreCase(existingGlobalRule));
        root.addView(cbAllLowest);

        cbSongHighest.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (isChecked && cbSongLowest.isChecked()) {
                    cbSongLowest.setChecked(false);
                }
            }
        });
        cbSongLowest.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (isChecked && cbSongHighest.isChecked()) {
                    cbSongHighest.setChecked(false);
                }
            }
        });
        cbAllHighest.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (isChecked && cbAllLowest.isChecked()) {
                    cbAllLowest.setChecked(false);
                }
            }
        });
        cbAllLowest.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (isChecked && cbAllHighest.isChecked()) {
                    cbAllHighest.setChecked(false);
                }
            }
        });

        LinearLayout variantsBox = new LinearLayout(MainActivity.this);
        variantsBox.setOrientation(LinearLayout.VERTICAL);
        variantsBox.setPadding(0, 12, 0, 4);
        root.addView(variantsBox);

        final AlertDialog dialog = new AlertDialog.Builder(MainActivity.this)
            .setTitle("What audio quality do you want?")
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .create();

        final int totalVariants = variants.length();
        final JSONArray finalVariants = variants;
        for (int i = 0; i < totalVariants; i++) {
            final JSONObject vObj = finalVariants.optJSONObject(i);
            if (vObj == null) continue;
            String qLabel = vObj.optString("quality_label", vObj.optString("short_quality", "Audio File"));
            String rankTag = "";
            if (totalVariants > 1) {
                if (i == 0) rankTag = "  [Highest]";
                else if (i == totalVariants - 1) rankTag = "  [Lowest]";
            }
            Button qBtn = new Button(MainActivity.this);
            qBtn.setText((isQueueAction ? "+ Queue: " : "Play: ") + qLabel + rankTag);
            styleDynamicButton(qBtn);
            qBtn.setPadding(16, 14, 16, 14);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.FILL_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.setMargins(0, 0, 0, 8);
            qBtn.setLayoutParams(blp);

            qBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean rulesChanged = false;
                    if (!groupKey.isEmpty()) {
                        if (cbSongHighest.isChecked()) {
                            setSongQualityPref(groupKey, songDisplayLabel, "highest");
                            rulesChanged = true;
                        } else if (cbSongLowest.isChecked()) {
                            setSongQualityPref(groupKey, songDisplayLabel, "lowest");
                            rulesChanged = true;
                        } else if (!existingSongRule.isEmpty()) {
                            removeSongQualityPref(groupKey);
                            rulesChanged = true;
                        }
                    }

                    if (cbAllHighest.isChecked()) {
                        setGlobalQualityPref("highest");
                        rulesChanged = true;
                    } else if (cbAllLowest.isChecked()) {
                        setGlobalQualityPref("lowest");
                        rulesChanged = true;
                    } else if (!"ask".equalsIgnoreCase(existingGlobalRule)) {
                        setGlobalQualityPref("ask");
                        rulesChanged = true;
                    }

                    updateLocalQualitySettingsUi();
                    dialog.dismiss();
                    executeVariantAction(vObj, songObj, isQueueAction, triggerBtn);
                    if (rulesChanged && currentLocalSubTab == 0) {
                        loadLocalSongs(currentLocalCommittedQuery, null);
                    }
                }
            });
            variantsBox.addView(qBtn);
        }

        dialog.show();
    }

    // =========================================================================
    // LOCAL MUSIC MANAGEMENT & PYMUSICINDEXER BRIDGE
    // =========================================================================

    private void showLocalScreen(int screenId) {
        if (localScreenFolders != null) localScreenFolders.setVisibility(screenId == 1 ? View.VISIBLE : View.GONE);
        if (localScreenIndexing != null) localScreenIndexing.setVisibility(screenId == 2 ? View.VISIBLE : View.GONE);
        if (localScreenFingerprint != null) localScreenFingerprint.setVisibility(screenId == 3 ? View.VISIBLE : View.GONE);
        if (localScreenLibrary != null) localScreenLibrary.setVisibility(screenId == 4 ? View.VISIBLE : View.GONE);
    }

    private void executeLocalSearch(final Button triggerBtn) {
        String q = localSearchInput != null ? localSearchInput.getText().toString().trim() : "";
        currentLocalCommittedQuery = q;
        currentLocalSongsOffset = 0;
        currentLocalArtistsOffset = 0;
        currentLocalAlbumsOffset = 0;
        currentLocalUnindexedOffset = 0;
        if (!q.isEmpty()) {
            currentLocalFilterArtist = null;
            currentLocalFilterAlbum = null;
            currentLocalFilterAlbumArtist = null;
        }
        if (currentLocalSubTab == 1) {
            loadLocalArtists(triggerBtn);
        } else if (currentLocalSubTab == 2) {
            loadLocalAlbums(triggerBtn);
        } else if (currentLocalSubTab == 4) {
            loadLocalUnindexed(q, triggerBtn);
        } else if (currentLocalSubTab == 3) {
            switchLocalLibrarySubTab(0, triggerBtn);
        } else {
            loadLocalSongs(q, triggerBtn);
        }
    }

    private void refreshLocalMusicState() {
        if (api == null) return;
        final Button tabBtn = (tabButtons != null && tabButtons.length > TAB_LOCAL_MUSIC) ? tabButtons[TAB_LOCAL_MUSIC] : null;
        if (tabBtn != null) startButtonSpinner(tabBtn);
        api.get("/api/indexer/status", new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                if (tabBtn != null) stopButtonSpinner(tabBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            boolean isScanning = json.optBoolean("is_scanning", false);
                            boolean isFingerprinting = json.optBoolean("is_fingerprinting", false);
                            boolean hasFolders = json.optBoolean("has_configured_folders", false);
                            JSONObject player = json.optJSONObject("player_status");
                            updateLocalPlayerUi(player);

                            if (isScanning) {
                                showLocalScreen(2);
                                startLocalIndexingPoll();
                            } else if (isFingerprinting) {
                                showLocalScreen(3);
                                switchReviewTab(currentReviewTab, null);
                                startFingerprintActionPoll("VLC Verify & Album Art");
                            } else if (!hasFolders) {
                                showLocalScreen(1);
                                loadLocalFolderBrowser("", null);
                                loadConfiguredFolders();
                            } else {
                                showLocalScreen(4);
                                switchLocalLibrarySubTab(currentLocalSubTab, null);
                            }
                        } catch (Exception e) {}
                    }
                });
            }
            @Override
            public void onError(String error) {
                if (tabBtn != null) stopButtonSpinner(tabBtn);
                showToast("Could not reach local music service", false);
            }
        });
    }

    private void loadLocalFolderBrowser(final String path, final Button triggerBtn) {
        if (api == null) return;
        currentBrowsedPath = path;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        String encoded = "";
        try { encoded = java.net.URLEncoder.encode(path, "UTF-8"); } catch (Exception e) {}
        api.get("/api/indexer/browse?path=" + encoded, new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            final boolean isDrives = json.optBoolean("is_drives", false);
                            final String cur = json.optString("current_path", "");
                            final String parent = json.optString("parent_path", "");
                            currentBrowsedPath = cur;

                            if (localFolderCurrentPath != null) {
                                localFolderCurrentPath.setText(cur.isEmpty() ? "Browsing: Root Drives" : cur);
                            }

                            if (btnLocalFolderUp != null) {
                                btnLocalFolderUp.setEnabled(!isDrives);
                                btnLocalFolderUp.setOnClickListener(new View.OnClickListener() {
                                    @Override
                                    public void onClick(View v) {
                                        loadLocalFolderBrowser(parent != null ? parent : "", (Button) v);
                                    }
                                });
                            }

                            if (localBrowserItemsContainer != null) {
                                localBrowserItemsContainer.removeAllViews();
                                JSONArray folders = json.optJSONArray("folders");
                                if (folders != null && folders.length() > 0) {
                                    for (int i = 0; i < folders.length(); i++) {
                                        final String name = folders.getString(i);
                                        final Button itemBtn = new Button(MainActivity.this);
                                        itemBtn.setText(isDrives ? ("[Drive] " + name) : ("[Folder] " + name));
                                        styleDynamicButton(itemBtn);
                                        itemBtn.setGravity(android.view.Gravity.LEFT | android.view.Gravity.CENTER_VERTICAL);
                                        itemBtn.setPadding(20, 15, 20, 15);
                                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                            LinearLayout.LayoutParams.FILL_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                                        lp.setMargins(0, 0, 0, 6);
                                        itemBtn.setLayoutParams(lp);

                                        itemBtn.setOnClickListener(new View.OnClickListener() {
                                            @Override
                                            public void onClick(View v) {
                                                String nextPath = isDrives ? name : (cur.endsWith("\\") ? cur + name : cur + "\\" + name);
                                                loadLocalFolderBrowser(nextPath, itemBtn);
                                            }
                                        });
                                        localBrowserItemsContainer.addView(itemBtn);
                                    }
                                } else {
                                    TextView empty = new TextView(MainActivity.this);
                                    empty.setText("No subdirectories found.");
                                    empty.setTextColor(0xFF8892b0);
                                    empty.setPadding(20, 20, 20, 20);
                                    localBrowserItemsContainer.addView(empty);
                                }
                            }
                        } catch (Exception e) {}
                    }
                });
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed to browse: " + error, false);
            }
        });
    }

    private void loadConfiguredFolders() {
        if (api == null) return;
        api.get("/api/indexer/folders", new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            JSONArray folders = json.optJSONArray("folders");
                            renderSelectedFolders(folders);
                        } catch (Exception e) {}
                    }
                });
            }
            @Override
            public void onError(String error) {}
        });
    }

    private void renderSelectedFolders(JSONArray folders) {
        if (localSelectedFoldersContainer == null) return;
        localSelectedFoldersContainer.removeAllViews();
        if (folders == null || folders.length() == 0) {
            TextView none = new TextView(this);
            none.setText("No folders configured yet. Navigate to your music directory and tap '+ Set Folder'.");
            none.setTextColor(0xFF8892b0);
            none.setTextSize(12);
            none.setPadding(10, 10, 10, 10);
            localSelectedFoldersContainer.addView(none);
            return;
        }

        for (int i = 0; i < folders.length(); i++) {
            final String folderPath = folders.optString(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(6, 6, 6, 6);

            TextView tv = new TextView(this);
            tv.setText("✓ " + folderPath);
            tv.setTextColor(0xFFffffff);
            tv.setTextSize(13);
            LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
            tv.setLayoutParams(tvLp);
            row.addView(tv);

            final Button btnRemove = new Button(this);
            btnRemove.setText("✕ Remove");
            btnRemove.setTextColor(0xFFff5252);
            btnRemove.setTextSize(11);
            styleDynamicButton(btnRemove);
            btnRemove.setPadding(12, 6, 12, 6);
            btnRemove.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    removeConfiguredFolder(folderPath, btnRemove);
                }
            });
            row.addView(btnRemove);

            localSelectedFoldersContainer.addView(row);
        }
    }

    private void addConfiguredFolder(final String folder, final Button triggerBtn) {
        if (api == null || folder == null || folder.isEmpty()) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        String encoded = "";
        try { encoded = java.net.URLEncoder.encode(folder, "UTF-8"); } catch (Exception e) {}
        api.get("/api/indexer/folders/add?folder=" + encoded, new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            renderSelectedFolders(json.optJSONArray("folders"));
                            showToast("Added folder: " + folder, true);
                        } catch (Exception e) {}
                    }
                });
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed to add: " + error, false);
            }
        });
    }

    private void removeConfiguredFolder(String folder, final Button triggerBtn) {
        if (api == null || folder == null) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        String encoded = "";
        try { encoded = java.net.URLEncoder.encode(folder, "UTF-8"); } catch (Exception e) {}
        api.get("/api/indexer/folders/remove?folder=" + encoded, new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            renderSelectedFolders(json.optJSONArray("folders"));
                            showToast("Folder removed", true);
                        } catch (Exception e) {}
                    }
                });
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed to remove: " + error, false);
            }
        });
    }

    private void startLocalScanAndShowProgress(final Button triggerBtn) {
        if (api == null) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        showLocalScreen(2);
        if (localIdxBar != null) localIdxBar.setProgress(0);
        if (localIdxPercent != null) localIdxPercent.setText("0%");
        if (localIdxFile != null) localIdxFile.setText("Starting scan...");
        if (localIdxCount != null) localIdxCount.setText("Songs indexed: 0");

        api.get("/api/indexer/scan", new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                startLocalIndexingPoll();
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed to start scan: " + error, false);
            }
        });
    }

    private final Runnable pollLocalIndexingRunnable = new Runnable() {
        @Override
        public void run() {
            if (api == null) return;
            api.get("/api/indexer/status", new ApiClient.Callback() {
                @Override
                public void onSuccess(final String response) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                JSONObject json = new JSONObject(response);
                                boolean isScanning = json.optBoolean("is_scanning", false);
                                JSONObject prog = json.optJSONObject("scan_progress");
                                int pct = prog != null ? prog.optInt("progress_percent", 0) : 0;
                                String curr = prog != null ? prog.optString("current_file", "") : "";
                                int total = json.optInt("total_songs", 0);
                                if (prog != null && prog.has("songs_indexed")) {
                                    total = prog.optInt("songs_indexed", total);
                                }
                                int inc = json.optInt("incomplete_count", 0);
                                int unindexed = json.optInt("unindexed_count", 0);

                                if (localIdxBar != null) localIdxBar.setProgress(pct);
                                if (localIdxPercent != null) localIdxPercent.setText(pct + "%");
                                if (localIdxFile != null) localIdxFile.setText(curr.isEmpty() ? "Indexing..." : "Scanning: " + curr);
                                if (localIdxCount != null) {
                                    localIdxCount.setText("Songs indexed: " + total + " | Needing Verify/Art: " + inc + " | Unindexed: " + unindexed);
                                }

                                if (isScanning) {
                                    handler.postDelayed(pollLocalIndexingRunnable, 1200);
                                } else {
                                    isLocalIndexingPolling = false;
                                    showToast("Indexing complete! " + total + " songs indexed.", true);
                                    if (inc > 0 || unindexed > 0) {
                                        showLocalScreen(3);
                                        currentReviewOffset = 0;
                                        currentReviewUnindexedOffset = 0;
                                        if (inc > 0) {
                                            switchReviewTab(0, null);
                                        } else {
                                            switchReviewTab(1, null);
                                        }
                                    } else {
                                        showLocalScreen(4);
                                        switchLocalLibrarySubTab(currentLocalSubTab, null);
                                    }
                                }
                            } catch (Exception e) {}
                        }
                    });
                }
                @Override
                public void onError(String error) {
                    if (isLocalIndexingPolling) {
                        handler.postDelayed(pollLocalIndexingRunnable, 2500);
                    }
                }
            });
        }
    };

    private void startLocalIndexingPoll() {
        isLocalIndexingPolling = true;
        handler.removeCallbacks(pollLocalIndexingRunnable);
        handler.post(pollLocalIndexingRunnable);
    }

    private void updateReviewFilterButtonsUi() {
        int f = currentReviewFilter;
        if (btnLocalFilterFailed != null) {
            btnLocalFilterFailed.setTextColor(f == 2 ? 0xFFffa726 : 0xFF8892b0);
            btnLocalFilterFailed.setBackgroundColor(f == 2 ? 0xFF3a2810 : 0xFF111827);
        }
        if (btnLocalFilterMissingArt != null) {
            btnLocalFilterMissingArt.setTextColor(f == 3 ? 0xFF00d4ff : 0xFF8892b0);
            btnLocalFilterMissingArt.setBackgroundColor(f == 3 ? 0xFF133854 : 0xFF111827);
        }
        if (btnLocalFilterWorked != null) {
            btnLocalFilterWorked.setTextColor(f == 1 ? 0xFF00ffaa : 0xFF8892b0);
            btnLocalFilterWorked.setBackgroundColor(f == 1 ? 0xFF102d20 : 0xFF111827);
        }
        if (btnLocalFilterAll != null) {
            btnLocalFilterAll.setTextColor(f == 0 ? 0xFF00d4ff : 0xFF8892b0);
            btnLocalFilterAll.setBackgroundColor(f == 0 ? 0xFF1a1f36 : 0xFF111827);
        }
    }

    private String getReviewFilterApiValue(int filter) {
        if (filter == 3) return "missing_art";
        if (filter == 1) return "worked";
        if (filter == 0) return "all";
        return "failed";
    }

    private void switchReviewTab(int tab, Button triggerBtn) {
        currentReviewTab = tab;
        if (btnLocalReviewIncomplete != null) {
            btnLocalReviewIncomplete.setTextColor(tab == 0 ? 0xFF00d4ff : 0xFF8892b0);
            btnLocalReviewIncomplete.setBackgroundColor(tab == 0 ? 0xFF1a1f36 : 0xFF111827);
        }
        if (btnLocalReviewUnindexed != null) {
            btnLocalReviewUnindexed.setTextColor(tab == 1 ? 0xFF00d4ff : 0xFF8892b0);
            btnLocalReviewUnindexed.setBackgroundColor(tab == 1 ? 0xFF1a1f36 : 0xFF111827);
        }
        if (localFpTitle != null) {
            localFpTitle.setText(tab == 0 ? "VLC Metadata Verification & Missing Album Art" : "Unindexed & Failed Files");
        }
        if (localFpSubtitle != null) {
            localFpSubtitle.setText(tab == 0
                ? "Verify missing tags via VLC + online lookup, download missing album covers, and save directly to audio files (50 per page)."
                : "Files that could not be indexed (non-audio, unsupported format, or corrupt) — 50 per page.");
        }
        if (localFpStatsContainer != null) {
            localFpStatsContainer.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        }
        if (localFpActionsContainer != null) {
            localFpActionsContainer.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        }
        if (localFpFilterContainer != null) {
            localFpFilterContainer.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        }
        if (localFpLiveCard != null && tab != 0 && !isLocalFpPolling) {
            localFpLiveCard.setVisibility(View.GONE);
        }
        updateReviewFilterButtonsUi();
        if (tab == 0) {
            loadIncompleteSongs(triggerBtn);
        } else {
            loadUnindexedFiles(localFpItemsContainer, "", currentReviewUnindexedOffset, true, triggerBtn);
        }
    }

    private void switchReviewFilter(int filter, Button triggerBtn) {
        currentReviewFilter = filter;
        currentReviewOffset = 0;
        updateReviewFilterButtonsUi();
        loadIncompleteSongs(triggerBtn);
    }

    private void addPaginationRow(
        LinearLayout container,
        final int totalItems,
        final int offset,
        final int limit,
        final int pageCount,
        final View.OnClickListener onPrev,
        final View.OnClickListener onNext
    ) {
        if (container == null || (totalItems <= limit && offset <= 0)) return;
        LinearLayout pageRow = new LinearLayout(MainActivity.this);
        pageRow.setOrientation(LinearLayout.HORIZONTAL);
        pageRow.setPadding(10, 6, 10, 12);
        pageRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

        Button prevBtn = new Button(MainActivity.this);
        prevBtn.setText("< Prev " + limit);
        styleDynamicButton(prevBtn);
        prevBtn.setEnabled(offset > 0);
        prevBtn.setOnClickListener(onPrev);
        pageRow.addView(prevBtn);

        int startNum = totalItems > 0 ? (offset + 1) : 0;
        int endNum = Math.min(offset + pageCount, totalItems > 0 ? totalItems : offset + pageCount);
        TextView pageInfo = new TextView(MainActivity.this);
        pageInfo.setText("Showing " + startNum + " - " + endNum + " of " + totalItems);
        pageInfo.setTextColor(0xFF8892b0);
        pageInfo.setTextSize(14);
        pageInfo.setGravity(android.view.Gravity.CENTER);
        pageInfo.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        pageRow.addView(pageInfo);

        Button nextBtn = new Button(MainActivity.this);
        nextBtn.setText("Next " + limit + " >");
        styleDynamicButton(nextBtn);
        nextBtn.setEnabled(offset + limit < totalItems);
        nextBtn.setOnClickListener(onNext);
        pageRow.addView(nextBtn);
        container.addView(pageRow);
    }

    private void loadLocalUnindexed(String query, Button triggerBtn) {
        loadUnindexedFiles(localLibraryItemsContainer, query, currentLocalUnindexedOffset, false, triggerBtn);
    }

    private void loadUnindexedFiles(
        final LinearLayout targetContainer,
        final String filterQuery,
        final int offset,
        final boolean isReviewScreen,
        final Button triggerBtn
    ) {
        if (api == null || targetContainer == null) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        if (targetContainer == localLibraryItemsContainer) {
            localArtLoadGeneration++;
            localSongTitleViews.clear();
        }
        clearContainerViews(targetContainer);
        TextView loading = new TextView(this);
        loading.setText("Loading unindexed files...");
        loading.setTextColor(0xFF8892b0);
        loading.setPadding(15, 20, 15, 20);
        targetContainer.addView(loading);

        StringBuilder ep = new StringBuilder("/api/indexer/unindexed?limit=50&offset=" + Math.max(0, offset));
        try {
            if (filterQuery != null && !filterQuery.trim().isEmpty()) {
                ep.append("&q=").append(java.net.URLEncoder.encode(filterQuery.trim(), "UTF-8"));
            }
        } catch (Exception ignored) {}

        api.get(ep.toString(), new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            JSONArray files = json.optJSONArray("unindexed");
                            int total = json.optInt("total", files != null ? files.length() : 0);
                            int respOffset = json.optInt("offset", offset);
                            int respLimit = json.optInt("limit", 50);
                            renderUnindexedList(files, total, respOffset, respLimit, targetContainer, filterQuery, isReviewScreen);
                        } catch (Exception e) {
                            renderUnindexedList(null, 0, 0, 50, targetContainer, filterQuery, isReviewScreen);
                        }
                    }
                });
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        clearContainerViews(targetContainer);
                        TextView err = new TextView(MainActivity.this);
                        err.setText("Failed to load unindexed files.");
                        err.setTextColor(0xFFff5555);
                        err.setPadding(15, 20, 15, 20);
                        targetContainer.addView(err);
                    }
                });
            }
        });
    }

    private void renderUnindexedList(
        JSONArray files,
        final int totalFiles,
        final int offset,
        final int limit,
        final LinearLayout targetContainer,
        final String query,
        final boolean isReviewScreen
    ) {
        if (targetContainer == null) return;
        if (targetContainer == localLibraryItemsContainer) {
            localArtLoadGeneration++;
            localSongTitleViews.clear();
        }
        clearContainerViews(targetContainer);

        if (files == null || files.length() == 0) {
            TextView none = new TextView(this);
            String q = query != null ? query.trim() : "";
            none.setText(q.isEmpty()
                ? "No unindexed files found. All files were successfully processed!"
                : ("No unindexed files matched '" + q + "'."));
            none.setTextColor(q.isEmpty() ? 0xFF00ffaa : 0xFF8892b0);
            none.setTextSize(14);
            none.setPadding(15, 20, 15, 20);
            targetContainer.addView(none);
            return;
        }

        addPaginationRow(
            targetContainer,
            totalFiles,
            offset,
            limit,
            files.length(),
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int nextOff = Math.max(0, offset - limit);
                    if (isReviewScreen) currentReviewUnindexedOffset = nextOff;
                    else currentLocalUnindexedOffset = nextOff;
                    loadUnindexedFiles(targetContainer, query, nextOff, isReviewScreen, (Button) v);
                }
            },
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int nextOff = offset + limit;
                    if (isReviewScreen) currentReviewUnindexedOffset = nextOff;
                    else currentLocalUnindexedOffset = nextOff;
                    loadUnindexedFiles(targetContainer, query, nextOff, isReviewScreen, (Button) v);
                }
            }
        );

        for (int i = 0; i < files.length(); i++) {
            JSONObject u = files.optJSONObject(i);
            if (u == null) continue;

            String fileName = u.optString("file_name", "Unknown File");
            String filePath = u.optString("file_path", "");
            String reason = u.optString("reason", "Not indexed");
            String errorDetails = u.optString("error_details", "");
            String size = u.optString("file_size_human", "");

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundColor(0xFF111827);
            card.setPadding(12, 10, 12, 10);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.FILL_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.setMargins(0, 0, 0, 8);
            card.setLayoutParams(clp);

            LinearLayout r1 = new LinearLayout(this);
            r1.setOrientation(LinearLayout.HORIZONTAL);
            r1.setGravity(android.view.Gravity.CENTER_VERTICAL);
            r1.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.FILL_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            TextView tvName = new TextView(this);
            tvName.setText((offset + i + 1) + ". " + fileName);
            tvName.setTextColor(0xFFffffff);
            tvName.setTextSize(14);
            tvName.setTypeface(null, Typeface.BOLD);
            tvName.setSingleLine(true);
            tvName.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
            tvName.setLayoutParams(nlp);
            r1.addView(tvName);

            boolean isCorrupt = reason.toLowerCase().contains("corrupt") || reason.toLowerCase().contains("failure") || (!errorDetails.isEmpty() && !"null".equals(errorDetails));
            TextView tvBadge = new TextView(this);
            tvBadge.setText(isCorrupt ? "  [CORRUPT]  " : "  [NON-AUDIO]  ");
            tvBadge.setTextColor(isCorrupt ? 0xFFff5555 : 0xFF8892b0);
            tvBadge.setTextSize(11);
            tvBadge.setTypeface(null, Typeface.BOLD);
            tvBadge.setBackgroundColor(isCorrupt ? 0xFF3a1414 : 0xFF1a1f36);
            tvBadge.setPadding(6, 3, 6, 3);
            r1.addView(tvBadge);
            card.addView(r1);

            TextView tvReason = new TextView(this);
            tvReason.setText("Reason: " + reason);
            tvReason.setTextColor(0xFFffa726);
            tvReason.setTextSize(12);
            tvReason.setPadding(0, 4, 0, 0);
            card.addView(tvReason);

            if (!errorDetails.isEmpty() && !"null".equals(errorDetails)) {
                TextView tvErr = new TextView(this);
                tvErr.setText("Error: " + errorDetails);
                tvErr.setTextColor(0xFFff7777);
                tvErr.setTextSize(11);
                tvErr.setPadding(0, 2, 0, 0);
                card.addView(tvErr);
            }

            TextView tvPath = new TextView(this);
            String sub = filePath;
            if (!size.isEmpty()) sub += " (" + size + ")";
            tvPath.setText(sub);
            tvPath.setTextColor(0xFF667085);
            tvPath.setTextSize(11);
            tvPath.setSingleLine(true);
            tvPath.setEllipsize(TextUtils.TruncateAt.END);
            tvPath.setPadding(0, 2, 0, 0);
            card.addView(tvPath);

            targetContainer.addView(card);
        }
    }

    private void loadIncompleteSongs(final Button triggerBtn) {
        if (api == null) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        String filterParam = getReviewFilterApiValue(currentReviewFilter);
        String ep = "/api/indexer/incomplete?filter=" + filterParam + "&limit=50&offset=" + Math.max(0, currentReviewOffset);
        api.get(ep, new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            JSONArray items = json.optJSONArray("items");
                            if (items == null) {
                                items = currentReviewFilter == 1 ? json.optJSONArray("worked") : json.optJSONArray("failed");
                            }

                            int totalSongs = json.optInt("total_songs", 0);
                            int workedCount = json.optInt("total_worked", 0);
                            int failedCount = json.optInt("total_failed", 0);
                            int missingArt = json.optInt("total_missing_art", 0);
                            int missingTags = json.optInt("total_missing_tags", 0);
                            int unindexedCount = json.optInt("total_unindexed", 0);
                            int totalFiltered = json.optInt("total_filtered", items != null ? items.length() : 0);
                            int respOffset = json.optInt("offset", currentReviewOffset);
                            int respLimit = json.optInt("limit", 50);
                            currentReviewOffset = respOffset;

                            if (localFpStatsText != null) {
                                localFpStatsText.setText("Indexed: " + totalSongs + "  |  Needs Fix: " + failedCount + "  |  Complete: " + workedCount);
                            }
                            if (localFpStatsSub != null) {
                                localFpStatsSub.setText("Missing Album Art: " + missingArt + "  |  Missing Tags: " + missingTags + "  |  Unindexed Files: " + unindexedCount);
                            }

                            if (btnLocalFilterFailed != null) {
                                btnLocalFilterFailed.setText("Needs Fix (" + failedCount + ")");
                            }
                            if (btnLocalFilterMissingArt != null) {
                                btnLocalFilterMissingArt.setText("Missing Art (" + missingArt + ")");
                            }
                            if (btnLocalFilterWorked != null) {
                                btnLocalFilterWorked.setText("Complete (" + workedCount + ")");
                            }
                            if (btnLocalFilterAll != null) {
                                btnLocalFilterAll.setText("All (" + totalSongs + ")");
                            }
                            updateReviewFilterButtonsUi();
                            renderReviewPagedList(items, totalFiltered, respOffset, respLimit);
                        } catch (Exception e) {}
                    }
                });
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
            }
        });
    }

    private void renderReviewPagedList(JSONArray items, final int totalFiltered, final int offset, final int limit) {
        if (localFpItemsContainer == null) return;
        localArtLoadGeneration++;
        clearContainerViews(localFpItemsContainer);

        if (items == null || items.length() == 0) {
            TextView none = new TextView(this);
            if (currentReviewFilter == 3) {
                none.setText("Every indexed song currently has verified album art!");
                none.setTextColor(0xFF00ffaa);
            } else if (currentReviewFilter == 2) {
                none.setText("All indexed songs have complete metadata tags and verified album art!");
                none.setTextColor(0xFF00ffaa);
            } else {
                none.setText("No songs match this filter.");
                none.setTextColor(0xFF8892b0);
            }
            none.setPadding(15, 20, 15, 20);
            localFpItemsContainer.addView(none);
            return;
        }

        addPaginationRow(
            localFpItemsContainer,
            totalFiltered,
            offset,
            limit,
            items.length(),
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentReviewOffset = Math.max(0, offset - limit);
                    loadIncompleteSongs((Button) v);
                }
            },
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentReviewOffset = offset + limit;
                    loadIncompleteSongs((Button) v);
                }
            }
        );

        for (int i = 0; i < items.length(); i++) {
            JSONObject s = items.optJSONObject(i);
            if (s == null) continue;
            renderReviewCard(s, offset + i);
        }
    }

    private void renderReviewCard(JSONObject s, int indexZeroBased) {
        boolean isWorked = s.optBoolean("worked", false);
        boolean hasArt = s.optBoolean("has_art", false);
        String filePath = s.optString("file_path", "");
        String title = s.optString("title", s.optString("file_name", "Untitled"));
        String artist = s.optString("artist", "Unknown Artist");
        String album = s.optString("album", "");
        String quality = s.optString("quality", "");
        String status = s.optString("status", "");

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(android.view.Gravity.CENTER_VERTICAL);
        card.setBackgroundColor(0xFF111827);
        card.setPadding(10, 10, 12, 10);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.FILL_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, 8);
        card.setLayoutParams(lp);

        String artUrl = buildLocalArtUrl(filePath, artist, album, 150, false);
        addLocalArtView(card, artUrl, hasArt, 78);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        r1.setGravity(android.view.Gravity.CENTER_VERTICAL);
        r1.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.FILL_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView tvTitle = new TextView(this);
        tvTitle.setText((indexZeroBased + 1) + ". " + title);
        tvTitle.setTextColor(0xFFffffff);
        tvTitle.setTextSize(14);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        tvTitle.setLayoutParams(nlp);
        r1.addView(tvTitle);

        JSONArray missing = s.optJSONArray("missing_fields_list");
        boolean missingTags = false;
        if (missing != null) {
            for (int m = 0; m < missing.length(); m++) {
                String mf = missing.optString(m, "");
                if (!"Album Art".equalsIgnoreCase(mf)) {
                    missingTags = true;
                    break;
                }
            }
        }

        String badgeText;
        int badgeTextColor;
        int badgeBgColor;
        if (isWorked) {
            badgeText = " [COMPLETE] ";
            badgeTextColor = 0xFF00ffaa;
            badgeBgColor = 0xFF102d20;
        } else if (!hasArt && !missingTags) {
            badgeText = " [NO ALBUM ART] ";
            badgeTextColor = 0xFF00d4ff;
            badgeBgColor = 0xFF133854;
        } else if (!hasArt && missingTags) {
            badgeText = " [NEEDS TAGS & ART] ";
            badgeTextColor = 0xFFffa726;
            badgeBgColor = 0xFF3a2810;
        } else {
            badgeText = " [NEEDS TAGS] ";
            badgeTextColor = 0xFFffa726;
            badgeBgColor = 0xFF3a2810;
        }

        TextView tvBadge = new TextView(this);
        tvBadge.setText(badgeText);
        tvBadge.setTextColor(badgeTextColor);
        tvBadge.setTextSize(11);
        tvBadge.setTypeface(null, Typeface.BOLD);
        tvBadge.setBackgroundColor(badgeBgColor);
        tvBadge.setPadding(6, 3, 6, 3);
        r1.addView(tvBadge);
        body.addView(r1);

        TextView tvSub = new TextView(this);
        String subLine = artist;
        if (!album.isEmpty()) subLine += "  •  " + album;
        if (!quality.isEmpty()) subLine += "  •  " + quality;
        tvSub.setText(subLine);
        tvSub.setTextColor(0xFF8892b0);
        tvSub.setTextSize(12);
        tvSub.setSingleLine(true);
        tvSub.setEllipsize(TextUtils.TruncateAt.END);
        tvSub.setPadding(0, 2, 0, 0);
        body.addView(tvSub);

        if (!status.isEmpty()) {
            TextView tvStatus = new TextView(this);
            tvStatus.setText("Status: " + status);
            tvStatus.setTextColor(isWorked ? 0xFF00ffaa : 0xFF00d4ff);
            tvStatus.setTextSize(11);
            tvStatus.setPadding(0, 2, 0, 0);
            body.addView(tvStatus);
        }

        if (missing != null && missing.length() > 0) {
            StringBuilder sb = new StringBuilder("Missing: ");
            for (int m = 0; m < missing.length(); m++) {
                if (m > 0) sb.append(", ");
                sb.append(missing.optString(m));
            }
            TextView tvMissing = new TextView(this);
            tvMissing.setText(sb.toString());
            tvMissing.setTextColor(0xFFffa726);
            tvMissing.setTextSize(11);
            tvMissing.setPadding(0, 2, 0, 0);
            body.addView(tvMissing);
        }

        card.addView(body);
        localFpItemsContainer.addView(card);
    }

    private boolean isLocalFpPolling = false;
    private boolean isVerifyButtonSpinning = false;
    private String currentFpActionLabel = "VLC Verify & Album Art";
    private final Runnable pollLocalFpRunnable = new Runnable() {
        @Override
        public void run() {
            if (api == null) return;
            api.get("/api/indexer/status", new ApiClient.Callback() {
                @Override
                public void onSuccess(final String response) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                JSONObject json = new JSONObject(response);
                                boolean isFp = json.optBoolean("is_fingerprinting", false);
                                JSONObject prog = json.optJSONObject("fingerprint_progress");
                                int pct = prog != null ? prog.optInt("progress_percent", 0) : 0;
                                int curIdx = prog != null ? prog.optInt("current_file_index", 0) : 0;
                                int totalFiles = prog != null ? prog.optInt("total_files", 0) : 0;
                                String phase = prog != null ? prog.optString("phase", "") : "";
                                String stepDetail = prog != null ? prog.optString("step_detail", "") : "";
                                int tagsFixed = prog != null ? prog.optInt("tags_verified_count", prog.optInt("enriched_count", 0)) : 0;
                                int artFound = prog != null ? prog.optInt("art_found_count", 0) : 0;
                                int filesSaved = prog != null ? prog.optInt("tags_saved_count", 0) : 0;
                                int stillNoArt = prog != null ? prog.optInt("still_missing_art_count", 0) : 0;

                                if (localFpLiveCard != null) {
                                    localFpLiveCard.setVisibility(View.VISIBLE);
                                }
                                if (localFpPhase != null) {
                                    String countPrefix = totalFiles > 0 ? ("[" + curIdx + " / " + totalFiles + "]  ") : "";
                                    localFpPhase.setText(countPrefix + (!phase.isEmpty() ? phase : (isFp ? "Verifying tags & fetching album art..." : "Verification Complete")));
                                }
                                if (localFpProgressBar != null) {
                                    localFpProgressBar.setVisibility(isFp ? View.VISIBLE : View.GONE);
                                    localFpProgressBar.setProgress(pct);
                                }
                                if (localFpStatus != null) {
                                    localFpStatus.setVisibility(View.VISIBLE);
                                    localFpStatus.setText(!stepDetail.isEmpty()
                                        ? (stepDetail + (isFp ? (" (" + pct + "%)") : ""))
                                        : (currentFpActionLabel + ": " + pct + "%"));
                                }
                                if (localFpCounters != null) {
                                    localFpCounters.setText("Tags Fixed: " + tagsFixed + "  |  Album Art Found: " + artFound + "  |  Saved to Files: " + filesSaved + "  |  Still Missing Art: " + stillNoArt);
                                }

                                if (isFp) {
                                    if (!isVerifyButtonSpinning && btnLocalFpVerifyAll != null) {
                                        isVerifyButtonSpinning = true;
                                        startButtonSpinner(btnLocalFpVerifyAll);
                                    }
                                    if (btnLocalFpVerifyAll != null) {
                                        btnLocalFpVerifyAll.setEnabled(false);
                                        btnLocalFpVerifyAll.setText("Running VLC Verify & Album Art (" + pct + "%)...");
                                    }
                                    if (isLocalFpPolling) {
                                        handler.postDelayed(pollLocalFpRunnable, 900);
                                    }
                                } else {
                                    isLocalFpPolling = false;
                                    if (isVerifyButtonSpinning && btnLocalFpVerifyAll != null) {
                                        isVerifyButtonSpinning = false;
                                        stopButtonSpinner(btnLocalFpVerifyAll);
                                    }
                                    if (btnLocalFpVerifyAll != null) {
                                        btnLocalFpVerifyAll.setEnabled(true);
                                        btnLocalFpVerifyAll.setText("Verify Tags & Fetch Missing Album Art (VLC + Online + Save)");
                                    }
                                    if (bitmapCache != null) {
                                        bitmapCache.clear();
                                    }
                                    showToast("Verification complete! Art found: " + artFound + ", Tags fixed: " + tagsFixed, true);
                                    loadIncompleteSongs(null);
                                }
                            } catch (Exception e) {}
                        }
                    });
                }
                @Override
                public void onError(String error) {
                    if (isLocalFpPolling) {
                        handler.postDelayed(pollLocalFpRunnable, 2000);
                    }
                }
            });
        }
    };

    private void runUnifiedVerifyAndArt(final Button triggerBtn) {
        if (api == null) return;
        currentFpActionLabel = "VLC Verify & Album Art";
        if (localFpLiveCard != null) localFpLiveCard.setVisibility(View.VISIBLE);
        if (localFpPhase != null) localFpPhase.setText("Starting VLC Verification & Album Art Lookup...");
        if (localFpProgressBar != null) {
            localFpProgressBar.setVisibility(View.VISIBLE);
            localFpProgressBar.setProgress(0);
        }
        if (localFpStatus != null) {
            localFpStatus.setVisibility(View.VISIBLE);
            localFpStatus.setText("Contacting PC to check missing tags and missing album art...");
        }
        if (localFpCounters != null) {
            localFpCounters.setText("Tags Fixed: 0  |  Album Art Found: 0  |  Saved to Files: 0  |  Still Missing Art: 0");
        }
        if (!isVerifyButtonSpinning && btnLocalFpVerifyAll != null) {
            isVerifyButtonSpinning = true;
            startButtonSpinner(btnLocalFpVerifyAll);
            btnLocalFpVerifyAll.setEnabled(false);
        }

        api.get("/api/indexer/verify_all", new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                startFingerprintActionPoll("VLC Verify & Album Art");
            }
            @Override
            public void onError(String error) {
                if (isVerifyButtonSpinning && btnLocalFpVerifyAll != null) {
                    isVerifyButtonSpinning = false;
                    stopButtonSpinner(btnLocalFpVerifyAll);
                }
                if (btnLocalFpVerifyAll != null) {
                    btnLocalFpVerifyAll.setEnabled(true);
                    btnLocalFpVerifyAll.setText("Verify Tags & Fetch Missing Album Art (VLC + Online + Save)");
                }
                showToast("Verification failed to start: " + error, false);
            }
        });
    }

    private void startFingerprintActionPoll(final String label) {
        if (label != null && !label.isEmpty()) {
            currentFpActionLabel = label;
        }
        isLocalFpPolling = true;
        handler.removeCallbacks(pollLocalFpRunnable);
        handler.post(pollLocalFpRunnable);
    }

    private final java.util.ArrayList<android.util.Pair<String, TextView>> localSongTitleViews = new java.util.ArrayList<android.util.Pair<String, TextView>>();

    private void updateLocalSongTitleHighlights() {
        java.util.HashSet<TextView> activeViews = new java.util.HashSet<TextView>();
        java.util.HashSet<TextView> allViews = new java.util.HashSet<TextView>();
        for (int i = 0; i < localSongTitleViews.size(); i++) {
            android.util.Pair<String, TextView> entry = localSongTitleViews.get(i);
            if (entry != null && entry.second != null) {
                allViews.add(entry.second);
                if (entry.first != null && !entry.first.isEmpty() && entry.first.equals(currentLocalNpPath)) {
                    activeViews.add(entry.second);
                }
            }
        }
        for (TextView tv : allViews) {
            tv.setTextColor(activeViews.contains(tv) ? 0xFF00FFaa : 0xFFFFFFFF);
        }
    }

    private String buildLocalArtUrl(String filePath, String artist, String album, int sizePx, boolean isCollection) {
        if (currentIp == null || currentIp.isEmpty()) return "";
        try {
            StringBuilder sb = new StringBuilder("http://").append(currentIp).append(":8080/api/indexer/art?size=").append(sizePx);
            if (isCollection) {
                sb.append("&collection=1");
            }
            if (filePath != null && !filePath.isEmpty()) {
                sb.append("&path=").append(java.net.URLEncoder.encode(filePath, "UTF-8"));
            }
            if (artist != null && !artist.isEmpty()) {
                sb.append("&artist=").append(java.net.URLEncoder.encode(artist, "UTF-8"));
            }
            if (album != null && !album.isEmpty()) {
                sb.append("&album=").append(java.net.URLEncoder.encode(album, "UTF-8"));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private void addLocalArtView(LinearLayout row, final String artUrl, final boolean hasArt) {
        addLocalArtView(row, artUrl, hasArt, 100);
    }

    private void addLocalArtView(LinearLayout row, final String artUrl, final boolean hasArt, final int boxSizePx) {
        if (!prefs.getBoolean("show_album_art", true)) return;

        final RelativeLayout artContainer = new RelativeLayout(MainActivity.this);
        artContainer.setLayoutParams(new LinearLayout.LayoutParams(boxSizePx, boxSizePx));
        artContainer.setPadding(0, 0, 14, 0);
        row.addView(artContainer);

        final ImageView img = new ImageView(MainActivity.this);
        img.setLayoutParams(new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.FILL_PARENT, RelativeLayout.LayoutParams.FILL_PARENT));
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        artContainer.addView(img);

        final ProgressBar pb = new ProgressBar(MainActivity.this);
        RelativeLayout.LayoutParams pbParams = new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.WRAP_CONTENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
        pbParams.addRule(RelativeLayout.CENTER_IN_PARENT);
        pb.setLayoutParams(pbParams);
        pb.setVisibility(View.GONE);
        artContainer.addView(pb);

        final int gen = localArtLoadGeneration;
        final Runnable fetchImage = new Runnable() {
            @Override
            public void run() {
                img.setTag(null);
                img.setImageDrawable(null);

                if (!hasArt || artUrl == null || artUrl.isEmpty()) {
                    pb.setVisibility(View.GONE);
                    img.setImageDrawable(new NoArtPlaceholderDrawable(boxSizePx < 60));
                    return;
                }

                Bitmap cached = bitmapCache.get(artUrl);
                if (cached != null) {
                    pb.setVisibility(View.GONE);
                    img.setTag(artUrl);
                    img.setImageBitmap(cached);
                    return;
                }

                img.setTag(artUrl);
                pb.setVisibility(View.VISIBLE);
                localArtExecutor.execute(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != localArtLoadGeneration || !artUrl.equals(img.getTag())) return;
                        final Bitmap b = downloadAndDecodeBitmap(artUrl, boxSizePx, boxSizePx, false);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (gen != localArtLoadGeneration) return;
                                pb.setVisibility(View.GONE);
                                if (b != null) {
                                    bitmapCache.put(artUrl, b);
                                    if (artUrl.equals(img.getTag())) {
                                        img.setImageBitmap(b);
                                    }
                                } else {
                                    if (artUrl.equals(img.getTag())) {
                                        img.setImageDrawable(new NoArtPlaceholderDrawable(boxSizePx < 60));
                                    }
                                }
                            }
                        });
                    }
                });
            }
        };

        fetchImage.run();
    }

    private final Runnable pollLocalPlayer = new Runnable() {
        @Override
        public void run() {
            if (!isLocalPlaying) {
                return;
            }
            if (isLocalPlayerPolling) {
                handler.postDelayed(this, 3000);
                return;
            }
            if (screenMain != null && screenMain.getVisibility() == View.VISIBLE &&
                tabLocalMusic != null && tabLocalMusic.getVisibility() == View.VISIBLE &&
                localScreenLibrary != null && localScreenLibrary.getVisibility() == View.VISIBLE &&
                api != null) {
                isLocalPlayerPolling = true;
                api.get("/api/indexer/player_status", new ApiClient.Callback() {
                    @Override
                    public void onSuccess(final String response) {
                        isLocalPlayerPolling = false;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    JSONObject player = new JSONObject(response);
                                    updateLocalPlayerUi(player);
                                } catch (Exception e) {}
                            }
                        });
                        if (isLocalPlaying) {
                            handler.removeCallbacks(pollLocalPlayer);
                            handler.postDelayed(pollLocalPlayer, 3000);
                        }
                    }
                    @Override
                    public void onError(String error) {
                        isLocalPlayerPolling = false;
                        if (isLocalPlaying) {
                            handler.removeCallbacks(pollLocalPlayer);
                            handler.postDelayed(pollLocalPlayer, 3000);
                        }
                    }
                });
            } else if (isLocalPlaying) {
                handler.removeCallbacks(pollLocalPlayer);
                handler.postDelayed(pollLocalPlayer, 3000);
            }
        }
    };

    private void switchLocalLibrarySubTab(int index, Button triggerBtn) {
        currentLocalSubTab = index;
        if (btnLocalSubSongs != null) {
            btnLocalSubSongs.setTextColor(index == 0 ? 0xFF00d4ff : 0xFF8892b0);
            btnLocalSubSongs.setBackgroundColor(index == 0 ? 0xFF1a1f36 : 0xFF111827);
        }
        if (btnLocalSubArtists != null) {
            btnLocalSubArtists.setTextColor(index == 1 ? 0xFF00d4ff : 0xFF8892b0);
            btnLocalSubArtists.setBackgroundColor(index == 1 ? 0xFF1a1f36 : 0xFF111827);
        }
        if (btnLocalSubAlbums != null) {
            btnLocalSubAlbums.setTextColor(index == 2 ? 0xFF00d4ff : 0xFF8892b0);
            btnLocalSubAlbums.setBackgroundColor(index == 2 ? 0xFF1a1f36 : 0xFF111827);
        }
        if (btnLocalSubQueue != null) {
            btnLocalSubQueue.setTextColor(index == 3 ? 0xFF00d4ff : 0xFF8892b0);
            btnLocalSubQueue.setBackgroundColor(index == 3 ? 0xFF1a1f36 : 0xFF111827);
        }
        if (btnLocalSubUnindexed != null) {
            btnLocalSubUnindexed.setTextColor(index == 4 ? 0xFF00d4ff : 0xFF8892b0);
            btnLocalSubUnindexed.setBackgroundColor(index == 4 ? 0xFF1a1f36 : 0xFF111827);
        }

        if (index == 0) {
            loadLocalSongs(currentLocalCommittedQuery, triggerBtn);
        } else if (index == 1) {
            loadLocalArtists(triggerBtn);
        } else if (index == 2) {
            loadLocalAlbums(triggerBtn);
        } else if (index == 3) {
            loadLocalQueue(triggerBtn);
        } else if (index == 4) {
            loadLocalUnindexed(currentLocalCommittedQuery, triggerBtn);
        }
    }

    private void loadLocalSongs(final String query, final Button triggerBtn) {
        if (api == null) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        StringBuilder ep = new StringBuilder("/api/indexer/songs?limit=" + LOCAL_SONGS_LIMIT + "&offset=" + currentLocalSongsOffset);
        try {
            if (currentLocalFilterArtist != null && !currentLocalFilterArtist.isEmpty()) {
                ep.append("&exact=1&artist=").append(java.net.URLEncoder.encode(currentLocalFilterArtist, "UTF-8"));
            } else if (currentLocalFilterAlbum != null && !currentLocalFilterAlbum.isEmpty()) {
                ep.append("&exact=1&album=").append(java.net.URLEncoder.encode(currentLocalFilterAlbum, "UTF-8"));
                if (currentLocalFilterAlbumArtist != null && !currentLocalFilterAlbumArtist.isEmpty()) {
                    ep.append("&artist=").append(java.net.URLEncoder.encode(currentLocalFilterAlbumArtist, "UTF-8"));
                }
            } else if (query != null && !query.isEmpty()) {
                ep.append("&q=").append(java.net.URLEncoder.encode(query, "UTF-8"));
            }
        } catch (Exception e) {}

        api.get(ep.toString(), new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            JSONArray songs = json.optJSONArray("songs");
                            int total = json.optInt("total", songs != null ? songs.length() : 0);
                            int offset = json.optInt("offset", currentLocalSongsOffset);
                            int limit = json.optInt("limit", LOCAL_SONGS_LIMIT);
                            currentLocalSongsTotal = total;
                            currentLocalSongsOffset = offset;
                            renderLocalSongsList(songs, total, offset, limit, query);
                        } catch (Exception e) {}
                    }
                });
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed to load songs: " + error, false);
            }
        });
    }

    private void renderLocalSongsList(JSONArray songs, final int totalSongs, final int offset, final int limit, final String query) {
        if (localLibraryItemsContainer == null) return;
        localArtLoadGeneration++;
        localSongTitleViews.clear();
        clearContainerViews(localLibraryItemsContainer);

        if (currentLocalFilterArtist != null || currentLocalFilterAlbum != null) {
            LinearLayout filterBar = new LinearLayout(this);
            filterBar.setOrientation(LinearLayout.HORIZONTAL);
            filterBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
            filterBar.setBackgroundColor(0xFF133854);
            filterBar.setPadding(10, 8, 10, 8);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.FILL_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            flp.setMargins(0, 0, 0, 8);
            filterBar.setLayoutParams(flp);

            TextView tvFilter = new TextView(this);
            tvFilter.setText("Showing: " + (currentLocalFilterArtist != null ? currentLocalFilterArtist : currentLocalFilterAlbum));
            tvFilter.setTextColor(0xFF00d4ff);
            tvFilter.setTextSize(13);
            tvFilter.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
            tvFilter.setLayoutParams(tlp);
            filterBar.addView(tvFilter);

            Button btnClear = new Button(this);
            btnClear.setText("Show All");
            styleDynamicButton(btnClear);
            btnClear.setPadding(12, 6, 12, 6);
            btnClear.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (localSearchInput != null) {
                        localSearchInput.setText("");
                    }
                    currentLocalCommittedQuery = "";
                    currentLocalFilterArtist = null;
                    currentLocalFilterAlbum = null;
                    currentLocalFilterAlbumArtist = null;
                    currentLocalSongsOffset = 0;
                    loadLocalSongs("", (Button) v);
                }
            });
            filterBar.addView(btnClear);
            localLibraryItemsContainer.addView(filterBar);
        }

        if (songs == null || songs.length() == 0) {
            TextView empty = new TextView(this);
            empty.setText("No songs found. Tap Search with a different query or Rescan folders.");
            empty.setTextColor(0xFF8892b0);
            empty.setPadding(15, 20, 15, 20);
            localLibraryItemsContainer.addView(empty);
            return;
        }

        addPaginationRow(
            localLibraryItemsContainer,
            totalSongs,
            offset,
            limit,
            songs.length(),
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentLocalSongsOffset = Math.max(0, offset - limit);
                    loadLocalSongs(query, (Button) v);
                }
            },
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentLocalSongsOffset = offset + limit;
                    loadLocalSongs(query, (Button) v);
                }
            }
        );

        for (int i = 0; i < songs.length(); i++) {
            final JSONObject s = songs.optJSONObject(i);
            if (s == null) continue;
            final String filePath = s.optString("file_path", "");
            final String artFilePath = s.optString("art_file_path", filePath);
            final String title = s.optString("title", s.optString("file_name", "Untitled"));
            final String artist = s.optString("contributing_artists", s.optString("artist", "Unknown Artist"));
            final String album = s.optString("album", "");
            final String artArtist = s.optString("art_artist", artist);
            final String artAlbum = s.optString("art_album", album);
            final String duration = s.optString("duration_formatted", "");
            final boolean hasArt = s.optBoolean("has_art", false);
            final int variantCount = s.optInt("variant_count", 1);
            final String qualitySummary = s.optString("quality_summary", "");
            final String groupKey = s.optString("group_key", "");
            final JSONArray variants = s.optJSONArray("variants");
            final int pos = offset + i;

            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(10, 14, 10, 14);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);

            String artUrl = buildLocalArtUrl(artFilePath, artArtist, artAlbum, 200, false);
            addLocalArtView(row, artUrl, hasArt);

            TextView num = new TextView(MainActivity.this);
            num.setText((pos + 1) + ". ");
            num.setTextColor(0xFF8892b0);
            num.setTextSize(16);
            row.addView(num);

            LinearLayout textCol = new LinearLayout(MainActivity.this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

            TextView tvTitle = new TextView(MainActivity.this);
            tvTitle.setText(title);
            tvTitle.setTextSize(16);

            boolean isCurrentGroupActive = false;
            if (variants != null && variants.length() > 0) {
                for (int vi = 0; vi < variants.length(); vi++) {
                    JSONObject vo = variants.optJSONObject(vi);
                    String vp = vo != null ? vo.optString("file_path", "") : "";
                    if (!vp.isEmpty()) {
                        localSongTitleViews.add(new android.util.Pair<String, TextView>(vp, tvTitle));
                        if (vp.equals(currentLocalNpPath)) {
                            isCurrentGroupActive = true;
                        }
                    }
                }
            } else if (!filePath.isEmpty()) {
                localSongTitleViews.add(new android.util.Pair<String, TextView>(filePath, tvTitle));
                if (filePath.equals(currentLocalNpPath)) {
                    isCurrentGroupActive = true;
                }
            }
            tvTitle.setTextColor(isCurrentGroupActive ? 0xFF00FFaa : 0xFFFFFFFF);
            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            tvTitle.setSingleLine(true);
            tvTitle.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(tvTitle);

            TextView tvSub = new TextView(MainActivity.this);
            String subText = artist;
            if (album != null && album.length() > 0) {
                subText = subText.length() > 0 ? (subText + "  •  " + album) : album;
            }
            if (variantCount <= 1 && qualitySummary != null && qualitySummary.length() > 0) {
                subText = subText.length() > 0 ? (subText + "  •  " + qualitySummary) : qualitySummary;
            }
            if (duration != null && duration.length() > 0) {
                subText = subText.length() > 0 ? (subText + "  •  " + duration) : duration;
            }
            tvSub.setText(subText);
            tvSub.setTextSize(13);
            tvSub.setTextColor(0xFF8892b0);
            tvSub.setSingleLine(true);
            tvSub.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(tvSub);

            if (variantCount > 1 && qualitySummary != null && qualitySummary.length() > 0) {
                TextView tvQual = new TextView(MainActivity.this);
                String savedSongRule = getSongQualityPref(groupKey);
                String ruleSuffix = "";
                if ("highest".equalsIgnoreCase(savedSongRule)) {
                    ruleSuffix = "  [Saved: Highest — Hold Play to change]";
                } else if ("lowest".equalsIgnoreCase(savedSongRule)) {
                    ruleSuffix = "  [Saved: Lowest — Hold Play to change]";
                } else if (!"ask".equalsIgnoreCase(getGlobalQualityPref())) {
                    ruleSuffix = "  [Default: " + ("highest".equalsIgnoreCase(getGlobalQualityPref()) ? "Highest" : "Lowest") + " — Hold Play to change]";
                }
                tvQual.setText(qualitySummary + ruleSuffix);
                tvQual.setTextSize(12);
                tvQual.setTextColor(0xFF00d4ff);
                tvQual.setTypeface(null, Typeface.BOLD);
                tvQual.setSingleLine(true);
                tvQual.setEllipsize(TextUtils.TruncateAt.END);
                tvQual.setPadding(0, 2, 0, 0);
                textCol.addView(tvQual);
            }

            row.addView(textCol);

            LinearLayout btns = new LinearLayout(MainActivity.this);
            btns.setOrientation(LinearLayout.HORIZONTAL);

            final Button playSongBtn = new Button(MainActivity.this);
            playSongBtn.setText("Play");
            styleDynamicButton(playSongBtn);
            playSongBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    handleLocalSongAction(s, false, false, playSongBtn);
                }
            });
            playSongBtn.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    handleLocalSongAction(s, false, true, playSongBtn);
                    return true;
                }
            });
            btns.addView(playSongBtn);

            textCol.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    handleLocalSongAction(s, false, false, playSongBtn);
                }
            });
            textCol.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    handleLocalSongAction(s, false, true, playSongBtn);
                    return true;
                }
            });

            final Button queueSongBtn = new Button(MainActivity.this);
            queueSongBtn.setText("Queue");
            styleDynamicButton(queueSongBtn);
            queueSongBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    handleLocalSongAction(s, true, false, queueSongBtn);
                }
            });
            queueSongBtn.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    handleLocalSongAction(s, true, true, queueSongBtn);
                    return true;
                }
            });
            btns.addView(queueSongBtn);

            row.addView(btns);
            localLibraryItemsContainer.addView(row);
        }
    }

    private void loadLocalArtists(final Button triggerBtn) {
        if (api == null) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        StringBuilder ep = new StringBuilder("/api/indexer/artists?limit=50&offset=" + Math.max(0, currentLocalArtistsOffset));
        try {
            if (currentLocalCommittedQuery != null && !currentLocalCommittedQuery.isEmpty()) {
                ep.append("&q=").append(java.net.URLEncoder.encode(currentLocalCommittedQuery, "UTF-8"));
            }
        } catch (Exception ignored) {}
        api.get(ep.toString(), new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            JSONArray artists = json.optJSONArray("artists");
                            int total = json.optInt("total", artists != null ? artists.length() : 0);
                            int offset = json.optInt("offset", currentLocalArtistsOffset);
                            int limit = json.optInt("limit", 50);
                            currentLocalArtistsOffset = offset;
                            renderLocalArtistsList(artists, total, offset, limit);
                        } catch (Exception e) {}
                    }
                });
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed to load artists: " + error, false);
            }
        });
    }

    private void renderLocalArtistsList(JSONArray artists, final int totalArtists, final int offset, final int limit) {
        if (localLibraryItemsContainer == null) return;
        localArtLoadGeneration++;
        localSongTitleViews.clear();
        clearContainerViews(localLibraryItemsContainer);
        if (artists == null || artists.length() == 0) {
            TextView empty = new TextView(this);
            empty.setText("No artists found.");
            empty.setTextColor(0xFF8892b0);
            empty.setPadding(15, 20, 15, 20);
            localLibraryItemsContainer.addView(empty);
            return;
        }

        addPaginationRow(
            localLibraryItemsContainer,
            totalArtists,
            offset,
            limit,
            artists.length(),
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentLocalArtistsOffset = Math.max(0, offset - limit);
                    loadLocalArtists((Button) v);
                }
            },
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentLocalArtistsOffset = offset + limit;
                    loadLocalArtists((Button) v);
                }
            }
        );

        for (int i = 0; i < artists.length(); i++) {
            final JSONObject a = artists.optJSONObject(i);
            if (a == null) continue;
            final String name = a.optString("artist", "Unknown Artist");
            final String samplePath = a.optString("sample_path", "");
            final boolean hasArt = a.optBoolean("has_art", false);
            int songsCount = a.optInt("song_count", 0);
            int albumCount = a.optInt("album_count", 0);

            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(10, 15, 10, 15);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);

            String artUrl = buildLocalArtUrl(samplePath, name, "", 200, true);
            addLocalArtView(row, artUrl, hasArt);

            LinearLayout textCol = new LinearLayout(MainActivity.this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

            TextView tvName = new TextView(MainActivity.this);
            tvName.setText(name);
            tvName.setTextColor(0xFFFFFFFF);
            tvName.setTextSize(18);
            tvName.setSingleLine(true);
            tvName.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(tvName);

            TextView tvCount = new TextView(MainActivity.this);
            tvCount.setText("Artist  •  " + songsCount + " tracks" + (albumCount > 0 ? "  •  " + albumCount + " albums" : ""));
            tvCount.setTextColor(0xFF8892b0);
            tvCount.setTextSize(14);
            tvCount.setSingleLine(true);
            tvCount.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(tvCount);

            textCol.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentLocalFilterArtist = name;
                    currentLocalFilterAlbum = null;
                    currentLocalFilterAlbumArtist = null;
                    currentLocalSongsOffset = 0;
                    switchLocalLibrarySubTab(0, null);
                }
            });

            row.addView(textCol);

            LinearLayout btns = new LinearLayout(MainActivity.this);
            btns.setOrientation(LinearLayout.HORIZONTAL);

            final Button songsBtn = new Button(MainActivity.this);
            songsBtn.setText("Songs");
            styleDynamicButton(songsBtn);
            songsBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentLocalFilterArtist = name;
                    currentLocalFilterAlbum = null;
                    currentLocalFilterAlbumArtist = null;
                    currentLocalSongsOffset = 0;
                    switchLocalLibrarySubTab(0, songsBtn);
                }
            });
            btns.addView(songsBtn);

            final Button playBtn = new Button(MainActivity.this);
            playBtn.setText("Play");
            styleDynamicButton(playBtn);
            playBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    playLocalCollection(name, "", name, playBtn);
                }
            });
            btns.addView(playBtn);

            row.addView(btns);
            localLibraryItemsContainer.addView(row);
        }
    }

    private void loadLocalAlbums(final Button triggerBtn) {
        if (api == null) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        StringBuilder ep = new StringBuilder("/api/indexer/albums?limit=50&offset=" + Math.max(0, currentLocalAlbumsOffset));
        try {
            if (currentLocalCommittedQuery != null && !currentLocalCommittedQuery.isEmpty()) {
                ep.append("&q=").append(java.net.URLEncoder.encode(currentLocalCommittedQuery, "UTF-8"));
            }
        } catch (Exception ignored) {}
        api.get(ep.toString(), new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            JSONArray albums = json.optJSONArray("albums");
                            int total = json.optInt("total", albums != null ? albums.length() : 0);
                            int offset = json.optInt("offset", currentLocalAlbumsOffset);
                            int limit = json.optInt("limit", 50);
                            currentLocalAlbumsOffset = offset;
                            renderLocalAlbumsList(albums, total, offset, limit);
                        } catch (Exception e) {}
                    }
                });
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed to load albums: " + error, false);
            }
        });
    }

    private void renderLocalAlbumsList(JSONArray albums, final int totalAlbums, final int offset, final int limit) {
        if (localLibraryItemsContainer == null) return;
        localArtLoadGeneration++;
        localSongTitleViews.clear();
        clearContainerViews(localLibraryItemsContainer);
        if (albums == null || albums.length() == 0) {
            TextView empty = new TextView(this);
            empty.setText("No albums found.");
            empty.setTextColor(0xFF8892b0);
            empty.setPadding(15, 20, 15, 20);
            localLibraryItemsContainer.addView(empty);
            return;
        }

        addPaginationRow(
            localLibraryItemsContainer,
            totalAlbums,
            offset,
            limit,
            albums.length(),
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentLocalAlbumsOffset = Math.max(0, offset - limit);
                    loadLocalAlbums((Button) v);
                }
            },
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentLocalAlbumsOffset = offset + limit;
                    loadLocalAlbums((Button) v);
                }
            }
        );

        for (int i = 0; i < albums.length(); i++) {
            final JSONObject alb = albums.optJSONObject(i);
            if (alb == null) continue;
            final String albumName = alb.optString("album", "Unknown Album");
            final String artistName = alb.optString("artist", "Unknown Artist");
            final String samplePath = alb.optString("sample_path", "");
            final boolean hasArt = alb.optBoolean("has_art", false);
            int tracks = alb.optInt("track_count", 0);
            String year = alb.optString("year", "");

            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(10, 15, 10, 15);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);

            String artUrl = buildLocalArtUrl(samplePath, artistName, albumName, 200, true);
            addLocalArtView(row, artUrl, hasArt);

            LinearLayout textCol = new LinearLayout(MainActivity.this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

            TextView tvName = new TextView(MainActivity.this);
            tvName.setText(albumName);
            tvName.setTextColor(0xFFFFFFFF);
            tvName.setTextSize(18);
            tvName.setSingleLine(true);
            tvName.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(tvName);

            TextView tvSub = new TextView(MainActivity.this);
            String sub = "Album  •  " + artistName;
            if (!year.isEmpty()) sub += " (" + year + ")";
            sub += "  •  " + tracks + " tracks";
            tvSub.setText(sub);
            tvSub.setTextColor(0xFF8892b0);
            tvSub.setTextSize(14);
            tvSub.setSingleLine(true);
            tvSub.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(tvSub);

            textCol.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentLocalFilterAlbum = albumName;
                    currentLocalFilterArtist = null;
                    currentLocalFilterAlbumArtist = artistName;
                    currentLocalSongsOffset = 0;
                    switchLocalLibrarySubTab(0, null);
                }
            });

            row.addView(textCol);

            LinearLayout btns = new LinearLayout(MainActivity.this);
            btns.setOrientation(LinearLayout.HORIZONTAL);

            final Button songsBtn = new Button(MainActivity.this);
            songsBtn.setText("Songs");
            styleDynamicButton(songsBtn);
            songsBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentLocalFilterAlbum = albumName;
                    currentLocalFilterArtist = null;
                    currentLocalFilterAlbumArtist = artistName;
                    currentLocalSongsOffset = 0;
                    switchLocalLibrarySubTab(0, songsBtn);
                }
            });
            btns.addView(songsBtn);

            final Button playBtn = new Button(MainActivity.this);
            playBtn.setText("Play");
            styleDynamicButton(playBtn);
            playBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    playLocalCollection(artistName, albumName, albumName, playBtn);
                }
            });
            btns.addView(playBtn);

            row.addView(btns);
            localLibraryItemsContainer.addView(row);
        }
    }

    private void loadLocalQueue(final Button triggerBtn) {
        if (api == null) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        final int loadId = startLoading("Loading Queue...");
        api.get("/api/indexer/queue", new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                stopLoading(loadId);
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (localLibraryItemsContainer == null) return;
                        localArtLoadGeneration++;
                        localSongTitleViews.clear();
                        clearContainerViews(localLibraryItemsContainer);
                        try {
                            JSONObject json = new JSONObject(response);
                            updateLocalPlayerUi(json.optJSONObject("player_status"));
                            JSONArray items = json.optJSONArray("queue");
                            if (items != null && items.length() > 0) {
                                final int totalItems = items.length();
                                for (int i = 0; i < totalItems; i++) {
                                    final JSONObject item = items.getJSONObject(i);
                                    final String filePath = item.optString("file_path", "");
                                    final String name = item.optString("title", "Unknown");
                                    final String artist = item.optString("artist", "Unknown Artist");
                                    final String album = item.optString("album", "");
                                    final String shortQuality = item.optString("short_quality", "");
                                    final String duration = item.optString("duration_formatted", "");
                                    final boolean hasArt = item.optBoolean("has_art", false);
                                    final int queuePos = i;

                                    LinearLayout row = new LinearLayout(MainActivity.this);
                                    row.setOrientation(LinearLayout.HORIZONTAL);
                                    row.setPadding(10, 15, 10, 15);
                                    row.setGravity(android.view.Gravity.CENTER_VERTICAL);

                                    String artUrl = buildLocalArtUrl(filePath, artist, album, 200, false);
                                    addLocalArtView(row, artUrl, hasArt);

                                    TextView num = new TextView(MainActivity.this);
                                    num.setText((i + 1) + ". ");
                                    num.setTextColor(0xFF8892b0);
                                    num.setTextSize(16);
                                    row.addView(num);

                                    LinearLayout textCol = new LinearLayout(MainActivity.this);
                                    textCol.setOrientation(LinearLayout.VERTICAL);
                                    textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

                                    TextView tvTitle = new TextView(MainActivity.this);
                                    tvTitle.setText(name);
                                    tvTitle.setTextSize(16);
                                    tvTitle.setTextColor((!filePath.isEmpty() && filePath.equals(currentLocalNpPath)) ? 0xFF00FFaa : 0xFFFFFFFF);
                                    tvTitle.setTypeface(null, Typeface.BOLD);
                                    tvTitle.setSingleLine(true);
                                    tvTitle.setEllipsize(TextUtils.TruncateAt.END);
                                    textCol.addView(tvTitle);
                                    if (!filePath.isEmpty()) {
                                        localSongTitleViews.add(new android.util.Pair<String, TextView>(filePath, tvTitle));
                                    }

                                    TextView tvSub = new TextView(MainActivity.this);
                                    String subText = artist;
                                    if (album != null && !album.isEmpty()) {
                                        subText = subText.isEmpty() ? album : (subText + "  •  " + album);
                                    }
                                    if (shortQuality != null && !shortQuality.isEmpty()) {
                                        subText = subText.isEmpty() ? shortQuality : (subText + "  •  " + shortQuality);
                                    }
                                    if (duration != null && !duration.isEmpty()) {
                                        subText = subText.isEmpty() ? duration : (subText + "  •  " + duration);
                                    }
                                    tvSub.setText(subText);
                                    tvSub.setTextSize(13);
                                    tvSub.setTextColor(0xFF8892b0);
                                    tvSub.setSingleLine(true);
                                    tvSub.setEllipsize(TextUtils.TruncateAt.END);
                                    textCol.addView(tvSub);

                                    row.addView(textCol);

                                    LinearLayout btns = new LinearLayout(MainActivity.this);
                                    btns.setOrientation(LinearLayout.HORIZONTAL);

                                    final Button btnPlay = new Button(MainActivity.this);
                                    btnPlay.setText("Play");
                                    btnPlay.setPadding(16, 10, 16, 10);
                                    styleDynamicButton(btnPlay);
                                    btnPlay.setOnClickListener(new View.OnClickListener() {
                                        @Override
                                        public void onClick(View v) {
                                            playLocalQueueItem(queuePos, name, btnPlay);
                                        }
                                    });
                                    btns.addView(btnPlay);

                                    if (queuePos > 0) {
                                        final Button btnUp = new Button(MainActivity.this);
                                        btnUp.setText("Up");
                                        btnUp.setPadding(14, 10, 14, 10);
                                        styleDynamicButton(btnUp);
                                        btnUp.setOnClickListener(new View.OnClickListener() {
                                            @Override
                                            public void onClick(View v) {
                                                moveLocalQueueItem(queuePos, queuePos - 1, btnUp);
                                            }
                                        });
                                        btns.addView(btnUp);
                                    }

                                    if (queuePos < totalItems - 1) {
                                        final Button btnDown = new Button(MainActivity.this);
                                        btnDown.setText("Down");
                                        btnDown.setPadding(14, 10, 14, 10);
                                        styleDynamicButton(btnDown);
                                        btnDown.setOnClickListener(new View.OnClickListener() {
                                            @Override
                                            public void onClick(View v) {
                                                moveLocalQueueItem(queuePos, queuePos + 1, btnDown);
                                            }
                                        });
                                        btns.addView(btnDown);
                                    }

                                    if (totalItems > 1) {
                                        final Button btnMove = new Button(MainActivity.this);
                                        btnMove.setText("Move");
                                        btnMove.setPadding(14, 10, 14, 10);
                                        styleDynamicButton(btnMove);
                                        btnMove.setOnClickListener(new View.OnClickListener() {
                                            @Override
                                            public void onClick(View v) {
                                                showMoveLocalQueueItemDialog(queuePos, totalItems, name);
                                            }
                                        });
                                        btns.addView(btnMove);
                                    }

                                    final Button btnRemove = new Button(MainActivity.this);
                                    btnRemove.setText("Remove");
                                    btnRemove.setPadding(14, 10, 14, 10);
                                    styleDynamicButton(btnRemove);
                                    btnRemove.setOnClickListener(new View.OnClickListener() {
                                        @Override
                                        public void onClick(View v) {
                                            removeLocalQueueItem(queuePos, name, btnRemove);
                                        }
                                    });
                                    btns.addView(btnRemove);

                                    row.addView(btns);
                                    localLibraryItemsContainer.addView(row);
                                }
                            }
                            if (localLibraryItemsContainer.getChildCount() == 0) {
                                TextView empty = new TextView(MainActivity.this);
                                empty.setText("Queue is empty");
                                empty.setTextColor(0xFF8892b0);
                                empty.setTextSize(18);
                                empty.setPadding(20, 40, 20, 40);
                                empty.setGravity(android.view.Gravity.CENTER);
                                localLibraryItemsContainer.addView(empty);
                            }
                        } catch (Exception e) {
                            TextView err = new TextView(MainActivity.this);
                            err.setText("Could not load queue");
                            err.setTextColor(0xFF8892b0);
                            localLibraryItemsContainer.addView(err);
                        }
                    }
                });
            }
            @Override
            public void onError(String error) {
                stopLoading(loadId);
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Queue load failed", false);
            }
        });
    }

    private void queueLocalSong(final String filePath, final String title, final Button triggerBtn) {
        if (api == null || filePath == null || filePath.isEmpty()) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        String encoded = "";
        try { encoded = java.net.URLEncoder.encode(filePath, "UTF-8"); } catch (Exception e) {}
        api.get("/api/indexer/queue/add?path=" + encoded, new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Queued: " + title, true);
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed to queue track", false);
            }
        });
    }

    private void playLocalQueueItem(final int position, final String trackName, final Button triggerBtn) {
        if (api == null) return;
        isNpPlaying = false;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        final int loadId = startLoading("Playing Track...");
        api.get("/api/indexer/queue/play?position=" + position, new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                stopLoading(loadId);
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            updateLocalPlayerUi(json.optJSONObject("player_status"));
                        } catch (Exception e) {}
                        showToast("Playing: " + trackName, true);
                        handler.removeCallbacks(pollLocalPlayer);
                        handler.postDelayed(pollLocalPlayer, 2500);
                        loadLocalQueue(null);
                    }
                });
            }
            @Override
            public void onError(String error) {
                stopLoading(loadId);
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed to play queued track", false);
            }
        });
    }

    private void removeLocalQueueItem(final int position, final String trackName, final Button triggerBtn) {
        if (api == null) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        final int loadId = startLoading("Removing from Queue...");
        api.get("/api/indexer/queue/remove?position=" + position, new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                stopLoading(loadId);
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Removed " + trackName, true);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        loadLocalQueue(null);
                    }
                });
            }
            @Override
            public void onError(String error) {
                stopLoading(loadId);
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed to remove from queue", false);
            }
        });
    }

    private void moveLocalQueueItem(final int fromPos, final int toPos, final Button triggerBtn) {
        if (api == null) return;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        final int loadId = startLoading("Reordering Queue...");
        api.get("/api/indexer/queue/move?from=" + fromPos + "&to=" + toPos, new ApiClient.Callback() {
            @Override
            public void onSuccess(String response) {
                stopLoading(loadId);
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Moved to #" + (toPos + 1), true);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        loadLocalQueue(null);
                    }
                });
            }
            @Override
            public void onError(String error) {
                stopLoading(loadId);
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Failed to move track in queue", false);
            }
        });
    }

    private void showMoveLocalQueueItemDialog(final int fromPos, final int totalItems, final String trackName) {
        LinearLayout layout = new LinearLayout(MainActivity.this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 16, 24, 16);

        TextView label = new TextView(MainActivity.this);
        label.setText("Move \"" + trackName + "\" (currently #" + (fromPos + 1) + ") to position (1 - " + totalItems + "):");
        label.setTextSize(15);
        label.setPadding(0, 0, 0, 10);
        layout.addView(label);

        final EditText posInput = new EditText(MainActivity.this);
        posInput.setHint("1 - " + totalItems);
        posInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        posInput.setSingleLine(true);
        layout.addView(posInput);

        new AlertDialog.Builder(MainActivity.this)
            .setTitle("Move in Queue")
            .setView(layout)
            .setPositiveButton("Move", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    String val = posInput.getText().toString().trim();
                    try {
                        int targetOneBased = Integer.parseInt(val);
                        int targetZeroBased = targetOneBased - 1;
                        if (targetZeroBased < 0 || targetZeroBased >= totalItems) {
                            showToast("Enter a number between 1 and " + totalItems, false);
                            return;
                        }
                        if (targetZeroBased == fromPos) return;
                        moveLocalQueueItem(fromPos, targetZeroBased, null);
                    } catch (Exception e) {
                        showToast("Invalid position number", false);
                    }
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void playNextLocalTrack(final Button triggerBtn) {
        if (api == null) return;
        isNpPlaying = false;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        api.get("/api/indexer/next", new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            updateLocalPlayerUi(json.optJSONObject("player_status"));
                            if (!json.optBoolean("ok", false)) {
                                showToast("Queue is empty", true);
                            } else {
                                handler.removeCallbacks(pollLocalPlayer);
                                handler.postDelayed(pollLocalPlayer, 2500);
                            }
                            if (currentLocalSubTab == 3) {
                                loadLocalQueue(null);
                            }
                        } catch (Exception e) {}
                    }
                });
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Next track failed", false);
            }
        });
    }

    private void playLocalCollection(final String artist, final String album, final String label, final Button triggerBtn) {
        if (api == null) return;
        isNpPlaying = false;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        String qPref = getGlobalQualityPref();
        if (!"lowest".equalsIgnoreCase(qPref)) qPref = "highest";
        StringBuilder ep = new StringBuilder("/api/indexer/play_collection?quality=").append(qPref);
        try {
            if (artist != null && !artist.isEmpty()) {
                ep.append("&artist=").append(java.net.URLEncoder.encode(artist, "UTF-8"));
            }
            if (album != null && !album.isEmpty()) {
                ep.append("&album=").append(java.net.URLEncoder.encode(album, "UTF-8"));
            }
        } catch (Exception e) {}

        final int loadId = startLoading("Starting Playback...");
        api.get(ep.toString(), new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                stopLoading(loadId);
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            JSONObject json = new JSONObject(response);
                            updateLocalPlayerUi(json.optJSONObject("player_status"));
                            if (json.optBoolean("ok", false)) {
                                showToast("Playing: " + label, true);
                                handler.removeCallbacks(pollLocalPlayer);
                                handler.postDelayed(pollLocalPlayer, 2500);
                            } else {
                                showToast("No playable tracks found", false);
                            }
                        } catch (Exception e) {}
                    }
                });
            }
            @Override
            public void onError(String error) {
                stopLoading(loadId);
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Playback failed: " + error, false);
            }
        });
    }

    private void playLocalSong(final String filePath, final String title, final String artist, final String album, final boolean hasArt, final String qualityBadge, final Button triggerBtn) {
        if (api == null || filePath == null || filePath.isEmpty()) return;

        isNpPlaying = false;
        if (triggerBtn != null) startButtonSpinner(triggerBtn);
        String encoded = "";
        try { encoded = java.net.URLEncoder.encode(filePath, "UTF-8"); } catch (Exception e) {}
        api.get("/api/indexer/play?path=" + encoded, new ApiClient.Callback() {
            @Override
            public void onSuccess(final String response) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        isLocalPlaying = true;
                        currentLocalNpPath = filePath;
                        if (localNpTitle != null) localNpTitle.setText(title);
                        if (localNpArtist != null) {
                            String artDisp = artist;
                            if (qualityBadge != null && !qualityBadge.isEmpty() && !qualityBadge.startsWith("2 ") && !qualityBadge.startsWith("3 ")) {
                                artDisp = artDisp.isEmpty() ? qualityBadge : (artDisp + "  •  " + qualityBadge);
                            }
                            localNpArtist.setText(artDisp);
                        }
                        if (btnLocalNpPlayPause != null) btnLocalNpPlayPause.setText("Pause");
                        updateLocalSongTitleHighlights();
                        updateLocalNpArt(filePath, artist, album, hasArt);
                        try {
                            JSONObject json = new JSONObject(response);
                            JSONObject ps = json.optJSONObject("player_status");
                            if (ps != null) updateLocalPlayerUi(ps);
                        } catch (Exception e) {}
                        handler.removeCallbacks(pollLocalPlayer);
                        handler.postDelayed(pollLocalPlayer, 2500);
                        String toastMsg = "Playing: " + title;
                        if (qualityBadge != null && !qualityBadge.isEmpty() && !qualityBadge.contains("Qualities:")) {
                            toastMsg += " (" + qualityBadge + ")";
                        }
                        showToast(toastMsg, true);
                    }
                });
            }
            @Override
            public void onError(String error) {
                if (triggerBtn != null) stopButtonSpinner(triggerBtn);
                showToast("Playback failed: " + error, false);
            }
        });
    }

    private void updateLocalNpArt(String filePath, String artist, String album, boolean hasArt) {
        if (localNpThumb == null) return;
        if (!hasArt || !prefs.getBoolean("show_album_art", true)) {
            lastLocalNpArtUrl = "";
            localNpThumb.setTag(null);
            localNpThumb.setImageDrawable(new NoArtPlaceholderDrawable(true));
            return;
        }
        final String artUrl = buildLocalArtUrl(filePath, artist, album, 150, false);
        if (artUrl.isEmpty()) {
            lastLocalNpArtUrl = "";
            localNpThumb.setTag(null);
            localNpThumb.setImageDrawable(new NoArtPlaceholderDrawable(true));
            return;
        }
        if (artUrl.equals(lastLocalNpArtUrl)) return;
        lastLocalNpArtUrl = artUrl;

        Bitmap cached = bitmapCache.get(artUrl);
        if (cached != null) {
            localNpThumb.setTag(artUrl);
            localNpThumb.setImageBitmap(cached);
            return;
        }
        localNpThumb.setTag(artUrl);
        localNpThumb.setImageDrawable(new NoArtPlaceholderDrawable(true));
        localArtExecutor.execute(new Runnable() {
            @Override
            public void run() {
                if (!artUrl.equals(localNpThumb.getTag())) return;
                final Bitmap b = downloadAndDecodeBitmap(artUrl, 80, 80, false);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (b != null) {
                            bitmapCache.put(artUrl, b);
                            if (artUrl.equals(localNpThumb.getTag())) {
                                localNpThumb.setImageBitmap(b);
                            }
                        } else if (artUrl.equals(localNpThumb.getTag())) {
                            localNpThumb.setImageDrawable(new NoArtPlaceholderDrawable(true));
                        }
                    }
                });
            }
        });
    }

    private void updateLocalPlayerUi(JSONObject player) {
        if (player == null) return;
        boolean wasPlaying = isLocalPlaying;
        isLocalPlaying = player.optBoolean("playing", false);
        JSONObject track = player.optJSONObject("current_track");
        if (track != null) {
            String path = track.optString("file_path", "");
            String title = track.optString("title", "Local Track");
            String artist = track.optString("artist", "");
            String album = track.optString("album", "");
            String shortQ = track.optString("short_quality", "");
            boolean hasArt = track.optBoolean("has_art", false);
            if (!path.equals(currentLocalNpPath)) {
                currentLocalNpPath = path;
                updateLocalSongTitleHighlights();
            }
            if (localNpTitle != null) localNpTitle.setText(title);
            if (localNpArtist != null) {
                String disp = artist;
                if (!shortQ.isEmpty()) {
                    disp = disp.isEmpty() ? shortQ : (disp + "  •  " + shortQ);
                }
                localNpArtist.setText(disp);
            }
            updateLocalNpArt(path, artist, album, hasArt);
        } else {
            if (!currentLocalNpPath.isEmpty()) {
                currentLocalNpPath = "";
                updateLocalSongTitleHighlights();
            }
            if (localNpTitle != null) localNpTitle.setText("Not Playing");
            if (localNpArtist != null) localNpArtist.setText("");
            updateLocalNpArt("", "", "", false);
        }
        if (btnLocalNpPlayPause != null) {
            btnLocalNpPlayPause.setText(isLocalPlaying ? "Pause" : "Play");
        }
        if (isLocalPlaying && !wasPlaying) {
            handler.removeCallbacks(pollLocalPlayer);
            handler.postDelayed(pollLocalPlayer, 2500);
        }
    }
}
