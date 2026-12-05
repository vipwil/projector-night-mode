package com.wil.nightmode;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 主界面（左右两栏）：
 *   左栏：模式选择（标准 / 夜间 / 自定义）
 *   右栏：亮度滑杆 + RGB 三路微调
 *
 * 亮度语义：100% = 不压暗（最亮），0% = 最暗（80% 黑色遮罩）。
 * RGB 与亮度都可以独立调节；改 RGB 会自动进入「自定义」。
 *
 * 焦点样式：金色描边 + 背景变亮 + 行首 ▶；● 表示当前生效模式。
 */
public class MainActivity extends Activity {

    private static final String PREFS = "night_mode";
    static final String KEY_MODE = "mode";          // 0=标准 1=夜间 2=自定义
    static final String KEY_R = "rgb_r";
    static final String KEY_G = "rgb_g";
    static final String KEY_B = "rgb_b";
    static final String KEY_BRIGHTNESS = "brightness"; // 0-100

    static final int MODE_STANDARD = 0;
    static final int MODE_NIGHT = 1;
    static final int MODE_CUSTOM = 2;

    /** 界面配色 */
    private static final int COLOR_BG = Color.parseColor("#0B0F14");
    private static final int COLOR_ROW = Color.parseColor("#141C26");
    private static final int COLOR_ROW_FOCUS = Color.parseColor("#223142");
    private static final int COLOR_STROKE = Color.parseColor("#263443");
    private static final int COLOR_GOLD = Color.parseColor("#F5C86B");
    private static final int COLOR_TEXT = Color.WHITE;
    private static final int COLOR_TEXT_DIM = Color.parseColor("#9AA7B4");

    /** RGB 三个通道对应的偏好键与显示名 */
    private static final String[] RGB_KEYS = {KEY_R, KEY_G, KEY_B};
    private static final String[] RGB_NAMES = {"R", "G", "B"};

    private SharedPreferences prefs;
    private TextView statusText;
    private TextView brightnessLabel;
    private SeekBar brightnessBar;
    private final SeekBar[] rgbBars = new SeekBar[3];
    private final TextView[] rgbLabels = new TextView[3];
    /** 模式按钮 -> 原始文案，用于刷新箭头和选中标记 */
    private final Map<Button, String> modeButtons = new LinkedHashMap<>();

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable applyRunnable = this::sendApply;
    private final Runnable brightnessRunnable = this::sendBrightness;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        setContentView(buildLayout());
        refreshAllUi();

        // 打开界面时按保存的状态重新应用一次，保证硬件与服务一致
        sendApply();

        // 默认把焦点放在当前模式上
        Button focus = findModeButton(prefs.getInt(KEY_MODE, MODE_STANDARD));
        if (focus != null) {
            focus.requestFocus();
        }
    }

    /** 构建左右两栏界面 */
    private View buildLayout() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(COLOR_BG);
        scroll.setFillViewport(true);
        scroll.setFocusable(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(48), dp(28), dp(48), dp(28));

        // 顶部：标题 + 状态
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("夜间模式");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(32);
        title.setTypeface(null, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        statusText = new TextView(this);
        statusText.setTextColor(COLOR_TEXT_DIM);
        statusText.setTextSize(16);
        statusText.setGravity(Gravity.END);
        header.addView(statusText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(header, lpMatchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("模式控制硬件，亮度与 RGB 可独立微调");
        subtitle.setTextColor(COLOR_TEXT_DIM);
        subtitle.setTextSize(14);
        subtitle.setPadding(0, dp(6), 0, dp(4));
        root.addView(subtitle, lpMatchWrap());

        // 左右两栏
        LinearLayout columns = new LinearLayout(this);
        columns.setOrientation(LinearLayout.HORIZONTAL);
        columns.setBaselineAligned(false);
        columns.setWeightSum(1f);

        // 左栏：模式
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(sectionTitle("模式"), lpMatchWrap());
        modeButtons.clear();
        left.addView(createModeButton(MODE_STANDARD, "标准"), lpRow());
        left.addView(createModeButton(MODE_NIGHT, "夜间"), lpRow());
        left.addView(createModeButton(MODE_CUSTOM, "自定义"), lpRow());
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0.38f);
        columns.addView(left, leftLp);

        // 右栏：亮度 + RGB
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.addView(sectionTitle("亮度（100% = 最亮）"), lpMatchWrap());
        buildBrightnessRow(right);
        right.addView(sectionTitle("RGB 微调（0-10，改动后进入自定义）"), lpMatchWrap());
        buildRgbRow(right, 0);
        buildRgbRow(right, 1);
        buildRgbRow(right, 2);
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0.62f);
        rightLp.leftMargin = dp(40);
        columns.addView(right, rightLp);

        root.addView(columns, lpMatchWrap());

        TextView hint = new TextView(this);
        hint.setText("遥控：左右切栏，上下选择，左右调节，确定键应用");
        hint.setTextColor(COLOR_TEXT_DIM);
        hint.setTextSize(13);
        hint.setPadding(0, dp(20), 0, 0);
        root.addView(hint, lpMatchWrap());

        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    /** 创建模式按钮，绑定焦点高亮与点击 */
    private Button createModeButton(int modeId, String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(22);
        button.setTextColor(COLOR_TEXT);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(80));
        button.setPadding(dp(16), dp(10), dp(16), dp(10));
        button.setFocusable(true);
        button.setBackground(rowBackground(false));
        button.setTag(modeId);
        button.setOnClickListener(v -> selectMode(modeId));
        button.setOnFocusChangeListener((v, hasFocus) -> {
            v.setBackground(rowBackground(hasFocus));
            updateModeButtonTexts();
        });
        modeButtons.put(button, label);
        return button;
    }

    /** 亮度滑杆行 */
    private void buildBrightnessRow(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(8), dp(16), dp(8));
        row.setBackground(rowBackground(false));

        brightnessLabel = new TextView(this);
        brightnessLabel.setTextColor(COLOR_TEXT);
        brightnessLabel.setTextSize(18);
        brightnessLabel.setWidth(dp(110));

        brightnessBar = new SeekBar(this);
        brightnessBar.setMax(100);
        brightnessBar.setProgress(prefs.getInt(KEY_BRIGHTNESS, 100));
        brightnessBar.setFocusable(true);
        brightnessBar.setOnFocusChangeListener((v, hasFocus) -> {
            row.setBackground(rowBackground(hasFocus));
            brightnessLabel.setTextColor(hasFocus ? COLOR_GOLD : COLOR_TEXT);
        });
        brightnessBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                // 亮度独立保存，不改变当前模式
                prefs.edit().putInt(KEY_BRIGHTNESS, progress).apply();
                brightnessLabel.setText(progress + "%");
                updateStatus();
                scheduleBrightness();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                // 无需处理
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                // 无需处理
            }
        });

        row.addView(brightnessLabel, new LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(brightnessBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row, lpRow());
    }

    /** 构建一路 RGB 滑杆 */
    private void buildRgbRow(LinearLayout parent, final int index) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(8), dp(16), dp(8));
        row.setBackground(rowBackground(false));

        final TextView label = new TextView(this);
        label.setTextColor(COLOR_TEXT);
        label.setTextSize(18);

        final SeekBar bar = new SeekBar(this);
        bar.setMax(10);
        bar.setProgress(prefs.getInt(RGB_KEYS[index], 10));
        bar.setFocusable(true);
        bar.setOnFocusChangeListener((v, hasFocus) -> {
            row.setBackground(rowBackground(hasFocus));
            label.setTextColor(hasFocus ? COLOR_GOLD : COLOR_TEXT);
        });
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                // 手动调 RGB 后自动进入自定义模式
                prefs.edit()
                        .putInt(RGB_KEYS[index], progress)
                        .putInt(KEY_MODE, MODE_CUSTOM)
                        .apply();
                label.setText(RGB_NAMES[index] + "  " + progress);
                updateModeButtonTexts();
                updateStatus();
                scheduleApply();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                // 无需处理
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                // 无需处理
            }
        });

        row.addView(label, new LinearLayout.LayoutParams(dp(80), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(bar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row, lpRow());

        rgbBars[index] = bar;
        rgbLabels[index] = label;
    }

    /** 选择模式 */
    private void selectMode(int mode) {
        if (mode == MODE_STANDARD) {
            prefs.edit()
                    .putInt(KEY_MODE, MODE_STANDARD)
                    .putInt(KEY_R, 10).putInt(KEY_G, 10).putInt(KEY_B, 10)
                    .putInt(KEY_BRIGHTNESS, 100)
                    .apply();
        } else if (mode == MODE_NIGHT) {
            prefs.edit()
                    .putInt(KEY_MODE, MODE_NIGHT)
                    .putInt(KEY_R, 10).putInt(KEY_G, 5).putInt(KEY_B, 10)
                    .putInt(KEY_BRIGHTNESS, 70)
                    .apply();
        } else {
            // 自定义：保留当前 RGB 与亮度
            prefs.edit().putInt(KEY_MODE, MODE_CUSTOM).apply();
        }
        refreshAllUi();
        sendApply();
    }

    /** 刷新所有控件 */
    private void refreshAllUi() {
        updateStatus();
        updateModeButtonTexts();

        for (int i = 0; i < 3; i++) {
            int value = prefs.getInt(RGB_KEYS[i], 10);
            rgbBars[i].setProgress(value);
            rgbLabels[i].setText(RGB_NAMES[i] + "  " + value);
        }

        int brightness = prefs.getInt(KEY_BRIGHTNESS, 100);
        brightnessBar.setProgress(brightness);
        brightnessLabel.setText(brightness + "%");
    }

    /** 状态行 */
    private void updateStatus() {
        int mode = prefs.getInt(KEY_MODE, MODE_STANDARD);
        String name = mode == MODE_STANDARD ? "标准" : mode == MODE_NIGHT ? "夜间" : "自定义";
        int brightness = prefs.getInt(KEY_BRIGHTNESS, 100);
        statusText.setText("当前：" + name + " · 亮度 " + brightness + "%");
    }

    /** 模式按钮文案：▶ 焦点，● 当前模式 */
    private void updateModeButtonTexts() {
        int current = prefs.getInt(KEY_MODE, MODE_STANDARD);
        for (Map.Entry<Button, String> entry : modeButtons.entrySet()) {
            Button button = entry.getKey();
            int id = (int) button.getTag();
            String prefix = "";
            if (button.hasFocus()) {
                prefix += "▶ ";
            }
            if (id == current) {
                prefix += "● ";
            }
            button.setText(prefix + entry.getValue());
        }
    }

    /** 查找某个模式的按钮 */
    private Button findModeButton(int mode) {
        for (Button button : modeButtons.keySet()) {
            if ((int) button.getTag() == mode) {
                return button;
            }
        }
        return null;
    }

    /** 普通/焦点背景：焦点时金色描边 + 更亮底色 */
    private GradientDrawable rowBackground(boolean focused) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(focused ? COLOR_ROW_FOCUS : COLOR_ROW);
        drawable.setCornerRadius(dp(12));
        drawable.setStroke(dp(focused ? 3 : 1), focused ? COLOR_GOLD : COLOR_STROKE);
        return drawable;
    }

    /** RGB 改动 250ms 防抖 */
    private void scheduleApply() {
        uiHandler.removeCallbacks(applyRunnable);
        uiHandler.postDelayed(applyRunnable, 250);
    }

    /** 亮度改动 120ms 防抖 */
    private void scheduleBrightness() {
        uiHandler.removeCallbacks(brightnessRunnable);
        uiHandler.postDelayed(brightnessRunnable, 120);
    }

    /** 通知服务按偏好应用完整状态 */
    private void sendApply() {
        Intent intent = new Intent(this, NightModeService.class)
                .setAction(NightModeService.ACTION_APPLY);
        startForegroundService(intent);
    }

    /** 只更新亮度 */
    private void sendBrightness() {
        Intent intent = new Intent(this, NightModeService.class)
                .setAction(NightModeService.ACTION_SET_BRIGHTNESS)
                .putExtra(NightModeService.EXTRA_BRIGHTNESS, prefs.getInt(KEY_BRIGHTNESS, 100));
        startForegroundService(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAllUi();
    }

    /** dp 转像素 */
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** 分区标题 */
    private TextView sectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_TEXT_DIM);
        tv.setTextSize(14);
        tv.setPadding(0, dp(20), 0, dp(8));
        return tv;
    }

    /** MATCH_PARENT x WRAP_CONTENT */
    private LinearLayout.LayoutParams lpMatchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** 带顶部间距的整行 */
    private LinearLayout.LayoutParams lpRow() {
        LinearLayout.LayoutParams lp = lpMatchWrap();
        lp.topMargin = dp(8);
        return lp;
    }
}
