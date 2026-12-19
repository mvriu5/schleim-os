package de.schleimos.tv;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;

import static android.view.KeyEvent.*;

/** Activity-level controls. All events and timers run on the main thread. */
final class Controls {
    interface Receiver { void send(int code, String text); }

    private static final long HOLD_MS = 480;
    private static final long REPEAT_MS = 80;
    private static final int SEARCH = 100, BROWSE = 101, SAVED = 102, IDLE = 103, QUICK = 104;
    private final Receiver receiver;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private int confirmKey, confirmDevice, accent, direction, stickDevice;
    private long confirmStart, lastArrow, stickStart;
    private int lastDirection;
    private final java.util.function.BooleanSupplier inGrid;
    private boolean held, secondary;
    private float wheel;

    Controls(java.util.function.BooleanSupplier inGrid,Receiver receiver) {
        this.inGrid=inGrid;
        this.receiver = receiver;
    }

    private long repeatDelay(long heldMs){
        return inGrid.getAsBoolean()?GridNavigation.interval(heldMs):REPEAT_MS;
    }

    private void command(int code) {
        accent = 0;
        receiver.send(code, null);
    }

    private final Runnable hold = () -> {
        if (confirmKey != 0 && !held) {
            held = true;
            command(QUICK);
        }
    };

    private boolean confirm(KeyEvent event) {
        int key = event.getKeyCode();
        if (event.getAction() == ACTION_DOWN && event.getRepeatCount() == 0 && confirmKey == 0) {
            confirmKey = key;
            confirmDevice = event.getDeviceId();
            confirmStart = event.getEventTime();
            held = false;
            timer.postAtTime(hold, confirmStart + HOLD_MS);
        } else if (event.getAction() == ACTION_UP && key == confirmKey &&
                confirmDevice == event.getDeviceId()) {
            timer.removeCallbacks(hold);
            confirmKey = 0;
            if (!held && !event.isCanceled()) {
                // Also handle a release queued while the UI thread was busy.
                command(event.getEventTime() - confirmStart >= HOLD_MS ? QUICK : KEYCODE_DPAD_CENTER);
            }
        }
        return true;
    }

    private static int mapping(KeyEvent event) {
        switch (event.getKeyCode()) {
            case KEYCODE_DPAD_UP: case KEYCODE_DPAD_DOWN:
            case KEYCODE_DPAD_LEFT: case KEYCODE_DPAD_RIGHT:
            case KEYCODE_BACK: case KEYCODE_MENU: case KEYCODE_DEL:
            case KEYCODE_MEDIA_PLAY_PAUSE: case KEYCODE_MEDIA_PLAY:
                return event.getKeyCode();
            case KEYCODE_TAB: return event.isShiftPressed() ? KEYCODE_DPAD_LEFT : KEYCODE_DPAD_RIGHT;
            case KEYCODE_BUTTON_B: case KEYCODE_ESCAPE: return KEYCODE_BACK;
            case KEYCODE_BUTTON_X: return QUICK;
            case KEYCODE_BUTTON_START: case KEYCODE_MEDIA_PAUSE: return KEYCODE_MEDIA_PLAY_PAUSE;
            case KEYCODE_F1: case KEYCODE_BUTTON_SELECT: case KEYCODE_SETTINGS: return KEYCODE_MENU;
            case KEYCODE_SEARCH: case KEYCODE_F2: case KEYCODE_BUTTON_Y: return SEARCH;
            case KEYCODE_F3: return BROWSE;
            case KEYCODE_F4: return SAVED;
            case KEYCODE_F5: return IDLE;
            case KEYCODE_F: return event.isCtrlPressed() && !event.isAltPressed() ? SEARCH : 0;
            default: return 0;
        }
    }

    boolean key(KeyEvent event) {
        int action = event.getAction(), key = event.getKeyCode();
        if (action == ACTION_MULTIPLE && key == KEYCODE_UNKNOWN) {
            String text = event.getCharacters();
            if (text == null) return false;
            accent = 0;
            text = text.replaceAll("\\p{Cc}", "");
            if (!text.isEmpty()) receiver.send(0, text);
            return true;
        }
        if (key == KEYCODE_DPAD_CENTER || key == KEYCODE_ENTER ||
                key == KEYCODE_NUMPAD_ENTER || key == KEYCODE_BUTTON_A) return confirm(event);

        int code = mapping(event);
        if (code != 0) {
            if (action != ACTION_DOWN) return true;
            boolean arrow = code >= KEYCODE_DPAD_UP && code <= KEYCODE_DPAD_RIGHT;
            if (arrow) {
                if (direction == code && event.getDeviceId() == stickDevice) return true;
                // Never throttle separate taps. Drop stale auto-repeats after a busy frame
                // instead of posting a burst of navigation and sound commands.
                long now = SystemClock.uptimeMillis();
                long delay=repeatDelay(event.getEventTime()-event.getDownTime());
                if (event.getRepeatCount() > 0 && (now-event.getEventTime()>2*delay ||
                        (code==lastDirection && event.getEventTime()-lastArrow < delay))) return true;
                lastDirection=code;
                lastArrow = event.getEventTime();
            }
            if (event.getRepeatCount() == 0 || arrow || code == KEYCODE_DEL) command(code);
            return true;
        }
        if (isModifierKey(key)) return false;
        // Respect the physical keyboard layout, including AltGr and dead keys.
        boolean altGr = (event.getMetaState() & META_ALT_RIGHT_ON) != 0;
        if (event.isMetaPressed() || (!altGr && (event.isCtrlPressed() || event.isAltPressed()))) {
            return event.isPrintingKey();
        }
        int meta = event.getMetaState();
        if (altGr) meta &= ~(META_CTRL_ON | META_CTRL_LEFT_ON | META_CTRL_RIGHT_ON);
        int cp = event.getUnicodeChar(meta);
        if (cp == 0 || Character.isISOControl(cp)) return false;
        if (action != ACTION_DOWN) return true;
        if ((cp & KeyCharacterMap.COMBINING_ACCENT) != 0) {
            accent = cp & KeyCharacterMap.COMBINING_ACCENT_MASK;
            return true;
        }
        String text = new String(Character.toChars(cp));
        if (accent != 0) {
            int combined = KeyEvent.getDeadChar(accent, cp);
            text = combined != 0 ? new String(Character.toChars(combined)) :
                    new String(Character.toChars(accent)) + text;
            accent = 0;
        }
        receiver.send(0, text);
        return true;
    }

    private final Runnable repeat = new Runnable() {
        @Override public void run() {
            if (direction == 0) return;
            command(direction);
            if (direction != 0) timer.postDelayed(this,repeatDelay(SystemClock.uptimeMillis()-stickStart));
        }
    };

    private void stick(MotionEvent event) {
        float x = event.getAxisValue(MotionEvent.AXIS_HAT_X);
        float y = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if (x == 0 && y == 0) {
            x = event.getAxisValue(MotionEvent.AXIS_X);
            y = event.getAxisValue(MotionEvent.AXIS_Y);
        }
        float ax = Math.abs(x), ay = Math.abs(y);
        int next = 0;
        boolean samePad = stickDevice == event.getDeviceId() && direction != 0;
        if (Math.max(ax, ay) >= (samePad ? .36f : .56f)) {
            // Avoid oscillating between axes when held near a diagonal.
            boolean horizontal = samePad && Math.abs(ax - ay) < .12f ?
                    direction == KEYCODE_DPAD_LEFT || direction == KEYCODE_DPAD_RIGHT : ax > ay;
            next = horizontal ? (x < 0 ? KEYCODE_DPAD_LEFT : KEYCODE_DPAD_RIGHT)
                              : (y < 0 ? KEYCODE_DPAD_UP : KEYCODE_DPAD_DOWN);
        }
        if (next == direction || (next == 0 && !samePad)) return;
        timer.removeCallbacks(repeat);
        direction = next;
        stickDevice = event.getDeviceId();
        if (next != 0) {
            stickStart=SystemClock.uptimeMillis();
            timer.postDelayed(repeat, 290);
            command(next);
        }
    }

    boolean motion(MotionEvent event) {
        int action = event.getActionMasked();
        if (event.isFromSource(InputDevice.SOURCE_CLASS_JOYSTICK)) {
            if (action == MotionEvent.ACTION_MOVE) stick(event);
            else if (action == MotionEvent.ACTION_CANCEL) {
                timer.removeCallbacks(repeat);
                direction = 0;
            } else return false;
            return true;
        }
        if (action == MotionEvent.ACTION_SCROLL) {
            float delta = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (delta == 0 || !Float.isFinite(delta)) return false;
            if (wheel * delta < 0) wheel = 0;
            wheel = Math.max(-4f, Math.min(4f, wheel + delta));
            while (Math.abs(wheel) >= 1f) {
                int step = wheel > 0 ? 1 : -1;
                wheel -= step;
                command(step > 0 ? KEYCODE_DPAD_UP : KEYCODE_DPAD_DOWN);
            }
            return true;
        }
        return touch(event);
    }

    boolean touch(MotionEvent event) {
        if (!event.isFromSource(InputDevice.SOURCE_MOUSE)) return false;
        int action = event.getActionMasked();
        boolean right = (event.getButtonState() & MotionEvent.BUTTON_SECONDARY) != 0;
        if ((action == MotionEvent.ACTION_DOWN && right) ||
                (action == MotionEvent.ACTION_BUTTON_PRESS && event.getActionButton() == MotionEvent.BUTTON_SECONDARY)) {
            if (!secondary) {
                secondary = true;
                command(KEYCODE_BACK);
            }
            return true;
        }
        if (action == MotionEvent.ACTION_BUTTON_RELEASE && event.getActionButton() == MotionEvent.BUTTON_SECONDARY) {
            secondary = false;
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean consumed = secondary;
            secondary = false;
            return consumed;
        }
        return secondary && right;
    }

    void pause() {
        timer.removeCallbacksAndMessages(null);
        confirmKey = direction = accent = 0;
        lastArrow = 0;
        held = secondary = false;
        wheel = 0;
    }
}
