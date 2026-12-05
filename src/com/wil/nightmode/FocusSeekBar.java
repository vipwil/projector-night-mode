package com.wil.nightmode;

import android.content.Context;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.widget.SeekBar;

/**
 * 只处理左右键调值的 SeekBar。
 *
 * 上/下键返回 false，交给系统焦点导航，
 * 这样滑杆不会“困住”遥控焦点——这是之前交互问题的根源。
 */
public class FocusSeekBar extends SeekBar {

    public FocusSeekBar(Context context) {
        super(context);
    }

    public FocusSeekBar(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public FocusSeekBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            return false;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            return false;
        }
        return super.onKeyUp(keyCode, event);
    }
}
