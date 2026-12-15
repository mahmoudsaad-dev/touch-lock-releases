package com.mahmoud.touchlock;

import android.app.admin.DeviceAdminReceiver;

/**
 * Device admin / Device Owner entry point. Used only for two things:
 * lockNow() (turn the screen off right away) and lock task mode for the
 * strict lock. Device Owner is set once from a computer:
 * adb shell dpm set-device-owner com.mahmoud.touchlock/.AdminReceiver
 */
public class AdminReceiver extends DeviceAdminReceiver {
}
