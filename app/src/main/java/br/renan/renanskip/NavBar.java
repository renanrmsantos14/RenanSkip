package br.renan.renanskip;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.animation.LinearInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.IntConsumer;

/** Barra de abas flutuante: uma pílula com um indicador que estica e desliza até a aba escolhida. */
final class NavBar extends LinearLayout {
    private final Ui ui;
    private final TextView[] tabs;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int current;
    private float left, right;
    private ValueAnimator anim;

    NavBar(Ui ui, String[] labels, IntConsumer onTab) {
        super(ui.context);
        this.ui = ui;
        int pad = ui.dp(5);
        setPadding(pad, pad, pad, pad);
        setBackground(ui.outlined(ui.surface, 999));
        setElevation(ui.dp(10));
        setWillNotDraw(false);
        p.setColor(ui.surface2);
        tabs = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            TextView t = ui.text(labels[i], 13.5f, ui.muted, 500);
            t.setGravity(Gravity.CENTER);
            t.setPadding(ui.dp(18), 0, ui.dp(18), 0);
            t.setClickable(true);
            t.setFocusable(true);
            t.setOnClickListener(v -> onTab.accept(index));
            tabs[i] = t;
            addView(t, new LayoutParams(LayoutParams.WRAP_CONTENT, ui.dp(42)));
        }
    }

    void select(int index, boolean animate) {
        int from = current;
        current = index;
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setTextColor(i == index ? ui.ink : ui.muted);
            tabs[i].setSelected(i == index);
        }
        if (anim != null) anim.cancel();
        if (!animate || !Ui.motion() || !isLaidOut() || from == index) { snap(); return; }
        float l0 = left, r0 = right, l1 = tabs[index].getLeft(), r1 = tabs[index].getRight();
        boolean forward = l1 > l0;
        anim = ValueAnimator.ofFloat(0, 1);
        anim.setDuration(420);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> {
            // a borda da frente chega antes: o indicador estica e depois recolhe
            float t = (float) a.getAnimatedValue(), lead = Ui.OUT.getInterpolation(Math.min(1, t * 1.5f)), trail = Ui.OUT.getInterpolation(t);
            left = l0 + (l1 - l0) * (forward ? trail : lead);
            right = r0 + (r1 - r0) * (forward ? lead : trail);
            invalidate();
        });
        anim.start();
    }

    private void snap() {
        left = tabs[current].getLeft();
        right = tabs[current].getRight();
        invalidate();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (anim == null || !anim.isRunning()) snap();
    }

    @Override protected void onDraw(Canvas c) {
        float top = getPaddingTop(), bottom = getHeight() - getPaddingBottom(), rad = (bottom - top) / 2f;
        c.drawRoundRect(left, top, right, bottom, rad, rad, p);
    }
}
