package de.schleimos.tv;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.StatFs;
import android.text.TextUtils;
import android.view.Display;
import android.view.InputDevice;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import org.json.JSONObject;

/** Snapshot on menu open. Only local framework state, never probe the network. */
final class DeviceInfo {
    private DeviceInfo() {}
    private static final String UNKNOWN = "Nicht verfügbar";

    static String read(Activity host) {
        Map<String,String> values = new LinkedHashMap<>();
        values.put("model", Build.MODEL);
        if (HomeReturn.connected()) values.put("returnHome",HomeReturn.enabled(host)?"on":"off");
        try {
            values.put("version",host.getPackageManager().getPackageInfo(host.getPackageName(),0).versionName);
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {}
        values.put("build", Build.DISPLAY);
        values.put("android", Build.VERSION.RELEASE + " · API " + Build.VERSION.SDK_INT);
        values.put("network", UNKNOWN);
        values.put("ip", UNKNOWN);
        values.put("dns", UNKNOWN);
        try { network(host, values); } catch (RuntimeException ignored) {}
        values.put("display", field(() -> {
            Display.Mode mode = host.getWindowManager().getDefaultDisplay().getMode();
            return mode.getPhysicalWidth() + " × " + mode.getPhysicalHeight() +
                    " · " + number(mode.getRefreshRate()) + " Hz";
        }));
        values.put("storage", field(() -> {
            StatFs fs = new StatFs(host.getFilesDir().getAbsolutePath());
            return size(fs.getAvailableBytes()) + " frei von " + size(fs.getTotalBytes());
        }));
        values.put("inputs", field(DeviceInfo::inputs));
        values.put("locale", Locale.getDefault().getDisplayName(Locale.GERMAN));
        values.put("timezone", TimeZone.getDefault().getID());
        values.put("volume", field(() -> {
            AudioManager audio = host.getSystemService(AudioManager.class);
            int stream = AudioManager.STREAM_MUSIC;
            if (audio.isVolumeFixed()) return "Fester Ausgangspegel";
            if (audio.isStreamMute(stream)) return "Stumm";
            return audio.getStreamVolume(stream) + " von " + audio.getStreamMaxVolume(stream);
        }));
        values.put("bluetooth", field(() -> {
            BluetoothAdapter adapter = host.getSystemService(BluetoothManager.class).getAdapter();
            return adapter == null ? "Nicht unterstützt" : adapter.isEnabled() ? "Ein" : "Aus";
        }));
        return new JSONObject(values).toString();
    }

    private interface Field { String value(); }
    private static String field(Field source) {
        try { return source.value(); }
        catch (RuntimeException unavailable) { return UNKNOWN; }
    }

    private static String number(double value) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.GERMANY);
        format.setMaximumFractionDigits(1);
        return format.format(value);
    }

    private static String size(long bytes) {
        return bytes >= 1_000_000_000L ? number(bytes / 1e9) + " GB" : number(bytes / 1e6) + " MB";
    }

    private static void network(Activity host, Map<String,String> values) {
        ConnectivityManager manager = host.getSystemService(ConnectivityManager.class);
        Network active = manager.getActiveNetwork();
        if (active == null) {
            values.put("network", "Nicht verbunden");
            return;
        }
        NetworkCapabilities cap = manager.getNetworkCapabilities(active);
        if (cap != null) {
            String type = cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ? "VPN"
                    : cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "LAN"
                    : cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "WLAN"
                    : cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "Mobilfunk"
                    : "Verbunden";
            values.put("network", type);
        }
        LinkProperties links = manager.getLinkProperties(active);
        if (links == null) return;
        // Avoid exposing hardware-derived IPv6 interface identifiers.
        values.put("ip", "Keine IPv4-Adresse");
        for (LinkAddress link : links.getLinkAddresses()) {
            InetAddress address = link.getAddress();
            if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                values.put("ip", address.getHostAddress());
                break;
            }
        }
        List<String> dns = new ArrayList<>();
        for (InetAddress server : links.getDnsServers()) {
            if (server instanceof Inet4Address) dns.add(server.getHostAddress());
            if (dns.size() == 2) break;
        }
        if (Build.VERSION.SDK_INT>=28 && links.isPrivateDnsActive() && links.getPrivateDnsServerName()!=null)
            values.put("dns",links.getPrivateDnsServerName());
        else if (!dns.isEmpty()) values.put("dns", TextUtils.join(" · ", dns));
        else if (!links.getDnsServers().isEmpty()) values.put("dns", "IPv6");
    }

    private static String inputs() {
        boolean remote = false, keyboard = false, mouse = false, pad = false;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (device == null || device.isVirtual()) continue;
            boolean game = device.supportsSource(InputDevice.SOURCE_GAMEPAD) ||
                    device.supportsSource(InputDevice.SOURCE_JOYSTICK);
            boolean keys = device.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC;
            pad |= game;
            keyboard |= keys;
            mouse |= device.supportsSource(InputDevice.SOURCE_MOUSE);
            remote |= !game && !keys && device.supportsSource(InputDevice.SOURCE_DPAD);
        }
        List<String> names = new ArrayList<>();
        if (remote) names.add("Fernbedienung");
        if (keyboard) names.add("Tastatur");
        if (mouse) names.add("Maus");
        if (pad) names.add("Gamepad");
        return names.isEmpty() ? "Keine erkannt" : TextUtils.join(" · ", names);
    }
}
