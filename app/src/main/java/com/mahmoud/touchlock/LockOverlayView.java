package com.mahmoud.touchlock;

import android.content.Context;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.FrameLayout;

/**
 * Full screen layer that swallows every touch. Ways out (each one only when
 * it's on in "طرق الفك"): a 3-second hold on the top corner, a two-finger hold,
 * volume presses, quick taps on the bottom-left corner, and a long press that
 * shows the PIN pad or asks for the fingerprint.
 */
public class LockOverlayView extends FrameLayout {

    public interface Listener {
        void onUnlockRequested();
    }

    /** Asks the phone's fingerprint; called on the main thread. */
    public interface Fingerprint {
        void ask();
    }

    private static final long HOLD_MS = 3000L;
    private static final long PAD_HOLD_MS = 1000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final boolean cornerEnabled;
    private final boolean twoFingerEnabled;
    private final boolean blockKeys;
    private final int cornerPx;
    private final int topInsetPx;
    private final Listener listener;
    private boolean methods;
    private Unlock.Watcher watcher;
    private Fingerprint fingerprint;
    private PinPad pad;
    private final Rect padBox = new Rect();

    private final Runnable unlockRunnable = new Runnable() {
        @Override
        public void run() {
            listener.onUnlockRequested();
        }
    };

    private final Runnable padRunnable = new Runnable() {
        @Override
        public void run() {
            showPad();
        }
    };

    public LockOverlayView(Context context, Listener listener, boolean cornerEnabled,
                           boolean twoFingerEnabled, boolean blockKeys, int cornerPx, int topInsetPx) {
        super(context);
        this.listener = listener;
        this.cornerEnabled = cornerEnabled;
        this.twoFingerEnabled = twoFingerEnabled;
        this.blockKeys = blockKeys;
        this.cornerPx = cornerPx;
        this.topInsetPx = topInsetPx;
        setClickable(true);
        setFocusable(true);
    }

    /** Turns on the ways from "طرق الفك" (volume, taps, PIN pad, fingerprint). */
    public void setMethods(boolean on, Fingerprint fp) {
        methods = on;
        fingerprint = fp;
        watcher = on ? new Unlock.Watcher(getContext(), unlockRunnable) : null;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (watcher != null && watcher.onKey(event)) {
            return true;
        }
        if (blockKeys) {
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_BACK) {
                if (pad != null && event.getAction() == KeyEvent.ACTION_UP) {
                    hidePad();
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_APP_SWITCH
                    || code == KeyEvent.KEYCODE_MENU
                    || code == KeyEvent.KEYCODE_HOME) {
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void startHold() {
        handler.removeCallbacks(unlockRunnable);
        handler.postDelayed(unlockRunnable, HOLD_MS);
    }

    private void cancelHold() {
        handler.removeCallbacks(unlockRunnable);
        handler.removeCallbacks(padRunnable);
    }

    private void showPad() {
        if (!methods || !Unlock.padOn(getContext())) {
            return;
        }
        if (!Unlock.on(getContext(), Unlock.K_PIN)) {
            // Fingerprint only: ask straight away.
            if (fingerprint != null) {
                fingerprint.ask();
            }
            return;
        }
        if (pad != null) {
            return;
        }
        pad = new PinPad(getContext(), new PinPad.Listener() {
            @Override
            public void onOpen() {
                hidePad();
                listener.onUnlockRequested();
            }

            @Override
            public void onFingerprint() {
                if (fingerprint != null) {
                    fingerprint.ask();
                }
            }

            @Override
            public void onClose() {
                hidePad();
            }
        });
        addView(pad, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    }

    public void hidePad() {
        if (pad != null) {
            pad.release();
            removeView(pad);
            pad = null;
        }
    }

    private boolean onPad(MotionEvent e) {
        if (pad == null) {
            return false;
        }
        pad.getHitRect(padBox);
        return padBox.contains((int) e.getX(), (int) e.getY());
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            float x = event.getX();
            float y = event.getY();
            boolean inCorner = cornerEnabled
                    && x >= (getWidth() - cornerPx)
                    && y >= topInsetPx
                    && y <= (topInsetPx + cornerPx);
            if (inCorner) {
                startHold();
            } else if (methods) {
                boolean tap = watcher != null && watcher.onTap(x, y, getWidth(), getHeight(), cornerPx);
                if (!tap && pad == null && Unlock.padOn(getContext())) {
                    handler.postDelayed(padRunnable, PAD_HOLD_MS);
                }
            }
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
            handler.removeCallbacks(padRunnable);
            if (twoFingerEnabled && event.getPointerCount() >= 2) {
                startHold();
            }
        } else if (action == MotionEvent.ACTION_UP
                || action == MotionEvent.ACTION_CANCEL
                || action == MotionEvent.ACTION_POINTER_UP) {
            cancelHold();
        }
        return true;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        // Let the pad's own buttons get their touches; everything else stays with the lock.
        return !onPad(event);
    }

    public void release() {
        cancelHold();
        hidePad();
    }
}
