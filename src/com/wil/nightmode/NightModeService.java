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
 * 夜间模式前台服务：
 *   - 按偏好应用硬件档位（标准 / 夜间 + 自定义 RGB）
 *   - 维持全屏黑色遮罩：亮度 100% = 不压暗，0% = 80% 遮罩
 *   - 每隔 60 秒只读检查一次硬件模式，被厂商改走才纠正
 *
 * 关键点：模式已经是目标值时绝对不重写 brightness 节点。
 * 该节点即使写同一个值也会让驱动重新初始化电流表，造成肉眼可见的闪烁。
 */
public class NightModeService extends Service {

    /** 按当前偏好应用完整状态 */
    public static final String ACTION_APPLY = "com.wil.nightmode.action.APPLY";
    /** 只更新亮度（遮罩） */
    public static final String ACTION_SET_BRIGHTNESS = "com.wil.nightmode.action.SET_BRIGHTNESS";
    public static final String EXTRA_BRIGHTNESS = "brightness";

    private static final String TAG = "NightModeService";
    private static final String PREFS = "night_mode";
    private static final String KEY_MODE = "mode";          // 0=标准 1=夜间 2=自定义
    private static final String KEY_R = "rgb_r";
    private static final String KEY_G = "rgb_g";
    private static final String KEY_B = "rgb_b";
    private static final String KEY_BRIGHTNESS = "brightness"; // 0-100
    private static final int MODE_STANDARD = 0;

    private static final String CHANNEL_ID = "night_mode";
    private static final int NOTIFICATION_ID = 1001;
    /** 每 60 秒只读检查一次硬件模式 */
    private static final long REAPPLY_INTERVAL_MS = 60_000L;

    private SharedPreferences prefs;
    private WindowManager windowManager;
    private View overlayView;
    private boolean overlayAdded;
    private Handler mainHandler;
    private ExecutorService ioExecutor;

    /** 定时检查：只读，不写节点，避免闪烁 */
    private final Runnable reapplyRunnable = new Runnable() {
        @Override
        public void run() {
            int mode = prefs.getInt(KEY_MODE, MODE_STANDARD);
            int brightness = prefs.getInt(KEY_BRIGHTNESS, 100);
            if (mode == MODE_STANDARD && brightness >= 100) {
                return;
            }
            ioExecutor.execute(() -> {
                String expected = mode == MODE_STANDARD ? "2" : "3";
                if (!expected.equals(HardwareController.currentMode())) {
                    // 只有被厂商改走时才纠正，这一次切换可能闪一下，但不会每分钟都闪
                    try {
                        HardwareController.applyMode(mode,
                                prefs.getInt(KEY_R, 10),
                                prefs.getInt(KEY_G, 10),
                                prefs.getInt(KEY_B, 10));
                    } catch (Exception e) {
                        Log.e(TAG, "watchdog reapply failed", e);
                    }
                }
            });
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
        // 进入前台，满足 Android 8+ 的前台服务要求
        startForeground(NOTIFICATION_ID, buildNotification());

        String action = intent == null ? null : intent.getAction();

        if (ACTION_SET_BRIGHTNESS.equals(action)) {
            // 亮度独立：只更新遮罩，模式偏离时才纠正
            int brightness = intent.getIntExtra(EXTRA_BRIGHTNESS,
                    prefs.getInt(KEY_BRIGHTNESS, 100));
            prefs.edit().putInt(KEY_BRIGHTNESS, brightness).apply();
            applyState(false);
            restartWatchdog();
        } else {
            // ACTION_APPLY 或服务被系统重启：应用完整状态
            applyState(true);
            restartWatchdog();
        }
        return START_STICKY;
    }

    /** 重新安排定时检查，先 2 秒后检查一次 */
    private void restartWatchdog() {
        int mode = prefs.getInt(KEY_MODE, MODE_STANDARD);
        int brightness = prefs.getInt(KEY_BRIGHTNESS, 100);
        mainHandler.removeCallbacks(reapplyRunnable);
        if (mode == MODE_STANDARD && brightness >= 100) {
            return;
        }
        mainHandler.postDelayed(reapplyRunnable, 2000L);
    }

    /**
     * 应用状态。
     *
     * @param includeRgb true 时确保 RGB 被写入（选择模式/调 RGB 时用）；
     *                   false 时只确保模式正确（调亮度时用，不碰 RGB）
     */
    private void applyState(final boolean includeRgb) {
        ioExecutor.execute(() -> {
            int mode = prefs.getInt(KEY_MODE, MODE_STANDARD);
            int r = prefs.getInt(KEY_R, 10);
            int g = prefs.getInt(KEY_G, 10);
            int b = prefs.getInt(KEY_B, 10);
            int brightness = prefs.getInt(KEY_BRIGHTNESS, 100);

            String expected = mode == MODE_STANDARD ? "2" : "3";
            boolean modeOk = expected.equals(HardwareController.currentMode());
            try {
                if (!modeOk) {
                    // 模式不一致：完整切换（驱动会重置电流，需要两次写入）
                    HardwareController.applyMode(mode, r, g, b);
                } else if (includeRgb) {
                    // 模式已正确：只写 RGB，不碰 brightness 节点，避免闪烁
                    HardwareController.applyRgbOnly(mode, r, g, b);
                }
            } catch (Exception e) {
                Log.e(TAG, "apply state failed", e);
            }

            mainHandler.post(() -> {
                updateOverlay(brightness);
                updateNotification();
                // 标准模式且亮度 100% 时说明已完全关闭，退出服务
                if (mode == MODE_STANDARD && brightness >= 100) {
                    mainHandler.removeCallbacks(reapplyRunnable);
                    stopForeground(true);
                    stopSelf();
                }
            });
        });
    }

    /**
     * 添加或更新全屏遮罩。
     * 亮度 100% = 不压暗；0% = 80% 黑色遮罩。
     */
    private void updateOverlay(int brightness) {
        if (brightness >= 100) {
            removeOverlay();
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "no overlay permission, skip overlay");
            return;
        }

        // 亮度越低，遮罩越浓，最大 80%
        int overlayPercent = Math.round((100 - brightness) * 0.8f);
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

    /** 常驻通知：当前模式 + 亮度 */
    private Notification buildNotification() {
        int mode = prefs.getInt(KEY_MODE, MODE_STANDARD);
        int brightness = prefs.getInt(KEY_BRIGHTNESS, 100);
        String modeName = mode == MODE_STANDARD ? "标准档" : "夜间档";
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("夜间模式")
                .setContentText(modeName + " · 亮度 " + brightness + "%")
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
