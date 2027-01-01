package com.flowstrap.mobile.data.real;

interface ISettingsHelper {
    void destroy() = 16777114;
    int uid() = 1;
    String sync(String target, in byte[] json, int cap, int userId, int fpsCap) = 2;
    String uninstallTarget(String target, int userId) = 3;
    String markAsGame(String target, String apkPath) = 4;
    String boostDisplayRefreshRate(String target, int targetHz) = 5;
    String readRecentPlaces(String target, int userId) = 6;
    String captureScreenshot(String fileName) = 7;
    String collectFpsDiagnostics(String target) = 8;
    String sampleOverlayTelemetry(String target, int userId) = 9;
    String setRobloxPerfStats(String target, int userId, boolean enabled) = 10;
    String applyResolutionScale(String target, int scalePercent) = 11;
}
