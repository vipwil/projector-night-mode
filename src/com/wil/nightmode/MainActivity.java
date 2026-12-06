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
 *   - 夜间亮度 10–100%：在系统亮度上叠加遮罩后的最终亮度
 *   - 还原系统亮度：一键把夜间亮度设为 100%（关闭遮罩）
 *
 * 渐进式披露：焦点所在的滑杆/按钮下方显示一行对应说明，
 * 说明区域始终占位，显示/隐藏时不改变布局尺寸。
 */
public class MainActivity extends Activity {

    static final String PREFS = "night_mode";
    static final String KEY_SYSTEM = "system_brightness"; // 1-10
    static final String KEY_NIGHT = "night_brightness";   // 10-100

    private static final int NIGHT_MIN = 10;
    private static final int NIGHT_MAX = 100;

    private static final int COLOR_TEXT = 0xFFF7F4EE;
    private static final int COLOR_TEXT_DIM = 0xFF9AA3AE;
    private static final int COLOR_HINT = 0xFFB8C2CC;
    private static final int COLOR_AMBER = 0xFFF2C879;

    private SharedPreferences prefs;
    private FocusSeekBar systemBar;
    private FocusSeekBar nightBar;
    private TextView systemValue;
    private TextView nightValue;
    private TextView systemLabel;
    private TextView nightLabel;
    private TextView systemHint;
    private TextView nightHint;
    private TextView resetHint;
    private LinearLayout systemRow;
    private LinearLayout nightRow;
    private Button resetButton;
    private LinearLayout heroCard;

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

        TextView title = new TextView(this);
        title.setText("夜间模式");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(28);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        content.addView(title, matchWrap());

        content.addView(new Space(this), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 固定大小的玻璃卡
        heroCard = new LinearLayout(this);
        heroCard.setOrientation(LinearLayout.VERTICAL);
        heroCard.setPadding(dp(32), dp(28), dp(32), dp(26));
        heroCard.setBackground(glassCard());
        heroCard.setElevation(dp(12));

        // 系统亮度行
        systemRow = new LinearLayout(this);
        systemRow.setOrientation(LinearLayout.VERTICAL);
        systemRow.setPadding(dp(18), dp(14), dp(18), dp(8));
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
            systemHint.setVisibility(hasFocus ? View.VISIBLE : View.INVISIBLE);
            if (hasFocus) {
                applyRowFocus(nightRow, nightBar, nightLabel, nightValue, false);
                nightHint.setVisibility(View.INVISIBLE);
                resetHint.setVisibility(View.INVISIBLE);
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

        systemHint = makeHint("投影仪的系统原生亮度调节");
        systemRow.addView(systemHint, matchWrap());
        heroCard.addView(systemRow, matchWrap());

        // 夜间亮度行
        nightRow = new LinearLayout(this);
        nightRow.setOrientation(LinearLayout.VERTICAL);
        nightRow.setPadding(dp(18), dp(14), dp(18), dp(8));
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
        nightBar.setMin(NIGHT_MIN);
        nightBar.setMax(NIGHT_MAX);
        nightBar.setKeyProgressIncrement(5);
        styleSeekBar(nightBar);
        nightBar.setOnFocusChangeListener((v, hasFocus) -> {
            applyRowFocus(nightRow, nightBar, nightLabel, nightValue, hasFocus);
            nightHint.setVisibility(hasFocus ? View.VISIBLE : View.INVISIBLE);
            if (hasFocus) {
                applyRowFocus(systemRow, systemBar, systemLabel, systemValue, false);
                systemHint.setVisibility(View.INVISIBLE);
                resetHint.setVisibility(View.INVISIBLE);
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

        nightHint = makeHint("在系统亮度上叠加遮罩，进一步降低亮度");
        nightRow.addView(nightHint, matchWrap());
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
            resetHint.setVisibility(hasFocus ? View.VISIBLE : View.INVISIBLE);
            if (hasFocus) {
                systemHint.setVisibility(View.INVISIBLE);
                nightHint.setVisibility(View.INVISIBLE);
            }
        });
        resetButton.setOnClickListener(v -> resetToSystemBrightness());
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        resetLp.gravity = Gravity.CENTER_HORIZONTAL;
        resetLp.topMargin = dp(18);
        heroCard.addView(resetButton, resetLp);

        resetHint = makeHint("一键还原为仅系统亮度调节");
        resetHint.setGravity(Gravity.CENTER);
        heroCard.addView(resetHint, matchWrap());

        // 焦点路径：系统亮度 → 夜间亮度 → 还原按钮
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
     * 不做缩放，避免左右描边被裁切。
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

    /** 焦点说明小字，默认隐藏但占位，避免布局跳动 */
    private TextView makeHint(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_HINT);
        tv.setTextSize(14);
        tv.setPadding(0, dp(6), 0, 0);
        tv.setFocusable(false);
        tv.setVisibility(View.INVISIBLE);
        return tv;
    }

    /** 从偏好恢复两个滑杆的显示 */
    private void refreshFromPrefs() {
        int system = Math.max(1, Math.min(10, prefs.getInt(KEY_SYSTEM, 1)));
        int night = Math.max(NIGHT_MIN, Math.min(NIGHT_MAX, prefs.getInt(KEY_NIGHT, 100)));
        systemBar.setProgress(system);
        systemValue.setText(system + " / 10");
        nightBar.setProgress(night);
        nightValue.setText(night + "%");
        updateResetButton();
    }

    /** 夜间亮度 100% 时按钮置灰 */
    private void updateResetButton() {
        int night = prefs.getInt(KEY_NIGHT, 100);
        boolean restored = night >= NIGHT_MAX;
        resetButton.setEnabled(!restored);
        resetButton.setAlpha(restored ? 0.4f : 1f);
        resetButton.setText(restored ? "已还原系统亮度" : "还原系统亮度");
    }

    /** 一键关闭遮罩：夜间亮度设为 100%，系统亮度不变 */
    private void resetToSystemBrightness() {
        prefs.edit().putInt(KEY_NIGHT, NIGHT_MAX).apply();
        nightBar.setProgress(NIGHT_MAX);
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
