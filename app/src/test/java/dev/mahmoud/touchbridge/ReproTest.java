package dev.mahmoud.touchbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Intent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;

/** Reproduces the three reported problems on the JVM, so they can be proven fixed. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ReproTest {

    /** Bug 1: the report screen dies when a crash file exists (the crash-log block). */
    @Test
    public void reportScreenOpensWithCrashFile() throws Exception {
        File f = new File(org.robolectric.RuntimeEnvironment.getApplication().getFilesDir(),
                "last-crash.txt");
        FileOutputStream out = new FileOutputStream(f);
        out.write("2026-12-03 21:40:00\njava.lang.RuntimeException: boom\n\tat x.y(Z.java:1)\n"
                .getBytes("UTF-8"));
        out.close();
        assertTrue(f.exists());

        Activity a = Robolectric.buildActivity(ReportActivity.class).setup().get();
        assertNotNull(a);
    }

    /** Bug 2: starting the panel crashes while it builds its views. */
    @Test
    public void panelServiceBuildsPanel() {
        ServiceController<PanelService> c = Robolectric.buildService(PanelService.class).create();
        PanelService s = c.get();
        Intent i = new Intent(org.robolectric.RuntimeEnvironment.getApplication(), PanelService.class)
                .setAction(PanelService.ACTION_START);
        s.onStartCommand(i, 0, 1);
        assertNotNull(s);
    }

    /** Bug 2 with the real state he has on the phone: a drawn rectangle and saved settings. */
    @Test
    public void panelStartsWithSavedRectangle() throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        Prefs.setS(c, "regions", "منطقتي|2000|3000|5000|4000");
        Prefs.setI(c, "selRegion", 0);
        Prefs.setB(c, "cursorMode", true);
        Prefs.setB(c, "panelShown", true);
        Prefs.setB(c, "shield", false);
        Prefs.setI(c, "pX", 20);
        Prefs.setI(c, "pY", 300);

        ServiceController<PanelService> ctrl = Robolectric.buildService(PanelService.class).create();
        PanelService s = ctrl.get();
        Intent i = new Intent(c, PanelService.class).setAction(PanelService.ACTION_START);
        s.onStartCommand(i, 0, 1);
        assertTrue(shown(s));

        // collapse and expand again, the way the buttons do it
        java.lang.reflect.Method hide = PanelService.class
                .getDeclaredMethod("collapse", new Class<?>[0]);
        hide.setAccessible(true);
        hide.invoke(s);
        assertEquals(false, shown(s));
        java.lang.reflect.Method show = PanelService.class
                .getDeclaredMethod("expand", new Class<?>[0]);
        show.setAccessible(true);
        show.invoke(s);
        assertEquals(true, shown(s));
    }

    /** Bug 2 with the real state he has on the phone: a drawn rectangle and saved settings. */
    @Test
    public void panelStartsWithSavedRectangle() throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        Prefs.setS(c, "regions", "x|2000|3000|5000|4000");
        Prefs.setI(c, "selRegion", 0);
        Prefs.setB(c, "cursorMode", true);
        Prefs.setB(c, "panelShown", true);
        Prefs.setB(c, "shield", false);
        Prefs.setI(c, "pX", 20);
        Prefs.setI(c, "pY", 300);

        ServiceController<PanelService> ctrl = Robolectric.buildService(PanelService.class).create();
        PanelService s = ctrl.get();
        Intent i = new Intent(c, PanelService.class).setAction(PanelService.ACTION_START);
        s.onStartCommand(i, 0, 1);
        assertTrue(shown(s));

        java.lang.reflect.Method hide = PanelService.class
                .getDeclaredMethod("collapse", new Class<?>[0]);
        hide.setAccessible(true);
        hide.invoke(s);
        assertEquals(false, shown(s));
        java.lang.reflect.Method show = PanelService.class
                .getDeclaredMethod("expand", new Class<?>[0]);
        show.setAccessible(true);
        show.invoke(s);
        assertEquals(true, shown(s));
    }


    /** Bug 1b: the report screen must open even when nothing is saved and the log is huge. */
    @Test
    public void reportScreenOpensWithNoCrashAndWithHugeLog() throws Exception {
        File dir = org.robolectric.RuntimeEnvironment.getApplication().getFilesDir();
        new File(dir, "last-crash.txt").delete();
        new File(dir, "steps.txt").delete();
        Activity a = Robolectric.buildActivity(ReportActivity.class).setup().get();
        assertNotNull(a);

        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 400; i++) {
            big.append("line ").append(i).append(" java.lang.IllegalStateException\n");
        }
        FileOutputStream out = new FileOutputStream(new File(dir, "last-crash.txt"));
        out.write(big.toString().getBytes("UTF-8"));
        out.close();
        FileOutputStream out2 = new FileOutputStream(new File(dir, "steps.txt"));
        out2.write(big.toString().getBytes("UTF-8"));
        out2.close();
        Activity b = Robolectric.buildActivity(ReportActivity.class).setup().get();
        assertNotNull(b);
    }

    /** Bug 2c: the whole start path on a real phone size, API 31, with the shield and the pill. */
    @Test
    @Config(sdk = 31, qualifiers = "w411dp-h891dp-xxhdpi")
    public void startPathOnRealScreen() throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        Prefs.setS(c, "regions", "x|2000|3000|9000|8000");
        Prefs.setI(c, "selRegion", 0);
        Prefs.setB(c, "panelShown", true);
        Prefs.setB(c, "shield", true);
        Prefs.setB(c, "panelDefault", true);

        ServiceController<PanelService> ctrl = Robolectric.buildService(PanelService.class).create();
        PanelService s = ctrl.get();
        Intent i = new Intent(c, PanelService.class).setAction(PanelService.ACTION_START);
        int r = s.onStartCommand(i, 0, 1);
        assertEquals(android.app.Service.START_STICKY, r);

        // the pill path and the app-switch rule, on the same instance
        java.lang.reflect.Method hide = PanelService.class
                .getDeclaredMethod("collapse", new Class<?>[0]);
        hide.setAccessible(true);
        hide.invoke(s);
        PanelService.onForeground("com.android.chrome");
        assertEquals(false, shown(s));

        // and a stop must not throw
        s.onStartCommand(new Intent(c, PanelService.class).setAction(PanelService.ACTION_STOP), 0, 2);
    }

    /** Bug 3: after X the panel must stay hidden when another app comes to the front. */
    @Test
    public void collapsedPanelStaysHiddenOnAppSwitch() throws Exception {
        ServiceController<PanelService> c = Robolectric.buildService(PanelService.class).create();
        PanelService s = c.get();
        Intent i = new Intent(org.robolectric.RuntimeEnvironment.getApplication(), PanelService.class)
                .setAction(PanelService.ACTION_START);
        s.onStartCommand(i, 0, 1);

        java.lang.reflect.Method hide = PanelService.class
                .getDeclaredMethod("collapse", new Class<?>[0]);
        hide.setAccessible(true);
        hide.invoke(s);
        assertEquals("collapsed", false, shown(s));

        PanelService.onForeground("com.sec.android.app.launcher");
        assertEquals("panel came back on Home", false, shown(s));

        PanelService.onForeground("com.whatsapp");
        assertEquals("panel came back on another app", false, shown(s));

        java.lang.reflect.Method show = PanelService.class
                .getDeclaredMethod("expand", new Class<?>[0]);
        show.setAccessible(true);
        show.invoke(s);
        assertEquals("tap on the floating button must bring it back", true, shown(s));
        PanelService.onForeground("com.whatsapp");
        assertEquals("after expanding, app switch keeps it visible", true, shown(s));

        java.lang.reflect.Method show = PanelService.class
                .getDeclaredMethod("expand", new Class<?>[0]);
        show.setAccessible(true);
        show.invoke(s);
        assertEquals("tap on the floating button must bring it back", true, shown(s));
        PanelService.onForeground("com.whatsapp");
        assertEquals("after expanding, app switch keeps it visible", true, shown(s));
    }

    private static boolean shown(PanelService s) throws Exception {
        Field f = PanelService.class.getDeclaredField("panelShown");
        f.setAccessible(true);
        return f.getBoolean(s);
    }

    private static boolean shown(PanelService s) throws Exception {
        Field f = PanelService.class.getDeclaredField("panelShown");
        f.setAccessible(true);
        return f.getBoolean(s);
    }

    /** The mapper screen must open too. */
    @Test
    public void mapperOpens() {
        Activity a = Robolectric.buildActivity(MapperActivity.class).setup().get();
        assertNotNull(a);
    }
}
