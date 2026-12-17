package de.danoeh.antennapod.net.download.service;

import android.app.ActivityManager;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.PowerManager;
import de.danoeh.antennapod.model.download.DownloadResult;

import java.util.ArrayList;
import java.util.List;

public class NetworkDiagnostics {
    public static final String MODE_FOREGROUND = "foreground service";
    public static final String MODE_FOREGROUND_REFUSED = "background (foreground start refused)";
    public static final String MODE_BACKGROUND = "background";

    private NetworkDiagnostics() {
    }

    public static void appendTo(Context context, DownloadResult result, String executionMode) {
        if (result == null || result.isSuccessful()) {
            return;
        }
        String detail = result.getReasonDetailed() == null ? "" : result.getReasonDetailed();
        result.setFailed(result.getReason(), detail + "\n\n" + describe(context, executionMode));
    }

    public static String describe(Context context, String executionMode) {
        List<String> parts = new ArrayList<>();
        parts.add("Execution: " + executionMode);
        try {
            parts.add("Process: " + describeProcessImportance());
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                NetworkInfo info = cm.getActiveNetworkInfo();
                boolean blocked = info != null && info.getDetailedState() == NetworkInfo.DetailedState.BLOCKED;
                parts.add("Network blocked for app: " + (blocked ? "yes" : "no"));
                Network network = cm.getActiveNetwork();
                if (network == null) {
                    parts.add("Default network: none");
                } else {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                    if (caps != null) {
                        parts.add("Transport: " + describeTransport(caps));
                        parts.add("Validated: " + (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                                ? "yes" : "no"));
                    }
                    if (Build.VERSION.SDK_INT >= 28) {
                        LinkProperties link = cm.getLinkProperties(network);
                        if (link != null) {
                            parts.add("Private DNS: " + (link.isPrivateDnsActive()
                                    ? "active" + (link.getPrivateDnsServerName() != null ? " (hostname)" : "")
                                    : "off"));
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= 24) {
                    parts.add("Data Saver: " + describeDataSaver(cm.getRestrictBackgroundStatus()));
                }
            }
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                parts.add("Device idle (Doze): " + (pm.isDeviceIdleMode() ? "yes" : "no"));
                parts.add("Battery Saver: " + (pm.isPowerSaveMode() ? "on" : "off"));
                parts.add("Battery optimization exempt: "
                        + (pm.isIgnoringBatteryOptimizations(context.getPackageName()) ? "yes" : "no"));
            }
            if (Build.VERSION.SDK_INT >= 28) {
                UsageStatsManager usm = (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
                if (usm != null) {
                    parts.add("Standby bucket: " + describeBucket(usm.getAppStandbyBucket()));
                }
            }
        } catch (RuntimeException e) {
            parts.add("Diagnostics incomplete: " + e.getClass().getSimpleName());
        }
        return "Diagnostics\n" + String.join("\n", parts);
    }

    private static String describeProcessImportance() {
        ActivityManager.RunningAppProcessInfo info = new ActivityManager.RunningAppProcessInfo();
        ActivityManager.getMyMemoryState(info);
        if (info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) {
            return "foreground";
        } else if (info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE) {
            return "foreground service";
        } else if (info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE) {
            return "visible";
        } else if (info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE) {
            return "background service";
        }
        return "background (" + info.importance + ")";
    }

    private static String describeTransport(NetworkCapabilities caps) {
        List<String> transports = new ArrayList<>();
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            transports.add("Wi-Fi");
        }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
            transports.add("cellular");
        }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
            transports.add("ethernet");
        }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            transports.add("VPN");
        }
        return transports.isEmpty() ? "other" : String.join(" + ", transports);
    }

    private static String describeDataSaver(int status) {
        if (status == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED) {
            return "on, app restricted";
        } else if (status == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED) {
            return "on, app allowed";
        }
        return "off";
    }

    private static String describeBucket(int bucket) {
        if (bucket <= UsageStatsManager.STANDBY_BUCKET_ACTIVE) {
            return "active";
        } else if (bucket <= UsageStatsManager.STANDBY_BUCKET_WORKING_SET) {
            return "working set";
        } else if (bucket <= UsageStatsManager.STANDBY_BUCKET_FREQUENT) {
            return "frequent";
        } else if (bucket <= UsageStatsManager.STANDBY_BUCKET_RARE) {
            return "rare";
        }
        return "restricted (" + bucket + ")";
    }
}
