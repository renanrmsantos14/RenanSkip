package br.renan.renanskip;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;

/**
 * Aba Registro: as quedas do serviço num quadro e os eventos em linha do tempo, do mais novo para o mais antigo.
 * "Copiar" leva o texto bruto das quedas e do diagnóstico (é o que serve para investigar); a tela só o apresenta
 * de forma legível.
 */
final class LogPage extends LinearLayout {
    private static final long REFRESH_MS = 1500;

    private final MainActivity host;
    private final Ui ui;
    private final ListView list;
    private final LinearLayout falls;
    private final TextView empty;
    private final Events events = new Events();
    private final Runnable tick = this::tick;
    private List<String> raw = Collections.emptyList();
    private long seen = -1;

    LogPage(MainActivity host, Ui ui) {
        super(host);
        this.host = host;
        this.ui = ui;
        setOrientation(VERTICAL);
        int side = ui.dp(Ui.SIDE);

        LinearLayout head = new LinearLayout(host);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(side, ui.dp(Ui.TOP), side, 0);
        head.addView(ui.title("Registro", 30), new LayoutParams(0, -2, 1));
        head.addView(ui.pill("Limpar", 13, ui.muted, 500, 13, v -> { Diag.clear(host); refresh(); }), new LayoutParams(-2, ui.dp(38)));
        TextView copy = ui.pill("Copiar", 13, ui.ink, 500, 13, v -> copy());
        copy.setBackground(ui.round(ui.surface2, Ui.PILL));
        head.addView(copy, new LayoutParams(-2, ui.dp(38)));
        addView(head);

        TextView build = ui.text("v" + BuildConfig.VERSION_NAME + " · " + BuildConfig.BUILD_TIME, 11.5f, ui.muted, 400);
        build.setTypeface(Typeface.MONOSPACE);
        build.setPadding(side, ui.dp(8), side, ui.dp(12));
        addView(build);

        // O quadro de quedas é o cabeçalho da lista: rola junto com os eventos e some sem deixar espaço.
        falls = ui.column();
        falls.setPadding(ui.dp(14), ui.dp(11), ui.dp(14), ui.dp(11));
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(-1, -2);
        fp.setMargins(side, 0, side, ui.dp(12));
        FrameLayout top = new FrameLayout(host);
        top.addView(falls, fp);

        list = new ListView(host);
        list.addHeaderView(top, null, false);
        list.setHeaderDividersEnabled(false);
        list.setAdapter(events);
        list.setDivider(new InsetDrawable(new ColorDrawable(ui.line), side, 0, side, 0));
        list.setDividerHeight(ui.hairline);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setClipToPadding(false);
        empty = ui.text("Sem eventos ainda.", 14.5f, ui.muted, 400);
        empty.setPadding(side, ui.dp(8), side, 0);
        FrameLayout body = new FrameLayout(host);
        body.addView(list);
        body.addView(empty);
        addView(body, new LayoutParams(-1, 0, 1));
    }

    void inset(int bottom) { list.setPadding(0, 0, 0, bottom); }

    /** Com a aba à vista, confere o diagnóstico de tempos em tempos: os eventos novos aparecem sozinhos. */
    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        removeCallbacks(tick);
        if (!visible) return;
        seen = -1; // relê ao voltar: "em 24 h" muda com o relógio, não só com o arquivo
        tick();
    }

    private void tick() {
        refresh();
        postDelayed(tick, REFRESH_MS);
    }

    private void refresh() {
        long stamp = Diag.stamp(host);
        if (stamp == seen) return;
        seen = stamp;
        raw = Diag.lines(host, Diag.FILE);
        Collections.reverse(raw);
        events.notifyDataSetChanged();
        falls(Quedas.ler(host), System.currentTimeMillis());
        empty.setVisibility(raw.isEmpty() && falls.getVisibility() == GONE ? VISIBLE : GONE);
    }

    /** Quadro das quedas do serviço: quantas em 24 h e as últimas, da mais nova para a mais antiga. */
    private void falls(List<String> quedas, long now) {
        falls.removeAllViews();
        falls.setVisibility(quedas.isEmpty() ? GONE : VISIBLE);
        if (quedas.isEmpty()) return;
        boolean recent = Quedas.em24h(quedas, now) > 0;
        falls.setBackground(ui.round(recent ? ui.warnSoft : ui.surface2, 14));
        String[] lines = Quedas.resumo(quedas, now).split("\n");
        falls.addView(ui.text(lines[0], 13, recent ? ui.warn : ui.muted, 600));
        for (int i = 1; i < lines.length; i++) {
            TextView t = ui.text(lines[i], 11.5f, ui.ink, 400);
            t.setTypeface(Typeface.MONOSPACE);
            t.setPadding(0, ui.dp(6), 0, 0);
            falls.addView(t);
        }
    }

    private void copy() {
        host.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("diag", Diag.relatorio(host)));
        // do Android 13 em diante o próprio sistema avisa que copiou
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(host, "Diagnóstico copiado", Toast.LENGTH_SHORT).show();
    }

    private final class Events extends BaseAdapter {
        @Override public int getCount() { return raw.size(); }
        @Override public Object getItem(int i) { return raw.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean isEnabled(int i) { return false; }

        @Override public View getView(int i, View reuse, ViewGroup parent) {
            LinearLayout row = (LinearLayout) reuse;
            if (row == null) {
                row = new LinearLayout(host);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(ui.dp(Ui.SIDE), ui.dp(10), ui.dp(Ui.SIDE), ui.dp(10));
                TextView time = ui.text("", 11.5f, ui.muted, 400);
                time.setTypeface(Typeface.MONOSPACE);
                row.addView(time, new LayoutParams(ui.dp(66), -2));
                row.addView(ui.text("", 13.5f, ui.ink, 400), new LayoutParams(0, -2, 1));
                TextView tag = ui.text("", 11, ui.accent, 600);
                tag.setPadding(ui.dp(8), ui.dp(3), ui.dp(8), ui.dp(3));
                tag.setBackground(ui.round(Color.TRANSPARENT, Ui.PILL));
                row.addView(tag);
            }
            bind(raw.get(i), (TextView) row.getChildAt(0), (TextView) row.getChildAt(1), (TextView) row.getChildAt(2));
            return row;
        }
    }

    /**
     * Uma linha do diagnóstico em hora, texto e etiqueta: nos toques, o intervalo (duplo ou lento); na queda, "queda".
     * O que vem depois do primeiro " · " (versão, quem religou, estado do aparelho) desce para uma linha apagada.
     */
    private void bind(String line, TextView time, TextView text, TextView tag) {
        String msg = Diag.message(line), label = null;
        int fg = ui.warn, bg = ui.warnSoft;
        Matcher tap = SkipService.TAP_LINE.matcher(msg);
        if (tap.matches()) {
            String kind = tap.group(3); // quem sabe se foi duplo ou lento é o serviço: só ele viu a direção do toque anterior
            if ("duplo".equals(kind)) { fg = ui.accent; bg = ui.accentSoft; }
            msg = "toque " + tap.group(1);
            if (kind != null) label = kind + " · " + tap.group(2) + " ms";
        } else if (msg.startsWith(SkipService.FALL_LINE)) {
            msg = msg.substring(SkipService.FALL_LINE.length());
            label = "queda";
            fg = ui.err;
            bg = ui.errSoft;
        }
        time.setText(Diag.time(line));
        int cut = msg.indexOf(" · ");
        SpannableString s = new SpannableString(cut < 0 ? msg.replace("→", " → ") : msg.substring(0, cut) + "\n" + msg.substring(cut + 3));
        if (cut >= 0) {
            s.setSpan(new ForegroundColorSpan(ui.muted), cut, s.length(), 0);
            s.setSpan(new RelativeSizeSpan(.88f), cut, s.length(), 0);
        }
        text.setText(s);
        tag.setVisibility(label == null ? GONE : VISIBLE);
        if (label == null) return;
        tag.setText(label);
        tag.setTextColor(fg);
        ((GradientDrawable) tag.getBackground()).setColor(bg);
    }
}
