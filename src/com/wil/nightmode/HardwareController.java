package com.wil.nightmode;

import java.io.BufferedReader;
import java.io.FileOutputStream;
import java.io.FileReader;

/**
 * 投影仪硬件亮度控制。
 * 直接读写 Amlogic 投影仪驱动的 sysfs 节点：
 *   /sys/class/aml_projector/brightness      亮度预设模式（1/2/3/4）
 *   /sys/class/aml_projector/ledmaincurrent  主电流档位
 *   /sys/class/aml_projector/ledcurrent_rgb  RGB 三路电流档位
 *
 * 实测结论：
 *   - 模式 1：高亮；模式 2：标准；模式 3：低亮；模式 4：高亮自定义
 *   - 模式 3 下 main=1 更暗，但 RGB 被驱动锁死为 91/91/91，偏色无法修正
 *   - 模式 3 下 main=0 + RGB 10/5/10 亮度较低且颜色正常，作为夜间档
 */
public final class HardwareController {

    private static final String BASE = "/sys/class/aml_projector/";
    private static final String NODE_BRIGHTNESS = BASE + "brightness";
    private static final String NODE_MAIN = BASE + "ledmaincurrent";
    private static final String NODE_R = BASE + "ledcurrent_r";
    private static final String NODE_G = BASE + "ledcurrent_g";
    private static final String NODE_B = BASE + "ledcurrent_b";

    private HardwareController() {
        // 工具类不需要实例化
    }

    /**
     * 写入一个 sysfs 节点。
     * 节点权限为全局可写，SELinux 为 Permissive，因此普通 App 也能写入。
     */
    public static void write(String path, String value) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(path)) {
            fos.write(value.getBytes());
            fos.flush();
        }
    }

    /** 读取 sysfs 节点，失败时返回空字符串 */
    public static String read(String path) {
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            String line = reader.readLine();
            return line == null ? "" : line.trim();
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * 应用指定硬件档位。
     *
     * @param mode 0 = 标准（模式 2 + 主电流 1 + RGB 10/10/10）
     *             1/2 = 夜间/自定义（模式 3 + 用户设定的 RGB）
     * @param r    夜间档的红色通道 0-10
     * @param g    夜间档的绿色通道 0-10
     * @param b    夜间档的蓝色通道 0-10
     */
    public static void applyMode(int mode, int r, int g, int b) throws Exception {
        if (mode == 0) {
            // 标准档：先切模式 2，等驱动稳定后再写主电流和 RGB
            write(NODE_BRIGHTNESS, "2");
            Thread.sleep(700);
            write(NODE_MAIN, "1");
            writeRgb(10, 10, 10);
            // 驱动完成模式切换后可能异步重置 RGB，再补写一次保证最终状态正确
            Thread.sleep(500);
            write(NODE_MAIN, "1");
            writeRgb(10, 10, 10);
        } else {
            // 夜间档：切模式 3 后驱动会重置电流，同样分两次写入
            write(NODE_BRIGHTNESS, "3");
            Thread.sleep(700);
            writeRgb(r, g, b);
            Thread.sleep(500);
            writeRgb(r, g, b);
        }
        Thread.sleep(200);
    }

    /**
     * 只补写 RGB / 主电流，不触碰 brightness 模式节点。
     * 模式已经是目标值时用这个方法，可以避免驱动重新初始化导致的瞬间闪烁。
     */
    public static void applyRgbOnly(int mode, int r, int g, int b) throws Exception {
        if (mode == 0) {
            write(NODE_MAIN, "1");
            writeRgb(10, 10, 10);
        } else {
            writeRgb(r, g, b);
        }
        Thread.sleep(150);
    }

    /** 一次写入三路 RGB 电流档位 */
    private static void writeRgb(int r, int g, int b) throws Exception {
        write(NODE_R, String.valueOf(r));
        write(NODE_G, String.valueOf(g));
        write(NODE_B, String.valueOf(b));
    }

    /** 当前亮度模式值，读取失败返回空字符串 */
    public static String currentMode() {
        return read(NODE_BRIGHTNESS);
    }
}
