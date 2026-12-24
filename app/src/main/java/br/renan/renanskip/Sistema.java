package br.renan.renanskip;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;

/** O que o aparelho permite ao app ficar vivo em segundo plano; lido pela tela e pelo diagnóstico. */
final class Sistema {
    /** App-op do Autostart no HyperOS/MIUI; não existe no Android puro nem no SDK. */
    private static final int OP_AUTOSTART = 10008;

    static boolean economia(Context c) {
        return c.getSystemService(PowerManager.class).isPowerSaveMode();
    }

    static boolean bateriaLiberada(Context c) {
        return c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName());
    }

    /** TRUE ligado, FALSE desligado, null quando o aparelho não informa (fora do HyperOS/MIUI). */
    static Boolean autostart(Context c) {
        try {
            Object modo = AppOpsManager.class.getMethod("checkOpNoThrow", int.class, int.class, String.class)
                    .invoke(c.getSystemService(AppOpsManager.class), OP_AUTOSTART, Process.myUid(), c.getPackageName());
            return (Integer) modo == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return null;
        }
    }

    static String resumo(Context c) {
        Boolean auto = autostart(c);
        return "economia " + (economia(c) ? "ligada" : "desligada")
                + " · bateria " + (bateriaLiberada(c) ? "liberada" : "restrita")
                + " · autostart " + (auto == null ? "?" : auto ? "ligado" : "desligado");
    }

    static void abrirAutostart(Context c) {
        abrir(c, new Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"));
    }

    /** Economia de bateria do app no HyperOS: é ali que se escolhe "Sem restrições". */
    static void abrirEconomiaDoApp(Context c) {
        abrir(c, new Intent().setClassName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
                .putExtra("package_name", c.getPackageName())
                .putExtra("package_label", "RenanSkip"));
    }

    /** Tela própria do HyperOS/MIUI; se ela não existir neste aparelho, abre os detalhes do app. */
    private static void abrir(Context c, Intent hyper) {
        try {
            c.startActivity(hyper);
        } catch (RuntimeException e) {
            c.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.getPackageName())));
        }
    }
}
