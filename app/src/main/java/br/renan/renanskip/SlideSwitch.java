package br.renan.renanskip;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Switch;

/**
 * Controle principal: trilho com um polegar que desliza para ligar ou desligar. Tocar também alterna
 * (o polegar faz o caminho inteiro, ensinando o gesto). Enquanto desligado, um brilho corre pelo rótulo;
 * ligado e saudável, os chevrons dão um empurrão de tempos em tempos.
 */
final class SlideSwitch extends android.view.View {
    interface Listener { void onChange(boolean on); }

    private static final String OFF = "Deslize para ligar", ON = "Deslize para desligar";

    private final Ui ui;
    private final Chevrons chev = new Chevrons();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final Ui.Loop loop = new Ui.Loop(this, 2200, 1000);
    private final int slop;
    private LinearGradient shine;
    private Listener listener;
    private boolean on, alive, dragging;
    private float pos, pressed, downX, downY, downPos;
    private ValueAnimator settle, press;

    SlideSwitch(Ui ui) {
        super(ui.context);
        this.ui = ui;
        slop = ViewConfiguration.get(ui.context).getScaledTouchSlop();
        tp.setTextSize(ui.dp(15));
        tp.setTypeface(ui.face(500));
        tp.setTextAlign(Paint.Align.CENTER);
        setFocusable(true);
        setClickable(true);
        setContentDescription(OFF);
        loops();
    }

    void setListener(Listener l) { listener = l; }

    /** Sincroniza com o estado real sem avisar o ouvinte. */
    void setOn(boolean v) {
        if (v != on) apply(v);
    }

    /** Ligado e com o serviço de pé: os chevrons do polegar ganham o empurrão periódico. */
    void setAlive(boolean v) {
        alive = v;
        loops();
    }

    private void commit(boolean v) {
        boolean changed = v != on;
        apply(v);
        if (changed) {
            Ui.haptic(this, true);
            if (listener != null) listener.onChange(on);
        }
    }

    private void apply(boolean v) {
        on = v;
        setContentDescription(on ? ON : OFF);
        if (isLaidOut()) settle();
        else pos = on ? 1 : 0; // antes de aparecer não há o que animar
        loops();
    }

    /** Leva o polegar de onde estiver até a ponta do estado atual. */
    private void settle() { settle = Ui.animate(this, settle, pos, on ? 1 : 0, 420, Ui.OUT, v -> pos = v); }

    /** Brilho no rótulo enquanto desligado; empurrão nos chevrons enquanto ligado e de pé. */
    private void loops() { loop.want(!on || alive); }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        loop.visible(visible);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        shine = new LinearGradient(0, 0, w * .6f, 0, new int[]{ui.muted, ui.ink, ui.muted}, new float[]{.3f, .5f, .7f}, Shader.TileMode.CLAMP);
    }

    private float travel() { return getWidth() - getHeight(); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = h / 2f, pad = ui.dp(5), td = h - 2 * pad, sw = ui.hairline;
        float tx = pad + travel() * pos;

        p.setStyle(Paint.Style.FILL);
        p.setColor(ui.surface);
        c.drawRoundRect(0, 0, w, h, rad, rad, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sw);
        p.setColor(ui.line);
        c.drawRoundRect(sw / 2, sw / 2, w - sw / 2, h - sw / 2, rad, rad, p);

        // preenchimento: acompanha o polegar e aparece aos poucos no começo do caminho
        p.setStyle(Paint.Style.FILL);
        if (pos > 0) {
            p.setColor(Ui.alpha(ui.fill, pos * 4));
            c.drawRoundRect(0, 0, tx + td + pad, h, rad, rad, p);
        }

        float base = h / 2f - (tp.ascent() + tp.descent()) / 2f;
        float offAlpha = 1 - pos * 2.5f, onAlpha = (pos - .6f) * 2.5f;
        if (offAlpha > 0) {
            if (loop.t > 0) { // o brilho atravessa o rótulo a cada passada do laço
                matrix.setTranslate(w * (-.6f + 1.6f * loop.t), 0);
                shine.setLocalMatrix(matrix);
                tp.setShader(shine);
            }
            tp.setColor(ui.muted);
            tp.setAlpha(Math.round(255 * Math.min(1, offAlpha)));
            c.drawText(OFF, (w + h) / 2f - pad, base, tp);
            tp.setShader(null);
        }
        if (onAlpha > 0) {
            tp.setColor(Ui.alpha(ui.fillInk, onAlpha));
            c.drawText(ON, (w - h) / 2f + pad, base, tp);
        }

        float cx = tx + td / 2f, cy = h / 2f, r = td / 2f * (1 - .06f * pressed);
        p.setColor(Ui.mix(ui.ink, ui.fillInk, pos));
        c.drawCircle(cx, cy, r, p);
        float g = r * 1.2f; // lado do desenho dos chevrons
        chev.color(Ui.mix(ui.bg, ui.fill, pos));
        chev.shift(nudge((loop.t - .1f) / .9f), nudge(loop.t / .9f)); // o de trás sai um instante depois
        chev.setBounds(Math.round(cx - g / 2), Math.round(cy - g / 2), Math.round(cx + g / 2), Math.round(cy + g / 2));
        chev.draw(c);
    }

    /** Empurrão de um chevron ao longo da passada (x de 0 a 1): vai rápido, volta devagar. */
    private float nudge(float x) {
        if (!on || x <= 0 || x >= 1) return 0;
        return .07f * Ui.IN_OUT.getInterpolation(x < .43f ? x / .43f : (1 - x) / .57f);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                downPos = pos;
                dragging = false;
                pressTo(1);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getX() - downX;
                if (!dragging && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(e.getY() - downY)) {
                    dragging = true;
                    if (settle != null) settle.cancel();
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragging) {
                    float before = pos;
                    pos = Math.max(0, Math.min(1, downPos + dx / travel()));
                    if ((before < .5f) != (pos < .5f)) Ui.haptic(this, false);
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
                pressTo(0);
                if (dragging) commit(pos > .5f); else performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressTo(0);
                settle();
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    @Override public boolean performClick() {
        super.performClick();
        commit(!on);
        return true;
    }

    private void pressTo(float target) {
        press = Ui.animate(this, press, pressed, target, target > 0 ? 120 : 220, Ui.OUT, v -> pressed = v);
    }

    @Override public CharSequence getAccessibilityClassName() { return Switch.class.getName(); }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCheckable(true);
        info.setChecked(on);
    }
}
