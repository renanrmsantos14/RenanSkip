package br.renan.renanskip;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Tema (claro/escuro), medidas, tipos e movimento. Uma instância por tela; as decisões estão no DESIGN.md. */
final class Ui {
    /** Saída forte: resposta imediata, desacelera no fim. Padrão para entrada e toque. */
    static final TimeInterpolator OUT = new PathInterpolator(.23f, 1f, .32f, 1f);
    /** Para o que se move já estando na tela. */
    static final TimeInterpolator IN_OUT = new PathInterpolator(.77f, 0f, .175f, 1f);
    /** Para quem aplica a própria curva por dentro (fases com tempos diferentes). */
    static final TimeInterpolator LINEAR = new LinearInterpolator();
    static final int LIME = 0xFFC8FF3D, ON_LIME = 0xFF10130A;
    /** Medidas em dp: margem lateral e topo das abas, raio de pílula e de cartão. */
    static final int SIDE = 22, TOP = 26, PILL = 999, CARD = 26;

    final Context context;
    final boolean dark;
    final int bg, surface, surface2, line, ink, muted, fill, fillInk, accent, accentSoft, warn, warnSoft, err, errSoft;
    /** Espessura dos fios e contornos: 1dp, nunca menos de 1px. */
    final int hairline;
    private final float density;

    Ui(Context c) {
        context = c;
        density = c.getResources().getDisplayMetrics().density;
        hairline = Math.max(1, dp(1));
        dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? 0xFF0B0C0E : 0xFFF5F4F0; // o mesmo valor está em res/values*/themes.xml (fundo da janela ao abrir)
        surface = dark ? 0xFF15171A : 0xFFFFFFFF;
        surface2 = dark ? 0xFF1F2227 : 0xFFECEAE4;
        line = dark ? 0xFF2A2D33 : 0xFFE2E0D9;
        ink = dark ? 0xFFF2F3F5 : 0xFF17181A;
        muted = dark ? 0xFF9BA0A8 : 0xFF6B6A67;
        // "Ligado" é lima no escuro e tinta no claro (a lima some em fundo claro); o conteúdo por cima inverte.
        fill = dark ? LIME : 0xFF17181A;
        fillInk = dark ? ON_LIME : LIME;
        accent = dark ? LIME : 0xFF3F6B12;
        accentSoft = dark ? 0xFF222B12 : 0xFFE8F2D6;
        warn = dark ? 0xFFF5B94A : 0xFF8A5C00;
        warnSoft = dark ? 0xFF2E2614 : 0xFFFBF1D4;
        err = dark ? 0xFFFF7A70 : 0xFFB42318;
        errSoft = dark ? 0xFF301B1A : 0xFFFCE9E6;
    }

    int dp(float v) { return Math.round(v * density); }

    /** Animações do sistema ligadas? Com "remover animações", nada fica em laço e tudo vai direto ao estado final. */
    static boolean motion() { return ValueAnimator.areAnimatorsEnabled(); }

    // ---------- texto e formas ----------

    Typeface face(int weight) {
        if (Build.VERSION.SDK_INT >= 28) return Typeface.create(Typeface.DEFAULT, weight, false);
        return Typeface.create(weight >= 500 ? "sans-serif-medium" : "sans-serif", weight >= 650 ? Typeface.BOLD : Typeface.NORMAL);
    }

    TextView text(String s, float sp, int color, int weight) {
        TextView t = new TextView(context);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(face(weight));
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Título grande: peso alto, letras juntas, uma linha que encolhe em tela estreita ou fonte ampliada. */
    TextView title(String s, int sp) {
        TextView t = text(s, sp, ink, 650);
        t.setLetterSpacing(-.04f);
        t.setMaxLines(1);
        t.setAutoSizeTextTypeUniformWithConfiguration(sp / 2, sp, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return t;
    }

    /** Botão de texto em pílula, com folga lateral e resposta ao toque. O fundo fica com quem usa. */
    TextView pill(String label, float sp, int color, int weight, int padDp, View.OnClickListener click) {
        TextView t = text(label, sp, color, weight);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(padDp), 0, dp(padDp), 0);
        press(t, click);
        return t;
    }

    GradientDrawable round(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    GradientDrawable outlined(int color, float radiusDp) {
        GradientDrawable d = round(color, radiusDp);
        d.setStroke(hairline, line);
        return d;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(context);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    /** Bloco de largura cheia numa coluna, afastado do de cima; a altura é a do conteúdo. */
    LinearLayout.LayoutParams below(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(topDp);
        return lp;
    }

    LinearLayout.LayoutParams below(int topDp, int heightDp) {
        LinearLayout.LayoutParams lp = below(topDp);
        lp.height = dp(heightDp);
        return lp;
    }

    // ---------- movimento ----------

    interface Step { void at(float v); }

    /**
     * Anima um número de um valor a outro e redesenha a view a cada passo. "old" é a animação anterior da
     * mesma coisa, cancelada antes; guarde o retorno para a próxima vez.
     */
    static ValueAnimator animate(View view, ValueAnimator old, float from, float to, long ms, TimeInterpolator curve, Step step) {
        if (old != null) old.cancel();
        ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration(ms);
        a.setInterpolator(curve);
        a.addUpdateListener(x -> { step.at((float) x.getAnimatedValue()); view.invalidate(); });
        a.start();
        return a;
    }

    /** Faz a view surgir, vinda de um deslocamento (em px). */
    static void enter(View v, float dx, float dy, long ms, long delay) {
        v.setAlpha(0);
        v.setTranslationX(dx);
        v.setTranslationY(dy);
        v.animate().alpha(1).translationX(0).translationY(0).setStartDelay(delay).setDuration(ms).setInterpolator(OUT);
    }

    /** Botão: encolhe um pouco ao toque (confirma que ouviu) e volta ao soltar. */
    void press(View v, View.OnClickListener click) {
        v.setClickable(true);
        v.setOnClickListener(click);
        v.setOnTouchListener((x, e) -> {
            int a = e.getActionMasked();
            if (!x.isClickable()) return false; // sem clique o "soltar" não chega e a view ficaria encolhida
            if (a == MotionEvent.ACTION_DOWN) x.animate().scaleX(.96f).scaleY(.96f).setStartDelay(0).setDuration(120).setInterpolator(OUT);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) x.animate().scaleX(1).scaleY(1).setStartDelay(0).setDuration(220).setInterpolator(OUT);
            return false;
        });
    }

    /** Troca o texto com um pequeno surgir de baixo; texto igual não anima. */
    void swap(TextView t, String s, int color) {
        t.setTextColor(color);
        if (s.contentEquals(t.getText())) return;
        t.setText(s);
        if (motion() && t.isLaidOut()) enter(t, 0, dp(6), 260, 0);
    }

    /** Entrada da tela: cada bloco sobe e aparece, um logo depois do outro. */
    void rise(View v, int order) {
        if (motion()) enter(v, 0, dp(12), 450, 60L * order);
    }

    /**
     * Animação que se repete numa view: descansa, depois "t" vai de 0 a 1, e de novo. No descanso t fica em 0
     * e nada é redesenhado. Só roda quando é desejada, a view está à vista e as animações do sistema estão
     * ligadas; a view avisa a visibilidade em onVisibilityAggregated.
     */
    static final class Loop {
        private final View view;
        private final long restMs, playMs;
        private final Runnable play = this::play;
        private ValueAnimator anim;
        private boolean want, shown, running;
        float t;

        Loop(View view, long restMs, long playMs) {
            this.view = view;
            this.restMs = restMs;
            this.playMs = playMs;
        }

        void want(boolean v) { want = v; update(); }

        void visible(boolean v) { shown = v; update(); }

        private void update() {
            boolean run = want && shown && motion();
            if (run == running) return;
            running = run;
            view.removeCallbacks(play);
            if (anim != null) anim.cancel();
            t = 0;
            if (run) view.postDelayed(play, restMs);
            view.invalidate();
        }

        private void play() {
            anim = animate(view, null, 0, 1, playMs, LINEAR, v -> t = v);
            anim.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator a) {
                    if (!running || anim != a) return; // cancelada: quem cancelou já cuidou do resto
                    t = 0;
                    view.invalidate();
                    view.postDelayed(play, restMs);
                }
            });
        }
    }

    static void haptic(View v, boolean confirm) {
        int kind = !confirm ? HapticFeedbackConstants.CLOCK_TICK
                : Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY;
        v.performHapticFeedback(kind);
    }

    // ---------- cor ----------

    /** Mistura duas cores (t de 0 a 1), canal a canal. */
    static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = a >>> 24, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = b >>> 24, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }

    static int alpha(int color, float a) { return (color & 0x00FFFFFF) | (Math.round(255 * Math.max(0, Math.min(1, a))) << 24); }
}
