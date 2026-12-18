package com.mahmoud.touchlock;

import android.content.Context;
import android.content.Intent;

/**
 * The subscription gate. Holds no Google Play Billing code itself, so builds where the
 * paywall is off never load the billing classes.
 *
 * The switch is the bool resource enforce_paywall: false in app/src/main/res/values/flags.xml
 * (every test APK), true only in app/src/release/res/values/flags.xml (the release bundle uploaded to Google Play).
 */
final class Premium {

    /** Play Console: Monetize > Subscriptions > product ID. */
    static final String PRODUCT_ID = "touchlock_premium";
    /** Play Console: base plan IDs inside that subscription. */
    static final String PLAN_MONTHLY = "monthly";
    static final String PLAN_YEARLY = "yearly";
    /** Play Console: the 7-day free trial offer ID (any offer with a free phase also counts). */
    static final String OFFER_TRIAL = "free-trial-7d";

    static final String K_ACTIVE = "premiumActive";
    static final String K_PENDING = "premiumPending";
    static final String K_CHECKED = "premiumCheckedAt";

    private Premium() {
    }

    /** True only in the Google Play build. */
    static boolean enforced(Context c) {
        try {
            return c.getResources().getBoolean(R.bool.enforce_paywall);
        } catch (Exception e) {
            return false;
        }
    }

    /** Last answer from Google: an active (or still paid-up) subscription. */
    static boolean active(Context c) {
        return Prefs.b(c, K_ACTIVE, false);
    }

    static boolean pending(Context c) {
        return Prefs.b(c, K_PENDING, false);
    }

    /** The lock features are closed: paywall on and no active subscription. */
    static boolean blocked(Context c) {
        return enforced(c) && !active(c);
    }

    static void save(Context c, boolean active, boolean pending) {
        Prefs.get(c).edit()
                .putBoolean(K_ACTIVE, active)
                .putBoolean(K_PENDING, pending)
                .putLong(K_CHECKED, System.currentTimeMillis())
                .apply();
    }

    /** Asks Google again for the subscription; called on every app start. */
    static void refresh(Context c) {
        if (!enforced(c)) {
            return;
        }
        try {
            Billing.get(c).refresh();
        } catch (Throwable ignored) {
            // No Play Store on this phone: keep the last known answer.
        }
    }

    /** Opens the subscription screen from anywhere (a service, the floating button). */
    static void openPaywall(Context c) {
        try {
            c.startActivity(new Intent(c, PaywallActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        } catch (Exception ignored) {
        }
    }

    /**
     * Call before starting any lock. Returns true when the lock may start; otherwise it
     * opens the subscription screen and returns false.
     */
    static boolean allowLock(Context c) {
        if (!blocked(c)) {
            return true;
        }
        openPaywall(c);
        return false;
    }
}
