package com.mahmoud.touchlock;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.FrameLayout;

/**
 * Full screen layer that swallows every touch. Two optional ways out:
 * long press (3 s) in the top corner zone, or a long press with two fingers.
 */
public class LockOverlayView extends FrameLayout {

    public interface Listener {
        void onUnlockRequested();
    }

    private static final long HOLD_MS = 3000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final boolean cornerEnabled;
    private final boolean twoFingerEnabled;
    private final boolean blockKeys;
    private final int cornerPx;
    private final int topInsetPx;
    private final Listener listener;

    private final Runnable unlockRunnable = new Runnable() {
        @Override
        public void run() {
            listener.onUnlockRequested();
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

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (Strict.handleVolumeKey(getContext(), event)) {
            // Instant lock: the overlay can hold the key focus, so it counts
            // the volume-up presses too.
            return true;
        }
        if (blockKeys) {
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_BACK
                    || code == KeyEvent.KEYCODE_APP_SWITCH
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
            }
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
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
        return true;
    }

    public void release() {
        cancelHold();
    }
}
