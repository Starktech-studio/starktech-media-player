// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.comum;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.ImageViewCompat;

import com.archos.mediacenter.video.R;

import br.com.starktechstudio.mediaplayer.comum.Navegacao.Aba;
import br.com.starktechstudio.mediaplayer.dados.ModeloMusicas.Musica;
import br.com.starktechstudio.mediaplayer.dados.RepositorioMusicas;
import br.com.starktechstudio.mediaplayer.musica.Fila;
import br.com.starktechstudio.mediaplayer.musica.Tocador;
import br.com.starktechstudio.mediaplayer.tablet.BarraLateralTablet;

/**
 * Tocando agora (1.5): capa grande, nome, artista e álbum, a barra com o tempo e os botões Aleatório,
 * Anterior, Tocar ou pausar, Próxima e Repetir; embaixo, Fila e Ir para o álbum. TV: a barra recebe o foco
 * e ← / → andam 10 s; tablet: tocar ou arrastar na barra. Abre também pela notificação. 2.2.2: no tablet e no
 * celular, o modelo do Spotify do carro ({@link #montarTablet}).
 */
public class TocandoAgoraActivity extends AppCompatActivity {

    private static final int PASSO_MS = 10_000;

    private boolean tv;
    private Tocador tocador;
    private FrameLayout lugarDaCapa;
    private TextView titulo;
    private TextView artista;
    private TextView tempo;
    private TextView duracao;
    private BarraCapitulosView barra;
    private ImageButton tocarPausar;
    private ImageButton aleatorio;
    private ImageButton repetir;
    /** Só na TV (no tablet ficam no ⋯). */
    @Nullable
    private TextView album;
    @Nullable
    private Button irParaAlbum;
    /** Só no tablet: o cartão na cor da capa. */
    @Nullable
    private View cartao;
    private Integer corDoCartao;
    private String capaMostrada;
    /** ⋯ do tablet: "Recolher o player" volta com RESULT_OK e a tela fecha (a barra do que toca fica embaixo). */
    private final ActivityResultLauncher<Intent> opcoesDoPlayer = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getResultCode() == RESULT_OK) finish();
            });
    /** Tablet: arrastando na barra, a posição da tela é a do dedo. */
    private float fracaoArrastada = -1;
    private final Runnable aoMudar = this::atualizar;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(Aparelho.tema(this));
        super.onCreate(savedInstanceState);
        tv = Aparelho.ehTv(this);
        tocador = Tocador.de(this);

        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundResource(R.color.st_fundo);
        raiz.addView(new FundoAnimado(this), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (tv) montarTv(raiz);
        else montarTablet(raiz);
        setContentView(raiz);
        if (tv) tocarPausar.post(tocarPausar::requestFocus);
    }

    /** TV: o Tocando agora de antes (capa à esquerda; a barra recebe o foco e ← / → andam 10 s). */
    private void montarTv(FrameLayout raiz) {
        LinearLayout pagina = new LinearLayout(this);
        pagina.setOrientation(LinearLayout.VERTICAL);
        int lateral = getResources().getDimensionPixelSize(R.dimen.st_tv_margem_lateral);
        pagina.setPadding(lateral, Medidas.px(this, 36), lateral, Medidas.px(this, 36));
        pagina.addView(PecasMusica.topo(this, getString(R.string.st_musicas_tocando_agora)));

        LinearLayout corpo = new LinearLayout(this);
        corpo.setOrientation(LinearLayout.HORIZONTAL);
        corpo.setGravity(Gravity.CENTER_VERTICAL);
        lugarDaCapa = new FrameLayout(this);
        int lado = Math.min(Medidas.px(this, 640), getResources().getDisplayMetrics().heightPixels - Medidas.px(this, 260));
        lado = Math.max(lado, Medidas.px(this, 240));
        corpo.addView(lugarDaCapa, new LinearLayout.LayoutParams(lado, lado));

        LinearLayout lado2 = new LinearLayout(this);
        lado2.setOrientation(LinearLayout.VERTICAL);
        titulo = Textos.novo(this, "", R.font.st_inter_black, 60, R.color.st_texto);
        titulo.setLetterSpacing(-0.02f);
        titulo.setMaxLines(2);
        titulo.setEllipsize(android.text.TextUtils.TruncateAt.END);
        lado2.addView(titulo);
        artista = PecasMusica.linha(this, "", R.font.st_inter_bold, 28, R.color.st_texto_secundario);
        lado2.addView(artista, PecasMusica.comTopo(Medidas.px(this, 14)));
        album = PecasMusica.linha(this, "", R.font.st_inter_semibold, 22, R.color.st_texto_apagado);
        lado2.addView(album, PecasMusica.comTopo(Medidas.px(this, 8)));

        criarBarra();
        LinearLayout.LayoutParams lpBarra = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Medidas.px(this, 44));
        lpBarra.topMargin = Medidas.px(this, 44);
        lado2.addView(barra, lpBarra);
        LinearLayout tempos = new LinearLayout(this);
        tempos.setOrientation(LinearLayout.HORIZONTAL);
        tempo = Textos.novo(this, "0:00", R.font.st_inter_bold, 20, R.color.st_texto_secundario);
        tempos.addView(tempo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        duracao = Textos.novo(this, "0:00", R.font.st_inter_bold, 20, R.color.st_texto_apagado);
        tempos.addView(duracao);
        lado2.addView(tempos, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout botoes = new LinearLayout(this);
        botoes.setOrientation(LinearLayout.HORIZONTAL);
        botoes.setGravity(Gravity.CENTER_VERTICAL);
        int ladoBotao = PecasMusica.ladoBotaoIcone(this) * 3 / 2;
        aleatorio = PecasMusica.botaoIcone(this, R.drawable.st_ic_aleatorio, R.string.st_musicas_aleatorio);
        aleatorio.setOnClickListener(v -> tocador.alternarAleatorio());
        botoes.addView(aleatorio, new LinearLayout.LayoutParams(ladoBotao, ladoBotao));
        ImageButton anterior = PecasMusica.botaoIcone(this, R.drawable.st_ic_cap_anterior, R.string.st_musicas_anterior);
        anterior.setOnClickListener(v -> tocador.anterior());
        botoes.addView(anterior, lpBotao(ladoBotao));
        tocarPausar = PecasMusica.botaoIcone(this, R.drawable.st_ic_pausar, R.string.st_pausar);
        tocarPausar.setBackgroundResource(R.drawable.st_botao_primario);
        tocarPausar.setOnClickListener(v -> tocador.pausarOuContinuar());
        int ladoGrande = ladoBotao * 4 / 3;
        botoes.addView(tocarPausar, lpBotao(ladoGrande));
        ImageButton proxima = PecasMusica.botaoIcone(this, R.drawable.st_ic_cap_proximo, R.string.st_musicas_proxima);
        proxima.setOnClickListener(v -> tocador.proxima());
        botoes.addView(proxima, lpBotao(ladoBotao));
        repetir = PecasMusica.botaoIcone(this, R.drawable.st_ic_repetir, R.string.st_musicas_repetir);
        repetir.setOnClickListener(v -> tocador.trocarRepetir());
        botoes.addView(repetir, lpBotao(ladoBotao));
        lado2.addView(botoes, PecasMusica.comTopo(Medidas.px(this, 36)));

        LinearLayout mais = new LinearLayout(this);
        mais.setOrientation(LinearLayout.HORIZONTAL);
        Button fila = PecasMusica.botao(this, R.string.st_musicas_fila, R.drawable.st_ic_fila, false);
        fila.setOnClickListener(v -> MenuMusicaActivity.abrirFila(this));
        mais.addView(fila);
        irParaAlbum = PecasMusica.botao(this, R.string.st_musicas_ir_album, R.drawable.st_ic_disco, false);
        irParaAlbum.setOnClickListener(v -> {
            Musica m = tocador.atual();
            if (m != null && RepositorioMusicas.de(this).album(m.idAlbum) != null) TelasMusica.abrirAlbum(this, m.idAlbum);
        });
        LinearLayout.LayoutParams lpAlbum = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpAlbum.setMarginStart(Medidas.px(this, 14));
        mais.addView(irParaAlbum, lpAlbum);
        // 2.2.0: fecha o player (para a música e esvazia a fila); a tela some sozinha no atualizar()
        Button fechar = PecasMusica.botao(this, R.string.st_musicas_fechar_player, R.drawable.st_ic_fechar, false);
        fechar.setOnClickListener(v -> tocador.parar());
        LinearLayout.LayoutParams lpFechar = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpFechar.setMarginStart(Medidas.px(this, 14));
        mais.addView(fechar, lpFechar);
        lado2.addView(mais, PecasMusica.comTopo(Medidas.px(this, 28)));

        LinearLayout.LayoutParams lpLado = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpLado.setMarginStart(Medidas.px(this, 64));
        corpo.addView(lado2, lpLado);
        LinearLayout.LayoutParams lpCorpo = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lpCorpo.topMargin = Medidas.px(this, 24);
        pagina.addView(corpo, lpCorpo);

        raiz.addView(pagina, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** Barra do tempo: TV, ← / → andam 10 s com ela em foco; tablet, tocar ou arrastar. */
    private void criarBarra() {
        barra = new BarraCapitulosView(this);
        barra.definirTv(tv);
        if (tv) {
            barra.setFocusable(true);
            barra.setForeground(ContextCompat.getDrawable(this, R.drawable.st_foco_tv));
            barra.setOnKeyListener((v, tecla, evento) -> {
                if (evento.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (tecla == KeyEvent.KEYCODE_DPAD_LEFT) {
                    tocador.irPara(tocador.posicaoMs() - PASSO_MS);
                    return true;
                }
                if (tecla == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    tocador.irPara(tocador.posicaoMs() + PASSO_MS);
                    return true;
                }
                return false;
            });
        } else {
            barra.definirAoArrastar((fracao, soltou) -> {
                fracaoArrastada = soltou ? -1 : fracao;
                if (soltou) tocador.irPara(Math.round(fracao * tocador.duracaoMs()));
                atualizar();
            });
        }
    }

    /**
     * Tablet e celular (2.2.2, no modelo do Spotify do carro): a barra lateral do app à esquerda, com Músicas
     * marcada (tocar numa aba fecha o player e abre a aba); ao lado, um cartão na cor da capa com ⋯ (Recolher o
     * player, Fila, Ir para o álbum, Fechar o player) e o símbolo do app no topo; nome da música e da banda, a
     * barra do tempo e Aleatório, Anterior, Tocar ou pausar, Próxima e Repetir à esquerda; a capa grande à
     * direita. Tela estreita (celular em pé): sem a barra lateral e com a capa em cima.
     */
    private void montarTablet(FrameLayout raiz) {
        boolean largo = getResources().getConfiguration().screenWidthDp >= 600;
        float densidade = getResources().getDisplayMetrics().density;
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.HORIZONTAL);
        tela.setBaselineAligned(false);
        BordasSistema.aplicar(tela, true, false, true, false);
        int larguraBarra = 0;
        if (largo) {
            larguraBarra = getResources().getDimensionPixelSize(R.dimen.st_tablet_barra_lateral);
            ScrollView rolagemBarra = new ScrollView(this);
            rolagemBarra.setBackgroundResource(R.color.st_barra_lateral);
            rolagemBarra.setFillViewport(true);
            rolagemBarra.setVerticalScrollBarEnabled(false);
            LinearLayout barraLateral = new LinearLayout(this);
            barraLateral.setOrientation(LinearLayout.VERTICAL);
            barraLateral.setGravity(Gravity.CENTER_HORIZONTAL);
            barraLateral.setPadding(0, Math.round(22 * densidade), 0, 0);
            barraLateral.setContentDescription(getString(R.string.st_secoes));
            BordasSistema.aplicar(barraLateral, false, true, false, true);
            Aba[] abas = Navegacao.emOrdem(this, Aba.values());
            View[] itens = BarraLateralTablet.montar(this, barraLateral, abas, indice -> {
                Navegacao.abrirAba(this, abas[indice]);
                finish();
            });
            for (int i = 0; i < abas.length; i++) {
                itens[i].setVisibility(Preferencias.abaLigada(this, abas[i]) ? View.VISIBLE : View.GONE);
                itens[i].setSelected(abas[i] == Aba.MUSICAS);
            }
            rolagemBarra.addView(barraLateral, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tela.addView(rolagemBarra, new LinearLayout.LayoutParams(larguraBarra, ViewGroup.LayoutParams.MATCH_PARENT));
            View borda = new View(this);
            borda.setBackgroundResource(R.color.st_borda);
            tela.addView(borda, new LinearLayout.LayoutParams(Math.max(1, Math.round(densidade)), ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // Cartão: rola só se não couber (fonte grande, celular deitado)
        androidx.core.widget.NestedScrollView rolagem = new androidx.core.widget.NestedScrollView(this);
        rolagem.setFillViewport(true);
        rolagem.setVerticalScrollBarEnabled(false);
        rolagem.setOverScrollMode(View.OVER_SCROLL_NEVER);
        int margem = Medidas.px(this, 32);
        rolagem.setPadding(margem, margem, margem, margem);
        rolagem.setClipToPadding(false);
        BordasSistema.aplicar(rolagem, false, true, false, true);

        LinearLayout cartao = new LinearLayout(this);
        cartao.setOrientation(LinearLayout.VERTICAL);
        int dentro = Medidas.px(this, largo ? 56 : 36);
        cartao.setPadding(dentro, Medidas.px(this, 36), dentro, Medidas.px(this, 48));
        this.cartao = cartao;

        // Topo do cartão: ⋯ à esquerda e o símbolo do app à direita
        LinearLayout topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.HORIZONTAL);
        topo.setGravity(Gravity.CENTER_VERTICAL);
        int ladoIcone = PecasMusica.ladoBotaoIcone(this) * 5 / 4;
        ImageButton maisOpcoes = botaoLimpo(R.drawable.st_ic_mais_opcoes, R.string.st_musicas_mais_opcoes, ladoIcone);
        maisOpcoes.setOnClickListener(v -> opcoesDoPlayer.launch(MenuMusicaActivity.intentDoPlayer(this)));
        topo.addView(maisOpcoes, new LinearLayout.LayoutParams(ladoIcone, ladoIcone));
        topo.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        ImageView simbolo = new ImageView(this);
        simbolo.setImageResource(R.drawable.st_icone_app);
        simbolo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        simbolo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int ladoSimbolo = Medidas.px(this, 80);
        topo.addView(simbolo, new LinearLayout.LayoutParams(ladoSimbolo, ladoSimbolo));
        cartao.addView(topo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Capa: cabe na altura (tablet deitado) e em ~40 % da largura que sobra
        android.util.DisplayMetrics tamanho = getResources().getDisplayMetrics();
        int larguraUtil = tamanho.widthPixels - larguraBarra - 2 * margem - 2 * dentro;
        int lado = largo ? Math.min(tamanho.heightPixels - Medidas.px(this, 380), larguraUtil * 2 / 5)
                : Math.min(larguraUtil, tamanho.heightPixels * 2 / 5);
        lado = Math.max(lado, Medidas.px(this, 220));
        lugarDaCapa = new FrameLayout(this);

        LinearLayout textoEControles = new LinearLayout(this);
        textoEControles.setOrientation(LinearLayout.VERTICAL);
        titulo = Textos.novo(this, "", R.font.st_inter_black, 64, R.color.st_texto);
        titulo.setLetterSpacing(-0.02f);
        titulo.setMaxLines(2);
        titulo.setEllipsize(android.text.TextUtils.TruncateAt.END);
        textoEControles.addView(titulo);
        artista = PecasMusica.linha(this, "", R.font.st_inter_bold, 34, R.color.st_texto);
        artista.setAlpha(0.75f);
        textoEControles.addView(artista, PecasMusica.comTopo(Medidas.px(this, 12)));

        criarBarra();
        LinearLayout.LayoutParams lpBarra = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Medidas.px(this, 44));
        lpBarra.topMargin = Medidas.px(this, 56);
        textoEControles.addView(barra, lpBarra);
        LinearLayout tempos = new LinearLayout(this);
        tempos.setOrientation(LinearLayout.HORIZONTAL);
        tempo = Textos.novo(this, "0:00", R.font.st_inter_bold, 22, R.color.st_texto);
        tempo.setAlpha(0.75f);
        tempos.addView(tempo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        duracao = Textos.novo(this, "0:00", R.font.st_inter_bold, 22, R.color.st_texto);
        duracao.setAlpha(0.75f);
        tempos.addView(duracao);
        textoEControles.addView(tempos, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Controles espalhados na largura da coluna, como no Spotify; Tocar ou pausar num círculo branco
        LinearLayout botoes = new LinearLayout(this);
        botoes.setOrientation(LinearLayout.HORIZONTAL);
        botoes.setGravity(Gravity.CENTER_VERTICAL);
        int ladoBotao = PecasMusica.ladoBotaoIcone(this) * 3 / 2;
        aleatorio = botaoLimpo(R.drawable.st_ic_aleatorio, R.string.st_musicas_aleatorio, ladoBotao);
        aleatorio.setOnClickListener(v -> tocador.alternarAleatorio());
        noMeio(botoes, aleatorio, ladoBotao);
        ImageButton anterior = botaoLimpo(R.drawable.st_ic_cap_anterior, R.string.st_musicas_anterior, ladoBotao);
        anterior.setOnClickListener(v -> tocador.anterior());
        noMeio(botoes, anterior, ladoBotao);
        int ladoGrande = ladoBotao * 3 / 2;
        tocarPausar = new ImageButton(this);
        tocarPausar.setImageResource(R.drawable.st_ic_pausar);
        tocarPausar.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ImageViewCompat.setImageTintList(tocarPausar, ContextCompat.getColorStateList(this, R.color.st_texto_escuro));
        android.graphics.drawable.GradientDrawable circulo = new android.graphics.drawable.GradientDrawable();
        circulo.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circulo.setColor(android.graphics.Color.WHITE);
        tocarPausar.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33000000), circulo, null));
        tocarPausar.setPadding(ladoGrande * 3 / 10, ladoGrande * 3 / 10, ladoGrande * 3 / 10, ladoGrande * 3 / 10);
        tocarPausar.setOnClickListener(v -> tocador.pausarOuContinuar());
        noMeio(botoes, tocarPausar, ladoGrande);
        ImageButton proxima = botaoLimpo(R.drawable.st_ic_cap_proximo, R.string.st_musicas_proxima, ladoBotao);
        proxima.setOnClickListener(v -> tocador.proxima());
        noMeio(botoes, proxima, ladoBotao);
        repetir = botaoLimpo(R.drawable.st_ic_repetir, R.string.st_musicas_repetir, ladoBotao);
        repetir.setOnClickListener(v -> tocador.trocarRepetir());
        noMeio(botoes, repetir, ladoBotao);
        textoEControles.addView(botoes, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) botoes.getLayoutParams()).topMargin = Medidas.px(this, 28);

        LinearLayout conteudo = new LinearLayout(this);
        conteudo.setGravity(Gravity.CENTER_VERTICAL);
        if (largo) {
            conteudo.setOrientation(LinearLayout.HORIZONTAL);
            conteudo.addView(textoEControles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams lpCapa = new LinearLayout.LayoutParams(lado, lado);
            lpCapa.setMarginStart(Medidas.px(this, 72));
            conteudo.addView(lugarDaCapa, lpCapa);
        } else {
            conteudo.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lpCapa = new LinearLayout.LayoutParams(lado, lado);
            lpCapa.gravity = Gravity.CENTER_HORIZONTAL;
            conteudo.addView(lugarDaCapa, lpCapa);
            LinearLayout.LayoutParams lpTexto = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpTexto.topMargin = Medidas.px(this, 40);
            conteudo.addView(textoEControles, lpTexto);
        }
        LinearLayout.LayoutParams lpConteudo = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lpConteudo.topMargin = Medidas.px(this, 16);
        cartao.addView(conteudo, lpConteudo);

        rolagem.addView(cartao, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tela.addView(rolagem, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        raiz.addView(tela, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** Botão só com o ícone, sem fundo (o toque mostra a onda redonda), no lado dado. */
    private ImageButton botaoLimpo(int icone, int descricao, int lado) {
        ImageButton botao = new ImageButton(this);
        botao.setImageResource(icone);
        botao.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ImageViewCompat.setImageTintList(botao, ContextCompat.getColorStateList(this, R.color.st_texto));
        android.util.TypedValue onda = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, onda, true);
        botao.setBackgroundResource(onda.resourceId);
        botao.setPadding(lado / 4, lado / 4, lado / 4, lado / 4);
        botao.setContentDescription(getString(descricao));
        return botao;
    }

    /** Põe {@code botao} no meio de uma fatia igual da linha. */
    private void noMeio(LinearLayout linha, View botao, int lado) {
        FrameLayout fatia = new FrameLayout(this);
        fatia.addView(botao, new FrameLayout.LayoutParams(lado, lado, Gravity.CENTER));
        linha.addView(fatia, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    /** Fundo do cartão: a cor da capa, escurecida para o fundo do app de cima para baixo. */
    private android.graphics.drawable.GradientDrawable fundoDoCartao(int cor) {
        int fundo = ContextCompat.getColor(this, R.color.st_fundo);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{ColorUtils.blendARGB(cor | 0xFF000000, fundo, 0.45f), ColorUtils.blendARGB(cor | 0xFF000000, fundo, 0.85f)});
        g.setCornerRadius(Medidas.px(this, 40));
        g.setStroke(Math.max(1, Math.round(getResources().getDisplayMetrics().density)), ContextCompat.getColor(this, R.color.st_branco_8));
        return g;
    }

    private LinearLayout.LayoutParams lpBotao(int lado) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(lado, lado);
        lp.setMarginStart(Medidas.px(this, 18));
        return lp;
    }

    @Override
    protected void onResume() {
        super.onResume();
        tocador.ouvir(aoMudar);
        atualizar();
    }

    @Override
    protected void onPause() {
        tocador.deixarDeOuvir(aoMudar);
        super.onPause();
    }

    private void atualizar() {
        Musica m = tocador.atual();
        if (m == null) {
            finish();
            return;
        }
        titulo.setText(m.titulo);
        artista.setText(PecasMusica.artista(this, m.artista));
        if (album != null) album.setText(PecasMusica.album(this, m.album));
        if (cartao != null && (corDoCartao == null || corDoCartao != m.cor)) {
            corDoCartao = m.cor;
            cartao.setBackground(fundoDoCartao(m.cor));
        }
        String capa = m.capa == null ? "" : m.capa;
        if (!capa.equals(capaMostrada) || lugarDaCapa.getChildCount() == 0) {
            capaMostrada = capa;
            lugarDaCapa.removeAllViews();
            int lado = lugarDaCapa.getLayoutParams().width;
            lugarDaCapa.addView(PecasMusica.capa(this, lado, m.cor, m.capa, R.drawable.st_ic_musicas, false));
        }
        int total = tocador.duracaoMs();
        int agora = fracaoArrastada >= 0 ? Math.round(fracaoArrastada * total) : tocador.posicaoMs();
        tempo.setText(PecasMusica.tempo(agora));
        duracao.setText(PecasMusica.tempo(total));
        barra.definirFracao(total > 0 ? agora / (float) total : 0f);

        boolean tocando = tocador.querTocar();
        tocarPausar.setImageResource(tocando ? R.drawable.st_ic_pausar : R.drawable.st_ic_assistir);
        tocarPausar.setContentDescription(getString(tocando ? R.string.st_pausar : R.string.st_musicas_tocar));
        ligado(aleatorio, tocador.aleatorio());
        aleatorio.setContentDescription(getString(tocador.aleatorio() ? R.string.st_musicas_aleatorio_ligado : R.string.st_musicas_aleatorio_desligado));
        Fila.Repetir modo = tocador.repetir();
        repetir.setImageResource(modo == Fila.Repetir.UMA ? R.drawable.st_ic_repetir_uma : R.drawable.st_ic_repetir);
        ligado(repetir, modo != Fila.Repetir.NAO);
        repetir.setContentDescription(getString(modo == Fila.Repetir.UMA ? R.string.st_musicas_repetir_uma
                : modo == Fila.Repetir.TODAS ? R.string.st_musicas_repetir_todas : R.string.st_musicas_repetir_nao));
        if (irParaAlbum != null) {
            irParaAlbum.setVisibility(RepositorioMusicas.de(this).album(m.idAlbum) != null ? View.VISIBLE : View.GONE);
        }
    }

    /** Aleatório e Repetir ligados: ícone em azul. */
    private void ligado(ImageButton botao, boolean ligado) {
        ImageViewCompat.setImageTintList(botao, ContextCompat.getColorStateList(this, ligado ? R.color.st_azul : R.color.st_texto));
    }
}
