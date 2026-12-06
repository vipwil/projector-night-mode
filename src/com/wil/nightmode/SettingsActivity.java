package com.wil.nightmode;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 信息页：只展示设备信息。
 * 使用遥控器返回键退出。
 *
 * 说明：这台投影仪的遥控器开关机是待机唤醒，系统会杀掉第三方 App，
 * 且后台启动前台服务被系统 app op 拦截，因此不提供开机/唤醒自动恢复。
 * App 会在打开时立即应用上次保存的亮度。
 */
public class SettingsActivity extends Activity {

    private static final int COLOR_TEXT = 0xFFF7F4EE;
    private static final int COLOR_TEXT_DIM = 0xFF9AA3AE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildLayout());
    }

    /** 构建信息页 */
    private View buildLayout() {
        FrameLayout root = new FrameLayout(this);
        root.addView(new GlassBackgroundView(this),
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(48), dp(36), dp(48), dp(36));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("设置");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(28);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        content.addView(title, matchWrap());

        content.addView(sectionTitle("设备信息"), matchWrap());
        DeviceProfile profile = DeviceProfile.get();
        TextView info = new TextView(this);
        info.setTextColor(COLOR_TEXT_DIM);
        info.setTextSize(16);
        info.setLineSpacing(dp(4), 1f);
        info.setText("设备：" + profile.deviceName
                + "\n控制方式：" + profile.controlModeText()
                + "\n亮度恢复：打开 App 时应用上次设置");
        content.addView(info, matchWrap());

        return root;
    }

    /** 分区标题 */
    private TextView sectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_TEXT_DIM);
        tv.setTextSize(14);
        tv.setPadding(0, dp(24), 0, dp(8));
        return tv;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
