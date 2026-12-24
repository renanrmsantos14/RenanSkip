package br.renan.renanskip;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Marca do app: dois chevrons, o de trás mais apagado. Em código para aceitar cor e deslocamento animados. */
final class Chevrons extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private int back, front;
    private float backShift, frontShift, fade = 1;

    Chevrons(int back, int front) {
        this.back = back;
        this.front = front;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    /** Uma cor só: o chevron de trás sai com 45% dela. */
    void color(int c) { colors(Ui.alpha(c, .45f * (c >>> 24) / 255f), c); }

    void colors(int back, int front) {
        this.back = back;
        this.front = front;
        invalidateSelf();
    }

    /** Deslocamento horizontal de cada chevron, em fração da largura (o "empurrão" para a frente). */
    void shift(float back, float front) {
        backShift = back;
        frontShift = front;
        invalidateSelf();
    }

    void fade(float f) {
        fade = f;
        invalidateSelf();
    }

    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        float s = b.width() / 100f;
        p.setStrokeWidth(10 * s);
        chevron(c, b, s, 31 + backShift * 100, back);
        chevron(c, b, s, 51 + frontShift * 100, front);
    }

    private void chevron(Canvas c, Rect b, float s, float x, int color) {
        path.rewind();
        path.moveTo(b.left + x * s, b.top + 32 * s);
        path.lineTo(b.left + (x + 18) * s, b.top + 50 * s);
        path.lineTo(b.left + x * s, b.top + 68 * s);
        p.setColor(Ui.alpha(color, fade * (color >>> 24) / 255f));
        c.drawPath(path, p);
    }

    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter f) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
