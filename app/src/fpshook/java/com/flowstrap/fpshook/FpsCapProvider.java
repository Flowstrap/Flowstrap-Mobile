package com.flowstrap.fpshook;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentName;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.Process;
import android.util.Log;
import android.view.Choreographer;
import android.view.Display;
import android.view.Window;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Experimental secondary-DEX ContentProvider injected into repacked Roblox APKs.
 * Runs inside Roblox's own UID on cold start, reads the target FPS cap from
 * `assets/flowstrap_fps_cap.txt`, atomically updates `FramerateCap` in
 * `GlobalBasicSettings_13.xml`, requests a matching high-refresh display mode
 * on every resumed Activity (including vivo/iQOO OriginOS private-FPS RMS voting
 * strictly scoped to Roblox foreground), and emits non-sensitive diagnostics
 * back to Flowstrap Mobile (and logcat).
 *
 * Pure Android Framework Java (no AndroidX / Kotlin stdlib dependencies).
 * OriginOS `rms` raw Binder layout adapted from AndroPlus-org/vivo-HighRefresh-NoRoot (MIT).
 */
public final class FpsCapProvider extends ContentProvider {

    private static final String TAG = "FlowstrapFps";
    private static final String FLOWSTRAP_PKG = "com.flowstrap.mobile";
    private static final String FLOWSTRAP_RECEIVER = "com.flowstrap.mobile.data.real.FpsDiagReceiver";
    private static final String ACTION_FPS_DIAG = "com.flowstrap.mobile.ACTION_FPS_DIAG";
    private static final String CONFIG_ASSET = "flowstrap_fps_cap.txt";
    private static final String PERF_STATS_ASSET = "flowstrap_perf_stats.txt";
    private static final String SETTINGS_FILE = "GlobalBasicSettings_13.xml";
    private static final long RECHECK_INTERVAL_MS = 5000L;
    private static final Pattern FRAMERATE_TAG = Pattern.compile(
            "<int\\s+name=[\"']FramerateCap[\"']>\\s*(-?\\d+)\\s*</int>"
    );
    private static final Pattern PERF_STATS_TAG = Pattern.compile(
            "<bool\\s+name=[\"']PerformanceStatsVisible[\"']>\\s*(true|false)\\s*</bool>"
    );
    private static final Pattern USER_GAME_SETTINGS = Pattern.compile(
            "class=[\"']UserGameSettings[\"']"
    );

    // vivo/iQOO OriginOS com.vivo.rms.IRM (MIT, AndroPlus-org/vivo-HighRefresh-NoRoot)
    private static final int RMS_TX_RELEASE = 24;
    private static final int RMS_TX_GET = 26;
    private static final int RMS_TX_ACQUIRE_V2 = 31;
    private static final long RMS_HANDLE_A = 901441L;
    private static final long RMS_HANDLE_B = 901442L;
    private static final int RMS_FLAGS_PRIVATE_FPS = 14; // USE_PRIVATE_FPS | USE_VSYNC_DFPS | IGNORE_BRIGHTNESS
    private static final int RMS_PRIORITY_KEEP_DC1P = -1;

    private final AtomicBoolean xmlConfirmed = new AtomicBoolean(false);
    private final AtomicBoolean recheckRunning = new AtomicBoolean(false);
    private final AtomicBoolean modesLogged = new AtomicBoolean(false);
    private final AtomicBoolean vsyncProbing = new AtomicBoolean(false);
    private final AtomicBoolean xmlVerifyScheduled = new AtomicBoolean(false);
    private final AtomicLong lastRecheckMs = new AtomicLong(0L);
    private final AtomicInteger resumedActivities = new AtomicInteger(0);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile Context appContext;
    private volatile float lastReportedDisplayHz = -1f;
    private volatile int lastReportedModeId = -1;
    private volatile long activeRmsHandle = 0L;
    private volatile int activeRmsCaller = -1;
    private volatile int activeRmsFps = 0;

    private final Runnable pendingRmsRelease = new Runnable() {
        @Override
        public void run() {
            if (resumedActivities.get() <= 0) {
                releaseVivoRmsVote("background");
            }
        }
    };

    @Override
    public boolean onCreate() {
        try {
            final Context ctx = getContext();
            if (ctx == null) {
                Log.w(TAG, "onCreate: context is null");
                return true;
            }
            appContext = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            final int targetFps = readTargetFps(ctx);
            final int perfStatsMode = readPerfStatsMode(ctx);
            emitDiag(appContext, "boot",
                    "pkg=" + ctx.getPackageName()
                            + " targetFps=" + targetFps
                            + " perfStats=" + perfStatsMode
                            + " sdk=" + Build.VERSION.SDK_INT
                            + " device=" + Build.MANUFACTURER + "/" + Build.BRAND + "/" + Build.MODEL
                            + " display=" + Build.DISPLAY);
            if (targetFps <= 0 && perfStatsMode < 0) return true;

            final List<File> roots = new ArrayList<File>();
            final File filesDir = ctx.getFilesDir();
            if (filesDir != null) roots.add(filesDir);
            final File extFilesDir = ctx.getExternalFilesDir(null);
            if (extFilesDir != null) roots.add(extFilesDir);

            registerDisplayListener(appContext);
            registerLifecycleHooks(ctx, targetFps, perfStatsMode, roots);

            final File found = findSettingsXml(roots);
            if (found != null) {
                if (patchXmlAtomically(appContext, found, targetFps, perfStatsMode)) {
                    xmlConfirmed.set(true);
                }
            } else {
                logDirectoryHint(appContext, filesDir);
                Thread watcher = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            for (int i = 0; i < 60; i++) {
                                Thread.sleep(2000L);
                                if (xmlConfirmed.get()) return;
                                File delayed = findSettingsXml(roots);
                                if (delayed != null) {
                                    emitDiag(appContext, "xml_found_delayed",
                                            "after=" + ((i + 1) * 2) + "s path=" + delayed.getName());
                                    if (patchXmlAtomically(appContext, delayed, targetFps, perfStatsMode)) {
                                        xmlConfirmed.set(true);
                                    }
                                    return;
                                }
                            }
                            emitDiag(appContext, "xml_missing", "timeout=120s file=" + SETTINGS_FILE);
                        } catch (Throwable t) {
                            emitDiag(appContext, "xml_error", "watcher=" + t);
                        }
                    }
                }, "FlowstrapFpsInit");
                watcher.setDaemon(true);
                watcher.start();
            }
        } catch (Throwable t) {
            Log.w(TAG, "onCreate error: " + t);
        }
        return true;
    }

    private static boolean isVivoOrIqoo() {
        String m = Build.MANUFACTURER != null ? Build.MANUFACTURER.toLowerCase(Locale.US) : "";
        String b = Build.BRAND != null ? Build.BRAND.toLowerCase(Locale.US) : "";
        return m.contains("vivo") || m.contains("iqoo") || b.contains("vivo") || b.contains("iqoo");
    }

    private static boolean isNubiaOrRedMagic() {
        String m = Build.MANUFACTURER != null ? Build.MANUFACTURER.toLowerCase(Locale.US) : "";
        String b = Build.BRAND != null ? Build.BRAND.toLowerCase(Locale.US) : "";
        String md = Build.MODEL != null ? Build.MODEL.toLowerCase(Locale.US) : "";
        return m.contains("nubia") || m.contains("redmagic")
                || b.contains("nubia") || b.contains("redmagic")
                || md.contains("redmagic");
    }

    private static IBinder getVivoRmsBinder() {
        try {
            Object binder = Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class)
                    .invoke(null, "rms");
            return binder instanceof IBinder ? (IBinder) binder : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static float readVivoRmsRate(IBinder rms) {
        if (rms == null) return -1f;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            rms.transact(RMS_TX_GET, data, reply, 0);
            reply.readException();
            return reply.readFloat();
        } catch (Throwable t) {
            return -1f;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private static boolean transactVivoRmsAcquireV2(IBinder rms, long handle, int fps, int callerPid) {
        Parcel d = Parcel.obtain();
        try {
            d.writeLong(handle);
            d.writeString("FixRate");
            d.writeString("Flowstrap");
            d.writeInt(-1);                   // reqDisplay: all
            d.writeInt(0);                    // reqResolution
            d.writeInt(fps);                  // reqFps
            d.writeInt(0);                    // reqDFps
            d.writeInt(0);                    // reqConfigBits
            d.writeInt(0);                    // reqStates
            d.writeInt(RMS_PRIORITY_KEEP_DC1P);
            d.writeInt(0);                    // duration
            d.writeInt(callerPid);            // caller (myPid or 0=system_server)
            d.writeInt(0);                    // client
            d.writeInt(RMS_FLAGS_PRIVATE_FPS);
            d.writeInt(0);                    // arg1
            d.writeInt(0);                    // arg2
            return rms.transact(RMS_TX_ACQUIRE_V2, d, null, IBinder.FLAG_ONEWAY);
        } catch (Throwable t) {
            return false;
        } finally {
            d.recycle();
        }
    }

    private static boolean transactVivoRmsRelease(IBinder rms, int callerPid, long handle) {
        if (rms == null || handle == 0L || callerPid < 0) return false;
        Parcel d = Parcel.obtain();
        try {
            d.writeInt(callerPid);
            d.writeLong(handle);
            return rms.transact(RMS_TX_RELEASE, d, null, IBinder.FLAG_ONEWAY);
        } catch (Throwable t) {
            return false;
        } finally {
            d.recycle();
        }
    }

    private synchronized void acquireVivoRmsVote(final int desiredHz) {
        if (!isVivoOrIqoo() || desiredHz <= 60) return;
        mainHandler.removeCallbacks(pendingRmsRelease);
        final IBinder rms = getVivoRmsBinder();
        if (rms == null) {
            emitDiag(appContext, "vivo_rms", "binder=null (service unavailable or hidden API restricted)");
            return;
        }
        final float beforeHz = readVivoRmsRate(rms);
        if (activeRmsHandle != 0L && activeRmsFps == desiredHz && beforeHz >= desiredHz - 2f) {
            return;
        }
        final long oldHandle = activeRmsHandle;
        final int oldCaller = activeRmsCaller;
        final long nextHandle = (oldHandle == RMS_HANDLE_A) ? RMS_HANDLE_B : RMS_HANDLE_A;
        final int myPid = Process.myPid();

        boolean sent = transactVivoRmsAcquireV2(rms, nextHandle, desiredHz, myPid);
        if (sent) {
            activeRmsHandle = nextHandle;
            activeRmsCaller = myPid;
            activeRmsFps = desiredHz;
            if (oldHandle != 0L) {
                transactVivoRmsRelease(rms, oldCaller, oldHandle);
            }
            emitDiag(appContext, "vivo_rms_vote",
                    String.format(Locale.US, "tx=31 fps=%d caller=%d handle=%d beforeHz=%.1f",
                            desiredHz, myPid, nextHandle, beforeHz));
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (resumedActivities.get() <= 0) return;
                    float afterPidHz = readVivoRmsRate(rms);
                    emitDiag(appContext, "vivo_rms_verify",
                            String.format(Locale.US, "caller=%d target=%d afterHz=%.1f", myPid, desiredHz, afterPidHz));
                    if (afterPidHz > 0f && afterPidHz < desiredHz - 2f) {
                        fallbackVivoRmsSystemCaller(desiredHz);
                    }
                }
            }, 350L);
        } else {
            emitDiag(appContext, "vivo_rms_error", "transact_failed caller=" + myPid + " fps=" + desiredHz);
        }
    }

    private synchronized void fallbackVivoRmsSystemCaller(final int desiredHz) {
        if (resumedActivities.get() <= 0) return;
        final IBinder rms = getVivoRmsBinder();
        if (rms == null) return;
        final long oldHandle = activeRmsHandle;
        final int oldCaller = activeRmsCaller;
        final long nextHandle = (oldHandle == RMS_HANDLE_A) ? RMS_HANDLE_B : RMS_HANDLE_A;
        if (transactVivoRmsAcquireV2(rms, nextHandle, desiredHz, 0)) {
            activeRmsHandle = nextHandle;
            activeRmsCaller = 0;
            activeRmsFps = desiredHz;
            if (oldHandle != 0L) {
                transactVivoRmsRelease(rms, oldCaller, oldHandle);
            }
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    float afterSysHz = readVivoRmsRate(rms);
                    emitDiag(appContext, "vivo_rms_fallback",
                            String.format(Locale.US, "caller=0 target=%d handle=%d afterHz=%.1f",
                                    desiredHz, nextHandle, afterSysHz));
                }
            }, 350L);
        }
    }

    private synchronized void releaseVivoRmsVote(String reason) {
        final long handle = activeRmsHandle;
        final int caller = activeRmsCaller;
        if (handle == 0L) return;
        activeRmsHandle = 0L;
        activeRmsCaller = -1;
        activeRmsFps = 0;
        IBinder rms = getVivoRmsBinder();
        if (rms != null) {
            boolean ok = transactVivoRmsRelease(rms, caller, handle);
            // Also clean alternate handle under same caller just in case
            long other = (handle == RMS_HANDLE_A) ? RMS_HANDLE_B : RMS_HANDLE_A;
            transactVivoRmsRelease(rms, caller, other);
            emitDiag(appContext, "vivo_rms_release",
                    "reason=" + reason + " caller=" + caller + " handle=" + handle + " ok=" + ok);
        }
    }

    private void registerDisplayListener(final Context ctx) {
        try {
            final DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            if (dm == null) return;
            dm.registerDisplayListener(new DisplayManager.DisplayListener() {
                @Override
                public void onDisplayAdded(int displayId) {
                }

                @Override
                public void onDisplayRemoved(int displayId) {
                }

                @Override
                public void onDisplayChanged(int displayId) {
                    if (displayId != Display.DEFAULT_DISPLAY) return;
                    try {
                        Display d = dm.getDisplay(Display.DEFAULT_DISPLAY);
                        if (d == null) return;
                        float hz = d.getRefreshRate();
                        int modeId = Build.VERSION.SDK_INT >= 23 && d.getMode() != null ? d.getMode().getModeId() : -1;
                        if (Math.abs(hz - lastReportedDisplayHz) >= 0.4f || modeId != lastReportedModeId) {
                            float prev = lastReportedDisplayHz;
                            lastReportedDisplayHz = hz;
                            lastReportedModeId = modeId;
                            emitDiag(ctx, "display_changed",
                                    String.format(Locale.US, "prevHz=%.1f nowHz=%.1f modeId=%d", prev, hz, modeId));
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }, mainHandler);
        } catch (Throwable t) {
            Log.w(TAG, "registerDisplayListener failed: " + t);
        }
    }

    private void registerLifecycleHooks(final Context ctx, final int targetFps, final int perfStatsMode, final List<File> roots) {
        try {
            Context appCtx = ctx.getApplicationContext();
            if (!(appCtx instanceof Application)) {
                emitDiag(ctx, "lifecycle_error", "appCtx is not Application");
                return;
            }
            ((Application) appCtx).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                    if (targetFps > 0) {
                        applyPreferredDisplayMode(activity, targetFps, false);
                    }
                }

                @Override
                public void onActivityStarted(Activity activity) {
                }

                @Override
                public void onActivityResumed(Activity activity) {
                    resumedActivities.incrementAndGet();
                    mainHandler.removeCallbacks(pendingRmsRelease);
                    if (targetFps > 0) {
                        int desiredPanelHz = applyPreferredDisplayMode(activity, targetFps, true);
                        if (desiredPanelHz > 60) {
                            acquireVivoRmsVote(desiredPanelHz);
                        }
                    }
                    scheduleXmlRecheck(roots, targetFps, perfStatsMode);
                    scheduleDelayedDisplayVerify(activity, targetFps);
                    scheduleVsyncProbe(activity);
                    scheduleReadOnlyXmlAudit(roots, targetFps);
                }

                @Override
                public void onActivityPaused(Activity activity) {
                    int remaining = resumedActivities.decrementAndGet();
                    if (remaining < 0) {
                        resumedActivities.set(0);
                        remaining = 0;
                    }
                    if (remaining == 0) {
                        mainHandler.removeCallbacks(pendingRmsRelease);
                        mainHandler.postDelayed(pendingRmsRelease, 300L);
                    }
                }

                @Override
                public void onActivityStopped(Activity activity) {
                    if (resumedActivities.get() <= 0) {
                        releaseVivoRmsVote("stopped");
                    }
                }

                @Override
                public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
                }

                @Override
                public void onActivityDestroyed(Activity activity) {
                    if (resumedActivities.get() <= 0) {
                        releaseVivoRmsVote("destroyed");
                    }
                }
            });
            Log.i(TAG, "registered ActivityLifecycleCallbacks for targetFps=" + targetFps);
        } catch (Throwable t) {
            Log.w(TAG, "registerLifecycleHooks failed: " + t);
        }
    }

    private int applyPreferredDisplayMode(Activity activity, int targetFps, boolean onResume) {
        try {
            if (activity == null) return 0;
            Window window = activity.getWindow();
            if (window == null) return 0;
            WindowManager.LayoutParams lp = window.getAttributes();
            if (lp == null) return 0;

            Display display = resolveDisplay(activity);
            String actName = activity.getClass().getSimpleName();
            if (Build.VERSION.SDK_INT >= 23 && display != null) {
                Display.Mode current = display.getMode();
                Display.Mode[] modes = display.getSupportedModes();
                if (onResume && modesLogged.compareAndSet(false, true)) {
                    emitDiag(appContext, "display_modes", formatSupportedModes(current, modes));
                }
                Display.Mode best = pickBestMode(modes, current, targetFps);
                if (best != null) {
                    lp.preferredDisplayModeId = best.getModeId();
                    lp.preferredRefreshRate = best.getRefreshRate();
                    window.setAttributes(lp);
                    float curHz = display.getRefreshRate();
                    lastReportedDisplayHz = curHz;
                    lastReportedModeId = current != null ? current.getModeId() : -1;
                    emitDiag(appContext, "window_mode",
                            String.format(Locale.US,
                                    "act=%s phase=%s targetFps=%d bestMode=%d(%.1fHz) curMode=%d curHz=%.1f",
                                    actName, onResume ? "resume" : "create", targetFps,
                                    best.getModeId(), best.getRefreshRate(),
                                    current != null ? current.getModeId() : -1, curHz));
                    return Math.round(best.getRefreshRate());
                }
            }

            float fallbackHz = targetFps == 9999 ? 240f : (float) targetFps;
            lp.preferredRefreshRate = fallbackHz;
            window.setAttributes(lp);
            emitDiag(appContext, "window_mode_fallback",
                    String.format(Locale.US, "act=%s fallbackHz=%.1f curHz=%.1f",
                            actName, fallbackHz, display != null ? display.getRefreshRate() : -1f));
            return Math.round(fallbackHz);
        } catch (Throwable t) {
            emitDiag(appContext, "window_mode_error", String.valueOf(t));
            return 0;
        }
    }

    private void scheduleDelayedDisplayVerify(final Activity activity, final int targetFps) {
        try {
            final boolean isNubia = isNubiaOrRedMagic();
            final long[] delays = new long[]{800L, 1500L, 4500L};
            for (final long delayMs : delays) {
                mainHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            if (activity == null || activity.isFinishing()) return;
                            Display d = resolveDisplay(activity);
                            Window w = activity.getWindow();
                            WindowManager.LayoutParams lp = w != null ? w.getAttributes() : null;
                            int activeModeId = (Build.VERSION.SDK_INT >= 23 && d != null && d.getMode() != null)
                                    ? d.getMode().getModeId() : -1;
                            float activeHz = d != null ? d.getRefreshRate() : -1f;
                            int reqModeId = (Build.VERSION.SDK_INT >= 23 && lp != null) ? lp.preferredDisplayModeId : -1;
                            float reqHz = lp != null ? lp.preferredRefreshRate : -1f;
                            boolean focused = w != null && w.getDecorView() != null && w.getDecorView().hasWindowFocus();
                            // On Nubia/RedMagic OS, Splash->NativeActivity transitions can swallow the initial mode vote;
                            // re-apply once after the activity actually has focus if the panel drifted off target.
                            if (delayMs == 800L && isNubia && targetFps > 0 && activeModeId != reqModeId && focused) {
                                applyPreferredDisplayMode(activity, targetFps, true);
                            }
                            if (delayMs >= 1500L) {
                                emitDiag(appContext, "display_check",
                                        String.format(Locale.US,
                                                "after=%dms act=%s activeMode=%d activeHz=%.1f reqMode=%d reqHz=%.1f focus=%b",
                                                delayMs, activity.getClass().getSimpleName(),
                                                activeModeId, activeHz, reqModeId, reqHz, focused));
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }, delayMs);
            }
        } catch (Throwable ignored) {
        }
    }

    private void scheduleVsyncProbe(final Activity activity) {
        if (!vsyncProbing.compareAndSet(false, true)) return;
        try {
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        final Choreographer choreographer = Choreographer.getInstance();
                        final long[] firstNs = new long[]{0L};
                        final long[] lastNs = new long[]{0L};
                        final int[] count = new int[]{0};
                        final long[] minDelta = new long[]{Long.MAX_VALUE};
                        final long[] maxDelta = new long[]{0L};
                        final Choreographer.FrameCallback cb = new Choreographer.FrameCallback() {
                            @Override
                            public void doFrame(long frameTimeNanos) {
                                if (firstNs[0] == 0L) {
                                    firstNs[0] = frameTimeNanos;
                                    lastNs[0] = frameTimeNanos;
                                } else {
                                    long dt = frameTimeNanos - lastNs[0];
                                    lastNs[0] = frameTimeNanos;
                                    if (dt > 0L) {
                                        count[0]++;
                                        if (dt < minDelta[0]) minDelta[0] = dt;
                                        if (dt > maxDelta[0]) maxDelta[0] = dt;
                                    }
                                }
                                long elapsed = frameTimeNanos - firstNs[0];
                                if (elapsed >= 2_500_000_000L || count[0] >= 400) {
                                    vsyncProbing.set(false);
                                    if (count[0] >= 5 && elapsed > 0L) {
                                        double avgHz = (count[0] * 1_000_000_000.0) / elapsed;
                                        double minMs = minDelta[0] / 1_000_000.0;
                                        double maxMs = maxDelta[0] / 1_000_000.0;
                                        Display d = resolveDisplay(activity);
                                        float curHz = d != null ? d.getRefreshRate() : -1f;
                                        emitDiag(appContext, "vsync_probe",
                                                String.format(Locale.US,
                                                        "samples=%d avgHz=%.1f minMs=%.2f maxMs=%.2f displayHz=%.1f",
                                                        count[0], avgHz, minMs, maxMs, curHz));
                                    }
                                    return;
                                }
                                choreographer.postFrameCallback(this);
                            }
                        };
                        choreographer.postFrameCallback(cb);
                    } catch (Throwable t) {
                        vsyncProbing.set(false);
                        emitDiag(appContext, "vsync_error", String.valueOf(t));
                    }
                }
            }, 2000L);
        } catch (Throwable ignored) {
            vsyncProbing.set(false);
        }
    }

    private void scheduleReadOnlyXmlAudit(final List<File> roots, final int targetFps) {
        if (!xmlVerifyScheduled.compareAndSet(false, true)) return;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    long[] sleeps = new long[]{6000L, 10000L};
                    int elapsedSec = 0;
                    for (long ms : sleeps) {
                        Thread.sleep(ms);
                        elapsedSec += (int) (ms / 1000L);
                        File xml = findSettingsXml(roots);
                        if (xml == null) {
                            emitDiag(appContext, "xml_audit", "after=" + elapsedSec + "s state=missing");
                        } else {
                            String currentCap = readFramerateCapFromXml(xml);
                            emitDiag(appContext, "xml_audit",
                                    "after=" + elapsedSec + "s FramerateCap=" + currentCap + " expected=" + targetFps);
                        }
                    }
                } catch (Throwable e) {
                    emitDiag(appContext, "xml_audit_error", String.valueOf(e));
                }
            }
        }, "FlowstrapXmlAudit");
        t.setDaemon(true);
        t.start();
    }

    private static String readFramerateCapFromXml(File xml) {
        try {
            byte[] raw = readAll(xml);
            String text = new String(raw, StandardCharsets.UTF_8);
            Matcher m = FRAMERATE_TAG.matcher(text);
            return m.find() ? m.group(1) : "absent";
        } catch (Throwable t) {
            return "err:" + t.getClass().getSimpleName();
        }
    }

    private static String formatSupportedModes(Display.Mode current, Display.Mode[] modes) {
        StringBuilder sb = new StringBuilder();
        if (Build.VERSION.SDK_INT >= 23) {
            if (current != null) {
                sb.append("cur=").append(current.getModeId())
                        .append("(").append(current.getPhysicalWidth()).append("x").append(current.getPhysicalHeight())
                        .append("@").append(String.format(Locale.US, "%.1f", current.getRefreshRate())).append(")");
            }
            sb.append(" modes=[");
            if (modes != null) {
                int limit = Math.min(modes.length, 16);
                for (int i = 0; i < limit; i++) {
                    Display.Mode m = modes[i];
                    if (m == null) continue;
                    if (i > 0) sb.append(", ");
                    sb.append(m.getModeId()).append(":")
                            .append(m.getPhysicalWidth()).append("x").append(m.getPhysicalHeight())
                            .append("@").append(String.format(Locale.US, "%.1f", m.getRefreshRate()));
                }
                if (modes.length > limit) sb.append(", ...+").append(modes.length - limit);
            }
            sb.append("]");
        }
        return sb.toString();
    }

    private static void emitDiag(Context ctx, String event, String detail) {
        String safeDetail = detail == null ? "" : detail;
        if (safeDetail.length() > 480) {
            safeDetail = safeDetail.substring(0, 480);
        }
        Log.i(TAG, event + ": " + safeDetail);
        if (ctx == null) return;
        try {
            Intent intent = new Intent(ACTION_FPS_DIAG);
            intent.setComponent(new ComponentName(FLOWSTRAP_PKG, FLOWSTRAP_RECEIVER));
            intent.putExtra("pkg", ctx.getPackageName());
            intent.putExtra("event", event);
            intent.putExtra("detail", safeDetail);
            intent.putExtra("ts", System.currentTimeMillis());
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private static Display resolveDisplay(Activity activity) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                Display d = activity.getDisplay();
                if (d != null) return d;
            }
            WindowManager wm = activity.getWindowManager();
            return wm != null ? wm.getDefaultDisplay() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Display.Mode pickBestMode(Display.Mode[] modes, Display.Mode current, int targetFps) {
        if (modes == null || modes.length == 0) return null;
        int curW = current != null ? current.getPhysicalWidth() : 0;
        int curH = current != null ? current.getPhysicalHeight() : 0;

        Display.Mode highest = null;
        Display.Mode smallestMatching = null;

        for (Display.Mode m : modes) {
            if (m == null) continue;
            if (curW > 0 && curH > 0 && (m.getPhysicalWidth() != curW || m.getPhysicalHeight() != curH)) {
                continue;
            }
            float hz = m.getRefreshRate();
            if (highest == null || hz > highest.getRefreshRate()) {
                highest = m;
            }
            if (targetFps != 9999 && hz >= targetFps - 0.5f) {
                if (smallestMatching == null || hz < smallestMatching.getRefreshRate()) {
                    smallestMatching = m;
                }
            }
        }
        return (targetFps != 9999 && smallestMatching != null) ? smallestMatching : highest;
    }

    private void scheduleXmlRecheck(final List<File> roots, final int targetFps, final int perfStatsMode) {
        if (xmlConfirmed.get()) return;
        long now = System.currentTimeMillis();
        long prev = lastRecheckMs.get();
        if (now - prev < RECHECK_INTERVAL_MS) return;
        if (!lastRecheckMs.compareAndSet(prev, now)) return;
        if (!recheckRunning.compareAndSet(false, true)) return;

        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    File xml = findSettingsXml(roots);
                    if (xml != null && patchXmlAtomically(appContext, xml, targetFps, perfStatsMode)) {
                        xmlConfirmed.set(true);
                    }
                } catch (Throwable e) {
                    emitDiag(appContext, "xml_recheck_error", String.valueOf(e));
                } finally {
                    recheckRunning.set(false);
                }
            }
        }, "FlowstrapFpsCheck");
        t.setDaemon(true);
        t.start();
    }

    private static int readPerfStatsMode(Context ctx) {
        InputStream in = null;
        try {
            in = ctx.getAssets().open(PERF_STATS_ASSET);
            BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line = br.readLine();
            if (line == null) return -1;
            String trimmed = line.trim().toLowerCase(Locale.US);
            if ("1".equals(trimmed) || "true".equals(trimmed)) return 1;
            if ("0".equals(trimmed) || "false".equals(trimmed)) return 0;
            return -1;
        } catch (Throwable ignored) {
            return -1;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static int readTargetFps(Context ctx) {
        InputStream in = null;
        try {
            in = ctx.getAssets().open(CONFIG_ASSET);
            BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line = br.readLine();
            if (line == null) return 0;
            String trimmed = line.replaceAll("[^0-9]", "");
            if (trimmed.isEmpty()) return 0;
            int value = Integer.parseInt(trimmed);
            if ((value >= 1 && value <= 360) || value == 9999) return value;
            return 0;
        } catch (Throwable t) {
            Log.w(TAG, "readTargetFps error: " + t);
            return 0;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static File findSettingsXml(List<File> roots) {
        for (File root : roots) {
            File[] candidates = new File[]{
                    new File(root, "appData/" + SETTINGS_FILE),
                    new File(root, SETTINGS_FILE),
                    new File(root, "exe/" + SETTINGS_FILE)
            };
            for (File c : candidates) {
                if (c.isFile() && c.canRead() && c.canWrite()) return c;
            }
        }
        for (File root : roots) {
            File found = searchRecursive(root, 0, 4);
            if (found != null) return found;
        }
        return null;
    }

    private static File searchRecursive(File dir, int depth, int maxDepth) {
        if (depth > maxDepth || dir == null || !dir.isDirectory()) return null;
        File[] children = dir.listFiles();
        if (children == null) return null;
        for (File f : children) {
            if (f.isFile() && SETTINGS_FILE.equals(f.getName())) {
                return f;
            }
        }
        for (File f : children) {
            if (f.isDirectory()) {
                File found = searchRecursive(f, depth + 1, maxDepth);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void logDirectoryHint(Context ctx, File root) {
        if (root == null) return;
        List<String> items = new ArrayList<String>();
        collectHints(root, root, 0, 3, items);
        emitDiag(ctx, "xml_pending", SETTINGS_FILE + " not found yet; files=" + items);
    }

    private static void collectHints(File root, File dir, int depth, int maxDepth, List<String> out) {
        if (depth > maxDepth || dir == null || !dir.isDirectory() || out.size() >= 20) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File f : children) {
            if (out.size() >= 20) return;
            String name = f.getName();
            if (name.endsWith(".xml") || name.endsWith(".json") || depth <= 1) {
                out.add(f.getAbsolutePath().replace(root.getAbsolutePath(), ""));
            }
            if (f.isDirectory()) {
                collectHints(root, f, depth + 1, maxDepth, out);
            }
        }
    }

    private static boolean patchXmlAtomically(Context ctx, File xml, int targetFps, int perfStatsMode) {
        if (xml == null || !xml.isFile() || xml.length() <= 0 || xml.length() > 4 * 1024 * 1024) {
            return false;
        }
        File tmp = new File(xml.getParentFile(), ".flowstrap_fps.tmp");
        try {
            byte[] raw = readAll(xml);
            String text = new String(raw, StandardCharsets.UTF_8);
            String updated = text;
            String oldVal = "unchanged";
            if (targetFps > 0) {
                String replacementTag = "<int name=\"FramerateCap\">" + targetFps + "</int>";
                Matcher m = FRAMERATE_TAG.matcher(updated);
                if (m.find()) {
                    oldVal = m.group(1);
                    updated = m.replaceAll(Matcher.quoteReplacement(replacementTag));
                } else {
                    oldVal = "missing";
                    Matcher ugs = USER_GAME_SETTINGS.matcher(updated);
                    if (!ugs.find()) {
                        emitDiag(ctx, "xml_error", "UserGameSettings not found");
                        return false;
                    }
                    int propsIdx = updated.indexOf("<Properties>", ugs.end());
                    if (propsIdx < 0) {
                        emitDiag(ctx, "xml_error", "<Properties> not found");
                        return false;
                    }
                    int insertAt = propsIdx + "<Properties>".length();
                    updated = updated.substring(0, insertAt) + "\n\t\t\t" + replacementTag + updated.substring(insertAt);
                }
            }
            if (perfStatsMode >= 0) {
                String desiredBool = perfStatsMode == 1 ? "true" : "false";
                String perfTag = "<bool name=\"PerformanceStatsVisible\">" + desiredBool + "</bool>";
                Matcher pm = PERF_STATS_TAG.matcher(updated);
                if (pm.find()) {
                    updated = pm.replaceAll(Matcher.quoteReplacement(perfTag));
                } else {
                    Matcher ugs = USER_GAME_SETTINGS.matcher(updated);
                    if (ugs.find()) {
                        int propsIdx = updated.indexOf("<Properties>", ugs.end());
                        if (propsIdx >= 0) {
                            int insertAt = propsIdx + "<Properties>".length();
                            updated = updated.substring(0, insertAt) + "\n\t\t\t" + perfTag + updated.substring(insertAt);
                        }
                    }
                }
            }
            if (updated.equals(text)) {
                emitDiag(ctx, "xml_already", "FramerateCap=" + oldVal + " perfStats=" + perfStatsMode);
                return true;
            }

            FileOutputStream fos = null;
            try {
                fos = new FileOutputStream(tmp);
                fos.write(updated.getBytes(StandardCharsets.UTF_8));
                fos.getFD().sync();
            } finally {
                if (fos != null) fos.close();
            }
            if (!tmp.renameTo(xml)) {
                FileOutputStream direct = null;
                try {
                    direct = new FileOutputStream(xml);
                    direct.write(updated.getBytes(StandardCharsets.UTF_8));
                    direct.getFD().sync();
                } finally {
                    if (direct != null) direct.close();
                }
                tmp.delete();
            }
            emitDiag(ctx, "xml_patched", "FramerateCap=" + oldVal + "->" + targetFps + " perfStats=" + perfStatsMode);
            return true;
        } catch (Throwable t) {
            emitDiag(ctx, "xml_error", "patch=" + t);
            if (tmp.exists()) tmp.delete();
            return false;
        }
    }

    private static byte[] readAll(File file) throws Exception {
        byte[] out = new byte[(int) file.length()];
        FileInputStream fis = new FileInputStream(file);
        try {
            int offset = 0;
            while (offset < out.length) {
                int n = fis.read(out, offset, out.length - offset);
                if (n < 0) break;
                offset += n;
            }
        } finally {
            fis.close();
        }
        return out;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
