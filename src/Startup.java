package de.schleimos.tv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import org.json.JSONException;
import org.json.JSONObject;

/** One normal launch at boot on Fire OS 7. Never poll for other foreground apps. */
public final class Startup extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                || Build.VERSION.SDK_INT >= 29 || SystemClock.elapsedRealtime() > 180000L) return;
        try {
            // Home.getPreferences(MODE_PRIVATE) uses the activity's local class name.
            String json = context.getSharedPreferences("Home", Context.MODE_PRIVATE).getString("config", "{}");
            if (!new JSONObject(json).optBoolean("boot", true)) return;
            Intent home = new Intent(context, Home.class).setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            context.startActivity(home);
        } catch (JSONException | RuntimeException ignored) {
            // Leave Fire TV's regular launcher available if automatic startup is refused.
        }
    }
}
