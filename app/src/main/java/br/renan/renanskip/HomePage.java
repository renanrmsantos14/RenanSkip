package br.renan.renanskip;

import android.animation.LayoutTransition;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Aba Início: o estado em letras grandes, o controle de ligar e o que falta para funcionar bem. */
final class HomePage extends Page {
    private static final int OK = 0, WARN = 1, ERR = 2, INFO = 3;

    private final MainActivity host;
    private final Dot dot;
    private final TextView eyebrow, title, sub;
    private final SlideSwitch slide;
    private final Req service, battery, autostart;
    private final Paint linePaint = new Paint();

    HomePage(MainActivity host, Ui ui, boolean onlyLocked) {
        super(ui);
        this.host = host;
        linePaint.setColor(ui.line);

        LinearLayout status = new LinearLayout(host);
        status.setGravity(Gravity.CENTER_VERTICAL);
        dot = new Dot();
        status.addView(dot, new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
        eyebrow = ui.text("", 13, ui.muted, 500);
        eyebrow.setPadding(ui.dp(4), 0, 0, 0);
        status.addView(eyebrow);
        // o ponto tem folga em volta para o anel pulsar: puxa a linha para o ponto alinhar com o título
        LinearLayout.LayoutParams sp = ui.below(0);
        sp.leftMargin = -ui.dp(6);
        col.addView(status, sp);

        title = ui.title("", 58);
        col.addView(title, ui.below(8));

        sub = ui.text("", 15.5f, ui.muted, 400);
        sub.setLineSpacing(0, 1.3f);
        sub.setMaxWidth(ui.dp(290));
        col.addView(sub, ui.below(10));

        slide = new SlideSwitch(ui, host::setEnabled);
        col.addView(slide, ui.below(26, 68));

        TextView reqLabel = ui.text("Requisitos", 13, ui.muted, 500);
        reqLabel.setPadding(0, 0, 0, ui.dp(8));
        col.addView(reqLabel, ui.below(28));

        LinearLayout reqs = ui.column();
        if (Ui.motion()) reqs.setLayoutTransition(new LayoutTransition());
        service = new Req("Serviço", v -> host.sync());
        battery = new Req("Bateria sem restrições", v -> host.openSystem(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS));
        Req saver = new Req("Economia do HyperOS", v -> Sistema.abrirEconomiaDoApp(host));
        saver.set(INFO, "Escolha Sem restrições e trave o app nos recentes.", "Abrir");
        autostart = new Req("Autostart", v -> Sistema.abrirAutostart(host));
        reqs.addView(service);
        reqs.addView(battery);
        reqs.addView(saver);
        reqs.addView(autostart);
        col.addView(reqs, ui.below(0));

        col.addView(preference(onlyLocked), ui.below(18));
    }

    private View preference(boolean onlyLocked) {
        LinearLayout row = new Row();
        row.setMinimumHeight(ui.dp(68));
        LinearLayout texts = ui.column();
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

    /** Entrada da tela: os blocos sobem em sequência. */
    void enter() {
        for (int i = 0; i < col.getChildCount(); i++) ui.rise(col.getChildAt(i), i + 1);
    }

    /**
     * "starting": o serviço acabou de ser pedido e ainda não subiu; não conta como parado.
     * "autostartOn": null quando o aparelho não informa (fora do HyperOS). "falls": quedas do serviço em 24 h.
     */
    void render(boolean on, boolean running, boolean starting, boolean batteryOk, boolean powerSave, Boolean autostartOn, int falls) {
        boolean stopped = on && !running && !starting;
        // Com a economia de energia ligada, a falta da liberação deixa de ser pendência e vira erro.
        int bat = batteryOk ? OK : powerSave ? ERR : WARN, auto = autostartOn == null ? INFO : autostartOn ? OK : WARN;
        int pending = (bat == WARN ? 1 : 0) + (auto == WARN ? 1 : 0);
        boolean healthy = on && running && bat == OK && pending == 0;
        dot.set(stopped || bat == ERR ? ui.err : pending > 0 ? ui.warn : healthy ? ui.accent : ui.muted, healthy);
        ui.swap(eyebrow, stopped ? "Serviço encerrado pelo sistema" : starting ? "Iniciando…" : bat == ERR ? "1 erro nos requisitos"
                : pending > 0 ? (pending == 1 ? "1 pendência" : pending + " pendências")
                : on ? "Serviço rodando" : "Pronto para ligar", ui.muted);
        ui.swap(title, stopped ? "Parado." : on ? "Ligado." : "Desligado.", stopped ? ui.err : ui.ink);
        ui.swap(sub, stopped ? "Reinicie o serviço para voltar a funcionar." : on ? "Dois toques rápidos no volume trocam a faixa."
                : "O volume funciona como sempre.", ui.muted);
        slide.setOn(on);
        slide.setAlive(on && running);
        service.setVisibility(on ? VISIBLE : GONE);
        service.set(stopped ? ERR : starting ? INFO : OK, falls > 0 && !stopped ? "Caiu " + falls + "× em 24 h." : null, stopped ? "Reiniciar" : null);
        battery.set(bat, bat == ERR ? "Economia de energia ligada: o sistema encerra o app." : null, batteryOk ? null : "Liberar");
        autostart.set(auto, auto == WARN ? "Desligado: o serviço não volta sozinho." : null, auto == OK ? null : "Abrir");
    }

    /** Linha com um fio em cima, usada na lista de requisitos e na preferência. */
    private class Row extends LinearLayout {
        Row() {
            super(host);
            setGravity(Gravity.CENTER_VERTICAL);
            setWillNotDraw(false);
        }

        @Override protected void onDraw(Canvas c) {
            c.drawRect(0, 0, getWidth(), ui.hairline, linePaint);
        }
    }

    /** Requisito: selo de estado, nome, uma nota quando ela diz o que está errado ou o que fazer, e o botão da ação. */
    private final class Req extends Row {
        private final Badge badge = new Badge();
        private final TextView note, action;

        Req(String name, OnClickListener click) {
            setOnClickListener(click); // a linha inteira é o alvo do toque; o botão sozinho é pequeno
            setMinimumHeight(ui.dp(54));
            addView(badge, new LayoutParams(ui.dp(22), ui.dp(22)));
            LinearLayout texts = ui.column();
            texts.setPadding(0, ui.dp(10), 0, ui.dp(10));
            texts.addView(ui.text(name, 15, ui.ink, 400));
            note = ui.text("", 13, ui.muted, 400);
            note.setPadding(0, ui.dp(3), 0, 0);
            note.setVisibility(GONE);
            texts.addView(note);
            LayoutParams lp = new LayoutParams(0, -2, 1);
            lp.leftMargin = lp.rightMargin = ui.dp(12);
            addView(texts, lp);
            action = ui.pill("", 13, ui.ink, 600, 14, click);
            action.setVisibility(GONE);
            addView(action, new LayoutParams(-2, ui.dp(32)));
        }

        void set(int state, String hint, String act) {
            badge.set(state);
            note.setVisibility(hint == null ? GONE : VISIBLE);
            note.setText(hint);
            note.setTextColor(state == ERR ? ui.err : ui.muted);
            action.setVisibility(act == null ? GONE : VISIBLE);
            setClickable(act != null);
            if (act == null) return;
            action.setText(act);
            action.setTextColor(state == ERR ? ui.err : state == WARN ? ui.warn : ui.ink);
            action.setBackground(ui.round(state == ERR ? ui.errSoft : state == WARN ? ui.warnSoft : ui.surface2, Ui.PILL));
        }
    }

    /** Selo redondo do requisito. Ao mudar de estado dá um pequeno salto, e o "✓" é desenhado traço a traço. */
    private final class Badge extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path check = new Path(), drawn = new Path();
        private final PathMeasure measure = new PathMeasure();
        private int state = INFO;
        private float t = 1;
        private ValueAnimator anim;

        Badge() {
            super(host);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        void set(int s) {
            if (s == state) return;
            state = s;
            if (isLaidOut() && Ui.motion()) anim = Ui.animate(this, anim, 0, 1, 380, Ui.OUT, v -> t = v);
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

    /** Ponto de estado ao lado do texto pequeno. Com tudo em dia, um anel se abre em volta dele de tempos em tempos. */
    private final class Dot extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Ui.Loop loop = new Ui.Loop(this, 1000, 1600);
        private int color;

        Dot() {
            super(host);
            color = ui.muted;
        }

        void set(int color, boolean pulse) {
            this.color = color;
            loop.want(pulse);
            invalidate();
        }

        @Override public void onVisibilityAggregated(boolean visible) {
            super.onVisibilityAggregated(visible);
            loop.visible(visible);
        }

        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = ui.dp(4);
            if (loop.t > 0) {
                float k = Ui.OUT.getInterpolation(loop.t);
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
