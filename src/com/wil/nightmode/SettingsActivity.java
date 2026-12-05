package com.wil.nightmode;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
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
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 设置页：
 *   - 开机自启开关（默认开）
 *   - 恢复标准：系统亮度 1 + 夜间亮度 100%
 *   - 设备信息与能力检测
 */
public class SettingsActivity extends Activity {

    private static final String PREFS = "night_mode";
    private static final String KEY_SYSTEM = "system_brightness";
    private static final String KEY_NIGHT = "night_brightness";
    private static final String KEY_BOOT = "boot_autostart";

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

        // 启动：开机自启开关
        content.addView(sectionTitle("启动"), matchWrap());
        LinearLayout bootRow = new LinearLayout(this);
        bootRow.setOrientation(LinearLayout.HORIZONTAL);
        bootRow.setGravity(Gravity.CENTER_VERTICAL);
        bootRow.setPadding(dp(24), dp(14), dp(24), dp(14));
        bootRow.setMinimumHeight(dp(68));
        bootRow.setBackground(glassRow(false));

        TextView bootLabel = new TextView(this);
        bootLabel.setText("开机自启");
        bootLabel.setTextColor(COLOR_TEXT);
        bootLabel.setTextSize(20);
        bootLabel.setFocusable(false);

        final Switch bootSwitch = new Switch(this);
        bootSwitch.setId(View.generateViewId());
        bootSwitch.setShowText(false);
        bootSwitch.setChecked(prefs.getBoolean(KEY_BOOT, true));
        bootSwitch.setFocusable(true);
        bootSwitch.setFocusableInTouchMode(true);
        // 电视上默认 Switch 太小，放大并提高轨道对比度
        bootSwitch.setScaleX(1.5f);
        bootSwitch.setScaleY(1.5f);
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{}
        };
        bootSwitch.setThumbTintList(new ColorStateList(states,
                new int[]{0xFFF7F4EE, 0xFF9AA3AE}));
        bootSwitch.setTrackTintList(new ColorStateList(states,
                new int[]{0x99F2C879, 0x4DFFFFFF}));
        bootSwitch.setOnFocusChangeListener((v, hasFocus) -> {
            bootRow.setBackground(glassRow(hasFocus));
            bootLabel.setTextColor(hasFocus ? COLOR_AMBER : COLOR_TEXT);
        });
        bootSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.edit().putBoolean(KEY_BOOT, isChecked).apply());

        bootRow.addView(bootLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bootRow.addView(bootSwitch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams bootRowLp = matchWrap();
        bootRowLp.topMargin = dp(10);
        content.addView(bootRow, bootRowLp);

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

        // 焦点路径：返回 → 开机自启 → 恢复标准
        backButton.setNextFocusDownId(bootSwitch.getId());
        bootSwitch.setNextFocusUpId(backButton.getId());
        bootSwitch.setNextFocusDownId(restore.getId());
        restore.setNextFocusUpId(bootSwitch.getId());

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
        drawable.setStroke(dp(focused ? 3 : 1),
                focused ? COLOR_AMBER : 0x2EFFFFFF);
        return drawable;
    }

    private GradientDrawable glassRow(boolean focused) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColors(new int[]{
                focused ? 0x26FFFFFF : 0x08FFFFFF,
                focused ? 0x12FFFFFF : 0x04FFFFFF});
        drawable.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        drawable.setCornerRadius(dp(18));
        drawable.setStroke(dp(focused ? 2 : 1),
                focused ? COLOR_AMBER : 0x1AFFFFFF);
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
