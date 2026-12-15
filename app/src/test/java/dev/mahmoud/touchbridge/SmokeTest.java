package dev.mahmoud.touchbridge;

import static org.junit.Assert.assertNotNull;

import android.app.Activity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class SmokeTest {

    @Test
    public void reportActivityOpens() {
        Activity a = Robolectric.buildActivity(ReportActivity.class).setup().get();
        assertNotNull(a);
    }
}
