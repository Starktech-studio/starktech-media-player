// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.tablet;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.archos.mediacenter.video.R;

import br.com.starktechstudio.mediaplayer.comum.Navegacao.Aba;

/**
 * Itens da barra lateral do tablet (2.2.2): os mesmos na tela principal e no Tocando agora. Início em
 * destaque (ícone e texto em amarelo); quem chama decide o que o toque faz.
 */
public final class BarraLateralTablet {

    /** O que fazer ao tocar no item de índice {@code indice} de {@code abas}. */
    public interface AoTocar {
        void aoTocar(int indice);
    }

    private BarraLateralTablet() {}

    /** Põe um item por aba em {@code barra}, na ordem de {@code abas}, e devolve os itens nessa ordem. */
    public static View[] montar(Context contexto, ViewGroup barra, Aba[] abas, AoTocar aoTocar) {
        LayoutInflater inflater = LayoutInflater.from(contexto);
        View[] itens = new View[abas.length];
        for (int i = 0; i < abas.length; i++) {
            final int indice = i;
            View item = inflater.inflate(R.layout.st_tablet_item_barra, barra, false);
            ImageView icone = item.findViewById(R.id.st_item_barra_icone);
            TextView texto = item.findViewById(R.id.st_item_barra_texto);
            icone.setImageResource(abas[i].icone);
            texto.setText(abas[i].nome);
            // Início em destaque: ícone e texto em amarelo, parado ou ativo
            if (abas[i] == Aba.INICIO) {
                int amarelo = ContextCompat.getColor(contexto, R.color.st_amarelo_marca);
                ImageViewCompat.setImageTintList(icone, ColorStateList.valueOf(amarelo));
                texto.setTextColor(amarelo);
                item.setBackgroundResource(R.drawable.st_item_barra_inicio);
            }
            item.setOnClickListener(v -> aoTocar.aoTocar(indice));
            barra.addView(item);
            itens[i] = item;
        }
        return itens;
    }
}
