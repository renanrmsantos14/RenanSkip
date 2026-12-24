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
    private static final String FILE = "diag.txt";
    private static final SimpleDateFormat FMT = new SimpleDateFormat("dd/MM HH:mm:ss.SSS", Locale.ROOT);

    static synchronized void log(Context c, String msg) {
        Log.d("RenanSkip", msg);
        append(c, FILE, FMT.format(new Date()) + "  " + msg, MAX);
    }

    static synchronized void clear(Context c) {
        file(c, FILE).delete();
        file(c, Quedas.FILE).delete();
    }

    /** O que a tela mostra e o botão Copiar leva: as quedas e as últimas linhas do registro. */
    static String relatorio(Context c, List<String> quedas, int ultimas) {
        List<String> d = lines(c, FILE);
        String eventos = d.isEmpty() ? "Sem eventos ainda." : String.join("\n", d.subList(Math.max(0, d.size() - ultimas), d.size()));
        String resumo = Quedas.resumo(quedas, System.currentTimeMillis());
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

    private static File file(Context c, String name) { return new File(c.getFilesDir(), name); }
}
