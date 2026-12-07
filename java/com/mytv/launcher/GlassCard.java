package com.mytv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

/**
 * Tile in vetro: la card e' davvero semitrasparente sopra lo sfondo, quindi
 * l'immagine si vede attraverso. Niente immagini di appoggio, solo disegno.
 */
public class GlassCard extends FrameLayout {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private float radius = 20f;
    private int accent = Color.WHITE;
    private int glassAlpha = 46;
    private boolean highlighted;

    public GlassCard(Context c) { this(c, null); }

    public GlassCard(Context c, AttributeSet a) {
        super(c, a);
        setWillNotDraw(false);
        edge.setStyle(Paint.Style.STROKE);
        fill.setStyle(Paint.Style.FILL);
        setOutlineProvider(new ViewOutlineProvider() {
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        setClipToOutline(true);
    }

    public void configure(float radiusPx, int glassAlpha, int accentArgb) {
        this.radius = radiusPx;
        this.glassAlpha = glassAlpha;
        this.accent = accentArgb;
        buildShader(getWidth(), getHeight());
        invalidateOutline();
        invalidate();
    }

    public void setHighlighted(boolean on) {
        if (highlighted != on) {
            highlighted = on;
            invalidate();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        buildShader(w, h);
    }

    private void buildShader(int w, int h) {
        if (w <= 0 || h <= 0) return;
        int top = Color.argb(Math.min(255, glassAlpha + 22), 255, 255, 255);
        int bottom = Color.argb(Math.max(0, glassAlpha - 18), 255, 255, 255);
        fill.setShader(new LinearGradient(0, 0, 0, h, top, bottom, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();

        if (w > 0 && h > 0) {
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, radius, radius, fill);
        }

        super.draw(canvas);

        if (w > 0 && h > 0) {
            float stroke = highlighted ? dp(2.5f) : dp(1f);
            edge.setStrokeWidth(stroke);
            edge.setColor(highlighted ? accent : Color.argb(70, 255, 255, 255));
            float inset = stroke / 2f;
            rect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(rect, radius, radius, edge);
        }
    }

    private float dp(float v) {
        return getResources().getDisplayMetrics().density * v;
    }
}
