package br.renan.renanskip;

import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Aba que rola: uma coluna com as margens da tela. */
class Page extends ScrollView {
    final Ui ui;
    final LinearLayout col;

    Page(Ui ui) {
        super(ui.context);
        this.ui = ui;
        setClipToPadding(false);
        setFillViewport(true);
        col = ui.column();
        col.setPadding(ui.dp(Ui.SIDE), ui.dp(Ui.TOP), ui.dp(Ui.SIDE), 0);
        addView(col);
    }

    /** Espaço no fim da rolagem para o conteúdo não ficar atrás da barra de abas. */
    void inset(int bottom) { setPadding(0, 0, 0, bottom); }
}
