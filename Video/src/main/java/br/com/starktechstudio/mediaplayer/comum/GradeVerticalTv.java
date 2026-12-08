// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.comum;

import android.content.Context;
import android.view.View;
import android.view.ViewParent;

import androidx.leanback.widget.VerticalGridView;

/**
 * Grade da TV (2.2.1) que deixa o foco sair por cima e por baixo. A VerticalGridView do Leanback, por padrão, só
 * deixa sair pelos lados: ↑ da primeira fileira e ↓ da última ficavam parados (só ← e → saíam). Aqui, na primeira
 * fileira o ↑ e na última o ↓ seguem a busca de foco da tela (as sub-abas, os botões, a barra Tocando agora). No meio
 * da grade, nada muda: o Leanback continua rolando e criando as fileiras seguintes.
 */
public class GradeVerticalTv extends VerticalGridView {

    private int colunas = 1;

    public GradeVerticalTv(Context contexto) {
        super(contexto);
    }

    /** Use no lugar de {@link #setNumColumns(int)}: a grade precisa saber quantas colunas tem. */
    public void definirColunas(int numero) {
        colunas = Math.max(1, numero);
        setNumColumns(colunas);
    }

    @Override
    public View focusSearch(View foco, int direcao) {
        View achado = super.focusSearch(foco, direcao);
        if (direcao != View.FOCUS_UP && direcao != View.FOCUS_DOWN) return achado;
        // Achou outro item ou algo fora: segue; só o foco parado (ou nada) passa pela regra das pontas
        if (achado != null && achado != foco) return achado;
        View item = foco == null ? null : findContainingItemView(foco);
        if (item == null || getAdapter() == null) return achado;
        int posicao = getChildAdapterPosition(item);
        if (posicao == NO_POSITION) return achado;
        boolean primeiraFileira = posicao < colunas;
        boolean ultimaFileira = posicao >= getAdapter().getItemCount() - colunas;
        if ((direcao == View.FOCUS_UP && !primeiraFileira) || (direcao == View.FOCUS_DOWN && !ultimaFileira)) return achado;
        ViewParent pai = getParent();
        if (pai == null) return achado;
        View fora = pai.focusSearch(foco, direcao);
        return fora != null && !dentro(fora) ? fora : achado;
    }

    private boolean dentro(View v) {
        for (ViewParent p = v.getParent(); p != null; p = p.getParent()) {
            if (p == this) return true;
        }
        return false;
    }
}
