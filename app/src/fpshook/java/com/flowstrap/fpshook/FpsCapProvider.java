package com.flowstrap.fpshook;

import android.app.Activity;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Experimental secondary-DEX ContentProvider injected into repacked Roblox APKs.
 * Runs inside Roblox's own UID on cold start, reads the target FPS cap from
 * `assets/flowstrap_fps_cap.txt`, atomically updates `FramerateCap` in
 * `GlobalBasicSettings_13.xml`, and requests a matching high-refresh display
 * mode on every resumed Activity.
 *
 * Pure Android Framework Java (no AndroidX / Kotlin stdlib dependencies).
 */
public final class FpsCapProvider extends ContentProvider {

    private static final String TAG = "FlowstrapFps";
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
    private final AtomicLong lastRecheckMs = new AtomicLong(0L);

    @Override
    public boolean onCreate() {
        try {
            final Context ctx = getContext();
            if (ctx == null) {
                Log.w(TAG, "onCreate: context is null");
                return true;
            }
            final int targetFps = readTargetFps(ctx);
            Log.i(TAG, "onCreate: pkg=" + ctx.getPackageName() + " targetFps=" + targetFps);
            if (targetFps <= 0) return true;

            final List<File> roots = new ArrayList<File>();
            final File filesDir = ctx.getFilesDir();
            if (filesDir != null) roots.add(filesDir);
            final File extFilesDir = ctx.getExternalFilesDir(null);
            if (extFilesDir != null) roots.add(extFilesDir);

            registerLifecycleHooks(ctx, targetFps, roots);

            final File found = findSettingsXml(roots);
            if (found != null) {
                if (patchXmlAtomically(found, targetFps)) {
                    xmlConfirmed.set(true);
                }
            } else {
                logDirectoryHint(filesDir);
                Thread watcher = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            for (int i = 0; i < 45; i++) {
                                Thread.sleep(1000L);
                                if (xmlConfirmed.get()) return;
                                File delayed = findSettingsXml(roots);
                                if (delayed != null) {
                                    Log.i(TAG, "watcher found XML after " + (i + 1) + "s: " + delayed.getAbsolutePath());
                                    if (patchXmlAtomically(delayed, targetFps)) {
                                        xmlConfirmed.set(true);
                                    }
                                    return;
                                }
                            }
                            Log.w(TAG, "watcher timed out after 45s without finding " + SETTINGS_FILE);
                        } catch (Throwable t) {
                            Log.w(TAG, "watcher error: " + t);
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

    private void registerLifecycleHooks(Context ctx, final int targetFps, final List<File> roots) {
        try {
            Context appCtx = ctx.getApplicationContext();
            if (!(appCtx instanceof Application)) {
                Log.w(TAG, "registerLifecycleHooks: appCtx is not Application");
                return;
            }
            ((Application) appCtx).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                    applyPreferredDisplayMode(activity, targetFps);
                }

                @Override
                public void onActivityStarted(Activity activity) {
                }

                @Override
                public void onActivityResumed(Activity activity) {
                    applyPreferredDisplayMode(activity, targetFps);
                    scheduleXmlRecheck(roots, targetFps);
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

    private void applyPreferredDisplayMode(Activity activity, int targetFps) {
        try {
            if (activity == null) return;
            Window window = activity.getWindow();
            if (window == null) return;
            WindowManager.LayoutParams lp = window.getAttributes();
            if (lp == null) return;

            Display display = resolveDisplay(activity);
            if (Build.VERSION.SDK_INT >= 23 && display != null) {
                Display.Mode current = display.getMode();
                Display.Mode[] modes = display.getSupportedModes();
                Display.Mode best = pickBestMode(modes, current, targetFps);
                if (best != null) {
                    lp.preferredDisplayModeId = best.getModeId();
                    lp.preferredRefreshRate = best.getRefreshRate();
                    window.setAttributes(lp);
                    Log.i(TAG, "applied display mode on " + activity.getClass().getSimpleName()
                            + ": modeId=" + best.getModeId()
                            + " preferredHz=" + best.getRefreshRate()
                            + " currentDisplayHz=" + display.getRefreshRate());
                    return;
                }
            }

            float fallbackHz = targetFps == 9999 ? 240f : (float) targetFps;
            lp.preferredRefreshRate = fallbackHz;
            window.setAttributes(lp);
            Log.i(TAG, "applied preferredRefreshRate=" + fallbackHz
                    + " on " + activity.getClass().getSimpleName()
                    + " currentDisplayHz=" + (display != null ? display.getRefreshRate() : -1f));
        } catch (Throwable t) {
            Log.w(TAG, "applyPreferredDisplayMode failed: " + t);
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
                    if (xml != null && patchXmlAtomically(xml, targetFps)) {
                        xmlConfirmed.set(true);
                    }
                } catch (Throwable e) {
                    Log.w(TAG, "recheck error: " + e);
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

    private static void logDirectoryHint(File root) {
        if (root == null) return;
        List<String> items = new ArrayList<String>();
        collectHints(root, root, 0, 3, items);
        Log.i(TAG, SETTINGS_FILE + " not found yet; sample files under filesDir=" + items);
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

    private static boolean patchXmlAtomically(File xml, int targetFps) {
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
                    Log.w(TAG, "UserGameSettings not found in " + xml.getAbsolutePath());
                    return false;
                }
                int propsIdx = text.indexOf("<Properties>", ugs.end());
                if (propsIdx < 0) {
                    Log.w(TAG, "<Properties> not found in " + xml.getAbsolutePath());
                    return false;
                }
                int insertAt = propsIdx + "<Properties>".length();
                updated = text.substring(0, insertAt) + "\n\t\t\t" + replacementTag + text.substring(insertAt);
            }
            if (updated.equals(text)) {
                Log.i(TAG, "already set: " + xml.getAbsolutePath() + " FramerateCap=" + oldVal);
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
            Log.i(TAG, "patched " + xml.getAbsolutePath() + " FramerateCap: " + oldVal + " -> " + targetFps);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "patchXmlAtomically failed: " + t);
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
