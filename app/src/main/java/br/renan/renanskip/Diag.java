package br.renan.renanskip;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Registro curto de eventos (últimas linhas) para diagnosticar sem ADB; visto na tela do app. */
final class Diag {
    private static final int MAX = 200;
    static final String FILE = "diag.txt";
    private static final SimpleDateFormat FMT = new SimpleDateFormat("dd/MM HH:mm:ss.SSS", Locale.ROOT);
    private static final String SEP = "  ";

    static synchronized void log(Context c, String msg) {
        Log.d("RenanSkip", msg);
        append(c, FILE, FMT.format(new Date()) + SEP + msg, MAX);
    }

    static synchronized void clear(Context c) {
        file(c, FILE).delete();
        file(c, Quedas.FILE).delete();
    }

    /** O que o botão Copiar leva: as quedas e o registro inteiro. */
    static String relatorio(Context c) {
        List<String> d = lines(c, FILE);
        String eventos = d.isEmpty() ? "Sem eventos ainda." : String.join("\n", d);
        String resumo = Quedas.resumo(Quedas.ler(c), System.currentTimeMillis());
        return resumo.isEmpty() ? eventos : resumo + "\n\n" + eventos;
    }

    /** Acrescenta uma linha ao arquivo, guardando só as últimas {@code max}. */
    static synchronized void append(Context c, String file, String line, int max) {
        List<String> lines = lines(c, file);
        lines.add(line);
        if (lines.size() > max) lines = lines.subList(lines.size() - max, lines.size());
        try { Files.write(file(c, file).toPath(), lines, StandardCharsets.UTF_8); } catch (Exception ignored) { }
    }

    static synchronized List<String> lines(Context c, String file) {
        try { return new ArrayList<>(Files.readAllLines(file(c, file).toPath(), StandardCharsets.UTF_8)); }
        catch (Exception e) { return new ArrayList<>(); }
    }

    /** Muda sempre que o registro ou as quedas mudam: quem os mostra usa para não reler os arquivos à toa. */
    static long stamp(Context c) {
        File d = file(c, FILE), q = file(c, Quedas.FILE);
        return (d.lastModified() * 31 + d.length()) * 31 + q.lastModified() + q.length();
    }

    /** Hora do dia ("HH:mm:ss") de uma linha gravada por log(). */
    static String time(String line) { return line.indexOf(SEP) >= 14 ? line.substring(6, 14) : ""; }

    /** Mensagem de uma linha gravada por log(), sem a data. */
    static String message(String line) {
        int cut = line.indexOf(SEP);
        return cut < 0 ? line : line.substring(cut + SEP.length());
    }

    private static File file(Context c, String name) { return new File(c.getFilesDir(), name); }
}
