// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.comum;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.archos.mediacenter.video.R;

import java.util.List;

import br.com.starktechstudio.mediaplayer.dados.ModeloMusicas.Musica;
import br.com.starktechstudio.mediaplayer.dados.RepositorioMusicas;
import br.com.starktechstudio.mediaplayer.musica.DestinoDownloads;
import br.com.starktechstudio.mediaplayer.musica.Downloads;

/**
 * Janela dos downloads (2.2.3), na TV e no tablet: onde grava (HD ou memória interna, com o sistema de arquivos), a
 * música em cópia com a capa, a barra, os MB e a velocidade; a fila ("3 de 12") e as próximas; o aviso do último
 * problema; Ocultar (a cópia segue em segundo plano) e Cancelar downloads. Ao esvaziar a fila, o resumo ("Pronto").
 * Abre sozinha no primeiro Baixar, pelo "Baixando 3 de 12" e pela notificação.
 */
public class DownloadsActivity extends AppCompatActivity {

    private static final int PROXIMAS = 3;

    /** Abre a janela (do Baixar, do botão do andamento). */
    public static void abrir(Context contexto) {
        Intent intent = new Intent(contexto, DownloadsActivity.class);
        if (!(contexto instanceof android.app.Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        contexto.startActivity(intent);
    }

    private boolean tv;
    private Downloads downloads;
    private TextView subtitulo;
    private TextView destino;
    private LinearLayout blocoAtual;
    private FrameLayout lugarDaCapa;
    private String capaMostrada;
    private TextView nomeAtual;
    private TextView artistaAtual;
    private ProgressBar barraAtual;
    private TextView bytesAtual;
    private TextView porcento;
    private LinearLayout blocoFila;
    private ProgressBar barraFila;
    private TextView textoFila;
    private LinearLayout proximas;
    private TextView aviso;
    private LinearLayout blocoPronto;
    private TextView textoPronto;
    private Button ocultar;
    private Button cancelar;
    private final Runnable aoMudar = this::atualizar;
    private final Runnable aoAndar = this::mostrarProgresso;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        tv = Aparelho.ehTv(this);
        setTheme(tv ? R.style.Theme_StarkTech_Menu_Tv : R.style.Theme_StarkTech_Menu);
        super.onCreate(savedInstanceState);
        setFinishOnTouchOutside(true);
        downloads = Downloads.de(this);

        LinearLayout caixa = new LinearLayout(this);
        caixa.setOrientation(LinearLayout.VERTICAL);
        caixa.setBackgroundResource(R.drawable.st_fundo_menu);
        int dentro = Medidas.px(this, 44);
        caixa.setPadding(dentro, dentro, dentro, dentro);
        caixa.setContentDescription(getString(R.string.st_downloads_titulo));

        // Cabeçalho: ícone num círculo azul, "Downloads" e o andamento
        LinearLayout cabecalho = new LinearLayout(this);
        cabecalho.setOrientation(LinearLayout.HORIZONTAL);
        cabecalho.setGravity(Gravity.CENTER_VERTICAL);
        int ladoSelo = Medidas.px(this, 84);
        ImageView selo = new ImageView(this);
        selo.setImageResource(R.drawable.st_ic_baixar);
        ImageViewCompat.setImageTintList(selo, ContextCompat.getColorStateList(this, R.color.st_texto));
        GradientDrawable circulo = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{ContextCompat.getColor(this, R.color.st_azul), 0xFF1D4ED8});
        circulo.setShape(GradientDrawable.OVAL);
        selo.setBackground(circulo);
        int folga = ladoSelo / 4;
        selo.setPadding(folga, folga, folga, folga);
        cabecalho.addView(selo, new LinearLayout.LayoutParams(ladoSelo, ladoSelo));
        LinearLayout titulos = new LinearLayout(this);
        titulos.setOrientation(LinearLayout.VERTICAL);
        TextView titulo = Textos.novo(this, getString(R.string.st_downloads_titulo), R.font.st_inter_black, 40, R.color.st_texto);
        titulo.setLetterSpacing(-0.02f);
        titulos.addView(titulo);
        subtitulo = PecasMusica.linha(this, "", R.font.st_inter_semibold, 20, R.color.st_texto_secundario);
        titulos.addView(subtitulo, PecasMusica.comTopo(Medidas.px(this, 4)));
        LinearLayout.LayoutParams lpTitulos = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpTitulos.setMarginStart(Medidas.px(this, 24));
        cabecalho.addView(titulos, lpTitulos);
        caixa.addView(cabecalho);

        // Onde grava: pílula com o ícone do HD
        destino = Textos.novo(this, "", R.font.st_inter_bold, 18, R.color.st_texto);
        GradientDrawable pilula = new GradientDrawable();
        pilula.setCornerRadius(Medidas.px(this, 100));
        pilula.setColor(ContextCompat.getColor(this, R.color.st_branco_8));
        destino.setBackground(pilula);
        int ph = Medidas.px(this, 20);
        int pv = Medidas.px(this, 10);
        destino.setPadding(ph, pv, ph, pv);
        destino.setGravity(Gravity.CENTER_VERTICAL);
        destino.setCompoundDrawablePadding(Medidas.px(this, 10));
        LinearLayout.LayoutParams lpDestino = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpDestino.topMargin = Medidas.px(this, 28);
        caixa.addView(destino, lpDestino);

        // A música em cópia: capa, nome, artista, barra, MB e velocidade
        blocoAtual = new LinearLayout(this);
        blocoAtual.setOrientation(LinearLayout.HORIZONTAL);
        blocoAtual.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable cartao = new GradientDrawable();
        cartao.setCornerRadius(Medidas.px(this, 28));
        cartao.setColor(ContextCompat.getColor(this, R.color.st_branco_8));
        blocoAtual.setBackground(cartao);
        int dentroCartao = Medidas.px(this, 24);
        blocoAtual.setPadding(dentroCartao, dentroCartao, dentroCartao, dentroCartao);
        lugarDaCapa = new FrameLayout(this);
        int ladoCapa = Medidas.px(this, 128);
        blocoAtual.addView(lugarDaCapa, new LinearLayout.LayoutParams(ladoCapa, ladoCapa));
        LinearLayout textosAtual = new LinearLayout(this);
        textosAtual.setOrientation(LinearLayout.VERTICAL);
        nomeAtual = PecasMusica.linha(this, "", R.font.st_inter_bold, 24, R.color.st_texto);
        textosAtual.addView(nomeAtual);
        artistaAtual = PecasMusica.linha(this, "", R.font.st_inter_semibold, 18, R.color.st_texto_apagado);
        textosAtual.addView(artistaAtual, PecasMusica.comTopo(Medidas.px(this, 4)));
        barraAtual = barra();
        LinearLayout.LayoutParams lpBarra = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Medidas.px(this, 12));
        lpBarra.topMargin = Medidas.px(this, 18);
        textosAtual.addView(barraAtual, lpBarra);
        LinearLayout linhaBytes = new LinearLayout(this);
        linhaBytes.setOrientation(LinearLayout.HORIZONTAL);
        bytesAtual = PecasMusica.linha(this, "", R.font.st_inter_semibold, 16, R.color.st_texto_apagado);
        linhaBytes.addView(bytesAtual, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        porcento = Textos.novo(this, "", R.font.st_inter_extrabold, 16, R.color.st_azul);
        linhaBytes.addView(porcento);
        textosAtual.addView(linhaBytes, PecasMusica.comTopo(Medidas.px(this, 10)));
        LinearLayout.LayoutParams lpTextosAtual = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpTextosAtual.setMarginStart(Medidas.px(this, 24));
        blocoAtual.addView(textosAtual, lpTextosAtual);
        LinearLayout.LayoutParams lpAtual = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpAtual.topMargin = Medidas.px(this, 24);
        caixa.addView(blocoAtual, lpAtual);

        // A fila: barra do total e as próximas
        blocoFila = new LinearLayout(this);
        blocoFila.setOrientation(LinearLayout.VERTICAL);
        LinearLayout linhaFila = new LinearLayout(this);
        linhaFila.setOrientation(LinearLayout.HORIZONTAL);
        linhaFila.setGravity(Gravity.CENTER_VERTICAL);
        linhaFila.addView(Textos.rotulo(this, getString(R.string.st_downloads_fila), 14));
        barraFila = barra();
        LinearLayout.LayoutParams lpBarraFila = new LinearLayout.LayoutParams(0, Medidas.px(this, 8), 1f);
        lpBarraFila.setMarginStart(Medidas.px(this, 18));
        lpBarraFila.setMarginEnd(Medidas.px(this, 18));
        linhaFila.addView(barraFila, lpBarraFila);
        textoFila = Textos.novo(this, "", R.font.st_inter_bold, 16, R.color.st_texto_secundario);
        linhaFila.addView(textoFila);
        blocoFila.addView(linhaFila);
        proximas = new LinearLayout(this);
        proximas.setOrientation(LinearLayout.VERTICAL);
        blocoFila.addView(proximas, PecasMusica.comTopo(Medidas.px(this, 10)));
        LinearLayout.LayoutParams lpFila = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpFila.topMargin = Medidas.px(this, 28);
        caixa.addView(blocoFila, lpFila);

        // Pronto: o resumo da última fila
        blocoPronto = new LinearLayout(this);
        blocoPronto.setOrientation(LinearLayout.HORIZONTAL);
        blocoPronto.setGravity(Gravity.CENTER_VERTICAL);
        ImageView feito = new ImageView(this);
        feito.setImageResource(R.drawable.st_ic_check);
        ImageViewCompat.setImageTintList(feito, ContextCompat.getColorStateList(this, R.color.st_origem_baixada));
        int ladoFeito = Medidas.px(this, 48);
        blocoPronto.addView(feito, new LinearLayout.LayoutParams(ladoFeito, ladoFeito));
        textoPronto = Textos.novo(this, "", R.font.st_inter_bold, 22, R.color.st_texto);
        LinearLayout.LayoutParams lpPronto = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpPronto.setMarginStart(Medidas.px(this, 18));
        blocoPronto.addView(textoPronto, lpPronto);
        LinearLayout.LayoutParams lpBlocoPronto = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpBlocoPronto.topMargin = Medidas.px(this, 28);
        caixa.addView(blocoPronto, lpBlocoPronto);

        // Aviso (âmbar): o HD não grava, sem espaço, servidor fora
        aviso = Textos.novo(this, "", R.font.st_inter_semibold, 17, R.color.st_aviso);
        GradientDrawable fundoAviso = new GradientDrawable();
        fundoAviso.setCornerRadius(Medidas.px(this, 18));
        fundoAviso.setColor(ContextCompat.getColor(this, R.color.st_aviso_14));
        aviso.setBackground(fundoAviso);
        aviso.setPadding(ph, pv + pv / 2, ph, pv + pv / 2);
        aviso.setCompoundDrawablePadding(Medidas.px(this, 12));
        LinearLayout.LayoutParams lpAviso = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpAviso.topMargin = Medidas.px(this, 24);
        caixa.addView(aviso, lpAviso);

        // Ocultar (segue em segundo plano) e Cancelar downloads
        LinearLayout botoes = new LinearLayout(this);
        botoes.setOrientation(LinearLayout.HORIZONTAL);
        botoes.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        cancelar = PecasMusica.botao(this, R.string.st_musicas_cancelar_downloads, R.drawable.st_ic_fechar, false);
        cancelar.setOnClickListener(v -> downloads.cancelar());
        botoes.addView(cancelar);
        ocultar = PecasMusica.botao(this, R.string.st_downloads_ocultar, R.drawable.st_ic_descer, true);
        ocultar.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams lpOcultar = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpOcultar.setMarginStart(Medidas.px(this, 16));
        botoes.addView(ocultar, lpOcultar);
        LinearLayout.LayoutParams lpBotoes = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpBotoes.topMargin = Medidas.px(this, 36);
        caixa.addView(botoes, lpBotoes);

        int largura = Math.min(Medidas.px(this, 1000), getResources().getDisplayMetrics().widthPixels - Medidas.px(this, 48));
        setContentView(caixa, new ViewGroup.LayoutParams(largura, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (tv) ocultar.post(ocultar::requestFocus);
    }

    private ProgressBar barra() {
        ProgressBar barra = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        barra.setProgressDrawable(ContextCompat.getDrawable(this, R.drawable.st_progresso));
        barra.setIndeterminate(false);
        barra.setMax(1000);
        return barra;
    }

    @Override
    protected void onResume() {
        super.onResume();
        downloads.ouvir(aoMudar);
        downloads.ouvirProgresso(aoAndar);
        atualizar();
    }

    @Override
    protected void onPause() {
        downloads.deixarDeOuvir(aoMudar);
        downloads.deixarDeOuvirProgresso(aoAndar);
        super.onPause();
    }

    /** A fila, o destino, o aviso e o estado (baixando ou pronto). */
    private void atualizar() {
        int[] andamento = downloads.andamento();
        boolean baixando = andamento[1] > 0;
        DestinoDownloads.Situacao s = downloads.situacao();
        mostrarDestino(s);

        if (baixando) {
            subtitulo.setText(getString(R.string.st_musicas_baixando, Math.max(andamento[0], 1), andamento[1]));
            textoFila.setText(getString(R.string.st_downloads_n_de_m, Math.max(andamento[0], 1), andamento[1]));
            barraFila.setProgress(Math.round(1000f * Math.max(andamento[0] - 1, 0) / andamento[1]));
            proximas.removeAllViews();
            RepositorioMusicas repositorio = RepositorioMusicas.de(this);
            List<String> seguintes = downloads.proximas(PROXIMAS);
            if (!seguintes.isEmpty()) proximas.addView(Textos.rotulo(this, getString(R.string.st_downloads_a_seguir), 13));
            for (String caminho : seguintes) {
                Musica m = repositorio.musica(caminho);
                String nome = m != null ? m.titulo : br.com.starktechstudio.mediaplayer.motor.ArquivosDaBiblioteca.nome(caminho);
                String artista = m != null && m.artista != null ? " · " + m.artista : "";
                TextView linha = PecasMusica.linha(this, nome + artista, R.font.st_inter_semibold, 17, R.color.st_texto_secundario);
                Icones.noTexto(linha, R.drawable.st_ic_musicas, Math.round(linha.getTextSize()), ContextCompat.getColor(this, R.color.st_texto_apagado));
                linha.setCompoundDrawablePadding(Medidas.px(this, 12));
                proximas.addView(linha, PecasMusica.comTopo(Medidas.px(this, 8)));
            }
            int restantes = downloads.naFila() - 1 - seguintes.size();
            if (restantes > 0) {
                proximas.addView(PecasMusica.linha(this, getResources().getQuantityString(R.plurals.st_downloads_mais_n, restantes, restantes),
                        R.font.st_inter_semibold, 16, R.color.st_texto_apagado), PecasMusica.comTopo(Medidas.px(this, 8)));
            }
            blocoAtual.setVisibility(View.VISIBLE);
            blocoFila.setVisibility(View.VISIBLE);
            blocoPronto.setVisibility(View.GONE);
            cancelar.setVisibility(View.VISIBLE);
            ocultar.setText(R.string.st_downloads_ocultar);
            mostrarProgresso();
        } else {
            int[] rodada = downloads.ultimaRodada();
            subtitulo.setText(rodada[0] + rodada[1] > 0 ? getString(R.string.st_downloads_pronto) : getString(R.string.st_downloads_nada));
            String resumo = getResources().getQuantityString(R.plurals.st_downloads_n_baixadas, rodada[0], rodada[0]);
            if (rodada[1] > 0) resumo += " · " + getResources().getQuantityString(R.plurals.st_downloads_n_falharam, rodada[1], rodada[1]);
            textoPronto.setText(resumo);
            blocoAtual.setVisibility(View.GONE);
            blocoFila.setVisibility(View.GONE);
            blocoPronto.setVisibility(rodada[0] + rodada[1] > 0 ? View.VISIBLE : View.GONE);
            cancelar.setVisibility(View.GONE);
            ocultar.setText(R.string.st_fechar);
        }

        String erro = downloads.ultimoErro();
        String textoAviso = s.hdRecusou ? getString(s.soLeitura || "NTFS".equals(s.sistema)
                ? R.string.st_downloads_hd_so_leitura : R.string.st_downloads_hd_recusou) : erro;
        if (s.modo == DestinoDownloads.Modo.PASTA_DO_APP && s.noHd && textoAviso == null) {
            textoAviso = getString(R.string.st_downloads_pasta_do_app);
        }
        aviso.setVisibility(textoAviso == null ? View.GONE : View.VISIBLE);
        if (textoAviso != null) {
            aviso.setText(textoAviso);
            Icones.noTexto(aviso, R.drawable.st_ic_info, Math.round(aviso.getTextSize() * 1.2f), ContextCompat.getColor(this, R.color.st_aviso));
        }
    }

    /** "HD · exFAT" ou "Memória interna", com o ícone. */
    private void mostrarDestino(DestinoDownloads.Situacao s) {
        String texto;
        if (s.noHd) {
            texto = s.sistema != null ? getString(R.string.st_downloads_salvando_hd_sistema, s.sistema) : getString(R.string.st_downloads_salvando_hd);
        } else {
            texto = getString(R.string.st_downloads_salvando_interna);
        }
        destino.setText(texto);
        int cor = ContextCompat.getColor(this, s.noHd ? R.color.st_origem_aparelho : R.color.st_texto_secundario);
        Icones.noTexto(destino, R.drawable.st_ic_hd, Math.round(destino.getTextSize() * 1.2f), cor);
    }

    /** A música em cópia: capa, nome, barra, "12,4 MB de 38,0 MB · 4,2 MB/s" e a porcentagem. */
    private void mostrarProgresso() {
        Downloads.Progresso p = downloads.progresso();
        if (p == null || blocoAtual.getVisibility() != View.VISIBLE) {
            if (p == null && blocoAtual.getVisibility() == View.VISIBLE) {
                nomeAtual.setText(R.string.st_downloads_preparando);
                artistaAtual.setText("");
                bytesAtual.setText("");
                porcento.setText("");
                barraAtual.setProgress(0);
            }
            return;
        }
        nomeAtual.setText(p.nome);
        artistaAtual.setText(p.artista != null ? p.artista : "");
        int fracao = p.total > 0 ? (int) Math.min(1000, p.copiados * 1000 / p.total) : 0;
        barraAtual.setProgress(fracao);
        porcento.setText((fracao / 10) + "%");
        StringBuilder bytes = new StringBuilder(Formatter.formatShortFileSize(this, p.copiados));
        if (p.total > 0) bytes.append(' ').append(getString(R.string.st_downloads_de)).append(' ').append(Formatter.formatShortFileSize(this, p.total));
        if (p.porSegundo > 0) bytes.append(" · ").append(Formatter.formatShortFileSize(this, p.porSegundo)).append("/s");
        bytesAtual.setText(bytes);
        Musica m = RepositorioMusicas.de(this).musica(p.caminho);
        String capa = m != null && m.capa != null ? m.capa : "";
        if (!capa.equals(capaMostrada) || lugarDaCapa.getChildCount() == 0) {
            capaMostrada = capa;
            lugarDaCapa.removeAllViews();
            int lado = lugarDaCapa.getLayoutParams().width;
            lugarDaCapa.addView(PecasMusica.capa(this, lado, m != null ? m.cor : 0xFF1E293B, m != null ? m.capa : null,
                    R.drawable.st_ic_musicas, false));
        }
    }
}
