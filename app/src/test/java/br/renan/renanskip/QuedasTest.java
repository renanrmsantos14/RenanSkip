package br.renan.renanskip;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

public class QuedasTest {
    private static final long H = 60 * 60 * 1000L;
    // 24/12/2026 12:00 em São Paulo.
    private static final long AGORA = 1_798_124_400_000L;

    @Test public void motivoDizQuemEncerrou() {
        assertEquals("parada forçada", Quedas.motivo(10, 0));
        assertEquals("falta de memória", Quedas.motivo(3, 0));
        assertEquals("morto por sinal 9", Quedas.motivo(2, 9));
        assertEquals("motivo 99", Quedas.motivo(99, 0));
    }

    @Test public void textoLevaADescricaoDoAndroidNumaLinhaSo() {
        assertEquals("parada forçada · stop br.renan.renanskip due to from pid 1234",
                Quedas.texto(10, 0, "stop br.renan.renanskip\n due to   from pid 1234"));
        assertEquals("encerrado pelo sistema", Quedas.texto(13, 0, null));
        assertEquals("encerrado pelo sistema", Quedas.texto(13, 0, "  "));
    }

    @Test public void textoCortaDescricaoLonga() {
        String longa = String.join("", Collections.nCopies(30, "abcde"));
        String t = Quedas.texto(13, 0, longa);
        assertEquals("encerrado pelo sistema · " + longa.substring(0, 90) + "…", t);
    }

    @Test public void duracaoEmUnidadeLegivel() {
        assertEquals("40 s", Quedas.duracao(40_000));
        assertEquals("12 min", Quedas.duracao(12 * 60_000));
        assertEquals("1h26", Quedas.duracao(86 * 60_000));
        assertEquals("3h05", Quedas.duracao(185 * 60_000));
        assertEquals("2 dias", Quedas.duracao(50 * H));
        assertEquals("0 s", Quedas.duracao(-5));
    }

    @Test public void contaSoAsQuedasDasUltimas24h() {
        List<String> linhas = Arrays.asList(
                (AGORA - 30 * H) + "\tfalta de memória",
                (AGORA - 23 * H) + "\tparada forçada",
                (AGORA - H) + "\tparada forçada",
                "linha quebrada");
        assertEquals(2, Quedas.em24h(linhas, AGORA));
    }

    @Test public void resumoMostraAsCincoMaisNovasPrimeiro() {
        TimeZone antes = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"));
        try {
            assertEquals("", Quedas.resumo(Collections.emptyList(), AGORA));
            List<String> linhas = Arrays.asList(
                    (AGORA - 30 * H) + "\tq1", (AGORA - 6 * H) + "\tq2", (AGORA - 5 * H) + "\tq3",
                    (AGORA - 4 * H) + "\tq4", (AGORA - 3 * H) + "\tq5", (AGORA - 2 * H) + "\tparada forçada · parado 1h26");
            assertEquals("Quedas: 5 em 24 h\n"
                    + "24/12 10:00  parada forçada · parado 1h26\n"
                    + "24/12 09:00  q5\n24/12 08:00  q4\n24/12 07:00  q3\n24/12 06:00  q2",
                    Quedas.resumo(linhas, AGORA));
        } finally {
            TimeZone.setDefault(antes);
        }
    }
}
