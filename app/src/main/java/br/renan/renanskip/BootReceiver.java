package br.renan.renanskip;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Religa o serviço sem abrir o app: ao ligar o celular, ao atualizar e no alarme do vigia. */
public class BootReceiver extends BroadcastReceiver {
    static final String VIGIA = "br.renan.renanskip.VIGIA";

    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        SkipService.sync(c, VIGIA.equals(a) ? "vigia" : Intent.ACTION_BOOT_COMPLETED.equals(a) ? "boot" : "atualização");
    }
}
