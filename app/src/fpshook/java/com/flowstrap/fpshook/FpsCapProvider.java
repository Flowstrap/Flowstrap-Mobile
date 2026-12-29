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
import android.os.Looper;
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
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Experimental secondary-DEX ContentProvider injected into repacked Roblox APKs.
 * Runs inside Roblox's own UID on cold start, reads the target FPS cap from
 * `assets/flowstrap_fps_cap.txt`, atomically updates `FramerateCap` in
 * `GlobalBasicSettings_13.xml`, requests a matching high-refresh display mode
 * on every resumed Activity, and emits non-sensitive refresh-rate diagnostics
 * back to Flowstrap Mobile (and logcat) for OEM troubleshooting.
 *
 * Pure Android Framework Java (no AndroidX / Kotlin stdlib dependencies).
 */
public final class FpsCapProvider extends ContentProvider {

    private static final String TAG = "FlowstrapFps";
    private static final String FLOWSTRAP_PKG = "com.flowstrap.mobile";
    private static final String FLOWSTRAP_RECEIVER = "com.flowstrap.mobile.data.real.FpsDiagReceiver";
    private static final String ACTION_FPS_DIAG = "com.flowstrap.mobile.ACTION_FPS_DIAG";
    private static final String CONFIG_ASSET = "flowstrap_fps_cap.txt";
    private static final String SETTINGS_FILE = "GlobalBasicSettings_13.xml";
    private static final long RECHECK_INTERVAL_MS = 5000L;
    private static final Pattern FRAMERATE_TAG = Pattern.compile(
            "<int\\s+name=[\"']FramerateCap[\"']>\\s*(-?\\d+)\\s*</int>"
    );
    private static final Pattern USER_GAME_SETTINGS = Pattern.compile(
            "class=[\"']UserGameSettings[\"']"
    );

    private final AtomicBoolean xmlConfirmed = new AtomicBoolean(false);
    private final AtomicBoolean recheckRunning = new AtomicBoolean(false);
    private final AtomicBoolean modesLogged = new AtomicBoolean(false);
    private final AtomicBoolean vsyncProbing = new AtomicBoolean(false);
    private final AtomicBoolean xmlVerifyScheduled = new AtomicBoolean(false);
    private final AtomicLong lastRecheckMs = new AtomicLong(0L);
    private volatile Context appContext;
    private volatile float lastReportedDisplayHz = -1f;
    private volatile int lastReportedModeId = -1;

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
            emitDiag(appContext, "boot",
                    "pkg=" + ctx.getPackageName()
                            + " targetFps=" + targetFps
                            + " sdk=" + Build.VERSION.SDK_INT
                            + " device=" + Build.MANUFACTURER + "/" + Build.BRAND + "/" + Build.MODEL
                            + " display=" + Build.DISPLAY);
            if (targetFps <= 0) return true;

            final List<File> roots = new ArrayList<File>();
            final File filesDir = ctx.getFilesDir();
            if (filesDir != null) roots.add(filesDir);
            final File extFilesDir = ctx.getExternalFilesDir(null);
            if (extFilesDir != null) roots.add(extFilesDir);

            registerDisplayListener(appContext);
            registerLifecycleHooks(ctx, targetFps, roots);

            final File found = findSettingsXml(roots);
            if (found != null) {
                if (patchXmlAtomically(appContext, found, targetFps)) {
                    xmlConfirmed.set(true);
                }
            } else {
                logDirectoryHint(appContext, filesDir);
                Thread watcher = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            for (int i = 0; i < 45; i++) {
                                Thread.sleep(1000L);
                                if (xmlConfirmed.get()) return;
                                File delayed = findSettingsXml(roots);
                                if (delayed != null) {
                                    emitDiag(appContext, "xml_found_delayed",
                                            "after=" + (i + 1) + "s path=" + delayed.getName());
                                    if (patchXmlAtomically(appContext, delayed, targetFps)) {
                                        xmlConfirmed.set(true);
                                    }
                                    return;
                                }
                            }
                            emitDiag(appContext, "xml_missing", "timeout=45s file=" + SETTINGS_FILE);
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

    private void registerDisplayListener(final Context ctx) {
        try {
            final DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            if (dm == null) return;
            final Handler mainHandler = new Handler(Looper.getMainLooper());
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

    private void registerLifecycleHooks(final Context ctx, final int targetFps, final List<File> roots) {
        try {
            Context appCtx = ctx.getApplicationContext();
            if (!(appCtx instanceof Application)) {
                emitDiag(ctx, "lifecycle_error", "appCtx is not Application");
                return;
            }
            ((Application) appCtx).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                    applyPreferredDisplayMode(activity, targetFps, false);
                }

                @Override
                public void onActivityStarted(Activity activity) {
                }

                @Override
                public void onActivityResumed(Activity activity) {
                    applyPreferredDisplayMode(activity, targetFps, true);
                    scheduleXmlRecheck(roots, targetFps);
                    scheduleDelayedDisplayVerify(activity);
                    scheduleVsyncProbe(activity);
                    scheduleReadOnlyXmlAudit(roots, targetFps);
                }

                @Override
                public void onActivityPaused(Activity activity) {
                }

                @Override
                public void onActivityStopped(Activity activity) {
                }

                @Override
                public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
                }

                @Override
                public void onActivityDestroyed(Activity activity) {
                }
            });
            Log.i(TAG, "registered ActivityLifecycleCallbacks for targetFps=" + targetFps);
        } catch (Throwable t) {
            Log.w(TAG, "registerLifecycleHooks failed: " + t);
        }
    }

    private void applyPreferredDisplayMode(Activity activity, int targetFps, boolean onResume) {
        try {
            if (activity == null) return;
            Window window = activity.getWindow();
            if (window == null) return;
            WindowManager.LayoutParams lp = window.getAttributes();
            if (lp == null) return;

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
                    return;
                }
            }

            float fallbackHz = targetFps == 9999 ? 240f : (float) targetFps;
            lp.preferredRefreshRate = fallbackHz;
            window.setAttributes(lp);
            emitDiag(appContext, "window_mode_fallback",
                    String.format(Locale.US, "act=%s fallbackHz=%.1f curHz=%.1f",
                            actName, fallbackHz, display != null ? display.getRefreshRate() : -1f));
        } catch (Throwable t) {
            emitDiag(appContext, "window_mode_error", String.valueOf(t));
        }
    }

    private void scheduleDelayedDisplayVerify(final Activity activity) {
        try {
            final Handler h = new Handler(Looper.getMainLooper());
            final long[] delays = new long[]{1500L, 4500L};
            for (final long delayMs : delays) {
                h.postDelayed(new Runnable() {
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
                            emitDiag(appContext, "display_check",
                                    String.format(Locale.US,
                                            "after=%dms act=%s activeMode=%d activeHz=%.1f reqMode=%d reqHz=%.1f",
                                            delayMs, activity.getClass().getSimpleName(),
                                            activeModeId, activeHz, reqModeId, reqHz));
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
            final Handler h = new Handler(Looper.getMainLooper());
            h.postDelayed(new Runnable() {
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

    private void scheduleXmlRecheck(final List<File> roots, final int targetFps) {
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
                    if (xml != null && patchXmlAtomically(appContext, xml, targetFps)) {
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

    private static boolean patchXmlAtomically(Context ctx, File xml, int targetFps) {
        if (xml == null || !xml.isFile() || xml.length() <= 0 || xml.length() > 4 * 1024 * 1024) {
            return false;
        }
        File tmp = new File(xml.getParentFile(), ".flowstrap_fps.tmp");
        try {
            byte[] raw = readAll(xml);
            String text = new String(raw, StandardCharsets.UTF_8);
            String replacementTag = "<int name=\"FramerateCap\">" + targetFps + "</int>";
            String updated;
            Matcher m = FRAMERATE_TAG.matcher(text);
            String oldVal = "missing";
            if (m.find()) {
                oldVal = m.group(1);
                updated = m.replaceAll(Matcher.quoteReplacement(replacementTag));
            } else {
                Matcher ugs = USER_GAME_SETTINGS.matcher(text);
                if (!ugs.find()) {
                    emitDiag(ctx, "xml_error", "UserGameSettings not found");
                    return false;
                }
                int propsIdx = text.indexOf("<Properties>", ugs.end());
                if (propsIdx < 0) {
                    emitDiag(ctx, "xml_error", "<Properties> not found");
                    return false;
                }
                int insertAt = propsIdx + "<Properties>".length();
                updated = text.substring(0, insertAt) + "\n\t\t\t" + replacementTag + text.substring(insertAt);
            }
            if (updated.equals(text)) {
                emitDiag(ctx, "xml_already", "FramerateCap=" + oldVal);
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
            emitDiag(ctx, "xml_patched", "FramerateCap=" + oldVal + "->" + targetFps);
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
