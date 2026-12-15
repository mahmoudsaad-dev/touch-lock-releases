package com.mahmoud.touchlock;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Invisible screen that only asks for the phone's fingerprint, for the
 * see-through lock (a service can't ask by itself). On success it opens the
 * lock; on cancel it just goes away and the lock stays.
 */
public class UnlockActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Bio.ask(this, new Runnable() {
            @Override
            public void run() {
                startService(new Intent(UnlockActivity.this, LockService.class)
                        .setAction(LockService.ACTION_UNLOCK));
                finish();
            }
        }, new Runnable() {
            @Override
            public void run() {
                finish();
            }
        });
    }
}
