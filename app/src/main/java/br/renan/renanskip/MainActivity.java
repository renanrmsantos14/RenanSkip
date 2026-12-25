package br.renan.renanskip;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Tela única com três abas (Início, Gesto, Registro) sob um cabeçalho fixo e uma barra de abas flutuante.
 * UI feita em código, sem AndroidX; as decisões visuais estão no DESIGN.md.
 */
public class MainActivity extends Activity {
    private static final int HOME = 0, GESTURE = 1;
    private static final String NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS";
    /** Tempo que o serviço tem para subir depois de pedido; passou disso sem subir, a tela diz que parou. */
    private static final long STARTING_MS = 3000;
    /** Distância, em dp, entre a barra de abas e o fim da tela. */
    private static final int NAV_MARGIN_DP = 18;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable rerender = this::render;
    private SharedPreferences prefs;
    private Ui ui;
    private HomePage home;
    private GesturePage gesture;
    private LogPage log;
    private View[] pages;
    private NavBar nav;
    private View header;
    private TextView chip;
    private ObjectAnimator chipPulse;
    private Updater.Release release;
    private boolean downloading;
    private int tab;
    private long startingUntil;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences(SkipService.PREFS, MODE_PRIVATE);
        ui = new Ui(this);

        home = new HomePage(this, ui, prefs.getBoolean(SkipService.KEY_ONLY_LOCKED, true));
        gesture = new GesturePage(ui);
        log = new LogPage(this, ui);
        pages = new View[]{home, gesture, log};
        tab = saved == null ? HOME : saved.getInt("tab");
        FrameLayout stack = new FrameLayout(this);
        for (int i = 0; i < pages.length; i++) {
            pages[i].setVisibility(i == tab ? View.VISIBLE : View.GONE);
            stack.addView(pages[i]);
        }

        header = header();
        LinearLayout column = ui.column();
        column.addView(header);
        column.addView(stack, new LinearLayout.LayoutParams(-1, 0, 1));

        nav = new NavBar(ui, new String[]{"Início", "Gesto", "Registro"}, this::show);
        nav.select(tab);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(ui.bg);
        root.addView(column);
        root.addView(nav, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        setContentView(root);
        edgeToEdge(root);

        if (saved == null) { // só na abertura; ao girar ou trocar de tema a tela volta pronta
            ui.rise(header, 0);
            home.enter();
            ui.rise(nav, 7);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        SkipService.onState = rerender; // o serviço subir ou cair muda a tela na hora
        sync();
        checkUpdate();
    }

    @Override protected void onPause() {
        super.onPause();
        SkipService.onState = null;
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (chipPulse != null) chipPulse.cancel();
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override public void onBackPressed() {
        if (tab != HOME) show(HOME); else super.onBackPressed();
    }

    /** Na aba Gesto as teclas de volume são do treino: contam como toque e não mexem no volume de verdade. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (tab != GESTURE || (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN)) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) gesture.key(code == KeyEvent.KEYCODE_VOLUME_UP ? 1 : -1);
        return true;
    }

    // ---------- estado ----------

    /** Liga ou desliga o serviço conforme a preferência; também é o "Reiniciar" quando o sistema o encerrou. */
    void sync() {
        SkipService.sync(this, "app");
        startingUntil = SystemClock.uptimeMillis() + STARTING_MS;
        render();
        handler.removeCallbacks(rerender);
        handler.postDelayed(rerender, STARTING_MS + 50); // se até lá não subiu, a tela passa a dizer "Parado"
    }

    private void render() {
        boolean on = prefs.getBoolean(SkipService.KEY_ENABLED, false), running = SkipService.running;
        boolean starting = on && !running && SystemClock.uptimeMillis() < startingUntil;
        home.render(on, running, starting, Sistema.bateriaLiberada(this), Sistema.economia(this), Sistema.autostart(this),
                Quedas.em24h(Quedas.ler(this), System.currentTimeMillis()));
    }

    void setEnabled(boolean on) {
        prefs.edit().putBoolean(SkipService.KEY_ENABLED, on).apply();
        // pede a notificação na hora em que ela passa a existir (o aviso fixo do serviço), não ao abrir o app
        if (on && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{NOTIFICATIONS}, 1);
        sync();
    }

    void setOnlyLocked(boolean on) { prefs.edit().putBoolean(SkipService.KEY_ONLY_LOCKED, on).apply(); }

    /** Abre uma tela do sistema que diz respeito a este app (bateria, instalar apps). */
    void openSystem(String action) {
        startActivity(new Intent(action, Uri.parse("package:" + getPackageName())));
    }

    // ---------- abas ----------

    private void show(int index) {
        if (index == tab) return;
        View out = pages[tab], in = pages[index];
        tab = index;
        nav.select(index);
        if (index == HOME) render(); // o Registro pode ter limpado as quedas que a Início conta
        for (View p : pages) {
            p.animate().cancel();
            if (p != out && p != in) p.setVisibility(View.GONE);
        }
        in.setVisibility(View.VISIBLE);
        if (!Ui.motion()) {
            out.setVisibility(View.GONE);
            in.setAlpha(1);
            in.setTranslationY(0);
            return;
        }
        // a que sai some rápido; a que entra sobe um pouco, logo em seguida
        out.animate().alpha(0).setStartDelay(0).setDuration(120).setInterpolator(Ui.OUT).withEndAction(() -> out.setVisibility(View.GONE));
        Ui.enter(in, 0, ui.dp(10), 280, 60);
    }

    // ---------- cabeçalho e atualização ----------

    private View header() {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        View tile = new View(this);
        tile.setBackground(new LayerDrawable(new Drawable[]{ui.round(ui.dark ? ui.surface2 : 0xFF111214, 9), new Chevrons(0x80FFFFFF, Ui.LIME)}));
        h.addView(tile, new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30)));

        TextView name = ui.text("", 17, ui.ink, 500);
        SpannableStringBuilder n = new SpannableStringBuilder("renan›skip");
        n.setSpan(new ForegroundColorSpan(ui.muted), 0, 5, 0);
        n.setSpan(new StyleSpan(Typeface.BOLD), 6, 10, 0);
        name.setTypeface(Typeface.MONOSPACE);
        name.setText(n);
        name.setPadding(ui.dp(10), 0, 0, 0);
        h.addView(name, new LinearLayout.LayoutParams(0, -2, 1));

        chip = ui.pill("", 12, ui.muted, 500, 11, v -> installUpdate());
        h.addView(chip, new LinearLayout.LayoutParams(-2, ui.dp(28)));
        renderChip();
        return h;
    }

    /** O selo do topo mostra a versão; com versão nova no GitHub, vira o botão de atualizar. */
    private void renderChip() {
        boolean update = release != null;
        chip.setClickable(update && !downloading);
        chip.setText(!update ? "v" + BuildConfig.VERSION_NAME : downloading ? "Baixando " + release.version + "…" : "Atualizar · " + release.version);
        chip.setTextColor(update ? ui.fillInk : ui.muted);
        chip.setTypeface(ui.face(update ? 600 : 500));
        chip.setBackground(update ? ui.round(ui.fill, Ui.PILL) : ui.outlined(Color.TRANSPARENT, Ui.PILL));
        if (chipPulse != null) chipPulse.cancel();
        chipPulse = null;
        chip.setAlpha(1);
        if (downloading && Ui.motion()) { // sem progresso real do download: o selo respira enquanto baixa
            chipPulse = ObjectAnimator.ofFloat(chip, View.ALPHA, 1, .55f);
            chipPulse.setDuration(700);
            chipPulse.setRepeatMode(ValueAnimator.REVERSE);
            chipPulse.setRepeatCount(ValueAnimator.INFINITE);
            chipPulse.start();
        }
    }

    private void showUpdate(Updater.Release r) {
        boolean appeared = release == null && r != null;
        release = r;
        renderChip();
        if (appeared && Ui.motion() && chip.isLaidOut()) {
            chip.setScaleX(.9f);
            chip.setScaleY(.9f);
            chip.animate().scaleX(1).scaleY(1).setStartDelay(0).setDuration(320).setInterpolator(Ui.OUT);
        }
    }

    private void checkUpdate() {
        if (downloading) return;
        new Thread(() -> {
            try {
                Updater.Release r = Updater.newer();
                runOnUiThread(() -> showUpdate(r));
            } catch (Exception ignored) { } // sem internet: tenta de novo na próxima abertura
        }).start();
    }

    private void installUpdate() {
        Updater.Release r = release;
        if (r == null) return;
        if (!getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(this, "Permita instalar apps do RenanSkip e volte aqui", Toast.LENGTH_LONG).show();
            openSystem(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
            return;
        }
        downloading = true;
        renderChip();
        new Thread(() -> {
            Exception failure = null;
            try {
                Updater.install(getApplicationContext(), r);
            } catch (Exception e) {
                failure = e;
            }
            Exception failed = failure;
            runOnUiThread(() -> {
                // baixou: agora é a confirmação do Android. Se a pessoa desistir lá, o botão está de volta.
                downloading = false;
                renderChip();
                if (failed != null) Toast.makeText(this, "Falha na atualização: " + failed.getMessage(), Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    // ---------- janela ----------

    /** O conteúdo vai de ponta a ponta, por baixo das barras do sistema; o respiro vem das medidas que o sistema informa. */
    private void edgeToEdge(View root) {
        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!ui.dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        root.setSystemUiVisibility(flags);
        insets(0, 0);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            // deitado, com a navegação de 3 botões, a barra do sistema fica na lateral: o conteúdo não entra embaixo dela
            v.setPadding(in.getSystemWindowInsetLeft(), 0, in.getSystemWindowInsetRight(), 0);
            insets(in.getSystemWindowInsetTop(), in.getSystemWindowInsetBottom());
            return in;
        });
    }

    private void insets(int top, int bottom) {
        header.setPadding(ui.dp(Ui.SIDE), top + ui.dp(10), ui.dp(Ui.SIDE), ui.dp(4));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) nav.getLayoutParams();
        lp.bottomMargin = bottom + ui.dp(NAV_MARGIN_DP);
        nav.setLayoutParams(lp);
        int clear = bottom + ui.dp(NAV_MARGIN_DP + NavBar.HEIGHT_DP + 20); // o que a barra de abas cobre, mais um respiro
        home.inset(clear);
        gesture.inset(clear);
        log.inset(clear);
    }
}
