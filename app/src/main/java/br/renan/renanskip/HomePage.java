package br.renan.renanskip;

import android.animation.LayoutTransition;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Aba Início: o estado em letras grandes, o controle de ligar e o que falta para funcionar bem. */
final class HomePage extends ScrollView {
    private static final int OK = 0, WARN = 1, ERR = 2, INFO = 3;

    private final MainActivity host;
    private final Ui ui;
    private final LinearLayout col;
    private final Dot dot;
    private final TextView eyebrow, title, sub;
    private final SlideSwitch slide;
    private final Req service, battery;
    private final Paint linePaint = new Paint();

    HomePage(MainActivity host, Ui ui, boolean onlyLocked) {
        super(host);
        this.host = host;
        this.ui = ui;
        linePaint.setColor(ui.line);
        setClipToPadding(false);
        setFillViewport(true);

        col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(ui.dp(22), ui.dp(26), ui.dp(22), 0);
        addView(col);

        LinearLayout status = new LinearLayout(host);
        status.setGravity(Gravity.CENTER_VERTICAL);
        dot = new Dot();
        status.addView(dot, new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
        eyebrow = ui.text("", 13, ui.muted, 500);
        eyebrow.setPadding(ui.dp(4), 0, 0, 0);
        status.addView(eyebrow);
        // o ponto tem folga em volta para o anel pulsar: puxa a linha para o ponto alinhar com o título
        LinearLayout.LayoutParams sp = block(0);
        sp.leftMargin = -ui.dp(6);
        col.addView(status, sp);

        title = ui.title("", 58);
        col.addView(title, block(8));

        sub = ui.text("", 15.5f, ui.muted, 400);
        sub.setLineSpacing(0, 1.3f);
        sub.setMaxWidth(ui.dp(290));
        col.addView(sub, block(10));

        slide = new SlideSwitch(ui);
        slide.setListener(host::setEnabled);
        LinearLayout.LayoutParams lp = block(26);
        lp.height = ui.dp(68);
        col.addView(slide, lp);

        TextView reqLabel = ui.text("Requisitos", 13, ui.muted, 500);
        reqLabel.setPadding(0, 0, 0, ui.dp(8));
        col.addView(reqLabel, block(28));

        LinearLayout reqs = new LinearLayout(host);
        reqs.setOrientation(LinearLayout.VERTICAL);
        if (Ui.motion()) reqs.setLayoutTransition(new LayoutTransition());
        service = new Req("Serviço", v -> host.restartService());
        battery = new Req("Bateria sem restrições", v -> host.openBattery());
        Req autostart = new Req("Autostart", v -> host.openAppSettings());
        autostart.set(INFO, "Abrir");
        reqs.addView(service);
        reqs.addView(battery);
        reqs.addView(autostart);
        col.addView(reqs, block(0));

        col.addView(preference(onlyLocked), block(18));
    }

    private View preference(boolean onlyLocked) {
        LinearLayout row = new Row();
        row.setMinimumHeight(ui.dp(68));
        LinearLayout texts = new LinearLayout(host);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(ui.text("Só com a tela bloqueada", 15, ui.ink, 400));
        TextView hint = ui.text("Desbloqueado, o volume fica normal.", 13, ui.muted, 400);
        hint.setPadding(0, ui.dp(3), 0, 0);
        texts.addView(hint);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        Toggle toggle = new Toggle(ui, onlyLocked, host::setOnlyLocked);
        row.addView(toggle, new LinearLayout.LayoutParams(ui.dp(50), ui.dp(30)));
        row.setOnClickListener(v -> toggle.toggle());
        return row;
    }

    private LinearLayout.LayoutParams block(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = ui.dp(topDp);
        return lp;
    }

    /** Espaço no fim da rolagem para o conteúdo não ficar atrás da barra de abas. */
    void inset(int bottom) { setPadding(0, 0, 0, bottom); }

    /** Entrada da tela: os blocos sobem em sequência. */
    void enter() {
        for (int i = 0; i < col.getChildCount(); i++) ui.rise(col.getChildAt(i), i + 1);
    }

    /** "starting": o serviço acabou de ser pedido e ainda não subiu; não conta como parado. */
    void render(boolean on, boolean running, boolean starting, boolean batteryOk) {
        boolean stopped = on && !running && !starting;
        boolean healthy = on && running && batteryOk;
        dot.set(stopped ? ui.err : !batteryOk ? ui.warn : healthy ? ui.accent : ui.muted, healthy);
        ui.swap(eyebrow, stopped ? "Serviço encerrado pelo sistema" : starting ? "Iniciando…" : !batteryOk ? "1 pendência"
                : on ? "Serviço rodando" : "Pronto para ligar", ui.muted);
        ui.swap(title, stopped ? "Parado." : on ? "Ligado." : "Desligado.", stopped ? ui.err : ui.ink);
        ui.swap(sub, stopped ? "Reinicie o serviço para voltar a funcionar." : on ? "Dois toques rápidos no volume trocam a faixa."
                : "O volume funciona como sempre.", ui.muted);
        slide.setOn(on, true);
        slide.setAlive(on && running);
        service.setVisibility(on ? VISIBLE : GONE);
        service.set(stopped ? ERR : starting ? INFO : OK, stopped ? "Reiniciar" : null);
        battery.set(batteryOk ? OK : WARN, batteryOk ? null : "Liberar");
    }

    /** Linha com um fio em cima, usada na lista de requisitos e na preferência. */
    private class Row extends LinearLayout {
        Row() {
            super(host);
            setGravity(Gravity.CENTER_VERTICAL);
            setWillNotDraw(false);
        }

        @Override protected void onDraw(Canvas c) {
            c.drawRect(0, 0, getWidth(), Math.max(1, ui.dp(1)), linePaint);
        }
    }

    /** Requisito: selo de estado, nome e, quando há o que fazer, o botão da ação. */
    private final class Req extends Row {
        private final Badge badge = new Badge();
        private final TextView action;

        Req(String name, OnClickListener click) {
            setMinimumHeight(ui.dp(54));
            addView(badge, new LayoutParams(ui.dp(22), ui.dp(22)));
            LayoutParams lp = new LayoutParams(0, -2, 1);
            lp.leftMargin = ui.dp(12);
            addView(ui.text(name, 15, ui.ink, 400), lp);
            action = ui.text("", 13, ui.ink, 600);
            action.setGravity(Gravity.CENTER);
            action.setPadding(ui.dp(14), 0, ui.dp(14), 0);
            action.setVisibility(GONE);
            ui.press(action, click);
            addView(action, new LayoutParams(-2, ui.dp(32)));
        }

        void set(int state, String act) {
            badge.set(state);
            action.setVisibility(act == null ? GONE : VISIBLE);
            if (act == null) return;
            action.setText(act);
            action.setTextColor(state == ERR ? ui.err : state == WARN ? ui.warn : ui.ink);
            action.setBackground(ui.round(state == ERR ? ui.errSoft : state == WARN ? ui.warnSoft : ui.surface2, 999));
        }
    }

    /** Selo redondo do requisito. Ao mudar de estado dá um pequeno salto, e o "✓" é desenhado traço a traço. */
    private final class Badge extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path check = new Path(), drawn = new Path();
        private final PathMeasure measure = new PathMeasure();
        private int state = INFO;
        private float t = 1;

        Badge() {
            super(host);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        void set(int s) {
            if (s == state) return;
            state = s;
            if (isLaidOut() && Ui.motion()) {
                ValueAnimator a = ValueAnimator.ofFloat(0, 1);
                a.setDuration(380);
                a.setInterpolator(Ui.OUT);
                a.addUpdateListener(x -> { t = (float) x.getAnimatedValue(); invalidate(); });
                a.start();
            }
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), r = w / 2f, scale = .75f + .25f * t;
            c.scale(scale, scale, r, r);
            p.setStyle(Paint.Style.FILL);
            p.setColor(state == OK ? ui.accentSoft : state == WARN ? ui.warn : state == ERR ? ui.err : ui.surface2);
            c.drawCircle(r, r, r, p);
            if (state == INFO) {
                p.setColor(ui.muted);
                c.drawCircle(r, r, ui.dp(1.5f), p);
                return;
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(ui.dp(2));
            if (state == OK) {
                p.setColor(ui.accent);
                check.rewind();
                check.moveTo(.29f * w, .52f * w);
                check.lineTo(.44f * w, .66f * w);
                check.lineTo(.72f * w, .36f * w);
                measure.setPath(check, false);
                drawn.rewind();
                measure.getSegment(0, measure.getLength() * t, drawn, true);
                c.drawPath(drawn, p);
            } else {
                p.setColor(ui.bg);
                c.drawLine(r, .28f * w, r, .55f * w, p);
                c.drawPoint(r, .72f * w, p);
            }
        }
    }

    /** Ponto de estado ao lado do texto pequeno. Com tudo em dia, um anel pulsa devagar em volta dele. */
    private final class Dot extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Ui.Loop loop = new Ui.Loop(this, 2600);
        private int color;
        private boolean pulse, shown;

        Dot() {
            super(host);
            color = ui.muted;
        }

        void set(int color, boolean pulse) {
            this.color = color;
            this.pulse = pulse;
            loop.run(shown && pulse);
            invalidate();
        }

        @Override public void onVisibilityAggregated(boolean visible) {
            super.onVisibilityAggregated(visible);
            shown = visible;
            loop.run(shown && pulse);
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            shown = false;
            loop.run(false);
        }

        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = ui.dp(4);
            if (loop.running()) {
                float k = Ui.OUT.getInterpolation(Math.min(1, loop.t * 1.6f));
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(ui.dp(1.5f));
                p.setColor(Ui.alpha(color, .5f * (1 - k)));
                c.drawCircle(cx, cy, r + ui.dp(5) * k, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            c.drawCircle(cx, cy, r, p);
        }
    }
}
