package com.flowstrap.fpshook;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Experimental secondary-DEX ContentProvider injected into repacked Roblox APKs.
 * Runs inside Roblox's own UID on cold start, reads the target FPS cap from
 * `assets/flowstrap_fps_cap.txt`, and atomically updates `FramerateCap` in
 * `GlobalBasicSettings_13.xml`.
 *
 * Pure Android Framework Java (no AndroidX / Kotlin stdlib dependencies).
 */
public final class FpsCapProvider extends ContentProvider {

    private static final String CONFIG_ASSET = "flowstrap_fps_cap.txt";
    private static final String SETTINGS_FILE = "GlobalBasicSettings_13.xml";
    private static final Pattern FRAMERATE_TAG = Pattern.compile(
            "<int\\s+name=[\"']FramerateCap[\"']>\\s*-?\\d+\\s*</int>"
    );
    private static final Pattern USER_GAME_SETTINGS = Pattern.compile(
            "class=[\"']UserGameSettings[\"']"
    );

    @Override
    public boolean onCreate() {
        try {
            final Context ctx = getContext();
            if (ctx == null) return true;
            final int targetFps = readTargetFps(ctx);
            if (targetFps <= 0) return true;

            final File filesDir = ctx.getFilesDir();
            if (filesDir == null) return true;

            final File found = findSettingsXml(filesDir);
            if (found != null) {
                patchXmlAtomically(found, targetFps);
            } else {
                Thread watcher = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            for (int i = 0; i < 15; i++) {
                                Thread.sleep(2000L);
                                File delayed = findSettingsXml(filesDir);
                                if (delayed != null) {
                                    patchXmlAtomically(delayed, targetFps);
                                    return;
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }, "FlowstrapFpsInit");
                watcher.setDaemon(true);
                watcher.start();
            }
        } catch (Throwable ignored) {
        }
        return true;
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
        } catch (Throwable ignored) {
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

    private static File findSettingsXml(File filesDir) {
        File[] candidates = new File[]{
                new File(filesDir, "appData/" + SETTINGS_FILE),
                new File(filesDir, SETTINGS_FILE),
                new File(filesDir, "exe/" + SETTINGS_FILE)
        };
        for (File c : candidates) {
            if (c.isFile() && c.canRead() && c.canWrite()) return c;
        }
        return searchRecursive(filesDir, 0, 4);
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

    private static void patchXmlAtomically(File xml, int targetFps) {
        if (xml == null || !xml.isFile() || xml.length() <= 0 || xml.length() > 4 * 1024 * 1024) {
            return;
        }
        File tmp = new File(xml.getParentFile(), ".flowstrap_fps.tmp");
        try {
            byte[] raw = readAll(xml);
            String text = new String(raw, StandardCharsets.UTF_8);
            String replacementTag = "<int name=\"FramerateCap\">" + targetFps + "</int>";
            String updated;
            Matcher m = FRAMERATE_TAG.matcher(text);
            if (m.find()) {
                updated = m.replaceAll(Matcher.quoteReplacement(replacementTag));
            } else {
                Matcher ugs = USER_GAME_SETTINGS.matcher(text);
                if (!ugs.find()) return;
                int propsIdx = text.indexOf("<Properties>", ugs.end());
                if (propsIdx < 0) return;
                int insertAt = propsIdx + "<Properties>".length();
                updated = text.substring(0, insertAt) + "\n\t\t\t" + replacementTag + text.substring(insertAt);
            }
            if (updated.equals(text)) return;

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
        } catch (Throwable ignored) {
            if (tmp.exists()) tmp.delete();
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
