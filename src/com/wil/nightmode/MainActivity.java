package com.wil.nightmode;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.TransitionDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 主界面：
 *   - 系统亮度 1–10：投影仪自己的硬件亮度
 *   - 夜间亮度 0–100%：在系统亮度上叠加遮罩后的最终亮度
 *   - 还原系统亮度：一键把夜间亮度设为 100%（关闭遮罩）
 *
 * 焦点只作用于“当前行”：该行背景变亮 + 琥珀描边 + 轻微上浮，
 * 卡片本身保持固定大小，不会随焦点移动放大缩小。
 */
public class MainActivity extends Activity {

    static final String PREFS = "night_mode";
    static final String KEY_SYSTEM = "system_brightness"; // 1-10
    static final String KEY_NIGHT = "night_brightness";   // 0-100

    private static final int COLOR_TEXT = 0xFFF7F4EE;
    private static final int COLOR_TEXT_DIM = 0xFF9AA3AE;
    private static final int COLOR_AMBER = 0xFFF2C879;

    private SharedPreferences prefs;
    private FocusSeekBar systemBar;
    private FocusSeekBar nightBar;
    private TextView systemValue;
    private TextView nightValue;
    private TextView systemLabel;
    private TextView nightLabel;
    private LinearLayout systemRow;
    private LinearLayout nightRow;
    private Button resetButton;
    private LinearLayout heroCard;
    private Button settingsButton;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable sendRunnable = this::sendApply;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        setContentView(buildLayout());
        refreshFromPrefs();
        sendApply();
        nightBar.requestFocus();
    }

    /** 构建主界面 */
    private View buildLayout() {
        FrameLayout root = new FrameLayout(this);
        root.addView(new GlassBackgroundView(this),
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(48), dp(36), dp(48), dp(36));
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // 顶栏
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("夜间模式");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(28);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        top.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        settingsButton = new Button(this);
        settingsButton.setId(View.generateViewId());
        settingsButton.setText("设置");
        settingsButton.setTextSize(18);
        settingsButton.setTextColor(COLOR_TEXT);
        settingsButton.setAllCaps(false);
        settingsButton.setMinHeight(dp(52));
        settingsButton.setPadding(dp(28), dp(8), dp(28), dp(8));
        settingsButton.setBackground(glassPill(false));
        settingsButton.setFocusable(true);
        settingsButton.setFocusableInTouchMode(true);
        settingsButton.setOnFocusChangeListener((v, hasFocus) -> {
            v.setBackground(glassPill(hasFocus));
            v.animate().scaleX(hasFocus ? 1.04f : 1f)
                    .scaleY(hasFocus ? 1.04f : 1f)
                    .setDuration(140).start();
        });
        settingsButton.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SettingsActivity.class)));
        top.addView(settingsButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(top, matchWrap());

        content.addView(new Space(this), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 固定大小的玻璃卡
        heroCard = new LinearLayout(this);
        heroCard.setOrientation(LinearLayout.VERTICAL);
        heroCard.setPadding(dp(32), dp(30), dp(32), dp(28));
        heroCard.setBackground(glassCard());
        heroCard.setElevation(dp(12));

        // 系统亮度行
        systemRow = new LinearLayout(this);
        systemRow.setOrientation(LinearLayout.VERTICAL);
        systemRow.setPadding(dp(18), dp(14), dp(18), dp(10));
        systemRow.setBackground(rowBg(false));

        LinearLayout systemHeader = new LinearLayout(this);
        systemHeader.setOrientation(LinearLayout.HORIZONTAL);
        systemHeader.setGravity(Gravity.CENTER_VERTICAL);
        systemLabel = makeLabel("系统亮度");
        systemValue = makeValue("1 / 10");
        systemHeader.addView(systemLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        systemHeader.addView(systemValue, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        systemRow.addView(systemHeader, matchWrap());

        systemBar = new FocusSeekBar(this);
        systemBar.setId(View.generateViewId());
        systemBar.setMin(1);
        systemBar.setMax(10);
        systemBar.setKeyProgressIncrement(1);
        styleSeekBar(systemBar);
        systemBar.setOnFocusChangeListener((v, hasFocus) -> {
            applyRowFocus(systemRow, systemBar, systemLabel, systemValue, hasFocus);
            if (hasFocus) {
                applyRowFocus(nightRow, nightBar, nightLabel, nightValue, false);
            }
        });
        systemBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                prefs.edit().putInt(KEY_SYSTEM, progress).apply();
                systemValue.setText(progress + " / 10");
                scheduleApply();
                updateResetButton();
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
        LinearLayout.LayoutParams systemBarLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        systemBarLp.topMargin = dp(8);
        systemRow.addView(systemBar, systemBarLp);
        heroCard.addView(systemRow, matchWrap());

        // 夜间亮度行
        nightRow = new LinearLayout(this);
        nightRow.setOrientation(LinearLayout.VERTICAL);
        nightRow.setPadding(dp(18), dp(14), dp(18), dp(10));
        nightRow.setBackground(rowBg(false));
        LinearLayout.LayoutParams nightRowLp = matchWrap();
        nightRowLp.topMargin = dp(14);

        LinearLayout nightHeader = new LinearLayout(this);
        nightHeader.setOrientation(LinearLayout.HORIZONTAL);
        nightHeader.setGravity(Gravity.CENTER_VERTICAL);
        nightLabel = makeLabel("夜间亮度");
        nightValue = makeValue("100%");
        nightHeader.addView(nightLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nightHeader.addView(nightValue, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        nightRow.addView(nightHeader, matchWrap());

        nightBar = new FocusSeekBar(this);
        nightBar.setId(View.generateViewId());
        nightBar.setMax(100);
        nightBar.setKeyProgressIncrement(5);
        styleSeekBar(nightBar);
        nightBar.setOnFocusChangeListener((v, hasFocus) -> {
            applyRowFocus(nightRow, nightBar, nightLabel, nightValue, hasFocus);
            if (hasFocus) {
                applyRowFocus(systemRow, systemBar, systemLabel, systemValue, false);
            }
        });
        nightBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                prefs.edit().putInt(KEY_NIGHT, progress).apply();
                nightValue.setText(progress + "%");
                updateResetButton();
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
        LinearLayout.LayoutParams nightBarLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nightBarLp.topMargin = dp(8);
        nightRow.addView(nightBar, nightBarLp);
        heroCard.addView(nightRow, nightRowLp);

        // 还原系统亮度按钮
        resetButton = new Button(this);
        resetButton.setId(View.generateViewId());
        resetButton.setText("还原系统亮度");
        resetButton.setTextSize(17);
        resetButton.setTextColor(COLOR_TEXT);
        resetButton.setAllCaps(false);
        resetButton.setMinHeight(dp(52));
        resetButton.setPadding(dp(28), dp(8), dp(28), dp(8));
        resetButton.setBackground(glassPill(false));
        resetButton.setFocusable(true);
        resetButton.setFocusableInTouchMode(true);
        resetButton.setOnFocusChangeListener((v, hasFocus) -> {
            v.setBackground(glassPill(hasFocus));
            v.animate().scaleX(hasFocus ? 1.03f : 1f)
                    .scaleY(hasFocus ? 1.03f : 1f)
                    .setDuration(140).start();
        });
        resetButton.setOnClickListener(v -> resetToSystemBrightness());
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        resetLp.gravity = Gravity.CENTER_HORIZONTAL;
        resetLp.topMargin = dp(20);
        heroCard.addView(resetButton, resetLp);

        // 焦点路径：设置 → 系统亮度 → 夜间亮度 → 还原按钮
        settingsButton.setNextFocusDownId(systemBar.getId());
        systemBar.setNextFocusUpId(settingsButton.getId());
        systemBar.setNextFocusDownId(nightBar.getId());
        nightBar.setNextFocusUpId(systemBar.getId());
        nightBar.setNextFocusDownId(resetButton.getId());
        resetButton.setNextFocusUpId(nightBar.getId());

        int heroWidth = Math.min(
                getResources().getDisplayMetrics().widthPixels - dp(96), dp(1000));
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                heroWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroLp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(heroCard, heroLp);

        content.addView(new Space(this), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        return root;
    }

    /**
     * 只高亮当前行：背景/描边交叉淡入淡出 + 滑杆透明度变化。
     *
     * 这里刻意不做缩放：行宽刚好铺满卡片内容区，缩放会把左右描边裁掉。
     * 淡入淡出同样能表达“选中变化”，且不会改变任何几何尺寸。
     */
    private void applyRowFocus(LinearLayout row, FocusSeekBar bar,
                               TextView label, TextView value, boolean focused) {
        if (row == null) {
            return;
        }
        TransitionDrawable transition = new TransitionDrawable(
                new Drawable[]{rowBg(!focused), rowBg(focused)});
        transition.setCrossFadeEnabled(true);
        row.setBackground(transition);
        transition.startTransition(140);

        bar.animate().alpha(focused ? 1f : 0.72f)
                .setDuration(140).start();
        label.setTextColor(focused ? COLOR_AMBER : COLOR_TEXT);
        value.setTextColor(focused ? COLOR_AMBER : COLOR_TEXT);
    }

    /** 统一的滑杆样式 */
    private void styleSeekBar(FocusSeekBar bar) {
        bar.setFocusable(true);
        bar.setFocusableInTouchMode(true);
        bar.setSplitTrack(false);
        bar.setProgressDrawable(getDrawable(R.drawable.slider_track));
        bar.setThumb(getDrawable(R.drawable.slider_thumb));
        bar.setBackgroundColor(Color.TRANSPARENT);
        bar.setPadding(dp(20), dp(8), dp(20), dp(8));
    }

    /** 标签样式 */
    private TextView makeLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_TEXT);
        tv.setTextSize(20);
        tv.setFocusable(false);
        return tv;
    }

    /** 数值样式 */
    private TextView makeValue(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_TEXT);
        tv.setTextSize(20);
        tv.setFocusable(false);
        return tv;
    }

    /** 从偏好恢复两个滑杆的显示 */
    private void refreshFromPrefs() {
        int system = Math.max(1, Math.min(10, prefs.getInt(KEY_SYSTEM, 1)));
        int night = Math.max(0, Math.min(100, prefs.getInt(KEY_NIGHT, 100)));
        systemBar.setProgress(system);
        systemValue.setText(system + " / 10");
        nightBar.setProgress(night);
        nightValue.setText(night + "%");
        updateResetButton();
    }

    /** 夜间亮度 100% 时按钮置灰 */
    private void updateResetButton() {
        int night = prefs.getInt(KEY_NIGHT, 100);
        boolean restored = night >= 100;
        resetButton.setEnabled(!restored);
        resetButton.setAlpha(restored ? 0.4f : 1f);
        resetButton.setText(restored ? "已还原系统亮度" : "还原系统亮度");
    }

    /** 一键关闭遮罩：夜间亮度设为 100%，系统亮度不变 */
    private void resetToSystemBrightness() {
        prefs.edit().putInt(KEY_NIGHT, 100).apply();
        nightBar.setProgress(100);
        nightValue.setText("100%");
        updateResetButton();
        sendApply();
        Toast.makeText(this, "已还原系统亮度", Toast.LENGTH_SHORT).show();
        nightBar.requestFocus();
    }

    /** 防抖后通知服务应用当前状态 */
    private void scheduleApply() {
        uiHandler.removeCallbacks(sendRunnable);
        uiHandler.postDelayed(sendRunnable, 150);
    }

    /** 通知服务应用系统亮度 + 夜间遮罩 */
    private void sendApply() {
        startForegroundService(new Intent(this, NightModeService.class)
                .setAction(NightModeService.ACTION_APPLY));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshFromPrefs();
        nightBar.requestFocus();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && nightBar != null) {
            nightBar.requestFocus();
        }
    }

    /** 固定大小的玻璃卡片背景 */
    private GradientDrawable glassCard() {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColors(new int[]{0x22FFFFFF, 0x0DFFFFFF});
        drawable.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        drawable.setCornerRadius(dp(28));
        drawable.setStroke(dp(1), 0x33FFFFFF);
        return drawable;
    }

    /** 行背景：只有当前行才亮起并描琥珀边 */
    private GradientDrawable rowBg(boolean focused) {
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

    /** 玻璃胶囊背景 */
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
