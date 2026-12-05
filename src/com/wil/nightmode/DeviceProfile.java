package com.wil.nightmode;

import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;

/**
 * 设备能力与硬件控制层。
 *
 * 设计目标：界面只认识两个值——
 *   - 系统亮度：1–10，直接写主电流
 *   - 夜间亮度：0–100%，由服务换算成软件遮罩
 *
 * App 不做任何 RGB / 颜色校正，只改亮度。
 * 找不到硬件节点的设备自动退化为仅软件遮罩。
 */
public final class DeviceProfile {

    private static final String BASE = "/sys/class/aml_projector/";
    private static final String NODE_BRIGHTNESS = BASE + "brightness";
    private static final String NODE_MAIN = BASE + "ledmaincurrent";

    /** 是否支持硬件亮度档 */
    public final boolean hardwareDim;
    /** 展示给设置页的设备名 */
    public final String deviceName;

    private static volatile DeviceProfile instance;

    public static DeviceProfile get() {
        if (instance == null) {
            synchronized (DeviceProfile.class) {
                if (instance == null) {
                    instance = new DeviceProfile();
                }
            }
        }
        return instance;
    }

    private DeviceProfile() {
        hardwareDim = new File(NODE_BRIGHTNESS).exists() && new File(NODE_MAIN).exists();
        deviceName = Build.MANUFACTURER + " " + Build.MODEL;
    }

    /** 设置页展示的控制方式 */
    public String controlModeText() {
        return hardwareDim ? "硬件亮度 + 软件遮罩" : "仅软件遮罩";
    }

    /** 当前硬件亮度模式值（2=标准） */
    public String currentMode() {
        return read(NODE_BRIGHTNESS);
    }

    /** 当前主电流档位（1-10） */
    public String currentMain() {
        return read(NODE_MAIN);
    }

    /**
     * 应用系统亮度档位（1-10）。
     *
     * 始终使用模式 2（标准），不写 RGB，保留系统在该亮度下的原生颜色。
     * 驱动切换模式后会异步重置电流，所以分两次写入。
     */
    public void applySystemLevel(int level) throws Exception {
        if (!hardwareDim) {
            return;
        }
        int clamped = Math.max(1, Math.min(10, level));

        // 只在模式不是 2 时切模式，避免无谓重写导致闪烁
        if (!"2".equals(currentMode())) {
            write(NODE_BRIGHTNESS, "2");
            Thread.sleep(700);
        }
        write(NODE_MAIN, String.valueOf(clamped));
        Thread.sleep(300);
        // 补写一次，避免驱动异步重置
        write(NODE_MAIN, String.valueOf(clamped));
        Thread.sleep(150);
    }

    /** 恢复系统最低亮度 */
    public void applyStandard() throws Exception {
        applySystemLevel(1);
    }

    /** 写 sysfs 节点 */
    public static void write(String path, String value) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(path)) {
            fos.write(value.getBytes());
            fos.flush();
        }
    }

    /** 读 sysfs 节点，失败返回空串 */
    public static String read(String path) {
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            String line = reader.readLine();
            return line == null ? "" : line.trim();
        } catch (Exception e) {
            return "";
        }
    }
}
