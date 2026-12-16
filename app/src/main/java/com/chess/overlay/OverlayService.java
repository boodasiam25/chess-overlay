package com.chess.overlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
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
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;

public class OverlayService extends Service {
    private WindowManager wm;
    private LinearLayout box;
    private TextView tv;
    private int w, h, dpi;

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel("ov", "Overlay", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        startForeground(1, new Notification.Builder(this, "ov")
                .setContentTitle("Chess Overlay running")
                .setSmallIcon(android.R.drawable.ic_menu_myplaces).build());

        DisplayMetrics dm = getResources().getDisplayMetrics();
        w = dm.widthPixels; h = dm.heightPixels; dpi = dm.densityDpi;

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Color.parseColor("#CC1B1B25"));
        box.setPadding(20, 20, 20, 20);

        tv = new TextView(this);
        tv.setText("Best: Nf3 (+0.6)");
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(18);
        box.addView(tv);

        Button cap = new Button(this);
        cap.setText("Capture");
        cap.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(OverlayService.this, CaptureActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        });
        box.addView(cap);

        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.x = 20; lp.y = 200;
        wm.addView(box, lp);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "PROJ_OK".equals(intent.getAction())) {
            int code = intent.getIntExtra("code", 0);
            Intent data = intent.getParcelableExtra("data");
            try {
                captureNow(code, data);
            } catch (Exception e) {
                tv.setText("ERR: " + e.getMessage());
            }
        }
        return START_STICKY;
    }

    private void captureNow(int code, Intent data) {
        MediaProjectionManager mgr = (MediaProjectionManager)
                getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        MediaProjection projection = mgr.getMediaProjection(code, data);
        ImageReader reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
        VirtualDisplay vd = projection.createVirtualDisplay("cap",
                w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.getSurface(), null, null);
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                Image img = reader.acquireLatestImage();
                if (img != null) {
                    Bitmap bmp = imageToBitmap(img, w, h);
                    img.close();
                    save(bmp);
                } else {
                    tv.setText("no image");
                }
                vd.release();
                projection.stop();
            }
        }, 500);
    }

    private Bitmap imageToBitmap(Image img, int w, int h) {
        ByteBuffer buf = img.getPlanes()[0].getBuffer();
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bmp.copyPixelsFromBuffer(buf);
        return bmp;
    }

    private void save(Bitmap bmp) {
        try {
            File f = new File("/sdcard/Download/chess_screen.png");
            FileOutputStream fos = new FileOutputStream(f);
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.close();
            tv.setText("saved " + f.getAbsolutePath());
        } catch (Exception e) {
            tv.setText("save err: " + e.getMessage());
        }
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public void onDestroy() {
        if (box != null && wm != null) wm.removeView(box);
        super.onDestroy();
    }
}
