package com.wil.nightmode;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 设置页：
 *   - 恢复标准：系统亮度 1 + 夜间亮度 100%（完全回到系统状态）
 *   - 设备信息与能力检测
 *
 * 不再包含 RGB / 色彩校正——App 只调亮度，不碰颜色。
 */
public class SettingsActivity extends Activity {

    private static final String PREFS = "night_mode";
    private static final String KEY_SYSTEM = "system_brightness";
    private static final String KEY_NIGHT = "night_brightness";

    private static final int COLOR_TEXT = 0xFFF7F4EE;
    private static final int COLOR_TEXT_DIM = 0xFF9AA3AE;
    private static final int COLOR_AMBER = 0xFFF2C879;

    private SharedPreferences prefs;
    private Button backButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        setContentView(buildLayout());
        backButton.requestFocus();
    }

    /** 构建设置页 */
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

        // 顶栏
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        backButton = new Button(this);
        backButton.setId(View.generateViewId());
        backButton.setText("返回");
        backButton.setTextSize(18);
        backButton.setTextColor(COLOR_TEXT);
        backButton.setAllCaps(false);
        backButton.setMinHeight(dp(52));
        backButton.setPadding(dp(28), dp(8), dp(28), dp(8));
        backButton.setBackground(glassPill(false));
        backButton.setFocusable(true);
        backButton.setFocusableInTouchMode(true);
        backButton.setOnFocusChangeListener((v, hasFocus) -> {
            v.setBackground(glassPill(hasFocus));
            animateFocus(v, hasFocus);
        });
        backButton.setOnClickListener(v -> finish());
        top.addView(backButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("设置");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(28);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(dp(24), 0, 0, 0);
        top.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(top, matchWrap());

        // 恢复标准
        content.addView(sectionTitle("恢复"), matchWrap());
        Button restore = new Button(this);
        restore.setId(View.generateViewId());
        restore.setText("恢复标准（系统 1 / 夜间 100%）");
        restore.setTextSize(18);
        restore.setTextColor(COLOR_TEXT);
        restore.setAllCaps(false);
        restore.setBackground(glassPill(false));
        restore.setPadding(dp(24), dp(10), dp(24), dp(10));
        restore.setFocusable(true);
        restore.setFocusableInTouchMode(true);
        restore.setOnFocusChangeListener((v, hasFocus) -> {
            v.setBackground(glassPill(hasFocus));
            animateFocus(v, hasFocus);
        });
        restore.setOnClickListener(v -> restoreStandard());
        content.addView(restore, matchWrap());

        backButton.setNextFocusDownId(restore.getId());
        restore.setNextFocusUpId(backButton.getId());

        // 设备信息
        DeviceProfile profile = DeviceProfile.get();
        content.addView(sectionTitle("设备信息"), matchWrap());
        TextView info = new TextView(this);
        info.setTextColor(COLOR_TEXT_DIM);
        info.setTextSize(16);
        info.setLineSpacing(dp(4), 1f);
        info.setText("设备：" + profile.deviceName
                + "\n控制方式：" + profile.controlModeText());
        content.addView(info, matchWrap());

        return root;
    }

    /** 完全恢复系统状态：系统亮度 1，夜间亮度 100% */
    private void restoreStandard() {
        prefs.edit()
                .putInt(KEY_SYSTEM, 1)
                .putInt(KEY_NIGHT, 100)
                .apply();
        startForegroundService(new Intent(this, NightModeService.class)
                .setAction(NightModeService.ACTION_APPLY));
        Toast.makeText(this, "已恢复标准", Toast.LENGTH_SHORT).show();
        finish();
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

    private void animateFocus(View v, boolean focused) {
        v.animate().scaleX(focused ? 1.01f : 1f)
                .scaleY(focused ? 1.01f : 1f)
                .setDuration(160)
                .start();
    }

    private GradientDrawable glassPill(boolean focused) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColors(new int[]{
                focused ? 0x33FFFFFF : 0x14FFFFFF,
                focused ? 0x1AFFFFFF : 0x0AFFFFFF});
        drawable.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        drawable.setCornerRadius(dp(26));
        drawable.setStroke(dp(focused ? 3 : 1), focused ? COLOR_AMBER : 0x2EFFFFFF);
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
