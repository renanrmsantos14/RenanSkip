package br.renan.renanskip;

import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.KeyEvent;

import java.util.regex.Pattern;

/**
 * Gesto único, com a tela acesa, no AOD ou 100% apagada: dois toques rápidos no volume
 * (DOUBLE_TAP_MS). O Android não entrega a tecla de volume a apps comuns com a tela
 * bloqueada, mas o volume de mídia muda e o sistema avisa (VOLUME_CHANGED_ACTION).
 * Dois passos na mesma direção dentro da janela = toque duplo: trocamos a faixa, vibramos
 * e devolvemos o volume ao valor de antes do primeiro toque.
 */
public class SkipService extends Service {
    static final String PREFS = "prefs", KEY_ENABLED = "enabled", KEY_ONLY_LOCKED = "only_locked";
    private static final String EXTRA_VIA = "via";
    /**
     * Intervalo do vigia, o alarme que religa o serviço quando o sistema mata o processo. O alarme é
     * inexato: o Android pode atrasá-lo em até 75% do intervalo (10 min viram de 10 a 17,5 min).
     * Não cobre a "parada forçada": nela o Android apaga os alarmes e só o usuário reabre o app.
     */
    private static final long VIGIA_MS = 10 * 60 * 1000L;
    /** Estado lido pela tela (mesmo processo). */
    static volatile boolean running;
    /** Avisa a tela aberta quando o serviço sobe ou cai; a tela põe e tira. */
    static Runnable onState;
    /** Lê de volta a linha escrita por tapLine. Grupos: sinal, intervalo em ms, "duplo" ou "lento". */
    static final Pattern TAP_LINE = Pattern.compile("toque ([+−]) intervalo=(\\d+)ms(?: → (duplo|lento))?");
    /** Como começa, no diagnóstico, a linha de uma queda do serviço. */
    static final String FALL_LINE = "queda: ";
    private static final String ACTION_VOLUME = "android.media.VOLUME_CHANGED_ACTION";
    private static final String EXTRA_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE";
    private static final String EXTRA_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE";
    private static final String EXTRA_PREV = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE";

    static final long DOUBLE_TAP_MS = 250; // intervalo máximo entre os dois toques
    /** Segundo toque até aqui, fora da janela do duplo, é um duplo lento; depois disso é um toque novo. */
    static final long SLOW_MAX_MS = 1200;
    private static final long RESTART_WINDOW_MS = 3000; // players recomeçam a faixa se já passou disso
    private static final long SETTLE_MS = 350;     // sem passos por esse tempo = tecla solta

    private final Handler handler = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private long lastEvent, ignoreUntil, lastPreviousAt, lastSkipAt;
    private static final long SKIP_GRACE_MS = 5000;
    private int direction, pressStartVolume;
    private boolean fired, anunciado;
    private final Runnable release = this::onRelease;
    private static final long UPDATE_EVERY_MS = 6 * 60 * 60 * 1000L;
    private final Runnable updateCheck = new Runnable() {
        @Override public void run() {
            new Thread(SkipService.this::notifyUpdate).start();
            handler.postDelayed(this, UPDATE_EVERY_MS);
        }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { onVolume(i); }
    };
    private boolean economia;
    /** Só registra no diagnóstico; não muda o comportamento. */
    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (PowerManager.ACTION_POWER_SAVE_MODE_CHANGED.equals(a)) {
                // O Android repete este aviso quando só a política da economia muda: registra só a troca.
                boolean agora = Sistema.economia(c);
                if (agora == economia) return;
                economia = agora;
                Diag.log(c, "economia de energia " + (agora ? "ligou" : "desligou"));
                return;
            }
            Diag.log(c, Intent.ACTION_SCREEN_OFF.equals(a) ? "tela apagou" : "tela acendeu");
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        audio = getSystemService(AudioManager.class);
        running = true;
        stateChanged();
        Quedas.marcar(this, true);
        economia = Sistema.economia(this);
        IntentFilter f = new IntentFilter(ACTION_VOLUME);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(receiver, f);
        handler.postDelayed(updateCheck, 60_000);
        IntentFilter sf = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        sf.addAction(Intent.ACTION_SCREEN_ON);
        sf.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        registerReceiver(screenReceiver, sf);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
        if (!anunciado) { // 1º comando desta instância: registra a queda anterior e como o serviço voltou
            anunciado = true;
            String queda = Quedas.registrar(this);
            if (queda != null) Diag.log(this, FALL_LINE + queda);
            // Sem intent, quem religou foi o próprio Android (START_STICKY).
            String via = intent == null ? "sistema" : intent.getStringExtra(EXTRA_VIA);
            Diag.log(this, "serviço iniciou · v" + BuildConfig.VERSION_NAME + " · via " + via + " · " + Sistema.resumo(this));
        }
        return START_STICKY;
    }

    @Override public void onTaskRemoved(Intent rootIntent) {
        Diag.log(this, "app tirado dos recentes");
    }

    @Override public void onDestroy() {
        Diag.log(this, "serviço parou");
        // A marca só sai quando o usuário desliga: se foi o sistema que parou, a morte seguinte ainda é queda.
        Quedas.marcar(this, getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_ENABLED, false));
        unregisterReceiver(screenReceiver);
        running = false;
        stateChanged();
        unregisterReceiver(receiver);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private static void stateChanged() {
        Runnable r = onState;
        if (r != null) r.run();
    }

    /** Linha de um toque no diagnóstico; a aba Registro a lê com TAP_LINE. */
    private static String tapLine(int d, long gap, boolean fast, boolean slow) {
        return "toque " + (d > 0 ? "+" : "−") + " intervalo=" + gap + "ms" + (fast ? " → duplo" : slow ? " → lento" : "");
    }

    private void onVolume(Intent i) {
        if (i.getIntExtra(EXTRA_TYPE, -1) != AudioManager.STREAM_MUSIC) return;
        Diag.log(this, "volume " + i.getIntExtra(EXTRA_PREV, -1) + "→" + i.getIntExtra(EXTRA_VALUE, -1));
        int value = i.getIntExtra(EXTRA_VALUE, -1), prev = i.getIntExtra(EXTRA_PREV, -1);
        if (value < 0 || prev < 0 || value == prev) return;
        long now = SystemClock.elapsedRealtime();
        if (now < ignoreUntil) return; // mudança feita por nós mesmos

        if (fired) { // passos logo após disparar (ex.: tecla segurada): desfaz cada um na hora
            if (value == pressStartVolume) return; // é o nosso próprio ajuste
            lastEvent = now;
            lockVolume();
            handler.removeCallbacks(release);
            handler.postDelayed(release, SETTLE_MS);
            return;
        }

        int d = Integer.signum(value - prev);
        long gap = now - lastEvent;
        boolean fast = d == direction && gap <= DOUBLE_TAP_MS;
        // lento: segundo toque na mesma tecla que passou da janela (a direção zera depois de um duplo que trocou a faixa)
        boolean slow = d == direction && !fast && gap <= SLOW_MAX_MS;
        Diag.log(this, tapLine(d, gap, fast, slow));
        if (!fast) pressStartVolume = prev; // 1º toque: volume a restaurar
        direction = d;
        lastEvent = now;

        if (fast && allowedNow()) {
            fired = true;
            lockVolume();
            if (d > 0) sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT); else previous();
            vibrate(this, d > 0);
            handler.postDelayed(release, SETTLE_MS);
        }
    }

    private boolean allowedNow() {
        if (!getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_ONLY_LOCKED, true)) return true;
        boolean locked = getSystemService(KeyguardManager.class).isKeyguardLocked();
        boolean screenOff = !getSystemService(PowerManager.class).isInteractive();
        return locked || screenOff;
    }

    private void lockVolume() {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, pressStartVolume, 0);
    }

    private void onRelease() {
        ignoreUntil = SystemClock.elapsedRealtime() + 300;
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) != pressStartVolume) lockVolume();
        fired = false;
        direction = 0; // o próximo toque começa um novo par
    }

    /** Players recomeçam a faixa no "anterior" se ela já passou de ~3 s; aí mandamos dois. */
    private void previous() {
        long now = SystemClock.elapsedRealtime();
        boolean justWentBack = now - lastPreviousAt < RESTART_WINDOW_MS;
        lastPreviousAt = now;
        sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        if (!justWentBack) handler.postDelayed(() -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS), 300);
    }

    private void sendMediaKey(int code) {
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    /** Próxima: uma vibração. Anterior: duas curtas. */
    static void vibrate(Context c, boolean next) {
        Vibrator v = c.getSystemService(Vibrator.class);
        if (v == null) return;
        long[] pattern = next ? new long[]{0, 150} : new long[]{0, 80, 90, 80};
        v.vibrate(VibrationEffect.createWaveform(pattern, -1));
    }

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("svc", "Serviço ativo", NotificationManager.IMPORTANCE_MIN));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "svc")
                .setSmallIcon(android.R.drawable.ic_media_next)
                .setContentTitle("RenanSkip ativo")
                .setContentText("Toque 2× rápido no volume + / −")
                .setContentIntent(open)
                .setOngoing(true)
                .build();
    }

    /** Avisa por notificação quando há versão nova (uma vez por versão). */
    private void notifyUpdate() {
        try {
            Updater.Release r = Updater.newer();
            android.content.SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
            if (r == null || r.version.equals(p.getString("notified", ""))) return;
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("upd", "Atualizações", NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
            nm.notify(2, new Notification.Builder(this, "upd")
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("RenanSkip v" + r.version + " disponível")
                    .setContentText("Toque para atualizar")
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build());
            p.edit().putString("notified", r.version).apply();
        } catch (Exception ignored) { } // sem internet: tenta no próximo ciclo
    }

    /** Deixa o serviço como a preferência manda. {@code via} diz quem pediu e vai para o diagnóstico. */
    static void sync(Context c, String via) {
        boolean on = c.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_ENABLED, false);
        // Em segundo plano o Android 12+ só deixa religar com a bateria liberada: sem ela o alarme
        // nem é agendado, e qualquer outra tentativa recusada vai para o diagnóstico.
        vigia(c, on && Sistema.bateriaLiberada(c));
        Intent i = new Intent(c, SkipService.class).putExtra(EXTRA_VIA, via);
        if (!on) c.stopService(i);
        else if (!running) {
            try { c.startForegroundService(i); }
            catch (IllegalStateException e) { Diag.log(c, "não religou via " + via + ": " + e.getClass().getSimpleName()); }
        }
    }

    /** Agenda (ou cancela) a próxima conferência; cada conferência chama o sync e agenda a seguinte. */
    private static void vigia(Context c, boolean on) {
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, new Intent(c, BootReceiver.class).setAction(BootReceiver.VIGIA),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        // Acorda o aparelho: sem isso, com a tela apagada o Android segura o alarme por até 1 h.
        if (on) am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + VIGIA_MS, pi);
        else am.cancel(pi);
    }
}
