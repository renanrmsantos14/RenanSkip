package br.renan.renanskip;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Quedas: vezes em que o processo morreu com o serviço ligado. Quem morre não consegue
 * registrar nada, então o serviço deixa uma marca no Android ao subir, e o motivo vem do
 * histórico do próprio sistema (Android 11+), lido quando o serviço volta.
 * Cada queda é uma linha "momento em ms, tabulação, texto".
 */
final class Quedas {
    static final String FILE = "quedas.txt";
    private static final int MAX = 20, NA_TELA = 5;
    private static final long DIA_MS = 24 * 60 * 60 * 1000L;
    private static final String KEY_SEEN = "exit_seen";
    private static final byte[] LIGADO = {1};

    /** O registro de morte que o Android guarda leva esta marca: é ela que diz se o serviço estava ligado. */
    static void marcar(Context c, boolean ligado) {
        if (Build.VERSION.SDK_INT < 30) return;
        // A documentação avisa que o sistema pode recusar chamadas demais; sem a marca só se perde o registro.
        try { c.getSystemService(ActivityManager.class).setProcessStateSummary(ligado ? LIGADO : null); }
        catch (RuntimeException ignored) { }
    }

    /** Guarda os encerramentos que ainda não tinham sido vistos; devolve o texto do mais recente ou null. */
    static String registrar(Context c) {
        if (Build.VERSION.SDK_INT < 30) return null;
        SharedPreferences p = c.getSharedPreferences(SkipService.PREFS, Context.MODE_PRIVATE);
        // Primeira leitura é a falta da preferência, não o valor 0: com o histórico vazio ela fica em 0.
        boolean primeira = !p.contains(KEY_SEEN);
        long antes = p.getLong(KEY_SEEN, 0), visto = antes, agora = System.currentTimeMillis();
        List<ApplicationExitInfo> exits = c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(null, 0, MAX);
        String ultima = null;
        for (int i = exits.size() - 1; i >= 0; i--) { // a lista vem do mais novo para o mais antigo
            ApplicationExitInfo e = exits.get(i);
            if (e.getTimestamp() <= antes) continue;
            visto = Math.max(visto, e.getTimestamp());
            // Na primeira leitura o histórico é de antes desta versão: sem marca e sem saber quando voltou.
            byte[] marca = e.getProcessStateSummary();
            boolean comServico = primeira || (marca != null && marca.length > 0);
            if (!comServico || e.getReason() == ApplicationExitInfo.REASON_PACKAGE_UPDATED) continue;
            ultima = texto(e.getReason(), e.getStatus(), e.getDescription());
            if (i == 0 && !primeira) ultima += " · parado " + duracao(agora - e.getTimestamp());
            Diag.append(c, FILE, e.getTimestamp() + "\t" + ultima, MAX);
        }
        p.edit().putLong(KEY_SEEN, visto).apply();
        return ultima;
    }

    static List<String> ler(Context c) { return Diag.lines(c, FILE); }

    // ---------- texto (sem Android: testado em QuedasTest) ----------

    static String motivo(int reason, int status) {
        switch (reason) {
            case ApplicationExitInfo.REASON_EXIT_SELF: return "saiu sozinho";
            case ApplicationExitInfo.REASON_SIGNALED: return "morto por sinal " + status;
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "falta de memória";
            case ApplicationExitInfo.REASON_CRASH:
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "erro no app";
            case ApplicationExitInfo.REASON_ANR: return "travou (ANR)";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "uso excessivo de recursos";
            case ApplicationExitInfo.REASON_USER_REQUESTED: return "parada forçada";
            case ApplicationExitInfo.REASON_DEPENDENCY_DIED: return "dependência morreu";
            case ApplicationExitInfo.REASON_OTHER: return "encerrado pelo sistema";
            case ApplicationExitInfo.REASON_FREEZER: return "congelador do sistema";
            default: return "motivo " + reason;
        }
    }

    /** Motivo e, quando o Android informa, a descrição dele (é ela que diz quem pediu). */
    static String texto(int reason, int status, String descricao) {
        String d = descricao == null ? "" : descricao.replaceAll("\\s+", " ").trim();
        if (d.length() > 90) d = d.substring(0, 90) + "…";
        return d.isEmpty() ? motivo(reason, status) : motivo(reason, status) + " · " + d;
    }

    static String duracao(long ms) {
        long min = ms / 60_000;
        if (min < 1) return Math.max(0, ms / 1000) + " s";
        if (min < 60) return min + " min";
        if (min < 48 * 60) return min / 60 + "h" + String.format(Locale.ROOT, "%02d", min % 60);
        return min / (24 * 60) + " dias";
    }

    static int em24h(List<String> linhas, long agora) {
        int n = 0;
        for (String l : linhas) if (agora - quando(l) < DIA_MS) n++;
        return n;
    }

    /** Bloco do diagnóstico: contagem em 24 h e as últimas quedas, da mais nova para a mais antiga. */
    static String resumo(List<String> linhas, long agora) {
        if (linhas.isEmpty()) return "";
        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM HH:mm", Locale.ROOT);
        StringBuilder sb = new StringBuilder("Quedas: " + em24h(linhas, agora) + " em 24 h");
        for (int i = linhas.size() - 1; i >= Math.max(0, linhas.size() - NA_TELA); i--) {
            String l = linhas.get(i);
            sb.append('\n').append(fmt.format(new Date(quando(l)))).append("  ").append(l.substring(l.indexOf('\t') + 1));
        }
        return sb.toString();
    }

    private static long quando(String linha) {
        try { return Long.parseLong(linha.substring(0, Math.max(0, linha.indexOf('\t')))); }
        catch (NumberFormatException e) { return 0; }
    }
}
