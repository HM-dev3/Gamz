package dev.obsidian.frameforge.shizuku;

import android.os.Bundle;

interface IFrameForgePrivilegedService {
    int getPrivilegedUid();
    Bundle grantSilentCapture(int targetUid, String packageName);
    boolean applySkipScreenshot(in Bundle extras);
    String queryForegroundPackage();
    String querySurfaceFlingerFps(String packageName);
    String readSystemMetrics();
    Bundle executeDeepBoost(String packagesCsv, String protectedCsv);
    String queryRunningPackages();
    boolean applyPersistence();
    String setPackageHidden(String packageName, boolean hidden);
    String captureSystemSnapshot();
    String applySystemOverrides(String minRefresh, String peakRefresh, int dndOn, int headsUpOff, int brightnessLock);
    String restoreSystemSnapshot(String payload);
    String queryDeviceCapabilities();
    String launchPackage(String packageName);
    String queryActiveProjectionPackage();
    void shutdownForUpgrade();
}
