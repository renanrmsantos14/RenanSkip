package br.renan.renanskip;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Aba Registro: os eventos do serviço em linha do tempo, do mais novo para o mais antigo. "Copiar" leva o
 * texto bruto do diagnóstico (é o que serve para investigar); a lista só o apresenta de forma legível.
 */
final class LogPage extends LinearLayout {
    /** Linha de toque gravada pelo serviço: "toque + intervalo=182ms → duplo". */
    private static final Pattern TAP = Pattern.compile("toque ([+−]) intervalo=(\\d+)ms( → duplo)?");
    private static final long REFRESH_MS = 1500;

    private final MainActivity host;
    private final Ui ui;
    private final ListView list;
    private final TextView empty;
    private final Events events = new Events();
    private final Runnable tick = this::tick;
    private List<String> raw = Collections.emptyList();
    private boolean live;

    LogPage(MainActivity host, Ui ui) {
        super(host);
        this.host = host;
        this.ui = ui;
        setOrientation(VERTICAL);

        LinearLayout head = new LinearLayout(host);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(ui.dp(22), ui.dp(26), ui.dp(22), 0);
        head.addView(ui.title("Registro", 30), new LayoutParams(0, -2, 1));
        head.addView(button("Limpar", false, v -> { Diag.clear(host); refresh(); }));
        head.addView(button("Copiar", true, v -> copy()));
        addView(head);

        TextView build = ui.text("v" + BuildConfig.VERSION_NAME + " · " + BuildConfig.BUILD_TIME, 11.5f, ui.muted, 400);
        build.setTypeface(Typeface.MONOSPACE);
        build.setPadding(ui.dp(22), ui.dp(8), ui.dp(22), ui.dp(12));
        addView(build);

        list = new ListView(host);
        list.setAdapter(events);
        list.setDivider(new InsetDrawable(new ColorDrawable(ui.line), ui.dp(22), 0, ui.dp(22), 0));
        list.setDividerHeight(Math.max(1, ui.dp(1)));
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setClipToPadding(false);
        empty = ui.text("Sem eventos ainda.", 14.5f, ui.muted, 400);
        empty.setPadding(ui.dp(22), ui.dp(8), ui.dp(22), 0);
        FrameLayout body = new FrameLayout(host);
        body.addView(list);
        body.addView(empty);
        addView(body, new LayoutParams(-1, 0, 1));
        refresh();
    }

    private TextView button(String label, boolean strong, OnClickListener click) {
        TextView b = ui.text(label, 13, strong ? ui.ink : ui.muted, 500);
        b.setGravity(Gravity.CENTER);
        b.setPadding(ui.dp(13), 0, ui.dp(13), 0);
        b.setMinimumHeight(ui.dp(34));
        if (strong) b.setBackground(ui.round(ui.surface2, 999));
        ui.press(b, click);
        return b;
    }

    void inset(int bottom) { list.setPadding(0, 0, 0, bottom); }

    /** Com a aba à vista, relê o diagnóstico de tempos em tempos: os eventos novos aparecem sozinhos. */
    void live(boolean on) {
        if (on == live) return;
        live = on;
        removeCallbacks(tick);
        if (on) tick();
    }

    private void tick() {
        refresh();
        postDelayed(tick, REFRESH_MS);
    }

    private void refresh() {
        List<String> now = Diag.read(host);
        Collections.reverse(now);
        if (now.equals(raw)) return;
        raw = now;
        events.notifyDataSetChanged();
        empty.setVisibility(raw.isEmpty() ? VISIBLE : GONE);
    }

    private void copy() {
        List<String> lines = new ArrayList<>(raw);
        Collections.reverse(lines);
        host.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("diag", String.join("\n", lines)));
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
                row.setPadding(ui.dp(22), ui.dp(10), ui.dp(22), ui.dp(10));
                TextView time = ui.text("", 11.5f, ui.muted, 400);
                time.setTypeface(Typeface.MONOSPACE);
                row.addView(time, new LayoutParams(ui.dp(66), -2));
                row.addView(ui.text("", 13.5f, ui.ink, 400), new LayoutParams(0, -2, 1));
                TextView tag = ui.text("", 11, ui.accent, 600);
                tag.setPadding(ui.dp(8), ui.dp(3), ui.dp(8), ui.dp(3));
                row.addView(tag);
            }
            bind(raw.get(i), (TextView) row.getChildAt(0), (TextView) row.getChildAt(1), (TextView) row.getChildAt(2));
            return row;
        }
    }

    /** Linha do diagnóstico ("dd/MM HH:mm:ss.SSS  mensagem") em hora, texto e etiqueta (duplo ou lento). */
    private void bind(String line, TextView time, TextView text, TextView tag) {
        int cut = line.indexOf("  ");
        String msg = cut < 0 ? line : line.substring(cut + 2);
        time.setText(cut >= 14 ? line.substring(6, 14) : "");
        String label = null;
        boolean good = false;
        Matcher tap = TAP.matcher(msg);
        if (tap.matches()) {
            long gap = Long.parseLong(tap.group(2));
            good = tap.group(3) != null;
            boolean slow = !good && gap > SkipService.DOUBLE_TAP_MS && gap <= GesturePage.SLOW_MAX_MS;
            msg = "toque " + tap.group(1);
            label = good ? "duplo · " + gap + " ms" : slow ? "lento · " + gap + " ms" : null;
        }
        text.setText(msg.replace("→", " → "));
        tag.setVisibility(label == null ? GONE : VISIBLE);
        if (label == null) return;
        tag.setText(label);
        tag.setTextColor(good ? ui.accent : ui.warn);
        tag.setBackground(ui.round(good ? ui.accentSoft : ui.warnSoft, 999));
    }
}
