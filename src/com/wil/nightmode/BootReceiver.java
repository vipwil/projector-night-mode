package com.wil.nightmode;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * 开机广播接收器：
 * 如果上次不是「标准 + 遮罩 0」的完全关闭状态，开机后自动启动服务恢复设置。
 * 硬件 sysfs 写入不会持久化，重启后厂商会按 ubootenv 恢复标准档，
 * 所以必须在这里重新应用。
 */
public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "BootReceiver";
    private static final String PREFS = "night_mode";
    private static final String KEY_MODE = "mode";
    private static final String KEY_BRIGHTNESS = "brightness";
    private static final int MODE_STANDARD = 0;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int mode = prefs.getInt(KEY_MODE, MODE_STANDARD);
        int brightness = prefs.getInt(KEY_BRIGHTNESS, 100);

        // 标准 + 亮度 100% 表示完全关闭，厂商开机会自动恢复标准档
        if (mode == MODE_STANDARD && brightness >= 100) {
            return;
        }

        try {
            Intent service = new Intent(context, NightModeService.class)
                    .setAction(NightModeService.ACTION_APPLY);
            context.startForegroundService(service);
        } catch (Exception e) {
            Log.e(TAG, "start service on boot failed", e);
        }
    }
}
