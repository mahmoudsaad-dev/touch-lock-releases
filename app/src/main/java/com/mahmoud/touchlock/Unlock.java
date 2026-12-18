package com.mahmoud.touchlock;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * The ways out of the black and see-through locks (and the lock test), chosen
 * on the "طرق الفك" page. At least one is always on. The timed lock ignores all
 * of them and only opens when its time ends.
 */
final class Unlock {

    static final String K_VOLUME = "uVolume";
    static final String K_CORNER = "corner";
    static final String K_TWO_FINGER = "twoFinger";
    static final String K_PIN = "uPin";
    static final String K_PIN_CODE = "uPinCode";
    static final String K_BIO = "uBio";
    static final String K_TAPS = "uTaps";
    static final String K_SEQ = "uVolSeq";
    static final String K_AUTO = "autoMinutes";

    static final int TAPS = 4;
    static final long TAP_GAP_MS = 600L;
    static final long SEQ_MS = 3000L;

    private Unlock() {
    }

    static boolean def(String key) {
        return K_VOLUME.equals(key) || K_CORNER.equals(key);
    }

    static boolean on(Context c, String key) {
        if (K_AUTO.equals(key)) {
            return autoMinutes(c) > 0;
        }
        if (K_PIN.equals(key) && pinCode(c).length() < 4) {
            return false;
        }
        if (K_BIO.equals(key) && !bioAvailable(c)) {
            return false;
        }
        return Prefs.b(c, key, def(key));
    }

    static int autoMinutes(Context c) {
        return Prefs.i(c, K_AUTO, 0);
    }

    static String pinCode(Context c) {
        String s = Prefs.get(c).getString(K_PIN_CODE, "");
        return s == null ? "" : s;
    }

    static void setPinCode(Context c, String code) {
        Prefs.get(c).edit().putString(K_PIN_CODE, code).apply();
    }

    static final String[] ALL = {K_VOLUME, K_CORNER, K_TWO_FINGER, K_PIN, K_BIO, K_TAPS, K_SEQ, K_AUTO};

    static int enabledCount(Context c) {
        int n = 0;
        for (String k : ALL) {
            if (on(c, k)) {
                n++;
            }
        }
        return n;
    }

    /** True when turning this one off would leave no way to open the lock. */
    static boolean isLastOne(Context c, String key) {
        return on(c, key) && enabledCount(c) <= 1;
    }

    /** A pad shows on a long press when the PIN or the fingerprint is on. */
    static boolean padOn(Context c) {
        return on(c, K_PIN) || on(c, K_BIO);
    }

    static boolean bioAvailable(Context c) {
        if (Build.VERSION.SDK_INT < 28) {
            return false;
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                android.hardware.biometrics.BiometricManager bm =
                        c.getSystemService(android.hardware.biometrics.BiometricManager.class);
                return bm != null && bm.canAuthenticate()
                        == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS;
            }
            return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FINGERPRINT);
        } catch (Exception e) {
            return false;
        }
    }

    /** One line that tells how to open, from the ways that are on. */
    static String hint(Context c) {
        List<String> ways = new ArrayList<>();
        if (on(c, K_VOLUME)) {
            ways.add("دوس رفع الصوت " + Strict.ar(Strict.unlockPresses(c)) + " مرات");
        }
        if (on(c, K_CORNER)) {
            ways.add("اضغط ٣ ثواني على الركن اللي فوق يمين");
        }
        if (on(c, K_TWO_FINGER)) {
            ways.add("اضغط بإصبعين ٣ ثواني");
        }
        if (padOn(c)) {
            ways.add(on(c, K_PIN) && on(c, K_BIO) ? "اضغط مطول للرقم السري أو البصمة"
                    : on(c, K_PIN) ? "اضغط مطول للرقم السري" : "اضغط مطول للبصمة");
        }
        if (on(c, K_TAPS)) {
            ways.add("دوس ٤ مرات بسرعة على الركن اللي تحت شمال");
        }
        if (on(c, K_SEQ)) {
            ways.add("دوس صوت فوق، تحت، فوق");
        }
        if (on(c, K_AUTO)) {
            ways.add("استنى " + Strict.ar(autoMinutes(c)) + " دقيقة");
        }
        StringBuilder b = new StringBuilder("للفك: ");
        for (int i = 0; i < ways.size(); i++) {
            if (i > 0) {
                b.append(i == ways.size() - 1 ? "، أو " : "، ");
            }
            b.append(ways.get(i));
        }
        return b.toString();
    }

    /** Counts volume presses (N times up, or up-down-up) and taps in the bottom-left corner. */
    static final class Watcher {
        private final Context c;
        private final Runnable open;
        private int upCount;
        private long firstUpAt;
        private final int[] seq = new int[3];
        private final long[] seqAt = new long[3];
        private int seqLen;
        private int taps;
        private long lastTapAt;

        Watcher(Context c, Runnable open) {
            this.c = c;
            this.open = open;
        }

        /** Returns true when the key is ours (volume keys while a volume way is on). */
        boolean onKey(KeyEvent e) {
            int code = e.getKeyCode();
            boolean vol = on(c, K_VOLUME);
            boolean sq = on(c, K_SEQ);
            boolean isUp = code == KeyEvent.KEYCODE_VOLUME_UP;
            boolean isDown = code == KeyEvent.KEYCODE_VOLUME_DOWN;
            if (!(isUp && (vol || sq)) && !(isDown && sq)) {
                if (e.getAction() == KeyEvent.ACTION_DOWN) {
                    upCount = 0;
                    seqLen = 0;
                }
                return false;
            }
            if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() != 0) {
                return true;
            }
            long now = SystemClock.uptimeMillis();
            if (vol) {
                if (isUp) {
                    int need = Strict.unlockPresses(c);
                    if (upCount > 0 && now - firstUpAt > Strict.windowMs(need)) {
                        upCount = 0;
                    }
                    if (upCount == 0) {
                        firstUpAt = now;
                    }
                    if (++upCount >= need) {
                        reset();
                        open.run();
                        return true;
                    }
                } else {
                    upCount = 0;
                }
            }
            if (sq) {
                if (seqLen == 3) {
                    seq[0] = seq[1];
                    seq[1] = seq[2];
                    seqAt[0] = seqAt[1];
                    seqAt[1] = seqAt[2];
                    seqLen = 2;
                }
                seq[seqLen] = code;
                seqAt[seqLen] = now;
                seqLen++;
                if (seqLen == 3
                        && seq[0] == KeyEvent.KEYCODE_VOLUME_UP
                        && seq[1] == KeyEvent.KEYCODE_VOLUME_DOWN
                        && seq[2] == KeyEvent.KEYCODE_VOLUME_UP
                        && now - seqAt[0] <= SEQ_MS) {
                    reset();
                    open.run();
                }
            }
            return true;
        }

        /** A finger went down at (x, y) on a w-by-h screen; zone is the corner size in px. */
        boolean onTap(float x, float y, int w, int h, int zone) {
            if (!on(c, K_TAPS)) {
                return false;
            }
            boolean rtlLeft = x <= zone && y >= h - zone;
            if (!rtlLeft) {
                taps = 0;
                return false;
            }
            long now = SystemClock.uptimeMillis();
            if (taps > 0 && now - lastTapAt > TAP_GAP_MS) {
                taps = 0;
            }
            lastTapAt = now;
            if (++taps >= TAPS) {
                reset();
                open.run();
            }
            return true;
        }

        void reset() {
            upCount = 0;
            seqLen = 0;
            taps = 0;
        }
    }
}
