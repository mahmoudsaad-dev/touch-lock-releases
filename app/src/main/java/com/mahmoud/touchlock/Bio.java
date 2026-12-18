package com.mahmoud.touchlock;

import android.app.Activity;
import android.os.Build;
import android.os.CancellationSignal;

/** The phone's own fingerprint (or face) dialog, through Android's BiometricPrompt. */
final class Bio {

    private Bio() {
    }

    static void ask(Activity a, final Runnable ok, final Runnable cancel) {
        if (Build.VERSION.SDK_INT < 28 || !Unlock.on(a, Unlock.K_BIO)) {
            cancel.run();
            return;
        }
        try {
            android.hardware.biometrics.BiometricPrompt p = new android.hardware.biometrics.BiometricPrompt.Builder(a)
                    .setTitle("افتح قفل اللمس")
                    .setDescription("حط صباعك على البصمة")
                    .setNegativeButton("إلغاء", a.getMainExecutor(), new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int w) {
                            cancel.run();
                        }
                    })
                    .build();
            p.authenticate(new CancellationSignal(), a.getMainExecutor(),
                    new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(
                                android.hardware.biometrics.BiometricPrompt.AuthenticationResult r) {
                            ok.run();
                        }

                        @Override
                        public void onAuthenticationError(int code, CharSequence msg) {
                            cancel.run();
                        }
                    });
        } catch (Exception e) {
            cancel.run();
        }
    }
}
