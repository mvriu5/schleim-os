package de.schleimos.tv;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

/** Fire OS settings routes in the order shown in SchleimOS. */
final class SettingsLinks {
    private static final String SETTINGS = "com.amazon.tv.settings.v2";
    private static final String AMAZON = "com.amazon.device.settings.action.";
    private static final String[][] LINKS = {
        {SETTINGS, Settings.ACTION_WIFI_SETTINGS},
        {SETTINGS, AMAZON + "DEVICE"},
        {SETTINGS, AMAZON + "MY_ACCOUNT"},
        {SETTINGS, AMAZON + "APPLICATIONS"},
        {SETTINGS, Settings.ACTION_DISPLAY_SETTINGS},
        {SETTINGS, "android.settings.CONTROLLERS_SETTINGS"},
        {SETTINGS, AMAZON + "PREFERENCES"},
        {"com.amazon.tv.devicecontrolsettings", "com.amazon.tv.oobe.settings.ACTION.DEVICE_CONTROL", "devicecontrolsettings://"},
        {"com.amazon.tv.livetv", "com.amazon.tv.livetv.action.LIVE_SETTINGS"},
        {"com.amazon.tv.notificationcenter", "com.amazon.tv.action.NOTIFICATION_CENTER"},
        {"com.amazon.vizzini", "amazon.intent.action.ALEXA_SETTING"},
        {SETTINGS, AMAZON + "ACCESSIBILITY"},
        {"com.amazon.tv.csapp", AMAZON + "HELP"}
    };

    private SettingsLinks() {}

    static void open(Activity host, int index) {
        open(host, index, null);
    }

    static void openLeaf(Activity host, String name) {
        if (name == null) return;
        switch (name) {
            case "wifi": open(host, 0); break;
            case "developer": open(host, 1, AMAZON + "APPLICATION_DEVELOPMENT_SETTINGS"); break;
            case "update": open(host, 1, "com.amazon.device.settings.about.action.CHECK_FOR_UPDATES"); break;
            case "storage": open(host, 3, "android.os.storage.action.MANAGE_STORAGE"); break;
            case "account": open(host, 2, AMAZON + "AMAZON_ACCOUNT"); break;
            case "display": open(host, 4, AMAZON + "VIDEO_SETTINGS"); break;
            case "audio": open(host, 4, AMAZON + "AUDIO"); break;
            // WIFI_DISPLAY_SETTINGS maps to NetworkActivity on this device.
            case "mirror": open(host, 4); break;
            case "bluetooth": open(host, 5, AMAZON + "INPUT_DEVICES"); break;
            case "controllers": open(host, 5, AMAZON + "CONTROLLERS"); break;
            case "preferences":
            case "parental": open(host, 6); break;
            case "language": open(host, 6, AMAZON + "LANGUAGE"); break;
            case "timezone": open(host, 6, AMAZON + "TIME_ZONE"); break;
            case "privacy": open(host, 6, AMAZON + "PRIVACY_SETTINGS"); break;
            case "equipment": open(host, 7); break;
            case "live": open(host, 8); break;
            case "notifications": open(host, 9); break;
            case "alexa": open(host, 10); break;
            case "accessibility": open(host, 11); break;
            case "help": open(host, 12); break;
            case "apps": open(host, 3, AMAZON + "MANAGE_APPLICATIONS"); break;
        }
    }

    private static void open(Activity host, int index, String action) {
        if (index < 0 || index >= LINKS.length) return;
        host.runOnUiThread(() -> {
            if (host.isFinishing() || host.isDestroyed()) return;
            String[] link = LINKS[index];
            if (action != null && start(host, new Intent(action).setPackage(link[0]))) return;
            Intent intent = new Intent(link[1]).setPackage(link[0]);
            if (link.length == 3) intent.setData(Uri.parse(link[2]));
            if (start(host, intent)) return;
            Toast.makeText(host, "Diese Einstellung ist auf dem Gerät nicht verfügbar.", Toast.LENGTH_SHORT).show();
        });
    }

    private static boolean start(Activity host, Intent intent) {
        try {
            ResolveInfo target = host.getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (target == null || target.activityInfo == null || !target.activityInfo.exported
                || !intent.getPackage().equals(target.activityInfo.packageName)
                || target.activityInfo.name.contains(".compliance.")
                || target.activityInfo.name.endsWith(".FallbackHome")) return false;
            int system = ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
            if ((target.activityInfo.applicationInfo.flags & system) == 0) return false;
            intent.setClassName(target.activityInfo.packageName, target.activityInfo.name);
            host.startActivity(intent);
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }
}
