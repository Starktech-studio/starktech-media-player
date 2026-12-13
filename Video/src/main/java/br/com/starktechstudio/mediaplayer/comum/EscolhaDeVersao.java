// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.comum;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.archos.mediacenter.video.R;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import br.com.starktechstudio.mediaplayer.dados.Modelo.Titulo;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Versao;
import br.com.starktechstudio.mediaplayer.dados.ModeloMusicas;

/**
 * Escolha da versão nos Detalhes (2.2.0): "Versão" e uma pílula por arquivo do título ("4K", "1080p", e
 * "Dispositivo" ou "Servidor" quando as duas origens existem). A escolhida fica azul; na TV, a do foco fica branca.
 * OK ou toque escolhe: o Assistir, o Continuar, os capítulos e o Áudio e legendas passam a ser dela. Some sem versões.
 */
public final class EscolhaDeVersao {

    /** Quem guarda a escolha e relê a tela. */
    public interface AoEscolher {
        void escolher(String idVersao);
    }

    public final LinearLayout view;
    private final boolean tv;
    private final AoEscolher aoEscolher;
    private final List<TextView> pilulas = new ArrayList<>();
    private final List<String> ids = new ArrayList<>();
    private List<String> rotulosMostrados = new ArrayList<>();

    public EscolhaDeVersao(Context contexto, boolean tv, AoEscolher aoEscolher) {
        this.tv = tv;
        this.aoEscolher = aoEscolher;
        view = new LinearLayout(contexto);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setVisibility(View.GONE);
    }

    /** Mostra as versões do título; com as mesmas de antes, só troca a escolhida (o foco fica onde está). */
    public void mostrar(Titulo titulo) {
        if (titulo == null || !titulo.temVersoes()) {
            view.setVisibility(View.GONE);
            return;
        }
        Context contexto = view.getContext();
        List<String> rotulos = rotulos(contexto, titulo.versoes);
        List<String> novosIds = new ArrayList<>();
        for (Versao v : titulo.versoes) novosIds.add(v.id);
        if (!rotulos.equals(rotulosMostrados) || !novosIds.equals(ids)) montar(contexto, rotulos, novosIds, origensComIcone(titulo.versoes));
        for (int i = 0; i < pilulas.size(); i++) pilulas.get(i).setSelected(ids.get(i).equals(titulo.versaoEscolhida));
        view.setVisibility(View.VISIBLE);
    }

    /** A pílula da versão escolhida (ou a primeira), para o foco da TV; nula escondida. */
    public View pilulaEscolhida() {
        if (view.getVisibility() != View.VISIBLE || pilulas.isEmpty()) return null;
        for (TextView p : pilulas) if (p.isSelected()) return p;
        return pilulas.get(0);
    }

    /** 2.2.3: com o mesmo título no aparelho e no servidor, cada pílula ganha o ícone da origem (HD ou nuvem). */
    @androidx.annotation.Nullable
    private static List<ModeloMusicas.Origem> origensComIcone(List<Versao> versoes) {
        Set<ModeloMusicas.Origem> origens = new HashSet<>();
        List<ModeloMusicas.Origem> lista = new ArrayList<>();
        for (Versao v : versoes) {
            origens.add(v.origem);
            lista.add(v.origem);
        }
        return origens.size() > 1 ? lista : null;
    }

    private void montar(Context contexto, List<String> rotulos, List<String> novosIds,
                        @androidx.annotation.Nullable List<ModeloMusicas.Origem> origens) {
        view.removeAllViews();
        pilulas.clear();
        ids.clear();
        ids.addAll(novosIds);
        rotulosMostrados = rotulos;
        TextView titulo = Textos.rotulo(contexto, contexto.getString(R.string.st_versao_do_titulo), tv ? 15 : 13);
        view.addView(titulo);
        int altura = Medidas.px(contexto, tv ? 48 : 40);
        int lado = Medidas.px(contexto, tv ? 24 : 18);
        for (int i = 0; i < rotulos.size(); i++) {
            final String id = novosIds.get(i);
            TextView p = Textos.novo(contexto, rotulos.get(i), R.font.st_inter_extrabold, tv ? 19 : 15, R.color.st_texto);
            p.setTextColor(ContextCompat.getColorStateList(contexto, R.color.st_cor_pilula_subaba));
            p.setBackgroundResource(R.drawable.st_pilula_subaba);
            p.setGravity(Gravity.CENTER);
            p.setPadding(lado, 0, lado, 0);
            if (origens != null) {
                ModeloMusicas.Origem o = origens.get(i);
                int tamanho = Math.round(p.getTextSize() * 1.15f);
                p.setCompoundDrawablePadding(Math.round(p.getTextSize() / 2.5f));
                Icones.noTexto(p, PecasDetalhe.iconeDaOrigem(o), tamanho, ContextCompat.getColor(contexto, PecasDetalhe.corDaOrigem(o)));
            }
            p.setFocusable(true);
            p.setClickable(true);
            p.setId(View.generateViewId());
            p.setOnClickListener(v -> {
                if (!v.isSelected()) aoEscolher.escolher(id);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, altura);
            lp.setMarginStart(Medidas.px(contexto, i == 0 ? 16 : 10));
            view.addView(p, lp);
            pilulas.add(p);
        }
    }

    /** "4K", "1080p"; com as duas origens, mais " · Dispositivo" ou " · Servidor"; só a origem se a qualidade é igual. */
    static List<String> rotulos(Context contexto, List<Versao> versoes) {
        Set<String> qualidades = new HashSet<>();
        Set<ModeloMusicas.Origem> origens = new HashSet<>();
        for (Versao v : versoes) {
            qualidades.add(v.qualidade == null ? "" : v.qualidade);
            origens.add(v.origem);
        }
        boolean comQualidade = qualidades.size() > 1 || origens.size() == 1;
        boolean comOrigem = origens.size() > 1;
        List<String> rotulos = new ArrayList<>();
        int n = 1;
        for (Versao v : versoes) {
            List<String> partes = new ArrayList<>();
            if (comQualidade) {
                partes.add(v.qualidade == null || v.qualidade.isEmpty()
                        ? contexto.getString(R.string.st_versao_n, n) : v.qualidade);
            }
            if (comOrigem) {
                partes.add(contexto.getString(v.origem == ModeloMusicas.Origem.SERVIDOR
                        ? R.string.st_versao_servidor : R.string.st_versao_dispositivo));
            }
            rotulos.add(android.text.TextUtils.join(" · ", partes));
            n++;
        }
        return rotulos;
    }
}
