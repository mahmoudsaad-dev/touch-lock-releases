package com.mahmoud.touchlock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;

/**
 * Takes exactly one screenshot through MediaProjection, then stops the projection and itself,
 * and opens the area picker. A failure or an all-black frame is reported to the picker, which
 * then shows a plain phone frame instead.
 */
public class CaptureService extends Service {

    public static final String EXTRA_CODE = "code";
    public static final String EXTRA_DATA = "data";
    public static final String EXTRA_DELAY = "delay";
    private static final int NOTIF_ID = 42;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private boolean done;
    private int width, height, density;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("capture", "تصوير الشاشة",
                NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "capture")
                .setSmallIcon(R.drawable.ic_lock)
                .setContentTitle("بتصور الشاشة مرة واحدة")
                .setContentText("هيقف تلقائي بعد اللقطة")
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n,
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Exception e) {
            finish(null, false);
            return START_NOT_STICKY;
        }
        if (intent == null || !intent.hasExtra(EXTRA_DATA)) {
            finish(null, false);
            return START_NOT_STICKY;
        }
        try {
            MediaProjectionManager mpm =
                    (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            Intent data = intent.getParcelableExtra(EXTRA_DATA);
            projection = mpm.getMediaProjection(intent.getIntExtra(EXTRA_CODE, 0), data);
            projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    if (!done) {
                        finish(null, false);
                    }
                }
            }, handler);
        } catch (Exception e) {
            finish(null, false);
            return START_NOT_STICKY;
        }
        long delay = intent.getLongExtra(EXTRA_DELAY, 0L);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                startCapture();
            }
        }, delay);
        return START_NOT_STICKY;
    }

    private void startCapture() {
        try {
            WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            DisplayMetrics dm = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(dm);
            width = dm.widthPixels;
            height = dm.heightPixels;
            density = dm.densityDpi;
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader r) {
                    if (done) {
                        return;
                    }
                    Image img = null;
                    try {
                        img = r.acquireLatestImage();
                        if (img == null) {
                            return;
                        }
                        grab(img);
                    } catch (Exception e) {
                        finish(null, false);
                    } finally {
                        if (img != null) {
                            img.close();
                        }
                    }
                }
            }, handler);
            display = projection.createVirtualDisplay("touchlock-shot", width, height, density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, handler);
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!done) {
                        finish(null, false);
                    }
                }
            }, 4000);
        } catch (Exception e) {
            finish(null, false);
        }
    }

    private void grab(Image img) throws Exception {
        Image.Plane p = img.getPlanes()[0];
        ByteBuffer buf = p.getBuffer();
        int pixelStride = p.getPixelStride();
        int rowStride = p.getRowStride();
        int padded = rowStride / pixelStride;
        Bitmap full = Bitmap.createBitmap(padded, height, Bitmap.Config.ARGB_8888);
        full.copyPixelsFromBuffer(buf);
        Bitmap shot = Bitmap.createBitmap(full, 0, 0, width, height);
        // black check on a coarse grid
        int bright = 0;
        int samples = 0;
        for (int gy = 0; gy < 24; gy++) {
            for (int gx = 0; gx < 12; gx++) {
                int c = shot.getPixel(gx * (width - 1) / 11, gy * (height - 1) / 23);
                int lum = (((c >> 16) & 0xFF) + ((c >> 8) & 0xFF) + (c & 0xFF)) / 3;
                samples++;
                if (lum > 12) {
                    bright++;
                }
            }
        }
        boolean black = bright * 100 / samples < 3;
        int w2 = Math.min(width, 720);
        int h2 = Math.round(height * (w2 / (float) width));
        Bitmap small = Bitmap.createScaledBitmap(shot, w2, h2, true);
        File f = new File(getCacheDir(), "area_shot.jpg");
        FileOutputStream out = new FileOutputStream(f);
        small.compress(Bitmap.CompressFormat.JPEG, 85, out);
        out.close();
        finish(black ? null : f.getAbsolutePath(), black);
    }

    private void finish(String path, boolean black) {
        if (done) {
            return;
        }
        done = true;
        handler.removeCallbacksAndMessages(null);
        try {
            if (display != null) {
                display.release();
            }
        } catch (Exception ignored) {
        }
        try {
            if (reader != null) {
                reader.close();
            }
        } catch (Exception ignored) {
        }
        try {
            if (projection != null) {
                projection.stop();
            }
        } catch (Exception ignored) {
        }
        Intent i = new Intent(this, AreaActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(AreaActivity.EXTRA_SHOT, path)
                .putExtra(AreaActivity.EXTRA_BLACK, black);
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "افتح التطبيق وجرب تاني", Toast.LENGTH_LONG).show();
        }
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        done = true;
        super.onDestroy();
    }
}
