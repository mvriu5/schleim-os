package de.schleimos.tv;

import android.accessibilityservice.AccessibilityService;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

/** Optional navigation aid. The system filters window events before delivery.
 * No screen tree, gestures, keys, usage history, network or polling. */
public final class HomeReturn extends AccessibilityService {
    private static final String LAUNCHER = "com.amazon.tv.launcher";
    private static volatile boolean connected;
    private static long skipUntil, pendingUntil;

    static boolean connected() { return connected; }
    static boolean enabled(Context context) {
        return context.getSharedPreferences("navigation", MODE_PRIVATE).getBoolean("returnHome", true);
    }
    static void toggle(Context context) {
        if (connected) context.getSharedPreferences("navigation", MODE_PRIVATE)
            .edit().putBoolean("returnHome", !enabled(context)).apply();
    }
    // Keep an explicit visit via Settings possible, including duplicate window events.
    static void visitAmazon() { skipUntil=SystemClock.elapsedRealtime()+30000L; }
    static boolean arrived() {
        boolean requested=SystemClock.elapsedRealtime()<pendingUntil;
        skipUntil=pendingUntil=0;
        return requested;
    }

    // Reuse only our own launcher screen. A settings dialog can share its task.
    private boolean resumeHome() {
        ComponentName home=new ComponentName(this,Home.class);
        try {
            for (ActivityManager.AppTask task:getSystemService(ActivityManager.class).getAppTasks()) {
                ActivityManager.RecentTaskInfo info=task.getTaskInfo();
                if (home.equals(info.baseActivity) && home.equals(info.topActivity)) {
                    task.moveToFront();
                    return true;
                }
            }
        } catch (RuntimeException unavailable) {
            // Task removed or evicted while the system was changing activities.
        }
        return false;
    }

    @Override protected void onServiceConnected() {
        connected=true;
        // This process shows the launcher next. A single short warm-up, no timer.
        Pixels.warm();
    }
    @Override public boolean onUnbind(Intent intent) {
        connected=false;
        return super.onUnbind(intent);
    }
    @Override public void onInterrupt() {}
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event==null || event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                !LAUNCHER.equals(String.valueOf(event.getPackageName()))) return;
        String window=String.valueOf(event.getClassName());
        if (!window.equals(LAUNCHER+".ui.HomeActivity_vNext") &&
                !window.equals(LAUNCHER+".ui.HomeActivity")) return;
        long now=SystemClock.elapsedRealtime();
        // Event timestamps exclude deep sleep, unlike our elapsed-time deadlines.
        if (now<skipUntil || now<pendingUntil ||
                SystemClock.uptimeMillis()-event.getEventTime()>1500 || !enabled(this)) return;
        pendingUntil=now+8000L;
        if (resumeHome()) return;
        try {
            startActivity(new Intent(this, Home.class).setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        } catch (RuntimeException unavailable) {
            // Fire OS retains its normal launcher. Never keep retrying.
        }
    }
}
