package br.renan.renanskip;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Switch;

import java.util.function.Consumer;

/** Interruptor pequeno das preferências: o botão desliza e o trilho troca de cor junto. */
final class Toggle extends View {
    private final Ui ui;
    private final Consumer<Boolean> onChange;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean on;
    private float pos;
    private ValueAnimator anim;

    Toggle(Ui ui, boolean on, Consumer<Boolean> onChange) {
        super(ui.context);
        this.ui = ui;
        this.on = on;
        this.onChange = onChange;
        pos = on ? 1 : 0;
        setFocusable(true);
        setOnClickListener(v -> toggle());
    }

    void toggle() {
        on = !on;
        Ui.haptic(this, false);
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(pos, on ? 1 : 0);
        anim.setDuration(260);
        anim.setInterpolator(Ui.OUT);
        anim.addUpdateListener(a -> { pos = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
        onChange.accept(on);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), r = h / 2f, sw = Math.max(1, ui.dp(1)), tr = r - ui.dp(4);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Ui.mix(ui.surface2, ui.fill, pos));
        c.drawRoundRect(0, 0, w, h, r, r, p);
        if (pos < 1) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sw);
            p.setColor(Ui.alpha(ui.line, 1 - pos));
            c.drawRoundRect(sw / 2, sw / 2, w - sw / 2, h - sw / 2, r, r, p);
            p.setStyle(Paint.Style.FILL);
        }
        p.setColor(Ui.mix(ui.muted, ui.fillInk, pos));
        c.drawCircle(r + (w - h) * pos, r, tr, p);
    }

    @Override public CharSequence getAccessibilityClassName() { return Switch.class.getName(); }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCheckable(true);
        info.setChecked(on);
    }
}
