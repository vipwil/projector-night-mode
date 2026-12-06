package com.wil.nightmode;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 夜间模式前台服务。
 *
 * 负责两层亮度的落地：
 *   - 系统亮度 1–10：写硬件主电流（模式 2，标准档）
 *   - 夜间亮度 0–100%：换算成软件遮罩（100% = 不遮罩，0% = 80% 遮罩）
 *
 * 系统亮度和夜间亮度都等于标准状态（1 和 100%）时，服务自动退出。
 * 每 60 秒只读检查硬件，模式/电流正确时完全不写节点，避免周期性闪烁。
 */
public class NightModeService extends Service {

    public static final String ACTION_APPLY = "com.wil.nightmode.action.APPLY";

    private static final String TAG = "NightModeService";
    private static final String PREFS = "night_mode";
    private static final String KEY_SYSTEM = "system_brightness"; // 1-10
    private static final String KEY_NIGHT = "night_brightness";   // 0-100
    private static final String CHANNEL_ID = "night_mode";
    private static final int NOTIFICATION_ID = 1001;
    private static final long REAPPLY_INTERVAL_MS = 60_000L;

    private SharedPreferences prefs;
    private WindowManager windowManager;
    private View overlayView;
    private boolean overlayAdded;
    private Handler mainHandler;
    private ExecutorService ioExecutor;

    /** 定时只读检查：硬件正确就完全不写节点 */
    private final Runnable reapplyRunnable = new Runnable() {
        @Override
        public void run() {
            int system = clampSystem(prefs.getInt(KEY_SYSTEM, 1));
            int night = clampNight(prefs.getInt(KEY_NIGHT, 100));
            if (system == 1 && night >= 100) {
                return;
            }
            ioExecutor.execute(() -> ensureHardware(system));
            mainHandler.postDelayed(this, REAPPLY_INTERVAL_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        mainHandler = new Handler(Looper.getMainLooper());
        ioExecutor = Executors.newSingleThreadExecutor();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIFICATION_ID, buildNotification());
        applyState();
        restartWatchdog();
        return START_STICKY;
    }

    /** 重新安排定时检查，启动后 2 秒先查一次 */
    private void restartWatchdog() {
        int system = clampSystem(prefs.getInt(KEY_SYSTEM, 1));
        int night = clampNight(prefs.getInt(KEY_NIGHT, 100));
        mainHandler.removeCallbacks(reapplyRunnable);
        if (system == 1 && night >= 100) {
            return;
        }
        mainHandler.postDelayed(reapplyRunnable, 2000L);
    }

    /** 应用系统亮度 + 夜间遮罩，并在完全标准时退出 */
    private void applyState() {
        ioExecutor.execute(() -> {
            int system = clampSystem(prefs.getInt(KEY_SYSTEM, 1));
            int night = clampNight(prefs.getInt(KEY_NIGHT, 100));

            ensureHardware(system);

            mainHandler.post(() -> {
                updateOverlay(night);
                updateNotification();
                if (system == 1 && night >= 100) {
                    mainHandler.removeCallbacks(reapplyRunnable);
                    stopForeground(true);
                    stopSelf();
                }
            });
        });
    }

    /** 只在模式或主电流不对时写硬件，正确时零写入 */
    private void ensureHardware(int system) {
        DeviceProfile profile = DeviceProfile.get();
        if (!profile.hardwareDim) {
            return;
        }
        try {
            if (!"2".equals(profile.currentMode())
                    || !String.valueOf(system).equals(profile.currentMain())) {
                profile.applySystemLevel(system);
            }
        } catch (Exception e) {
            Log.e(TAG, "apply system level failed", e);
        }
    }

    /** 夜间亮度 100% = 不压暗；越低遮罩越浓，最大 80% */
    private void updateOverlay(int night) {
        if (night >= 100) {
            removeOverlay();
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "no overlay permission, skip overlay");
            return;
        }

        // 夜间亮度范围 10-100%：10% 对应最大 80% 遮罩，100% 对应不遮罩
        int overlayPercent = Math.round((100 - night) / 90f * 80f);
        int alpha = Math.round(overlayPercent / 100f * 255f);

        if (overlayView == null) {
            overlayView = new View(this);
        }
        overlayView.setBackgroundColor(Color.argb(alpha, 0, 0, 0));

        if (overlayAdded) {
            return;
        }

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        try {
            windowManager.addView(overlayView, params);
            overlayAdded = true;
        } catch (Exception e) {
            Log.e(TAG, "add overlay failed", e);
            overlayView = null;
        }
    }

    /** 移除遮罩 */
    private void removeOverlay() {
        if (overlayAdded && overlayView != null) {
            try {
                windowManager.removeView(overlayView);
            } catch (Exception e) {
                Log.e(TAG, "remove overlay failed", e);
            }
        }
        overlayAdded = false;
        overlayView = null;
    }

    /** 更新通知 */
    private void updateNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(NOTIFICATION_ID, buildNotification());
    }

    /** 常驻通知：系统亮度和夜间亮度 */
    private Notification buildNotification() {
        int system = clampSystem(prefs.getInt(KEY_SYSTEM, 1));
        int night = clampNight(prefs.getInt(KEY_NIGHT, 100));
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("夜间模式")
                .setContentText("系统 " + system + "/10 · 夜间 " + night + "%")
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();
    }

    /** 创建低优先级通知渠道 */
    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "夜间模式", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("保持夜间模式在后台运行");
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(channel);
    }

    private static int clampSystem(int value) {
        return Math.max(1, Math.min(10, value));
    }

    private static int clampNight(int value) {
        return Math.max(10, Math.min(100, value));
    }

    @Override
    public void onDestroy() {
        mainHandler.removeCallbacks(reapplyRunnable);
        removeOverlay();
        ioExecutor.shutdown();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
