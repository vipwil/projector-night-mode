package com.wil.nightmode;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * 开机广播接收器：
 * 如果上次不是「系统亮度 1 + 夜间亮度 100%」的标准状态，
 * 开机后自动启动服务恢复设置。
 */
public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "BootReceiver";
    private static final String PREFS = "night_mode";
    private static final String KEY_SYSTEM = "system_brightness";
    private static final String KEY_NIGHT = "night_brightness";
    private static final String KEY_BOOT = "boot_autostart";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        // 用户在设置里关闭「开机自启」时不处理
        if (!prefs.getBoolean(KEY_BOOT, true)) {
            return;
        }

        int system = Math.max(1, Math.min(10, prefs.getInt(KEY_SYSTEM, 1)));
        int night = Math.max(0, Math.min(100, prefs.getInt(KEY_NIGHT, 100)));

        // 完全标准状态不需要启动服务，厂商开机会自动恢复
        if (system == 1 && night >= 100) {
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
