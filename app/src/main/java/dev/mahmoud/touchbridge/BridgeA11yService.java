package dev.mahmoud.touchbridge;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Two jobs: let the panel send a touch that the user asked for, and notice which app is in front
 * so per-app rules can show or hide the panel. It never reads screen content.
 */
public class BridgeA11yService extends AccessibilityService {

    static volatile String foreground = "";

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        TouchInjector.attach(this);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        TouchInjector.detach(this);
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        CharSequence p = event.getPackageName();
        if (p == null) {
            return;
        }
        String pkg = p.toString();
        if (pkg.isEmpty() || pkg.equals(foreground)) {
            return;
        }
        foreground = pkg;
        PanelService.onForeground(pkg);

    }

    @Override
    public void onInterrupt() {
    }
}
