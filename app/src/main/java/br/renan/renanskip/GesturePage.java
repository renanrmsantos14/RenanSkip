package br.renan.renanskip;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Aba Gesto: um player de mentira e a tecla de volume na tela, para treinar o toque duplo e ver quantos
 * milissegundos houve entre os toques. Usa o mesmo critério e a mesma vibração do serviço, mas não troca
 * a faixa de verdade nem mexe no volume do aparelho.
 */
final class GesturePage extends ScrollView {
    /** Segundo toque até aqui, fora da janela do duplo, é um duplo lento; depois disso é um toque novo. */
    static final long SLOW_MAX_MS = 1200;
    private static final int VOLUME_MAX = 15;
    private static final int IDLE = 0, GOOD = 1, SLOW = 2;
    private static final String HINT = "Toque 2× em até " + SkipService.DOUBLE_TAP_MS + " ms";

    private final Ui ui;
    private final Art art;
    private final Bar bar;
    private final Key plus, minus;
    private final LinearLayout track;
    private final TextView trackName, read;
    private final GradientDrawable readBg;
    private final Runnable idle = () -> read(HINT, IDLE);
    private int number = 4, volume = 8, volumeBefore = 8, lastDir;
    private long lastTap;

    GesturePage(Ui ui) {
        super(ui.context);
        this.ui = ui;
        setClipToPadding(false);
        setFillViewport(true);

        LinearLayout col = new LinearLayout(ui.context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(ui.dp(22), ui.dp(26), ui.dp(22), 0);
        addView(col);

        col.addView(ui.title("Experimente", 30));
        TextView sub = ui.text("Dois toques rápidos no + ou no −. Vale com as teclas do aparelho.", 14.5f, ui.muted, 400);
        sub.setLineSpacing(0, 1.3f);
        sub.setPadding(0, ui.dp(8), 0, 0);
        col.addView(sub);

        LinearLayout player = new LinearLayout(ui.context);
        player.setOrientation(LinearLayout.VERTICAL);
        player.setBackground(ui.outlined(ui.surface, 26));
        player.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(16));
        art = new Art();
        player.addView(art, new LinearLayout.LayoutParams(-1, 0, 1));
        track = new LinearLayout(ui.context);
        track.setOrientation(LinearLayout.VERTICAL);
        track.setPadding(0, ui.dp(12), 0, 0);
        trackName = ui.text(trackName(), 16, ui.ink, 600);
        track.addView(trackName);
        TextView queue = ui.text("Fila de teste", 12.5f, ui.muted, 400);
        queue.setPadding(0, ui.dp(3), 0, 0);
        track.addView(queue);
        player.addView(track);
        bar = new Bar();
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, ui.dp(4));
        bp.topMargin = ui.dp(12);
        player.addView(bar, bp);

        LinearLayout rocker = new LinearLayout(ui.context);
        rocker.setOrientation(LinearLayout.VERTICAL);
        rocker.setBackground(ui.outlined(ui.surface, 26));
        int edge = Math.max(1, ui.dp(1)); // as teclas ficam por dentro do contorno
        rocker.setPadding(edge, edge, edge, edge);
        plus = new Key(1, "Volume +");
        minus = new Key(-1, "Volume −");
        View split = new View(ui.context);
        split.setBackgroundColor(ui.line);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, edge);
        dp.setMargins(ui.dp(16), 0, ui.dp(16), 0);
        rocker.addView(plus, new LinearLayout.LayoutParams(-1, 0, 1));
        rocker.addView(split, dp);
        rocker.addView(minus, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout stage = new LinearLayout(ui.context);
        stage.addView(player, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ui.dp(76), -1);
        rp.leftMargin = ui.dp(14);
        stage.addView(rocker, rp);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, ui.dp(320));
        sp.topMargin = ui.dp(24);
        col.addView(stage, sp);

        read = ui.text(HINT, 14, ui.muted, 500);
        read.setGravity(Gravity.CENTER);
        readBg = ui.outlined(ui.surface, 16);
        read.setBackground(readBg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(48));
        lp.topMargin = ui.dp(16);
        col.addView(read, lp);
    }

    void inset(int bottom) { setPadding(0, 0, 0, bottom); }

    /** Um toque na tecla (da tela ou do aparelho): +1 aumenta, −1 diminui. */
    void key(int dir) {
        (dir > 0 ? plus : minus).flash();
        long now = SystemClock.uptimeMillis(), gap = now - lastTap;
        if (dir == lastDir && gap <= SkipService.DOUBLE_TAP_MS) {
            lastDir = 0;
            volume = volumeBefore; // como no serviço: o volume volta ao de antes do primeiro toque
            bar.set(volume);
            skip(dir, gap);
            return;
        }
        if (dir == lastDir && gap <= SLOW_MAX_MS) read("Devagar demais: " + gap + " ms", SLOW);
        volumeBefore = volume;
        volume = Math.max(0, Math.min(VOLUME_MAX, volume + dir));
        bar.set(volume);
        lastDir = dir;
        lastTap = now;
    }

    private void skip(int dir, long gap) {
        number = Math.max(1, number + dir);
        SkipService.vibrate(ui.context, dir > 0);
        art.shoot(dir);
        trackName.setText(trackName());
        if (Ui.motion()) { // a faixa nova entra pelo lado para onde se pulou
            track.setTranslationX(ui.dp(40) * dir);
            track.setAlpha(0);
            track.animate().translationX(0).alpha(1).setDuration(320).setInterpolator(Ui.OUT);
        }
        read((dir > 0 ? "Próxima ››" : "‹‹ Anterior") + " · " + gap + " ms", GOOD);
    }

    private String trackName() { return String.format("Faixa %02d", number); }

    private void read(String s, int kind) {
        removeCallbacks(idle);
        readBg.setColor(kind == GOOD ? ui.accentSoft : kind == SLOW ? ui.warnSoft : ui.surface);
        readBg.setStroke(Math.max(1, ui.dp(1)), kind == IDLE ? ui.line : Color.TRANSPARENT);
        read.setTypeface(ui.face(kind == GOOD ? 600 : 500));
        ui.swap(read, s, kind == GOOD ? ui.accent : kind == SLOW ? ui.warn : ui.muted);
        if (kind != IDLE) postDelayed(idle, 2600);
    }

    /** Capa do player: degradê da marca com os chevrons, que disparam para o lado na troca de faixa. */
    private final class Art extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Chevrons chev = new Chevrons(0, 0);
        private float t = 1;
        private int dir = 1;

        Art() {
            super(ui.context);
            chev.color(0xFF10130A);
        }

        void shoot(int d) {
            dir = d;
            if (!Ui.motion()) return;
            ValueAnimator a = ValueAnimator.ofFloat(0, 1);
            a.setDuration(520);
            a.addUpdateListener(x -> { t = (float) x.getAnimatedValue(); invalidate(); });
            a.start();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            p.setShader(new LinearGradient(0, 0, w, h, 0xFF2B3A12, 0xFF9AC631, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), rad = ui.dp(16), size = Math.min(w, h) * .56f;
            c.drawRoundRect(0, 0, w, h, rad, rad, p);
            // sai para a frente e some; volta por trás e aparece
            float out = Math.min(1, t / .45f), in = Math.max(0, (t - .45f) / .55f);
            float x = t < .45f ? Ui.OUT.getInterpolation(out) * .5f : -(1 - Ui.OUT.getInterpolation(in)) * .5f;
            chev.fade(t < .45f ? 1 - out : in);
            c.save();
            if (dir < 0 && t < 1) c.scale(-1, 1, w / 2f, h / 2f); // voltar: o desenho aponta para trás durante o movimento
            c.translate(x * w, 0);
            chev.setBounds(Math.round((w - size) / 2), Math.round((h - size) / 2), Math.round((w + size) / 2), Math.round((h + size) / 2));
            chev.draw(c);
            c.restore();
        }
    }

    /** Barra fina de volume do player. */
    private final class Bar extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float level = volume / (float) VOLUME_MAX;
        private ValueAnimator anim;

        Bar() { super(ui.context); }

        void set(int v) {
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(level, v / (float) VOLUME_MAX);
            anim.setDuration(240);
            anim.setInterpolator(Ui.OUT);
            anim.addUpdateListener(a -> { level = (float) a.getAnimatedValue(); invalidate(); });
            anim.start();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            p.setColor(ui.surface2);
            c.drawRoundRect(0, 0, w, h, r, r, p);
            p.setColor(ui.muted);
            c.drawRoundRect(0, 0, w * level, h, r, r, p);
        }
    }

    /** Metade da tecla de volume: desenha + ou − e acende por um instante a cada toque. */
    private final class Key extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();
        private final int dir;
        private float glow;
        private ValueAnimator anim;

        Key(int dir, String label) {
            super(ui.context);
            this.dir = dir;
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(ui.dp(3));
            setContentDescription(label);
            setFocusable(true);
            setClickable(true);
        }

        void flash() {
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(1, 0);
            anim.setDuration(340);
            anim.setInterpolator(Ui.IN_OUT);
            anim.addUpdateListener(a -> { glow = (float) a.getAnimatedValue(); invalidate(); });
            anim.start();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float r = ui.dp(25); // só os cantos de fora são redondos, acompanhando o contorno da tecla inteira
            float[] radii = dir > 0 ? new float[]{r, r, r, r, 0, 0, 0, 0} : new float[]{0, 0, 0, 0, r, r, r, r};
            shape.rewind();
            shape.addRoundRect(0, 0, w, h, radii, Path.Direction.CW);
        }

        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, len = ui.dp(9) * (1 - .08f * glow);
            if (glow > 0) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(Ui.alpha(ui.fill, glow));
                c.drawPath(shape, p);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setColor(Ui.mix(ui.ink, ui.fillInk, glow));
            c.drawLine(cx - len, cy, cx + len, cy, p);
            if (dir > 0) c.drawLine(cx, cy - len, cx, cy + len, p);
        }

        // O toque conta ao encostar, como a tecla física: o intervalo medido é entre as descidas.
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) key(dir);
            return true;
        }

        @Override public boolean performClick() {
            super.performClick();
            key(dir);
            return true;
        }

        @Override public CharSequence getAccessibilityClassName() { return Button.class.getName(); }
    }
}
