// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.comum;

import android.app.Dialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;

import com.archos.mediacenter.video.R;

import java.io.IOException;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import br.com.starktechstudio.mediaplayer.comum.Navegacao.Aba;
import br.com.starktechstudio.mediaplayer.dados.Modelo;
import br.com.starktechstudio.mediaplayer.dados.RepositorioBiblioteca;
import br.com.starktechstudio.mediaplayer.motor.ArquivosDoAparelho;
import br.com.starktechstudio.mediaplayer.motor.Atualizador;
import br.com.starktechstudio.mediaplayer.motor.Cache;
import br.com.starktechstudio.mediaplayer.motor.EfeitosDeAudio;
import br.com.starktechstudio.mediaplayer.musica.DestinoDownloads;
import br.com.starktechstudio.mediaplayer.musica.Downloads;
import br.com.starktechstudio.mediaplayer.tv.PainelMarcaTv;

/**
 * Configurações (D16, sem desenho; no padrão de Pastas), salvas no aparelho ({@link Preferencias}).
 * Lista em grupos com título (ajuste de 21/11/2026): no topo, em destaque, Biblioteca de mídia (Pastas da biblioteca,
 * cada servidor em casa com Conectado / Fora de alcance, Adicionar servidor e a seção Biblioteca); depois, em ordem
 * alfabética, Aparência e navegação (Início, só na TV, Navegação e Shows), Músicas (só fora da TV), Reprodução
 * (Equalizador, Legendas, Player, Séries e Volume extra, os dois da 2.1 com {@link EfeitosDeAudio}) e Sistema (App).
 * Cada seção abre a própria subtela; nos grupos, as seções em ordem
 * alfabética, e as opções também. Voltar retorna da subtela à lista, com o foco da TV na seção de onde veio; no tablet
 * há também o botão Voltar. Opção de dois valores: OK ou toque troca na hora; com mais valores, abre um seletor em
 * janela. O que só existe na TV não aparece no tablet (D12). TV: tela aberta pelo botão do topo, com o painel da marca
 * à direita ({@link PainelMarcaTv}: logo, versão instalada e as novidades dela); tablet: aba Ajustes (título
 * "Configurações").
 */
public class ConfiguracoesFragment extends Fragment {

    private static final String ESTADO_SECAO_ABERTA = "secaoAberta";

    /** Monta uma opção na subtela da seção. */
    private interface Montar {
        void em(LinearLayout corpo);
    }

    /** Valor escolhido no seletor, pelo índice. */
    private interface Escolha {
        void em(int indice);
    }

    private static final class Opcao {
        final String nome;
        final Montar montar;

        Opcao(String nome, Montar montar) {
            this.nome = nome;
            this.montar = montar;
        }
    }

    /**
     * Grupos da lista, com título (ajuste de 21/11/2026): {@link #BIBLIOTECA} em destaque no topo; os outros em ordem
     * alfabética do título ({@link #compararGrupos}).
     */
    private enum Grupo {
        BIBLIOTECA(R.string.st_cfg_titulo_biblioteca_midia),
        APARENCIA(R.string.st_cfg_titulo_aparencia),
        MUSICAS(R.string.st_cfg_grupo_musicas),
        REPRODUCAO(R.string.st_cfg_titulo_reproducao),
        SISTEMA(R.string.st_cfg_titulo_sistema);

        @StringRes
        final int titulo;

        Grupo(@StringRes int titulo) {
            this.titulo = titulo;
        }
    }

    /** Uma seção: a linha na lista de seções e a subtela, que fica montada mesmo escondida. */
    private static final class Secao {
        final Grupo grupo;
        @DrawableRes
        final int icone;
        @StringRes
        final int nome;
        @StringRes
        final int dica;
        final List<Opcao> opcoes = new ArrayList<>();
        View linha;
        LinearLayout corpo;

        Secao(Grupo grupo, @DrawableRes int icone, @StringRes int nome, @StringRes int dica) {
            this.grupo = grupo;
            this.icone = icone;
            this.nome = nome;
            this.dica = dica;
        }
    }

    private boolean tv;
    private View pastaImagens;
    private TextView valorPastaImagens;
    /** Tamanho do cache, ao lado de Limpar o cache (1.5). */
    @Nullable
    private TextView valorCache;
    /** Configurações › Músicas (2.0; 2.2.3: também na TV): onde baixar e o espaço das baixadas. */
    @Nullable
    private TextView valorDestino;
    @Nullable
    private TextView valorBaixadas;
    private final Runnable aoMudarDownloads = this::medirBaixadas;
    /** 2.2.3: o HD à espera da liberação da pasta pelo seletor do Android. */
    @Nullable
    private java.io.File hdALiberar;
    private final androidx.activity.result.ActivityResultLauncher<android.content.Intent> liberarPastaDoHd =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
                    r -> pastaDoHdLiberada(r.getResultCode() == android.app.Activity.RESULT_OK && r.getData() != null
                            ? r.getData().getData() : null));
    /** Biblioteca de mídia: as linhas dos servidores em casa, refeitas quando a lista ou o estado deles muda. */
    private LinearLayout servidoresNaLista;
    @Nullable
    private String assinaturaDosServidores;
    /** Adicionar servidor: o foco da TV vem para cá quando o servidor em foco sai da lista. */
    private View adicionarServidor;
    private final Runnable aoMudarBiblioteca = this::mostrarServidores;
    /**
     * Equalizador e volume extra (2.1): o liga/desliga de cada um e a linha que depende dele (Estilo, Nível), que fica
     * apagada e sem foco com o efeito desligado. Nulos até a seção ser montada.
     */
    @Nullable
    private LinearLayout linhaEqualizador;
    @Nullable
    private TextView valorEqualizador;
    @Nullable
    private LinearLayout linhaEstilo;
    @Nullable
    private TextView valorEstilo;
    @Nullable
    private LinearLayout linhaVolumeExtra;
    @Nullable
    private TextView valorVolumeExtra;
    @Nullable
    private LinearLayout linhaNivel;
    @Nullable
    private PuxadorNivel puxador;
    /** TV: logo, versão instalada e novidades, à direita da lista. */
    @Nullable
    private PainelMarcaTv painelMarca;
    private final List<Secao> secoes = new ArrayList<>();
    /** Índice em {@link #secoes}; -1 = a lista de seções. */
    private int secaoAberta = -1;
    private boolean verificando;
    private TextView versaoPublicada;
    private TextView avisoDeVersao;
    private Button botaoDeVersao;
    /** Versão mais nova que a instalada, já achada: o botão passa a ser Baixar e instalar. */
    @Nullable
    private Atualizador.Versao versaoParaInstalar;
    private TextView titulo;
    private TextView dica;
    @Nullable
    private Button voltar;
    private LinearLayout listaDeSecoes;
    private ViewGroup rolagem;
    @Nullable
    private Dialog seletor;

    /** Voltar na subtela retorna à lista; na lista, segue o caminho normal da tela. */
    private final OnBackPressedCallback voltarParaSecoes = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            abrir(-1);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context contexto = requireContext();
        tv = Aparelho.ehTv(contexto);
        if (savedInstanceState != null) secaoAberta = savedInstanceState.getInt(ESTADO_SECAO_ABERTA, -1);
        LinearLayout pagina = new LinearLayout(contexto);
        pagina.setOrientation(LinearLayout.VERTICAL);
        int lateral = getResources().getDimensionPixelSize(tv ? R.dimen.st_tv_margem_lateral : R.dimen.st_tablet_margem_h);
        int topo = tv ? Medidas.px(contexto, 44) : getResources().getDimensionPixelSize(R.dimen.st_tablet_margem_v);
        pagina.setPadding(lateral, topo, lateral, Medidas.px(contexto, 44));

        // Tablet: sem tecla Voltar à vista, a subtela tem o botão
        if (!tv) {
            voltar = new Button(contexto, null, 0, R.style.StarkTech_Botao_Tablet_Secundario);
            voltar.setText(R.string.st_voltar);
            voltar.setSingleLine(true);
            Icones.noTexto(voltar, R.drawable.st_ic_voltar, getResources().getDimensionPixelSize(R.dimen.st_tablet_botao_icone));
            voltar.setOnClickListener(v -> abrir(-1));
            LinearLayout.LayoutParams lpVoltar = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    getResources().getDimensionPixelSize(R.dimen.st_tablet_botao_altura));
            lpVoltar.bottomMargin = Medidas.px(contexto, 22);
            pagina.addView(voltar, lpVoltar);
        }

        titulo = Textos.novo(contexto, getString(R.string.st_configuracoes), R.font.st_inter_black,
                tv ? Medidas.TITULO_PAGINA_TV : Medidas.TITULO_PAGINA_TABLET, R.color.st_texto);
        titulo.setLetterSpacing(-0.02f);
        pagina.addView(titulo);
        dica = Textos.novo(contexto, getString(R.string.st_configuracoes_dica), R.font.st_inter_semibold, 20, R.color.st_texto_apagado);
        adicionar(pagina, dica, Medidas.px(contexto, 6));

        // Largura de leitura confortável: até 1100 px do desenho
        int larguraConteudo = Math.min(getResources().getDisplayMetrics().widthPixels, Medidas.px(contexto, 1100));
        LinearLayout conteudo = new LinearLayout(contexto);
        conteudo.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lpConteudo = new LinearLayout.LayoutParams(larguraConteudo, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpConteudo.topMargin = Medidas.px(contexto, 32);
        pagina.addView(conteudo, lpConteudo);

        listaDeSecoes = new LinearLayout(contexto);
        listaDeSecoes.setOrientation(LinearLayout.VERTICAL);
        conteudo.addView(listaDeSecoes, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        montarSecoes(conteudo);
        if (secaoAberta >= secoes.size()) secaoAberta = -1;

        if (tv) {
            ScrollView sv = new ScrollView(contexto);
            sv.setFocusable(false);
            rolagem = sv;
        } else {
            NestedScrollView sv = new NestedScrollView(contexto);
            sv.setClipToPadding(false);
            BordasSistema.aplicar(sv, false, false, false, true);
            rolagem = sv;
        }
        rolagem.setVerticalScrollBarEnabled(false);
        rolagem.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rolagem.addView(pagina, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mostrarAberta();
        if (!tv) return rolagem;
        View primeira = secaoAberta >= 0 ? secoes.get(secaoAberta).corpo : listaDeSecoes;
        primeira.post(() -> primeira.requestFocus(View.FOCUS_DOWN));

        // TV (ajuste de 21/11/2026): a lista rola à esquerda; à direita, parado, o painel da marca na área que ficava vazia
        LinearLayout tela = new LinearLayout(contexto);
        tela.setOrientation(LinearLayout.HORIZONTAL);
        tela.setBaselineAligned(false);
        tela.addView(rolagem, new LinearLayout.LayoutParams(larguraConteudo + 2 * lateral, ViewGroup.LayoutParams.MATCH_PARENT));
        painelMarca = new PainelMarcaTv(contexto, versaoInstalada(contexto));
        LinearLayout.LayoutParams lpPainel = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpPainel.gravity = Gravity.CENTER_VERTICAL;
        lpPainel.setMarginStart(Medidas.px(contexto, 24));
        lpPainel.setMarginEnd(lateral);
        tela.addView(painelMarca.view, lpPainel);
        return tela;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), voltarParaSecoes);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(ESTADO_SECAO_ABERTA, secaoAberta);
    }

    @Override
    public void onResume() {
        super.onResume();
        // Volta da escolha da pasta de imagens (ou o HD com a pasta "Imagens" foi ligado)
        Context contexto = requireContext();
        String pasta = Preferencias.pastaImagens(contexto);
        valorPastaImagens.setText(pasta == null ? getString(R.string.st_pasta_imagens_nenhuma)
                : ArquivosDoAparelho.exibir(contexto, pasta));
        pastaImagens.setContentDescription(getString(R.string.st_cfg_pasta_imagens) + ", " + valorPastaImagens.getText());
        // Volta da tela do acesso a todos os arquivos (ou o HD foi ligado): confere de novo onde grava
        Downloads.de(contexto).conferirDestino();
        Downloads.de(contexto).ouvir(aoMudarDownloads);
        mostrarDestino();
        medirBaixadas();
        // Volta do Adicionar ou do Editar servidor; o estado (Conectado / Fora de alcance) chega pelo aviso da biblioteca
        RepositorioBiblioteca.atual(contexto).ouvir(aoMudarBiblioteca);
        mostrarServidores();
        mostrarEfeitos();
        if (painelMarca != null) painelMarca.ligar();
    }

    @Override
    public void onPause() {
        Downloads.de(requireContext()).deixarDeOuvir(aoMudarDownloads);
        RepositorioBiblioteca.atual(requireContext()).deixarDeOuvir(aoMudarBiblioteca);
        if (painelMarca != null) painelMarca.desligar();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        if (seletor != null) seletor.dismiss();
        super.onDestroyView();
    }

    // ---- Seções e subtelas ----

    private void montarSecoes(LinearLayout conteudo) {
        Context contexto = conteudo.getContext();
        secoes.clear();
        definirApp();
        definirBiblioteca();
        definirEqualizador();
        if (tv) definirInicio();
        definirLegendas();
        definirMusicas();
        definirNavegacao();
        definirPlayer();
        definirSeries();
        definirShows();
        definirVolumeExtra();

        Collator ordem = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
        // A ordem das seções é a da lista: o grupo (Biblioteca de mídia primeiro) e, nele, o nome
        Collections.sort(secoes, (a, b) -> {
            int grupo = compararGrupos(ordem, a.grupo, b.grupo);
            return grupo != 0 ? grupo : ordem.compare(getString(a.nome), getString(b.nome));
        });
        Grupo grupoAtual = null;
        LinearLayout alvo = listaDeSecoes;
        for (int i = 0; i < secoes.size(); i++) {
            Secao secao = secoes.get(i);
            final int indice = i;
            boolean primeiraDoGrupo = secao.grupo != grupoAtual;
            if (primeiraDoGrupo) {
                grupoAtual = secao.grupo;
                alvo = grupoAtual == Grupo.BIBLIOTECA ? destaqueDaBiblioteca(contexto) : tituloDoGrupo(contexto, grupoAtual);
            }
            LinearLayout linha = linha(alvo, secao.icone, secao.nome, secao.dica);
            adicionarSeta(linha);
            linha.setOnClickListener(v -> abrir(indice));
            secao.linha = linha;
            if (primeiraDoGrupo && grupoAtual != Grupo.BIBLIOTECA) mostrarTituloAoFocar(linha, alvo.getChildAt(alvo.getChildCount() - 2));

            secao.corpo = new LinearLayout(contexto);
            secao.corpo.setOrientation(LinearLayout.VERTICAL);
            Collections.sort(secao.opcoes, (a, b) -> ordem.compare(a.nome, b.nome));
            for (Opcao opcao : secao.opcoes) opcao.montar.em(secao.corpo);
            conteudo.addView(secao.corpo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    /** Biblioteca de mídia em cima; os outros grupos pela ordem alfabética do título (pt-BR). */
    private int compararGrupos(Collator ordem, Grupo a, Grupo b) {
        if (a == b) return 0;
        if (a == Grupo.BIBLIOTECA) return -1;
        if (b == Grupo.BIBLIOTECA) return 1;
        return ordem.compare(getString(a.titulo), getString(b.titulo));
    }

    /**
     * Título de um grupo da lista, no padrão dos rótulos de Pastas (Inter 900 em caixa alta, #94a3b8); as linhas do
     * grupo vêm logo abaixo, na própria lista.
     */
    private LinearLayout tituloDoGrupo(Context contexto, Grupo grupo) {
        TextView titulo = Textos.rotulo(contexto, getString(grupo.titulo), 16);
        titulo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = listaDeSecoes.getChildCount() > 0 ? Medidas.px(contexto, 40) : 0;
        lp.setMarginStart(Medidas.px(contexto, 4));
        listaDeSecoes.addView(titulo, lp);
        return listaDeSecoes;
    }

    /**
     * Biblioteca de mídia, em destaque no topo (painel azul, como o "Como organizar" de Pastas): o título em azul, a
     * dica, Pastas da biblioteca, os servidores em casa (cada um com Conectado / Fora de alcance, OK ou toque abre o
     * Editar servidor), Adicionar servidor e, por último, a seção Biblioteca (quem chama põe a linha dela).
     */
    private LinearLayout destaqueDaBiblioteca(Context contexto) {
        LinearLayout painel = new LinearLayout(contexto);
        painel.setOrientation(LinearLayout.VERTICAL);
        painel.setBackgroundResource(R.drawable.st_fundo_como_organizar);
        int folga = Medidas.px(contexto, 22);
        painel.setPadding(folga, Medidas.px(contexto, 22), folga, folga);
        TextView titulo = Textos.rotulo(contexto, getString(Grupo.BIBLIOTECA.titulo), 16);
        titulo.setTextColor(ContextCompat.getColor(contexto, R.color.st_azul));
        titulo.setCompoundDrawablePadding(Medidas.px(contexto, 10));
        Icones.noTexto(titulo, R.drawable.st_ic_pastas, Medidas.px(contexto, 22));
        painel.addView(titulo);
        adicionar(painel, Textos.novo(contexto, getString(R.string.st_cfg_titulo_biblioteca_midia_dica), R.font.st_inter_semibold, 17,
                R.color.st_texto_apagado), Medidas.px(contexto, 6));

        View pastas = acao(painel, R.drawable.st_ic_pastas, R.string.st_cfg_pastas, R.string.st_cfg_pastas_dica,
                () -> Navegacao.abrirPastas(requireActivity()));
        adicionarSeta((LinearLayout) pastas);
        ((LinearLayout.LayoutParams) pastas.getLayoutParams()).topMargin = Medidas.px(contexto, 18);
        mostrarTituloAoFocar(pastas, titulo);

        servidoresNaLista = new LinearLayout(contexto);
        servidoresNaLista.setOrientation(LinearLayout.VERTICAL);
        servidoresNaLista.setVisibility(View.GONE);
        LinearLayout.LayoutParams lpServidores = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpServidores.topMargin = Medidas.px(contexto, 12);
        painel.addView(servidoresNaLista, lpServidores);

        adicionarServidor = acao(painel, R.drawable.st_ic_servidor, R.string.st_adicionar_servidor, R.string.st_cfg_adicionar_servidor_dica,
                () -> ServidorActivity.abrirNovo(requireActivity()));
        adicionarSeta((LinearLayout) adicionarServidor);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = listaDeSecoes.getChildCount() > 0 ? Medidas.px(contexto, 40) : 0;
        listaDeSecoes.addView(painel, lp);
        return painel;
    }

    /**
     * Os servidores cadastrados, na ordem em que entraram, com o estado guardado (sem rede): Conectado em verde, Fora de
     * alcance em vermelho e, com a senha que não abriu neste aparelho, Digite a senha de novo em âmbar, como em Pastas. Só
     * refaz se mudou; o foco da TV fica no mesmo servidor ou, se ele saiu, vai para Adicionar servidor.
     */
    private void mostrarServidores() {
        if (servidoresNaLista == null || getContext() == null) return;
        Context contexto = requireContext();
        List<Modelo.Servidor> servidores = RepositorioBiblioteca.atual(contexto).servidores();
        StringBuilder assinatura = new StringBuilder();
        for (Modelo.Servidor s : servidores) {
            assinatura.append(s.id).append('|').append(s.ip).append('|').append(s.compartilhamento).append('|')
                    .append(s.conectado).append('|').append(s.precisaDaSenha).append(';');
        }
        if (assinatura.toString().equals(assinaturaDosServidores)) return;
        assinaturaDosServidores = assinatura.toString();
        View foco = servidoresNaLista.findFocus();
        Object marca = foco == null ? null : foco.getTag();
        // Refazer com o foco dentro o perderia: ele passa por Adicionar servidor e volta ao mesmo servidor no fim
        if (foco != null) adicionarServidor.requestFocus();
        servidoresNaLista.removeAllViews();
        for (Modelo.Servidor s : servidores) {
            LinearLayout linha = linha(servidoresNaLista, R.drawable.st_ic_servidor, getString(R.string.st_servidor_em_casa),
                    getString(R.string.st_servidor_linha, s.ip, s.compartilhamento));
            boolean ligado = s.conectado && !s.precisaDaSenha;
            TextView estado = adicionarValor(linha, getString(s.precisaDaSenha ? R.string.st_servidor_digite_a_senha
                    : s.conectado ? R.string.st_conectado : R.string.st_servidor_fora_de_alcance));
            estado.setTextColor(ContextCompat.getColor(contexto, s.precisaDaSenha ? R.color.st_aviso_claro
                    : ligado ? R.color.st_selo_hd_texto : R.color.st_selo_sem_hd_texto));
            adicionarSeta(linha);
            long id = s.id;
            linha.setTag("servidor:" + id);
            linha.setOnClickListener(v -> ServidorActivity.abrirEditar(requireActivity(), id));
            linha.setContentDescription(getString(R.string.st_servidor_em_casa) + ", "
                    + getString(R.string.st_servidor_linha, s.ip, s.compartilhamento) + ", " + estado.getText());
        }
        servidoresNaLista.setVisibility(servidores.isEmpty() ? View.GONE : View.VISIBLE);
        if (marca != null) {
            View alvo = servidoresNaLista.findViewWithTag(marca);
            if (alvo != null) alvo.requestFocus();
        }
    }

    /**
     * TV: o título do grupo fica à vista quando o foco chega à primeira linha dele subindo (a rolagem só mostraria a
     * linha). Mantém o realce de foco da linha: só pede à rolagem a área do título.
     */
    private void mostrarTituloAoFocar(View primeira, View titulo) {
        if (!tv || titulo == null) return;
        primeira.setOnFocusChangeListener((v, temFoco) -> {
            if (temFoco) titulo.post(() -> titulo.requestRectangleOnScreen(new android.graphics.Rect(0, 0, titulo.getWidth(), titulo.getHeight())));
        });
    }

    /**
     * Vai à subtela da seção (ou à lista, com -1). O foco da TV muda antes de esconder o que saiu: sem
     * foco, ele cairia no primeiro item da janela.
     */
    private void abrir(int indice) {
        int antes = secaoAberta;
        secaoAberta = indice;
        if (indice < 0) listaDeSecoes.setVisibility(View.VISIBLE);
        else secoes.get(indice).corpo.setVisibility(View.VISIBLE);
        rolagem.scrollTo(0, 0);
        if (tv) {
            View alvo = indice >= 0 ? secoes.get(indice).corpo : antes >= 0 ? secoes.get(antes).linha : listaDeSecoes;
            alvo.requestFocus(View.FOCUS_DOWN);
        }
        mostrarAberta();
        // Áudio direto pode ter mudado no Player: o aviso do Equalizador e do Volume extra acompanha
        if (indice >= 0) mostrarEfeitos();
    }

    /** Só a lista ou só a subtela aberta à vista, com o título e a dica de cada uma. */
    private void mostrarAberta() {
        boolean naLista = secaoAberta < 0;
        listaDeSecoes.setVisibility(naLista ? View.VISIBLE : View.GONE);
        for (int i = 0; i < secoes.size(); i++) {
            secoes.get(i).corpo.setVisibility(i == secaoAberta ? View.VISIBLE : View.GONE);
        }
        Secao aberta = naLista ? null : secoes.get(secaoAberta);
        titulo.setText(aberta == null ? R.string.st_configuracoes : aberta.nome);
        dica.setText(aberta == null ? R.string.st_configuracoes_dica : aberta.dica);
        if (voltar != null) voltar.setVisibility(naLista ? View.GONE : View.VISIBLE);
        voltarParaSecoes.setEnabled(!naLista);
    }

    private Secao secao(Grupo grupo, @DrawableRes int icone, @StringRes int nome, @StringRes int dica) {
        Secao secao = new Secao(grupo, icone, nome, dica);
        secoes.add(secao);
        return secao;
    }

    private void opcao(Secao secao, @StringRes int nome, Montar montar) {
        secao.opcoes.add(new Opcao(getString(nome), montar));
    }

    private void opcaoAcao(Secao secao, @DrawableRes int icone, @StringRes int nome, @StringRes int dica, Runnable acao) {
        opcao(secao, nome, corpo -> acao(corpo, icone, nome, dica, acao));
    }

    private void opcaoValor(Secao secao, @DrawableRes int icone, @StringRes int nome, @StringRes int dica, Preferencias.Item item) {
        opcao(secao, nome, corpo -> valor(corpo, icone, nome, dica, item));
    }

    private void definirApp() {
        Secao secao = secao(Grupo.SISTEMA, R.drawable.st_ic_info, R.string.st_cfg_grupo_app, R.string.st_cfg_grupo_app_dica);
        opcaoAcao(secao, R.drawable.st_ic_ajuda, R.string.st_cfg_uso, R.string.st_cfg_uso_dica,
                () -> Navegacao.abrirInformacoesUso(requireActivity()));
        opcaoAcao(secao, R.drawable.st_ic_info, R.string.st_cfg_sobre, R.string.st_cfg_sobre_dica,
                () -> Navegacao.abrirSobre(requireActivity()));
        opcaoValor(secao, R.drawable.st_ic_atualizar, R.string.st_cfg_atualizar_app, R.string.st_cfg_atualizar_app_dica,
                Preferencias.Item.ATUALIZAR_APP);
        opcao(secao, R.string.st_cfg_versao, this::versao);
        opcao(secao, R.string.st_cfg_limpar_cache, this::limparCache);
    }

    /** Limpar o cache (1.5): o tamanho ao lado; OK ou toque apaga só o temporário ({@link Cache}) e diz quanto liberou. */
    private void limparCache(LinearLayout corpo) {
        Context contexto = corpo.getContext();
        View linha = acao(corpo, R.drawable.st_ic_lixeira, R.string.st_cfg_limpar_cache, R.string.st_cfg_limpar_cache_dica, this::apagarCache);
        valorCache = Textos.novo(contexto, "", R.font.st_inter_extrabold, 18, R.color.st_texto);
        valorCache.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Medidas.px(contexto, 22));
        ((LinearLayout) linha).addView(valorCache, lp);
        medirCache();
    }

    private void medirCache() {
        TextView alvo = valorCache;
        if (alvo == null) return;
        Context app = alvo.getContext().getApplicationContext();
        new Thread(() -> {
            long tamanho = Cache.tamanho(app);
            alvo.post(() -> alvo.setText(Formatter.formatShortFileSize(app, tamanho)));
        }, "StarkTechCache").start();
    }

    private void apagarCache() {
        TextView alvo = valorCache;
        if (alvo == null) return;
        Context app = alvo.getContext().getApplicationContext();
        new Thread(() -> {
            long liberado = Cache.limpar(app);
            alvo.post(() -> {
                Toast.makeText(app, app.getString(R.string.st_cache_limpo, Formatter.formatShortFileSize(app, liberado)),
                        Toast.LENGTH_SHORT).show();
                medirCache();
            });
        }, "StarkTechCache").start();
    }

    /** Atualização e pasta de imagens; Pastas da biblioteca e o servidor em casa ficam direto no destaque do topo. */
    private void definirBiblioteca() {
        Context contexto = requireContext();
        Secao secao = secao(Grupo.BIBLIOTECA, R.drawable.st_ic_atualizar, R.string.st_cfg_grupo_biblioteca, R.string.st_cfg_grupo_biblioteca_dica);
        opcaoAcao(secao, R.drawable.st_ic_atualizar, R.string.st_atualizar_biblioteca, R.string.st_cfg_atualizar_dica, () -> {
            RepositorioBiblioteca.atual(contexto).atualizarAgora();
            Toast.makeText(contexto, R.string.st_atualizando_biblioteca, Toast.LENGTH_SHORT).show();
        });
        opcaoValor(secao, R.drawable.st_ic_atualizar, R.string.st_cfg_atualizar_ao_abrir, R.string.st_cfg_atualizar_ao_abrir_dica,
                Preferencias.Item.ATUALIZAR_AO_ABRIR);
        opcao(secao, R.string.st_cfg_pasta_imagens, this::pastaDeImagens);
    }

    private void pastaDeImagens(LinearLayout corpo) {
        Context contexto = corpo.getContext();
        pastaImagens = acao(corpo, R.drawable.st_ic_imagem, R.string.st_cfg_pasta_imagens, R.string.st_cfg_pasta_imagens_dica,
                () -> Navegacao.abrirPastaImagens(requireActivity()));
        valorPastaImagens = Textos.novo(contexto, "", R.font.st_inter_extrabold, 18, R.color.st_texto);
        valorPastaImagens.setSingleLine(true);
        valorPastaImagens.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        valorPastaImagens.setMaxWidth(Medidas.px(contexto, 360));
        LinearLayout.LayoutParams lpPasta = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpPasta.setMarginStart(Medidas.px(contexto, 22));
        ((LinearLayout) pastaImagens).addView(valorPastaImagens, lpPasta);
    }

    /** Só na TV: o Início do tablet não tem Novidades. */
    private void definirInicio() {
        Secao secao = secao(Grupo.APARENCIA, R.drawable.st_ic_inicio, R.string.st_cfg_grupo_inicio, R.string.st_cfg_grupo_inicio_dica);
        opcaoValor(secao, R.drawable.st_ic_assistir, R.string.st_cfg_previa_video, R.string.st_cfg_previa_video_dica,
                Preferencias.Item.PREVIA_VIDEO);
        opcaoValor(secao, R.drawable.st_ic_atualizar, R.string.st_cfg_troca_novidades, R.string.st_cfg_troca_novidades_dica,
                Preferencias.Item.TROCA_NOVIDADES);
    }

    private void definirLegendas() {
        Secao secao = secao(Grupo.REPRODUCAO, R.drawable.st_ic_legendas, R.string.st_cfg_grupo_legendas, R.string.st_cfg_grupo_legendas_dica);
        int icone = R.drawable.st_ic_legendas;
        opcaoValor(secao, icone, R.string.st_cfg_legenda, R.string.st_cfg_legenda_dica, Preferencias.Item.LEGENDA);
        opcaoValor(secao, icone, R.string.st_cfg_tamanho_legenda, R.string.st_cfg_tamanho_legenda_dica, Preferencias.Item.TAMANHO_LEGENDA);
        opcaoValor(secao, icone, R.string.st_cfg_fonte_legenda, R.string.st_cfg_fonte_legenda_dica, Preferencias.Item.FONTE_LEGENDA);
        opcaoValor(secao, icone, R.string.st_cfg_negrito_legenda, R.string.st_cfg_negrito_legenda_dica, Preferencias.Item.NEGRITO_LEGENDA);
        opcaoValor(secao, icone, R.string.st_cfg_cor_legenda, R.string.st_cfg_cor_legenda_dica, Preferencias.Item.COR_LEGENDA);
        opcaoValor(secao, icone, R.string.st_cfg_contorno_legenda, R.string.st_cfg_contorno_legenda_dica, Preferencias.Item.CONTORNO_LEGENDA);
        opcaoValor(secao, icone, R.string.st_cfg_sombra_legenda, R.string.st_cfg_sombra_legenda_dica, Preferencias.Item.SOMBRA_LEGENDA);
        opcaoValor(secao, icone, R.string.st_cfg_fundo_legenda, R.string.st_cfg_fundo_legenda_dica, Preferencias.Item.FUNDO_LEGENDA);
        opcaoValor(secao, icone, R.string.st_cfg_posicao_legenda, R.string.st_cfg_posicao_legenda_dica, Preferencias.Item.POSICAO_LEGENDA);
    }

    /**
     * Músicas (2.0, D12; 2.2.3: também na TV): onde baixar (a memória interna de fábrica, ou um cartão / pendrive /
     * HD), a janela dos downloads, o espaço das baixadas e Remover todas as baixadas, com confirmação.
     */
    private void definirMusicas() {
        Secao secao = secao(Grupo.MUSICAS, R.drawable.st_ic_musicas, R.string.st_cfg_grupo_musicas, R.string.st_cfg_grupo_musicas_dica);
        opcao(secao, R.string.st_cfg_onde_baixar, this::ondeBaixar);
        opcaoAcao(secao, R.drawable.st_ic_baixar, R.string.st_cfg_ver_downloads, R.string.st_cfg_ver_downloads_dica,
                () -> DownloadsActivity.abrir(requireContext()));
        opcao(secao, R.string.st_cfg_espaco_baixadas, this::espacoBaixadas);
        opcaoAcao(secao, R.drawable.st_ic_lixeira, R.string.st_cfg_remover_baixadas, R.string.st_cfg_remover_baixadas_dica,
                this::confirmarRemoverBaixadas);
    }

    private void ondeBaixar(LinearLayout corpo) {
        Context contexto = corpo.getContext();
        LinearLayout linha = linha(corpo, R.drawable.st_ic_pastas, R.string.st_cfg_onde_baixar, R.string.st_cfg_onde_baixar_dica);
        valorDestino = adicionarValor(linha, "");
        valorDestino.setEllipsize(TextUtils.TruncateAt.END);
        valorDestino.setMaxWidth(Medidas.px(contexto, 360));
        adicionarSeta(linha);
        linha.setOnClickListener(v -> {
            List<ArquivosDoAparelho.Raiz> raizes = ArquivosDoAparelho.raizes(contexto);
            if (raizes.isEmpty()) return;
            String[] nomes = new String[raizes.size()];
            for (int i = 0; i < nomes.length; i++) nomes[i] = NavegadorPastasActivity.nomeDaRaiz(contexto, raizes.get(i), raizes);
            abrirSeletor(getString(R.string.st_cfg_onde_baixar), nomes, indiceDoDestino(contexto, raizes), escolhido -> {
                ArquivosDoAparelho.Raiz r = raizes.get(escolhido);
                // A memória interna é a de fábrica: guarda nada
                Preferencias.definirDestinoDownloads(contexto, r.removivel ? r.pasta.getAbsolutePath() : null);
                Downloads.de(contexto).destinoMudou();
                mostrarDestino();
                if (r.removivel) conferirHd(r.pasta);
            });
        });
    }

    /** O destino de agora na lista de raízes; o que sumiu (cartão tirado) conta como a memória interna. */
    private static int indiceDoDestino(Context contexto, List<ArquivosDoAparelho.Raiz> raizes) {
        String atual = Downloads.de(contexto).raiz().getAbsolutePath();
        int interno = 0;
        for (int i = 0; i < raizes.size(); i++) {
            String raiz = raizes.get(i).pasta.getAbsolutePath();
            if (raiz.equals(atual)) return i;
            if (!raizes.get(i).removivel) interno = i;
        }
        return interno;
    }

    /**
     * 2.2.3: escolheu um HD; confere se grava. Não grava: pede o acesso a todos os arquivos (Android 11+) ou a
     * liberação da pasta do HD pelo seletor do Android; sem como, explica (NTFS só leitura, formatar em exFAT).
     */
    private void conferirHd(java.io.File hd) {
        Context contexto = requireContext();
        DestinoDownloads.Situacao s = Downloads.de(contexto).situacao();
        if (s.noHd && s.modo != DestinoDownloads.Modo.PASTA_DO_APP) {
            Toast.makeText(contexto, s.sistema != null ? getString(R.string.st_downloads_salvando_hd_sistema, s.sistema)
                    : getString(R.string.st_downloads_salvando_hd), Toast.LENGTH_SHORT).show();
            return;
        }
        if (s.soLeitura) {
            avisoDoDestino(getString(R.string.st_downloads_hd_so_leitura));
            return;
        }
        if (!AcessoTodosArquivos.tem() && AcessoTodosArquivos.abrirTela(requireActivity(), -1)) {
            Toast.makeText(contexto, R.string.st_downloads_pedir_acesso, Toast.LENGTH_LONG).show();
            return;
        }
        if (pedirPastaDoHd(hd)) return;
        avisoDoDestino(getString(s.noHd ? R.string.st_downloads_pasta_do_app
                : "NTFS".equals(s.sistema) ? R.string.st_downloads_hd_so_leitura : R.string.st_downloads_hd_recusou));
    }

    /** Abre o seletor do Android na raiz do HD; false se o aparelho não tem o seletor (algumas TVs). */
    private boolean pedirPastaDoHd(java.io.File hd) {
        Context contexto = requireContext();
        android.content.Intent pedido = null;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            android.os.storage.StorageVolume volume = ArquivosDoAparelho.volumeDe(contexto, hd);
            if (volume != null) pedido = volume.createOpenDocumentTreeIntent();
        }
        if (pedido == null) pedido = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT_TREE);
        pedido.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if (pedido.resolveActivity(contexto.getPackageManager()) == null) return false;
        hdALiberar = hd;
        try {
            liberarPastaDoHd.launch(pedido);
        } catch (android.content.ActivityNotFoundException e) {
            hdALiberar = null;
            return false;
        }
        Toast.makeText(contexto, R.string.st_downloads_escolha_raiz, Toast.LENGTH_LONG).show();
        return true;
    }

    /** Volta do seletor: guarda a liberação se é a raiz do HD e confere de novo. */
    private void pastaDoHdLiberada(@Nullable android.net.Uri arvore) {
        java.io.File hd = hdALiberar;
        hdALiberar = null;
        Context contexto = getContext();
        if (hd == null || arvore == null || contexto == null) return;
        if (!DestinoDownloads.arvoreServe(hd, arvore)) {
            avisoDoDestino(getString(R.string.st_downloads_raiz_errada));
            return;
        }
        try {
            contexto.getContentResolver().takePersistableUriPermission(arvore,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException e) {
            avisoDoDestino(getString(R.string.st_downloads_hd_recusou));
            return;
        }
        Preferencias.definirArvoreDoHd(contexto, hd.getAbsolutePath(), arvore.toString());
        Downloads.de(contexto).destinoMudou();
        mostrarDestino();
        DestinoDownloads.Situacao s = Downloads.de(contexto).situacao();
        if (s.noHd && s.modo == DestinoDownloads.Modo.LIBERADA) {
            Toast.makeText(contexto, s.sistema != null ? getString(R.string.st_downloads_salvando_hd_sistema, s.sistema)
                    : getString(R.string.st_downloads_salvando_hd), Toast.LENGTH_SHORT).show();
        } else {
            avisoDoDestino(getString("NTFS".equals(s.sistema) || s.soLeitura ? R.string.st_downloads_hd_so_leitura
                    : R.string.st_downloads_hd_recusou));
        }
    }

    /** Janela no padrão do Menu da capa com o aviso sobre o HD e Entendi. */
    private void avisoDoDestino(String texto) {
        Dialog janela = janelaDoMenu(getString(R.string.st_downloads_titulo_hd));
        TextView dicaJanela = janela.findViewById(R.id.st_menu_dica);
        dicaJanela.setText(texto);
        dicaJanela.setVisibility(View.VISIBLE);
        LinearLayout opcoes = janela.findViewById(R.id.st_menu_opcoes);
        View ok = OpcaoMenu.adicionar(opcoes, R.drawable.st_ic_check, getString(R.string.st_downloads_entendi), janela::dismiss);
        janela.setOnDismissListener(d -> {
            if (seletor == janela) seletor = null;
        });
        seletor = janela;
        janela.show();
        ok.requestFocus();
    }

    private void mostrarDestino() {
        TextView alvo = valorDestino;
        if (alvo == null) return;
        Context contexto = alvo.getContext();
        List<ArquivosDoAparelho.Raiz> raizes = ArquivosDoAparelho.raizes(contexto);
        String nome = raizes.isEmpty() ? getString(R.string.st_armazenamento_interno)
                : NavegadorPastasActivity.nomeDaRaiz(contexto, raizes.get(indiceDoDestino(contexto, raizes)), raizes);
        // 2.2.3: o sistema de arquivos do HD e se ele grava de verdade
        if (Downloads.de(contexto).hdEscolhido() != null) {
            DestinoDownloads.Situacao s = Downloads.de(contexto).situacao();
            if (s.sistema != null) nome += " · " + s.sistema;
            if (s.hdRecusou) nome += " · " + getString(R.string.st_cfg_destino_nao_grava);
            else if (s.modo == DestinoDownloads.Modo.PASTA_DO_APP) nome += " · " + getString(R.string.st_cfg_destino_pasta_do_app);
        }
        alvo.setText(nome);
        ((View) alvo.getParent()).setContentDescription(getString(R.string.st_cfg_onde_baixar) + ", " + nome);
    }

    /** Só mostra: "1,2 GB · 34 músicas". */
    private void espacoBaixadas(LinearLayout corpo) {
        LinearLayout linha = linha(corpo, R.drawable.st_ic_hd, R.string.st_cfg_espaco_baixadas, R.string.st_cfg_espaco_baixadas_dica);
        linha.setClickable(false);
        valorBaixadas = adicionarValor(linha, "");
        medirBaixadas();
    }

    private void medirBaixadas() {
        TextView alvo = valorBaixadas;
        if (alvo == null || getContext() == null) return;
        Context contexto = alvo.getContext();
        Downloads downloads = Downloads.de(contexto);
        int quantas = downloads.baixadas().size();
        String texto = getResources().getQuantityString(R.plurals.st_cfg_n_baixadas, quantas, quantas,
                Formatter.formatShortFileSize(contexto, downloads.espacoUsado()));
        alvo.setText(texto);
        ((View) alvo.getParent()).setContentDescription(getString(R.string.st_cfg_espaco_baixadas) + ", " + texto);
    }

    /** Janela no padrão do Menu da capa, com o foco em Cancelar; Remover apaga as cópias (as do servidor ficam). */
    private void confirmarRemoverBaixadas() {
        Context contexto = requireContext();
        Dialog janela = janelaDoMenu(getString(R.string.st_cfg_remover_baixadas_titulo));
        TextView aviso = janela.findViewById(R.id.st_menu_dica);
        aviso.setText(R.string.st_cfg_remover_baixadas_dica);
        aviso.setVisibility(View.VISIBLE);
        LinearLayout opcoes = janela.findViewById(R.id.st_menu_opcoes);
        View cancelar = OpcaoMenu.adicionar(opcoes, R.drawable.st_ic_fechar, getString(R.string.st_cancelar), janela::dismiss);
        OpcaoMenu.adicionar(opcoes, R.drawable.st_ic_lixeira, getString(R.string.st_remover), () -> {
            janela.dismiss();
            Downloads.de(contexto).removerTodas();
            Toast.makeText(contexto, R.string.st_cfg_baixadas_removidas, Toast.LENGTH_SHORT).show();
        });
        janela.setOnDismissListener(d -> {
            if (seletor == janela) seletor = null;
        });
        seletor = janela;
        janela.show();
        cancelar.requestFocus();
    }

    /** Quais abas aparecem no nav. Início e Ajustes ficam sempre: sem eles, não dá para voltar aqui. */
    private void definirNavegacao() {
        Secao secao = secao(Grupo.APARENCIA, R.drawable.st_ic_capitulos, R.string.st_cfg_grupo_navegacao, R.string.st_cfg_grupo_navegacao_dica);
        for (Aba aba : Aba.values()) {
            if (aba.itemDoNav != null) opcaoValor(secao, aba.icone, aba.nome, R.string.st_cfg_navegacao_dica, aba.itemDoNav);
        }
    }

    private void definirPlayer() {
        Secao secao = secao(Grupo.REPRODUCAO, R.drawable.st_ic_assistir, R.string.st_cfg_grupo_player, R.string.st_cfg_grupo_player_dica);
        opcaoValor(secao, R.drawable.st_ic_audio, R.string.st_cfg_audio, R.string.st_cfg_audio_dica, Preferencias.Item.AUDIO);
        opcaoValor(secao, R.drawable.st_ic_do_inicio, R.string.st_cfg_retomar, R.string.st_cfg_retomar_dica, Preferencias.Item.RETOMAR);
        opcao(secao, R.string.st_cfg_zoom, this::zoom);
        opcaoValor(secao, R.drawable.st_ic_cap_proximo, tv ? R.string.st_cfg_pulo_tv : R.string.st_cfg_pulo_tablet,
                tv ? R.string.st_cfg_pulo_tv_dica : R.string.st_cfg_pulo_tablet_dica, Preferencias.Item.PULO);
        opcaoValor(secao, R.drawable.st_ic_pausar, R.string.st_cfg_tempo_controles, R.string.st_cfg_tempo_controles_dica,
                Preferencias.Item.TEMPO_CONTROLES);
        if (tv) {
            opcaoValor(secao, R.drawable.st_ic_ajustes, R.string.st_cfg_taxa_tv, R.string.st_cfg_taxa_tv_dica, Preferencias.Item.TAXA_DA_TV);
        }
        opcaoValor(secao, R.drawable.st_ic_ajustes, R.string.st_cfg_decodificacao, R.string.st_cfg_decodificacao_dica,
                Preferencias.Item.DECODIFICACAO);
        if (tv) {
            opcaoValor(secao, R.drawable.st_ic_audio, R.string.st_cfg_audio_direto, R.string.st_cfg_audio_direto_dica,
                    Preferencias.Item.AUDIO_DIRETO);
        }
        opcaoValor(secao, R.drawable.st_ic_imagem, R.string.st_cfg_dolby_vision, R.string.st_cfg_dolby_vision_dica,
                Preferencias.Item.DOLBY_VISION);
    }

    private void definirSeries() {
        Secao secao = secao(Grupo.REPRODUCAO, R.drawable.st_ic_series, R.string.st_cfg_grupo_series, R.string.st_cfg_grupo_series_dica);
        opcaoValor(secao, R.drawable.st_ic_series, R.string.st_cfg_proximo_episodio, R.string.st_cfg_proximo_episodio_dica,
                Preferencias.Item.PROXIMO_EPISODIO);
    }

    private void definirShows() {
        Secao secao = secao(Grupo.APARENCIA, R.drawable.st_ic_shows, R.string.st_cfg_grupo_shows, R.string.st_cfg_grupo_shows_dica);
        opcaoValor(secao, R.drawable.st_ic_shows, R.string.st_cfg_shows_por_grupo, R.string.st_cfg_shows_por_grupo_dica,
                Preferencias.Item.SHOWS_POR_GRUPO);
    }

    // ---- Equalizador e volume extra (2.1) ----

    /**
     * Equalizador (2.1, vídeos e músicas): o liga/desliga e, embaixo, o Estilo (os do aparelho, em ordem alfabética, no
     * seletor). Uma opção só, para o Estilo ficar sempre abaixo do liga/desliga.
     */
    private void definirEqualizador() {
        Secao secao = secao(Grupo.REPRODUCAO, R.drawable.st_ic_equalizador, R.string.st_cfg_grupo_equalizador,
                R.string.st_cfg_grupo_equalizador_dica);
        opcao(secao, R.string.st_cfg_equalizador, this::equalizador);
    }

    /** Volume extra (2.1, vídeos e músicas): o liga/desliga e, embaixo, o Nível no puxador, de 100 a 200 %. */
    private void definirVolumeExtra() {
        Secao secao = secao(Grupo.REPRODUCAO, R.drawable.st_ic_volume_extra, R.string.st_cfg_grupo_volume_extra,
                R.string.st_cfg_grupo_volume_extra_dica);
        opcao(secao, R.string.st_cfg_volume_extra, this::volumeExtra);
    }

    private void equalizador(LinearLayout corpo) {
        Context contexto = corpo.getContext();
        linhaEqualizador = linha(corpo, R.drawable.st_ic_equalizador, R.string.st_cfg_equalizador, R.string.st_cfg_equalizador_dica);
        valorEqualizador = adicionarValor(linhaEqualizador, "");
        linhaEqualizador.setOnClickListener(v -> {
            if (!EfeitosDeAudio.temEqualizador(contexto)) {
                Toast.makeText(contexto, R.string.st_equalizador_sem_suporte, Toast.LENGTH_SHORT).show();
                return;
            }
            Preferencias.definirEqualizador(contexto, !Preferencias.equalizadorLigado(contexto));
            mostrarEfeitos();
        });

        linhaEstilo = linha(corpo, R.drawable.st_ic_equalizador, R.string.st_cfg_estilo_equalizador, R.string.st_cfg_estilo_equalizador_dica);
        valorEstilo = adicionarValor(linhaEstilo, "");
        valorEstilo.setEllipsize(TextUtils.TruncateAt.END);
        valorEstilo.setMaxWidth(Medidas.px(contexto, 360));
        adicionarSeta(linhaEstilo);
        linhaEstilo.setOnClickListener(v -> escolherEstilo());
        mostrarEfeitos();
    }

    /** O seletor com os estilos do aparelho; a escolha vale na hora, também no que está tocando. */
    private void escolherEstilo() {
        Context contexto = requireContext();
        List<EfeitosDeAudio.Estilo> estilos = EfeitosDeAudio.estilos(contexto);
        if (estilos.isEmpty()) return;
        EfeitosDeAudio.Estilo atual = EfeitosDeAudio.estiloAtual(contexto);
        String[] nomes = new String[estilos.size()];
        int marcado = -1;
        for (int i = 0; i < nomes.length; i++) {
            nomes[i] = estilos.get(i).nome;
            if (atual != null && estilos.get(i).original.equals(atual.original)) marcado = i;
        }
        abrirSeletor(getString(R.string.st_cfg_estilo_equalizador), nomes, marcado, escolhido -> {
            Preferencias.definirEstiloEqualizador(contexto, estilos.get(escolhido).original);
            mostrarEfeitos();
        });
    }

    /**
     * O puxador fica na própria linha do Nível, à direita. TV: o foco é da linha (o realce das outras), e ← → mudam
     * 10 %; tablet: tocar ou arrastar no trilho (a linha não reage ao toque).
     */
    private void volumeExtra(LinearLayout corpo) {
        Context contexto = corpo.getContext();
        linhaVolumeExtra = linha(corpo, R.drawable.st_ic_volume_extra, R.string.st_cfg_volume_extra, R.string.st_cfg_volume_extra_dica);
        valorVolumeExtra = adicionarValor(linhaVolumeExtra, "");
        linhaVolumeExtra.setOnClickListener(v -> {
            if (!EfeitosDeAudio.temVolumeExtra(contexto)) {
                Toast.makeText(contexto, R.string.st_volume_extra_sem_suporte, Toast.LENGTH_SHORT).show();
                return;
            }
            Preferencias.definirVolumeExtra(contexto, !Preferencias.volumeExtraLigado(contexto));
            mostrarEfeitos();
        });

        LinearLayout nivel = linha(corpo, R.drawable.st_ic_volume_extra, R.string.st_cfg_nivel_volume_extra,
                tv ? R.string.st_cfg_nivel_volume_extra_dica_tv : R.string.st_cfg_nivel_volume_extra_dica_tablet);
        linhaNivel = nivel;
        puxador = new PuxadorNivel(contexto, Preferencias.nivelVolumeExtra(contexto), false, novo -> {
            Preferencias.definirNivelVolumeExtra(contexto, novo);
            nivel.setContentDescription(getString(R.string.st_cfg_nivel_volume_extra) + ", " + getString(R.string.st_porcento, novo));
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginStart(Medidas.px(contexto, 22));
        nivel.addView(puxador.view, lp);
        nivel.setContentDescription(getString(R.string.st_cfg_nivel_volume_extra) + ", " + getString(R.string.st_porcento, puxador.nivel()));
        if (tv) puxador.ligarTeclas(nivel);
        else nivel.setClickable(false);
        mostrarEfeitos();
    }

    /**
     * Valores, dicas e o que fica apagado, conforme o aparelho e as preferências: sem o efeito, o liga/desliga fica
     * apagado, com a dica de sem suporte (OK ou toque só avisa); desligado, o Estilo e o Nível ficam apagados e sem
     * foco. Com o áudio direto ligado (TV), a dica do liga/desliga avisa em âmbar que os vídeos com Dolby ou DTS ficam
     * sem efeito.
     */
    private void mostrarEfeitos() {
        if (getContext() == null) return;
        Context contexto = requireContext();
        boolean direto = Preferencias.audioDiretoLigado(contexto);
        if (linhaEqualizador != null && valorEqualizador != null && linhaEstilo != null && valorEstilo != null) {
            boolean tem = EfeitosDeAudio.temEqualizador(contexto);
            boolean ligado = tem && Preferencias.equalizadorLigado(contexto);
            valorEqualizador.setText(ligado ? R.string.st_valor_ligado : R.string.st_valor_desligado);
            linhaEqualizador.setAlpha(tem ? 1f : 0.4f);
            mostrarDica(linhaEqualizador, !tem ? R.string.st_equalizador_sem_suporte
                    : direto ? R.string.st_cfg_efeitos_audio_direto : R.string.st_cfg_equalizador_dica, tem && direto);
            linhaEqualizador.setContentDescription(getString(R.string.st_cfg_equalizador) + ", " + valorEqualizador.getText());

            EfeitosDeAudio.Estilo estilo = EfeitosDeAudio.estiloAtual(contexto);
            valorEstilo.setText(estilo == null ? "" : estilo.nome);
            linhaEstilo.setVisibility(tem ? View.VISIBLE : View.GONE);
            habilitarLinha(linhaEstilo, ligado);
            mostrarDica(linhaEstilo, ligado ? R.string.st_cfg_estilo_equalizador_dica : R.string.st_cfg_estilo_desligado_dica, false);
            linhaEstilo.setContentDescription(getString(R.string.st_cfg_estilo_equalizador) + ", " + valorEstilo.getText());
        }
        if (linhaVolumeExtra != null && valorVolumeExtra != null && linhaNivel != null && puxador != null) {
            boolean tem = EfeitosDeAudio.temVolumeExtra(contexto);
            boolean ligado = tem && Preferencias.volumeExtraLigado(contexto);
            valorVolumeExtra.setText(ligado ? R.string.st_valor_ligado : R.string.st_valor_desligado);
            linhaVolumeExtra.setAlpha(tem ? 1f : 0.4f);
            mostrarDica(linhaVolumeExtra, !tem ? R.string.st_volume_extra_sem_suporte
                    : direto ? R.string.st_cfg_efeitos_audio_direto : R.string.st_cfg_volume_extra_dica, tem && direto);
            linhaVolumeExtra.setContentDescription(getString(R.string.st_cfg_volume_extra) + ", " + valorVolumeExtra.getText());

            puxador.definir(Preferencias.nivelVolumeExtra(contexto));
            linhaNivel.setVisibility(tem ? View.VISIBLE : View.GONE);
            habilitarLinha(linhaNivel, ligado);
            puxador.habilitar(ligado);
            // A linha inteira já fica apagada: o puxador, dentro dela, não apaga de novo
            puxador.view.setAlpha(1f);
            mostrarDica(linhaNivel, ligado ? (tv ? R.string.st_cfg_nivel_volume_extra_dica_tv : R.string.st_cfg_nivel_volume_extra_dica_tablet)
                    : R.string.st_cfg_nivel_desligado_dica, false);
        }
    }

    /** Linha que depende de outra ligada: apagada e sem foco nem toque enquanto ela está desligada. */
    private void habilitarLinha(LinearLayout linha, boolean ligada) {
        linha.setAlpha(ligada ? 1f : 0.4f);
        linha.setFocusable(ligada);
        // No tablet, a linha do Nível nunca reage ao toque: quem recebe é o puxador
        linha.setClickable(ligada && (tv || linha != linhaNivel));
    }

    /** Troca a dica da linha ({@link #linha}: o segundo texto); {@code aviso} em âmbar. */
    private static void mostrarDica(LinearLayout linha, @StringRes int texto, boolean aviso) {
        TextView dica = (TextView) ((LinearLayout) linha.getChildAt(1)).getChildAt(1);
        dica.setText(texto);
        dica.setTextColor(ContextCompat.getColor(linha.getContext(), aviso ? R.color.st_aviso_claro : R.color.st_texto_apagado));
    }

    // ---- Versão ----

    /**
     * Versão instalada e versão disponível no GitHub, com o aviso do que isso quer dizer (D11). Tablet: o botão é quem
     * recebe o toque (Verificar ou, com versão nova, Baixar e instalar). TV (ajustes de 21/11/2026): a versão instalada
     * fica no painel da marca, à direita; a linha Versão disponível inteira recebe o foco, com o mesmo realce das outras
     * linhas, e OK faz o que o botão diz (o botão só mostra). Com "Atualizar automaticamente" ligado, já procura ao
     * montar a tela.
     */
    private void versao(LinearLayout lista) {
        Context contexto = lista.getContext();
        String numero = versaoInstalada(contexto);
        if (!tv) {
            LinearLayout instalada = linha(lista, R.drawable.st_ic_info, R.string.st_cfg_versao_instalada, R.string.st_cfg_versao_dica);
            adicionarValor(instalada, numero);
            instalada.setContentDescription(getString(R.string.st_cfg_versao_instalada) + ", " + numero);
            instalada.setFocusable(false);
            instalada.setClickable(false);
        }

        LinearLayout disponivel = linha(lista, R.drawable.st_ic_atualizar, R.string.st_cfg_versao_disponivel, R.string.st_cfg_versao_disponivel_dica);
        if (!tv) {
            disponivel.setFocusable(false);
            disponivel.setClickable(false);
        }
        versaoPublicada = adicionarValor(disponivel, getString(R.string.st_versao_sem_valor));
        // A dica é o segundo texto da linha ({@link #linha})
        avisoDeVersao = (TextView) ((LinearLayout) disponivel.getChildAt(1)).getChildAt(1);

        botaoDeVersao = new Button(contexto, null, 0, tv ? R.style.StarkTech_Botao_Tv_Secundario : R.style.StarkTech_Botao_Tablet_Secundario);
        botaoDeVersao.setText(R.string.st_versao_verificar);
        botaoDeVersao.setSingleLine(true);
        botaoDeVersao.setContentDescription(getString(R.string.st_versao_verificar_descricao, numero));
        Icones.noTexto(botaoDeVersao, R.drawable.st_ic_atualizar,
                getResources().getDimensionPixelSize(tv ? R.dimen.st_tv_botao_icone : R.dimen.st_tablet_botao_icone));
        View.OnClickListener acao = v -> {
            if (versaoParaInstalar != null) Navegacao.abrirAtualizacao(requireActivity(), versaoParaInstalar);
            else verificar();
        };
        if (tv) {
            // O foco é da linha (fundo claro e borda branca); o botão dentro dela só mostra o que o OK faz
            botaoDeVersao.setFocusable(false);
            botaoDeVersao.setClickable(false);
            botaoDeVersao.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            disponivel.setOnClickListener(acao);
            disponivel.setContentDescription(getString(R.string.st_cfg_versao_disponivel) + ", " + getString(R.string.st_versao_verificar_descricao, numero));
        } else {
            botaoDeVersao.setOnClickListener(acao);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                getResources().getDimensionPixelSize(tv ? R.dimen.st_tv_botao_altura : R.dimen.st_tablet_botao_altura));
        lp.setMarginStart(Medidas.px(contexto, 22));
        disponivel.addView(botaoDeVersao, lp);

        if (Preferencias.procurarVersaoSozinho(contexto)) verificar();
    }

    /** Pergunta ao GitHub, fora da thread da tela; sem resposta só avisa, e o uso segue normal. */
    private void verificar() {
        if (verificando) return;
        verificando = true;
        botaoDeVersao.setText(R.string.st_versao_verificando);
        Context aplicativo = requireContext().getApplicationContext();
        Button botao = botaoDeVersao;
        new Thread(() -> {
            Atualizador.Versao publicada = null;
            try {
                publicada = Atualizador.versaoPublicada();
            } catch (IOException e) {
                // sem resposta: fica nula
            }
            Atualizador.Versao resultado = publicada;
            boolean nova = publicada != null && Atualizador.ehMaisNova(aplicativo, publicada);
            botao.post(() -> aoVerificar(resultado, nova));
        }).start();
    }

    private void aoVerificar(@Nullable Atualizador.Versao publicada, boolean nova) {
        verificando = false;
        if (!isAdded()) return;
        versaoParaInstalar = nova ? publicada : null;
        versaoPublicada.setText(publicada == null ? getString(R.string.st_versao_sem_valor) : publicada.nome);
        avisoDeVersao.setText(publicada == null ? getString(R.string.st_versao_sem_resposta)
                : nova ? getString(R.string.st_versao_nova_titulo, publicada.nome) : getString(R.string.st_versao_atualizado));
        avisoDeVersao.setTextColor(ContextCompat.getColor(requireContext(), nova ? R.color.st_azul : R.color.st_texto_apagado));
        botaoDeVersao.setText(nova ? R.string.st_versao_baixar_instalar : R.string.st_versao_verificar);
        // TV: quem tem o foco é a linha; a descrição dela acompanha o resultado
        if (tv) ((View) botaoDeVersao.getParent()).setContentDescription(getString(R.string.st_cfg_versao_disponivel) + ", "
                + versaoPublicada.getText() + ", " + avisoDeVersao.getText() + ", " + botaoDeVersao.getText());
    }

    private static String versaoInstalada(Context contexto) {
        try {
            String nome = contexto.getPackageManager().getPackageInfo(contexto.getPackageName(), 0).versionName;
            return nome == null ? "" : nome;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    // ---- As linhas ----

    /** Linha que abre outra tela ou faz uma ação. */
    private View acao(LinearLayout lista, @DrawableRes int icone, @StringRes int nome, @StringRes int dica, Runnable acao) {
        LinearLayout linha = linha(lista, icone, nome, dica);
        linha.setOnClickListener(v -> acao.run());
        return linha;
    }

    /**
     * Linha com o valor atual à direita. Dois valores: OK / toque troca. Mais que isso: abre o seletor.
     * A escolha já vale no vídeo aberto.
     */
    private void valor(LinearLayout lista, @DrawableRes int icone, @StringRes int nome, @StringRes int dica, Preferencias.Item item) {
        Context contexto = lista.getContext();
        LinearLayout linha = linha(lista, icone, nome, dica);
        TextView valor = adicionarValor(linha, getString(Preferencias.valor(contexto, item)));
        linha.setContentDescription(getString(nome) + ", " + valor.getText());
        if (item.valores.length <= 2) {
            linha.setOnClickListener(v -> {
                valor.setText(Preferencias.proximo(contexto, item));
                linha.setContentDescription(getString(nome) + ", " + valor.getText());
                Reproducao.aoMudarConfiguracao();
                if (getActivity() instanceof Navegacao.TelaComAbas) ((Navegacao.TelaComAbas) getActivity()).aoMudarAbas();
            });
            return;
        }
        String[] nomes = new String[item.valores.length];
        for (int i = 0; i < nomes.length; i++) nomes[i] = getString(item.valores[i]);
        adicionarSeta(linha);
        linha.setOnClickListener(v -> abrirSeletor(getString(nome), nomes, Preferencias.indice(contexto, item), escolhido -> {
            Preferencias.escolher(contexto, item, escolhido);
            valor.setText(nomes[escolhido]);
            linha.setContentDescription(getString(nome) + ", " + valor.getText());
            Reproducao.aoMudarConfiguracao();
        }));
    }

    /** Zoom padrão: o mesmo número do botão Zoom do player, com os mesmos nomes. */
    private void zoom(LinearLayout lista) {
        Context contexto = lista.getContext();
        String[] nomes = getResources().getStringArray(R.array.st_zoom_nomes);
        LinearLayout linha = linha(lista, R.drawable.st_ic_zoom, R.string.st_cfg_zoom, R.string.st_cfg_zoom_dica);
        TextView valor = adicionarValor(linha, nomes[Reproducao.zoomValido(Preferencias.zoomPlayer(contexto))]);
        adicionarSeta(linha);
        linha.setOnClickListener(v -> abrirSeletor(getString(R.string.st_cfg_zoom), nomes,
                Reproducao.zoomValido(Preferencias.zoomPlayer(contexto)), escolhido -> {
                    Preferencias.definirZoomPlayer(contexto, escolhido);
                    valor.setText(nomes[escolhido]);
                    linha.setContentDescription(getString(R.string.st_cfg_zoom) + ", " + valor.getText());
                    Reproducao.aoMudarConfiguracao();
                }));
        linha.setContentDescription(getString(R.string.st_cfg_zoom) + ", " + valor.getText());
    }

    /**
     * Seletor em janela, no padrão do Menu da capa: o valor atual com ✓ e, na TV, com o foco. Escolher
     * fecha a janela; Voltar ou tocar fora fecha sem mudar nada.
     */
    private void abrirSeletor(String nome, String[] nomes, int atual, Escolha escolha) {
        Dialog janela = janelaDoMenu(nome);

        // A lista rola se não couber (celular deitado)
        LinearLayout opcoes = janela.findViewById(R.id.st_menu_opcoes);
        ViewGroup pai = (ViewGroup) opcoes.getParent();
        pai.removeView(opcoes);
        ScrollView rolar = new ScrollView(janela.getContext());
        rolar.setFocusable(false);
        rolar.setVerticalScrollBarEnabled(false);
        rolar.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rolar.addView(opcoes, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        pai.addView(rolar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        View marcada = null;
        for (int i = 0; i < nomes.length; i++) {
            final int indice = i;
            View item = OpcaoMenu.adicionar(opcoes, i == atual ? R.drawable.st_ic_check : 0, nomes[i], () -> {
                janela.dismiss();
                escolha.em(indice);
            });
            if (i == atual) marcada = item;
        }
        janela.setOnDismissListener(d -> {
            if (seletor == janela) seletor = null;
        });
        seletor = janela;
        janela.show();
        if (tv && marcada != null) marcada.requestFocus();
    }

    /** A janela do Menu da capa com o título (a dica escondida), sem opções; quem chama põe as opções e mostra. */
    private Dialog janelaDoMenu(String nome) {
        Resources res = getResources();
        Dialog janela = new Dialog(requireContext(), tv ? R.style.Theme_StarkTech_Menu_Tv : R.style.Theme_StarkTech_Menu);
        janela.setContentView(R.layout.st_menu_capa);
        janela.setCanceledOnTouchOutside(true);

        int padding = res.getDimensionPixelSize(tv ? R.dimen.st_tv_menu_padding : R.dimen.st_tablet_menu_padding);
        View caixa = janela.findViewById(R.id.st_menu_caixa);
        ViewGroup.LayoutParams lpCaixa = caixa.getLayoutParams();
        lpCaixa.width = res.getDimensionPixelSize(tv ? R.dimen.st_tv_menu_largura : R.dimen.st_tablet_menu_largura);
        caixa.setLayoutParams(lpCaixa);
        caixa.setPadding(padding, padding, padding, padding);

        int recuo = padding * 2 / 3;
        TextView cabecalho = janela.findViewById(R.id.st_menu_titulo);
        cabecalho.setText(nome);
        cabecalho.setTextSize(TypedValue.COMPLEX_UNIT_PX, res.getDimension(tv ? R.dimen.st_tv_texto_menu_titulo : R.dimen.st_tablet_texto_menu_titulo));
        cabecalho.setPadding(recuo, padding / 3, recuo, recuo);
        janela.findViewById(R.id.st_menu_dica).setVisibility(View.GONE);
        return janela;
    }

    /** Seta à direita: a linha abre outra coisa (subtela ou seletor). */
    private static void adicionarSeta(LinearLayout linha) {
        Context contexto = linha.getContext();
        ImageView seta = new ImageView(contexto);
        seta.setImageResource(R.drawable.st_ic_voltar);
        seta.setRotation(180f);
        ImageViewCompat.setImageTintList(seta, ContextCompat.getColorStateList(contexto, R.color.st_texto_apagado));
        seta.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Medidas.px(contexto, 28), Medidas.px(contexto, 28));
        lp.setMarginStart(Medidas.px(contexto, 22));
        linha.addView(seta, lp);
    }

    private static TextView adicionarValor(LinearLayout linha, String texto) {
        Context contexto = linha.getContext();
        TextView valor = Textos.novo(contexto, texto, R.font.st_inter_extrabold, 18, R.color.st_texto);
        valor.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Medidas.px(contexto, 22));
        linha.addView(valor, lp);
        return valor;
    }

    /** Cartão: ícone azul, nome (Inter 800) e a dica embaixo; na TV, em foco, fundo claro e borda branca. */
    private LinearLayout linha(LinearLayout lista, @DrawableRes int icone, @StringRes int nome, @StringRes int dica) {
        return linha(lista, icone, getString(nome), getString(dica));
    }

    /** {@link #linha(LinearLayout, int, int, int)} com os textos prontos (servidor em casa: o IP e o compartilhamento). */
    private LinearLayout linha(LinearLayout lista, @DrawableRes int icone, String nome, String dica) {
        Context contexto = lista.getContext();
        LinearLayout linha = new LinearLayout(contexto);
        linha.setOrientation(LinearLayout.HORIZONTAL);
        linha.setGravity(Gravity.CENTER_VERTICAL);
        linha.setBackgroundResource(tv ? R.drawable.st_linha_configuracao : R.drawable.st_fundo_cartao);
        linha.setPadding(Medidas.px(contexto, 22), Medidas.px(contexto, 18), Medidas.px(contexto, 22), Medidas.px(contexto, 18));
        linha.setFocusable(true);
        linha.setClickable(true);
        if (tv) {
            linha.setForeground(ContextCompat.getDrawable(contexto, R.drawable.st_foco_tv));
        } else {
            TypedValue valor = new TypedValue();
            contexto.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, valor, true);
            linha.setForeground(ContextCompat.getDrawable(contexto, valor.resourceId));
        }

        ImageView imagem = new ImageView(contexto);
        imagem.setImageResource(icone);
        ImageViewCompat.setImageTintList(imagem, ContextCompat.getColorStateList(contexto, R.color.st_azul));
        linha.addView(imagem, new LinearLayout.LayoutParams(Medidas.px(contexto, 28), Medidas.px(contexto, 28)));

        LinearLayout textos = new LinearLayout(contexto);
        textos.setOrientation(LinearLayout.VERTICAL);
        TextView nomeDaLinha = Textos.novo(contexto, nome, R.font.st_inter_extrabold, 23, R.color.st_texto);
        nomeDaLinha.setSingleLine(true);
        nomeDaLinha.setEllipsize(TextUtils.TruncateAt.END);
        textos.addView(nomeDaLinha);
        adicionar(textos, Textos.novo(contexto, dica, R.font.st_inter_semibold, 17, R.color.st_texto_apagado),
                Medidas.px(contexto, 4));
        LinearLayout.LayoutParams lpTextos = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpTextos.setMarginStart(Medidas.px(contexto, 22));
        linha.addView(textos, lpTextos);
        linha.setContentDescription(nome);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (lista.getChildCount() > 0) lp.topMargin = Medidas.px(contexto, 12);
        lista.addView(linha, lp);
        return linha;
    }

    private static void adicionar(LinearLayout pai, View filho, int topo) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topo;
        pai.addView(filho, lp);
    }
}
