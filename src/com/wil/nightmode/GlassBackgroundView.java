package com.wil.nightmode;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

/**
 * 毛玻璃背景：
 *   - 深色底 + 琥珀 / 靛蓝 / 梅紫三团大光斑
 *   - 通过 RenderEffect 做背景模糊，形成投影仪光晕的感觉
 *
 * 只负责画背景，所有控件都浮在它上面。
 */
@SuppressLint("ViewConstructor")
public class GlassBackgroundView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GlassBackgroundView(Context context) {
        super(context);
        // RenderEffect 在硬件层上效果更好
        setLayerType(LAYER_TYPE_HARDWARE, null);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRenderEffect(RenderEffect.createBlurEffect(72f, 72f, Shader.TileMode.CLAMP));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            return;
        }

        // 深色底，避免纯黑死板
        canvas.drawColor(0xFF07090C);

        // 三团低透明度光斑，模糊后成为柔和的环境光
        drawBlob(canvas, w * 0.78f, h * 0.22f, w * 0.58f, 0x40F2C879);
        drawBlob(canvas, w * 0.16f, h * 0.78f, w * 0.55f, 0x3A3B4B8F);
        drawBlob(canvas, w * 0.52f, h * 0.92f, w * 0.42f, 0x222C1B3A);
    }

    /** 画一团径向渐变光斑 */
    private void drawBlob(Canvas canvas, float cx, float cy, float radius, int color) {
        paint.setShader(new RadialGradient(cx, cy, radius,
                new int[]{color, 0x00000000},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);
    }
}
