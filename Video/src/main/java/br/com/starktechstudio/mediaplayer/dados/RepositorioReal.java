// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.dados;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Resources;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.archos.mediacenter.video.R;

import org.json.JSONException;

import java.io.File;
import java.io.IOException;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import br.com.starktechstudio.mediaplayer.comum.Preferencias;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Campo;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Capitulo;
import br.com.starktechstudio.mediaplayer.dados.Modelo.DadosDoArquivo;
import br.com.starktechstudio.mediaplayer.dados.Modelo.DadosTecnicos;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Episodio;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Faixa;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Origem;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Pasta;
import br.com.starktechstudio.mediaplayer.dados.Modelo.PreviaTmdb;
import br.com.starktechstudio.mediaplayer.dados.Modelo.PessoaElenco;
import br.com.starktechstudio.mediaplayer.dados.Modelo.ResultadoTmdb;
import br.com.starktechstudio.mediaplayer.dados.Modelo.SecaoShows;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Temporada;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Tipo;
import br.com.starktechstudio.mediaplayer.dados.Modelo.TipoFaixa;
import br.com.starktechstudio.mediaplayer.dados.Modelo.TipoPasta;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Titulo;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Versao;
import br.com.starktechstudio.mediaplayer.motor.Acervo;
import br.com.starktechstudio.mediaplayer.motor.AcervoMusicas;
import br.com.starktechstudio.mediaplayer.motor.ArquivosDaBiblioteca;
import br.com.starktechstudio.mediaplayer.motor.ArquivosDoAparelho;
import br.com.starktechstudio.mediaplayer.motor.BuscaArtista;
import br.com.starktechstudio.mediaplayer.motor.BuscaTmdb;
import br.com.starktechstudio.mediaplayer.motor.Capitulos;
import br.com.starktechstudio.mediaplayer.motor.Classificador;
import br.com.starktechstudio.mediaplayer.motor.Edicoes;
import br.com.starktechstudio.mediaplayer.motor.Faixas;
import br.com.starktechstudio.mediaplayer.motor.ImagemDoAparelho;
import br.com.starktechstudio.mediaplayer.motor.EstadoServidor;
import br.com.starktechstudio.mediaplayer.motor.Pastas;
import br.com.starktechstudio.mediaplayer.motor.Servidores;
import br.com.starktechstudio.mediaplayer.motor.Varredura;
import br.com.starktechstudio.mediaplayer.motor.VarreduraMusicas;
import br.com.starktechstudio.mediaplayer.motor.WikipediaArtista;
import br.com.starktechstudio.mediaplayer.musica.Downloads;

/**
 * Biblioteca real (F3): as pastas escolhidas em Pastas ({@link Pastas}), varridas e classificadas
 * pelo tipo da pasta ({@link Varredura}, {@link Classificador}), com os dados técnicos lidos pelo
 * motor, os dados do TMDB ({@link BuscaTmdb}), a edição à mão ({@link Edicoes}) e o estado
 * (favorito, assistido, posição), tudo no banco do app ({@link Acervo}).
 *
 * <p>As telas leem um retrato na memória, montado fora da tela a cada mudança; a edição e o estado
 * entram na hora da leitura. Varredura e TMDB rodam numa thread só, em ordem (lista das pastas, TMDB,
 * leitura dos arquivos, quadros), ao abrir o app, em "Atualizar biblioteca", ao mudar uma pasta e ao
 * ligar um HD; HD desligado esconde os títulos dele.
 *
 * <p>2.0: servidor em casa ({@link Servidores}) com as pastas em {@code servidor:<id>/…}, lidas pela camada dos
 * arquivos ({@link ArquivosDaBiblioteca}); ligado ou não pelo estado guardado ({@link EstadoServidor}), sem rede
 * na tela. Servidor fora esconde os títulos dele, como o HD; quando volta, varre (D8). Voltar ao app antes de
 * 30 min do último olhar no servidor varre só o aparelho.
 */
public final class RepositorioReal implements RepositorioBiblioteca {

    /** Bloco de cor de quem está sem imagem (as cores do desenho), pelo id. */
    private static final int[] CORES = {
            cor("#172554"), cor("#083344"), cor("#1e1b4b"), cor("#1e293b"), cor("#134e4a"),
            cor("#2e1065"), cor("#0c4a6e"), cor("#3b0764"), cor("#451a03"), cor("#4c0519")
    };
    /** Erro de rede no TMDB: tenta de novo depois deste tempo. */
    private static final long NOVA_TENTATIVA_MS = 10 * 60 * 1000L;
    /** Pasta veio sem vídeos com o HD ligado (erro de leitura): varre de novo, até 3 vezes seguidas. */
    private static final long NOVA_VARREDURA_MS = 30 * 1000L;
    private static final int VARREDURAS_DE_NOVO = 3;
    /** Voltar ao app varre de novo se o HD mudou ou se a última varredura foi há mais que isto. */
    private static final long CONFERIR_MS = 60 * 1000L;
    /** D8: voltar ao app só varre o servidor em casa depois disto da última vez. */
    private static final long CONFERIR_SERVIDOR_MS = 30 * 60 * 1000L;
    private static final int DESTAQUES = 5;
    private static final String LOG = "StarkTechVarredura";
    /** 2.2.0: a versão escolhida por último em cada título com versões ("TIPO|nome em comum" → id). */
    private static final String PREFS_VERSOES = "starktech_versoes";
    private static final int RECENTES = 15;
    private static final long AVISO_MS = 300;
    /** Idiomas de legenda no resumo do Detalhe. */
    private static final int LEGENDAS_NO_RESUMO = 3;
    /** Filmes da mesma coleção para virar uma capa só (D5). */
    private static final int FILMES_NA_COLETANEA = 2;

    private static RepositorioReal instancia;

    private final Context app;
    private final Acervo acervo;
    private final Pastas pastas;
    private final Edicoes edicoes;
    private final Servidores servidores;
    private final EstadoServidor estadoServidor;
    private final ArquivosDaBiblioteca arquivos;
    private final Map<String, Acervo.Estado> estados;
    private final ExecutorService trabalho = Executors.newSingleThreadExecutor(r -> new Thread(r, "StarkTechBiblioteca"));
    /** Leitura de um vídeo aberto na tela, sem esperar a fila da varredura. */
    private final ExecutorService agora = Executors.newSingleThreadExecutor(r -> new Thread(r, "StarkTechLerAgora"));
    private final Set<String> lendoAgora = ConcurrentHashMap.newKeySet();
    private final Set<String> quadrosPedidos = ConcurrentHashMap.newKeySet();
    /**
     * Quadros dos episódios da Série aberta (2.0.1): à parte, para uma série grande (ou do servidor) não segurar a
     * leitura de um vídeo aberto no Detalhe, que é a fila {@link #agora}.
     */
    private final ExecutorService filaDeQuadros = Executors.newSingleThreadExecutor(r -> new Thread(r, "StarkTechQuadrosSerie"));
    /** Quadros da Série entre um aviso e outro (cada aviso refaz o retrato). */
    private static final int QUADROS_POR_AVISO = 4;
    private final Set<String> artigosPedidos = ConcurrentHashMap.newKeySet();
    /** Quantos saltos seguir nas pastas juntadas (A em B, B em C); o limite também corta volta sem fim. */
    private static final int MAXIMO_JUNTADOS = 8;
    /** Pastas juntadas no Editar: chave do artista → nome do artista que vale. */
    private volatile Map<String, String> apelidos = Collections.emptyMap();
    /** Capa de artista, um pedido a cada 2,1 s: à parte, sem segurar a leitura e os quadros; uma busca por vez. */
    private final ExecutorService filaDeArtistas = Executors.newSingleThreadExecutor(r -> new Thread(r, "StarkTechArtistas"));
    /** Busca de artista esperando a vez: pedido repetido não empilha. */
    private final AtomicBoolean artistasNaFila = new AtomicBoolean();
    /** A próxima busca de artista também tenta quem não achou ou perdeu a imagem. */
    private final AtomicBoolean artistasTudo = new AtomicBoolean();
    /** Só um monta o retrato por vez: as filas correm juntas, e um mais velho cobriria o novo. */
    private final Object montagem = new Object();
    private final Handler tela = new Handler(Looper.getMainLooper());
    private final List<Runnable> ouvintes = new CopyOnWriteArrayList<>();
    /** Resultados da última "Buscar no TMDB", para o Selecionar. */
    private final Map<String, BuscaTmdb.Resultado> resultados = new ConcurrentHashMap<>();
    /** Dados do resultado escolhido no Editar (por título), ainda não salvos: o Salvar usa sem buscar de novo. */
    private final Map<String, Acervo.Tmdb> previas = new ConcurrentHashMap<>();
    private volatile Retrato retrato;
    /** Conta os retratos montados ({@link #versao}). */
    private volatile int versao;
    private boolean emAndamento;
    private volatile boolean repetir;
    /** Atualizar biblioteca: tenta de novo também o que o TMDB não achou ou veio sem capa. */
    private volatile boolean buscarTudo;
    /** Atualizar biblioteca ou HD ligado: mostra o resultado mesmo sem nada novo. */
    private volatile boolean mostrarResultado;
    /** Só na thread de {@link #trabalho}. */
    private int varredurasDeNovo;
    private int atualizadosNaRodada;
    private volatile long ultimaVarredura;
    /** Última rodada que olhou o servidor em casa (D8). */
    private volatile long ultimaVarreduraServidor;
    /** A próxima rodada deixa o servidor como está (voltar ao app antes de 30 min). */
    private volatile boolean pularServidor;
    /** A rodada ainda vai listar o servidor: o aviso de que ele voltou não pede outra. */
    private volatile boolean vaiListarServidor;
    /** Andamento da atualização: passo (0 TMDB, 1 leitura, 2 quadros) e quanto dele já foi. */
    private volatile int passo;
    private volatile int feitosNoPasso;
    private volatile int totalDoPasso;
    private volatile int ultimoAvisado = -1;
    private final List<Runnable> ouvintesDoAndamento = new CopyOnWriteArrayList<>();
    /** O TMDB não respondeu ao completar uma coleção: os outros ficam para a próxima rodada. Só na thread de {@link #trabalho}. */
    private boolean colecaoSemResposta;

    public static synchronized RepositorioReal instancia(Context contexto) {
        if (instancia == null) {
            instancia = new RepositorioReal(contexto.getApplicationContext());
            // "Atualizar ao abrir" desligado: abre com o que já está no banco
            if (Preferencias.atualizarAoAbrir(contexto)) {
                instancia.indexarPastas();
                instancia.atualizarBiblioteca();
            }
        }
        return instancia;
    }

    private RepositorioReal(Context app) {
        this.app = app;
        acervo = Acervo.de(app);
        pastas = Pastas.de(app);
        edicoes = Edicoes.de(app);
        servidores = Servidores.de(app);
        // A senha de cada servidor vai para a memória do Nova antes de qualquer leitura
        servidores.entregarTodas();
        estadoServidor = EstadoServidor.de(app);
        arquivos = ArquivosDaBiblioteca.de(app);
        apelidos = edicoes.doCampo(Edicoes.Campo.ARTISTA);
        estados = new ConcurrentHashMap<>(acervo.estados());
        retrato = montar();
        ouvirHd();
        ouvirServidor();
        // D10: ao abrir, as músicas baixadas são reconhecidas de volta; a fila que parou continua
        Downloads.de(app).reconhecer();
        Downloads.de(app).retomar();
    }

    // =====================================================================
    // Retrato
    // =====================================================================

    /** O que as telas leem: títulos, episódios e dados técnicos, sem estado e sem edição. */
    private static final class Retrato {
        final Map<String, Titulo> titulos = new LinkedHashMap<>();
        final Map<String, Episodio> episodios = new HashMap<>();
        final Map<String, List<Temporada>> temporadas = new HashMap<>();
        final Map<String, Acervo.Video> videos = new HashMap<>();
        final Map<String, Acervo.Tmdb> tmdb = new HashMap<>();
        final Map<String, Acervo.Artista> artistas = new HashMap<>();
        final Map<String, Pastas.Pasta> pastas = new LinkedHashMap<>();
        /** Pastas com o HD ligado quando o retrato foi montado. */
        final Set<String> montadas = new HashSet<>();
        /** Contagem por pasta: {vídeos, séries, episódios}, com o HD ligado ou não. */
        final Map<String, int[]> contagem = new HashMap<>();
        final List<String> naoIdentificados = new ArrayList<>();
    }

    private Set<String> pastasMontadas() {
        Set<String> montadas = new HashSet<>();
        for (Pastas.Pasta p : pastas.lista()) {
            if (pastaLigada(p.caminho)) montadas.add(p.caminho);
        }
        return montadas;
    }

    /** Do aparelho: a pasta abre; do servidor: o estado guardado (sem rede). */
    private boolean pastaLigada(String pasta) {
        if (ArquivosDaBiblioteca.local(pasta)) return new File(pasta).isDirectory();
        return estadoServidor.conectado(Servidores.idDo(pasta)) && servidores.doCaminho(pasta) != null;
    }

    private Retrato montar() {
        Retrato r = new Retrato();
        for (Pastas.Pasta p : pastas.lista()) r.pastas.put(p.caminho, p);
        r.tmdb.putAll(acervo.tmdb());
        r.artistas.putAll(acervo.artistas());
        r.montadas.addAll(pastasMontadas());

        Map<String, List<Acervo.Video>> porSerie = new LinkedHashMap<>();
        Map<String, Set<String>> seriesPorPasta = new HashMap<>();
        for (Acervo.Video v : acervo.videos()) {
            int[] conta = r.contagem.get(v.pasta);
            if (conta == null) {
                conta = new int[3];
                r.contagem.put(v.pasta, conta);
            }
            if (v.tipo == Classificador.Tipo.EPISODIO) {
                conta[2]++;
                Set<String> series = seriesPorPasta.get(v.pasta);
                if (series == null) {
                    series = new HashSet<>();
                    seriesPorPasta.put(v.pasta, series);
                }
                if (series.add(chaveDaSerie(v, r.pastas.get(v.pasta)))) conta[1]++;
            } else {
                conta[0]++;
            }
            // HD desligado: os títulos dele somem até ligar de novo
            if (!r.montadas.contains(v.pasta)) continue;
            r.videos.put(v.caminho, v);
            switch (v.tipo) {
                case FILME:
                case DESENHO:
                case SHOW:
                case STANDUP:
                case CLIPE:
                    r.titulos.put(v.caminho, tituloDoVideo(r, v));
                    break;
                case EPISODIO: {
                    String chave = chaveDaSerie(v, r.pastas.get(v.pasta));
                    List<Acervo.Video> lista = porSerie.get(chave);
                    if (lista == null) {
                        lista = new ArrayList<>();
                        porSerie.put(chave, lista);
                    }
                    lista.add(v);
                    break;
                }
                default:
                    r.titulos.put(v.caminho, tituloDoVideo(r, v));
                    r.naoIdentificados.add(v.caminho);
                    break;
            }
        }
        for (Map.Entry<String, List<Acervo.Video>> serie : porSerie.entrySet()) {
            montarSerie(r, serie.getKey(), serie.getValue());
        }
        // 2.2.0: a 1080p e a 4K, e o mesmo arquivo no aparelho e no servidor, viram um título só
        Map<String, Integer> alturas = new HashMap<>();
        for (Acervo.Video v : r.videos.values()) alturas.put(v.caminho, v.altura);
        Versoes.juntar(r.titulos, alturas);
        montarColetaneasComoSerie(r);
        return r;
    }

    /** Chave da série do episódio: a do desenho (pasta Desenhos) separada da série de mesmo nome (1.8.0). */
    private static String chaveDaSerie(Acervo.Video v, Pastas.Pasta pasta) {
        return Acervo.chaveSerie(v.serie, pasta != null && pasta.tipo == Pastas.Tipo.DESENHOS);
    }

    /** A pasta cadastrada pelo caminho; nula se não estiver mais na lista. */
    private Pastas.Pasta pastaDe(String caminho) {
        for (Pastas.Pasta p : pastas.lista()) if (p.caminho.equals(caminho)) return p;
        return null;
    }

    private Titulo tituloDoVideo(Retrato r, Acervo.Video v) {
        Acervo.Tmdb dados = achado(r.tmdb.get(v.caminho));
        Titulo t = new Titulo();
        t.id = v.caminho;
        t.caminho = v.caminho;
        t.naoIdentificado = v.tipo == Classificador.Tipo.NAO_IDENTIFICADO;
        t.tipo = v.tipo == Classificador.Tipo.FILME ? Tipo.FILME : v.tipo == Classificador.Tipo.SHOW ? Tipo.SHOW
                : v.tipo == Classificador.Tipo.STANDUP ? Tipo.STANDUP
                : v.tipo == Classificador.Tipo.DESENHO ? Tipo.DESENHO
                : v.tipo == Classificador.Tipo.CLIPE ? Tipo.CLIPE : null;
        String nomeArquivo = semExtensao(new File(v.caminho).getName());
        // Vídeo de música (1.5.1): o título sem o artista (a tela dele já diz quem é)
        String doArquivo = v.titulo == null ? nomeArquivo
                : v.artista != null && v.tipo != Classificador.Tipo.CLIPE ? v.artista + " - " + v.titulo : v.titulo;
        t.titulo = dados != null && temTexto(dados.titulo) ? dados.titulo : doArquivo;
        t.tituloOriginal = dados != null && dados.tituloOriginal != null ? dados.tituloOriginal : doArquivo;
        t.ano = dados != null && dados.ano != null ? dados.ano : v.ano == null ? "" : String.valueOf(v.ano);
        t.duracaoSegundos = (int) (v.duracaoMs / 1000);
        if (t.duracaoSegundos <= 0 && dados != null) t.duracaoSegundos = dados.duracaoMin * 60;
        t.duracaoMin = Math.max(t.duracaoSegundos > 0 ? 1 : 0, Math.round(t.duracaoSegundos / 60f));
        t.generos = dados != null && dados.generos != null ? dados.generos : "";
        t.genero = primeiro(t.generos);
        if (t.genero.isEmpty() && v.tipo == Classificador.Tipo.SHOW) t.genero = "Show";
        if (t.genero.isEmpty() && v.tipo == Classificador.Tipo.STANDUP) t.genero = "Stand-up";
        if (t.genero.isEmpty() && v.tipo == Classificador.Tipo.DESENHO) t.genero = "Animação";
        t.qualidade = qualidade(v);
        t.sinopse = dados != null && dados.sinopse != null ? dados.sinopse : "";
        int cor = corDe(t.id);
        t.corCapa = cor;
        t.corFundo = cor;
        t.corCartao = cor;
        if (dados != null) {
            t.capaTmdb = existe(dados.capa);
            t.fundoTmdb = existe(dados.fundo);
            t.idResultadoTmdb = dados.escolhido ? idResultado(dados) : null;
            if (dados.colecaoId > 0) {
                t.colecaoNome = dados.colecaoNome;
                t.colecaoCapa = existe(dados.colecaoCapa);
                t.colecaoFundo = existe(dados.colecaoFundo);
            }
        }
        t.quadro = existe(v.miniatura);
        t.arquivo = exibir(r, v.pasta, v.caminho);
        t.adicionado = v.adicionado;
        t.modificado = v.modificado;
        t.chaveNome = Acervo.chaveNome(v);
        t.artista = v.artista;
        t.grupo = v.grupo;
        t.origem = origemDoArquivo(v.caminho);
        return t;
    }

    /** D16: servidor em casa ou aparelho (vídeo não é baixado). */
    private static ModeloMusicas.Origem origemDoArquivo(String caminho) {
        return ArquivosDaBiblioteca.local(caminho) ? ModeloMusicas.Origem.APARELHO : ModeloMusicas.Origem.SERVIDOR;
    }

    /** D16: a origem da maioria (série: os episódios; coletânea e artista: os títulos). */
    private static ModeloMusicas.Origem origemDaMaioria(List<Titulo> titulos) {
        int servidor = 0;
        for (Titulo t : titulos) if (t.origem == ModeloMusicas.Origem.SERVIDOR) servidor++;
        return ModeloMusicas.daMaioria(titulos.size() - servidor, 0, servidor);
    }

    private void montarSerie(Retrato r, String chave, List<Acervo.Video> episodiosDaSerie) {
        Acervo.Tmdb dados = achado(r.tmdb.get(chave));
        Acervo.Video primeiro = episodiosDaSerie.get(0);
        Map<Integer, List<Episodio>> porTemporada = new TreeMap<>();
        long adicionado = 0;
        long modificado = 0;
        long somaDuracao = 0;
        int doServidor = 0;
        for (Acervo.Video v : episodiosDaSerie) {
            if (!ArquivosDaBiblioteca.local(v.caminho)) doServidor++;
            Acervo.Tmdb doEpisodio = achado(r.tmdb.get(v.caminho));
            Episodio e = new Episodio();
            e.id = v.caminho;
            e.caminho = v.caminho;
            e.idSerie = chave;
            e.temporada = v.temporada;
            e.numero = v.episodio;
            e.arquivo = new File(v.caminho).getName();
            // 2.0.1: sem nome do TMDB nem no arquivo, o nome do arquivo sem a extensão (não "Episódio N")
            e.nome = doEpisodio != null && temTexto(doEpisodio.nomeEpisodio) ? doEpisodio.nomeEpisodio
                    : Classificador.nomeDoEpisodio(v.titulo, e.arquivo);
            e.duracaoSegundos = (int) (v.duracaoMs / 1000);
            if (e.duracaoSegundos <= 0 && doEpisodio != null) e.duracaoSegundos = doEpisodio.duracaoMin * 60;
            e.duracaoMin = Math.max(e.duracaoSegundos > 0 ? 1 : 0, Math.round(e.duracaoSegundos / 60f));
            e.corMiniatura = CORES[(e.numero + CORES.length - 1) % 4];
            String foto = doEpisodio == null ? null : existe(doEpisodio.miniatura);
            e.miniatura = foto != null ? foto : existe(v.miniatura);
            r.episodios.put(e.id, e);
            List<Episodio> lista = porTemporada.get(e.temporada);
            if (lista == null) {
                lista = new ArrayList<>();
                porTemporada.put(e.temporada, lista);
            }
            lista.add(e);
            adicionado = Math.max(adicionado, v.adicionado);
            modificado = Math.max(modificado, v.modificado);
            somaDuracao += e.duracaoSegundos;
        }
        List<Temporada> temporadas = new ArrayList<>();
        int total = 0;
        for (Map.Entry<Integer, List<Episodio>> t : porTemporada.entrySet()) {
            List<Episodio> lista = t.getValue();
            Collections.sort(lista, (a, b) -> Integer.compare(a.numero, b.numero));
            temporadas.add(new Temporada(t.getKey(), lista));
            total += lista.size();
        }
        r.temporadas.put(chave, temporadas);

        Titulo t = new Titulo();
        t.id = chave;
        t.tipo = Tipo.SERIE;
        Pastas.Pasta pasta = r.pastas.get(primeiro.pasta);
        t.tvShow = pasta != null && pasta.tipo == Pastas.Tipo.TVSHOWS;
        // 1.8.0 (D7): episódios da pasta Desenhos viram um desenho com temporadas, na aba Desenhos
        t.desenho = pasta != null && pasta.tipo == Pastas.Tipo.DESENHOS;
        t.titulo = dados != null && temTexto(dados.titulo) ? dados.titulo : primeiro.serie;
        t.tituloOriginal = dados != null && dados.tituloOriginal != null ? dados.tituloOriginal : primeiro.serie;
        t.ano = dados != null && dados.ano != null ? dados.ano : primeiro.ano == null ? "" : String.valueOf(primeiro.ano);
        t.duracaoSegundos = total == 0 ? 0 : (int) (somaDuracao / total);
        t.duracaoMin = Math.max(t.duracaoSegundos > 0 ? 1 : 0, Math.round(t.duracaoSegundos / 60f));
        t.generos = dados != null && dados.generos != null ? dados.generos : "";
        t.genero = primeiro(t.generos);
        t.qualidade = qualidade(primeiro);
        t.origem = ModeloMusicas.daMaioria(episodiosDaSerie.size() - doServidor, 0, doServidor);
        t.sinopse = dados != null && dados.sinopse != null ? dados.sinopse : "";
        int cor = corDe(chave);
        t.corCapa = cor;
        t.corFundo = cor;
        t.corCartao = cor;
        if (dados != null) {
            t.capaTmdb = existe(dados.capa);
            t.fundoTmdb = existe(dados.fundo);
            t.idResultadoTmdb = dados.escolhido ? idResultado(dados) : null;
        }
        t.quadro = existe(primeiro.miniatura);
        t.arquivo = exibir(r, primeiro.pasta, primeiro.pasta) + " / " + primeiro.serie;
        t.numeroTemporadas = temporadas.size();
        t.numeroEpisodios = total;
        t.adicionado = adicionado;
        t.modificado = modificado;
        r.titulos.put(chave, t);
        for (Temporada temporada : temporadas) {
            for (Episodio e : temporada.episodios) e.nomeSerie = t.titulo;
        }
    }

    /**
     * Coletâneas de desenhos "Como série (episódios)" (ajuste de 22/11/2026): os desenhos dela saem da aba como
     * filmes e viram os episódios de uma série de desenho (Temporada 1), com o id da coletânea — o nome, a capa,
     * o fundo e o favorito dela continuam valendo. Só com 2 ou mais desenhos, como a capa da coletânea.
     */
    private void montarColetaneasComoSerie(Retrato r) {
        Map<String, String> escolhas = edicoes.doCampo(Edicoes.Campo.EXIBICAO);
        if (escolhas.isEmpty()) return;
        for (Map.Entry<String, List<Titulo>> grupo : porColetanea(doTipo(r, Tipo.DESENHO)).entrySet()) {
            if (!Edicoes.COMO_SERIE.equals(escolhas.get(grupo.getKey())) || grupo.getValue().size() < FILMES_NA_COLETANEA) continue;
            montarColetaneaComoSerie(r, grupo.getKey(), grupo.getValue());
        }
    }

    /**
     * A série da coletânea: o número de cada episódio vem do nome do arquivo e, sem ele, da ordem alfabética
     * ({@link Classificador#numerarEpisodios}); o nome, o editado à mão no desenho, o que vem depois do número ou,
     * sem ele, o nome do arquivo sem a extensão (2.0.1: não o título do desenho no TMDB, que podia ser o da série
     * em todos); a imagem, o quadro do vídeo ({@link #lerQuadrosDaSerie}).
     */
    private void montarColetaneaComoSerie(Retrato r, String id, List<Titulo> desenhos) {
        List<String> arquivos = new ArrayList<>();
        for (Titulo d : desenhos) arquivos.add(new File(d.caminho).getName());
        int[] numeros = Classificador.numerarEpisodios(arquivos);
        List<Episodio> episodios = new ArrayList<>();
        long somaDuracao = 0;
        for (int i = 0; i < desenhos.size(); i++) {
            Titulo d = desenhos.get(i);
            Classificador.NumeroNoNome doNome = Classificador.numeroNoNome(arquivos.get(i));
            Episodio e = new Episodio();
            e.id = d.id;
            e.caminho = d.caminho;
            e.idSerie = id;
            e.temporada = 1;
            e.numero = numeros[i];
            e.nome = d.editadosAMao.contains(Campo.TITULO) ? d.titulo : Classificador.nomeDoEpisodio(doNome.nome, arquivos.get(i));
            e.arquivo = arquivos.get(i);
            e.duracaoSegundos = d.duracaoSegundos;
            e.duracaoMin = d.duracaoMin;
            e.corMiniatura = CORES[(e.numero + CORES.length - 1) % 4];
            e.miniatura = d.quadro;
            episodios.add(e);
            somaDuracao += e.duracaoSegundos;
        }
        Collator alfabetica = collator();
        Collections.sort(episodios, (a, b) -> {
            int c = Integer.compare(a.numero, b.numero);
            return c != 0 ? c : alfabetica.compare(a.arquivo, b.arquivo);
        });

        Titulo primeiro = desenhos.get(0);
        Titulo t = capaVazia(id, Tipo.SERIE, primeiro.colecaoNome);
        t.desenho = true;
        t.colecaoNome = primeiro.colecaoNome;
        t.ano = primeiro.ano;
        t.generos = primeiro.generos;
        t.genero = primeiro.genero;
        t.qualidade = primeiro.qualidade;
        t.duracaoSegundos = (int) (somaDuracao / desenhos.size());
        t.duracaoMin = Math.max(t.duracaoSegundos > 0 ? 1 : 0, Math.round(t.duracaoSegundos / 60f));
        t.numeroTemporadas = 1;
        t.numeroEpisodios = episodios.size();
        t.quadro = primeiro.quadro;
        for (Titulo d : desenhos) {
            if (t.capaTmdb == null) t.capaTmdb = d.colecaoCapa;
            if (t.fundoTmdb == null) t.fundoTmdb = d.colecaoFundo;
            t.adicionado = Math.max(t.adicionado, d.adicionado);
            t.modificado = Math.max(t.modificado, d.modificado);
            r.titulos.remove(d.id);
        }
        if (t.capaTmdb == null) t.capaTmdb = primeiro.imagemCapa();
        if (t.fundoTmdb == null) t.fundoTmdb = primeiro.imagemFundo();
        t.origem = origemDaMaioria(desenhos);
        r.titulos.put(id, t);
        r.temporadas.put(id, Collections.singletonList(new Temporada(1, episodios)));
        // O nome que vale (o editado na coletânea), para o player e o Continuar assistindo
        String nomeDaSerie = comEstado(r, t).titulo;
        for (Episodio e : episodios) {
            e.nomeSerie = nomeDaSerie;
            r.episodios.put(e.id, e);
        }
    }

    // =====================================================================
    // Estado e edição (na hora da leitura)
    // =====================================================================

    private Acervo.Estado estado(String id) {
        Acervo.Estado e = estados.get(id);
        return e == null ? new Acervo.Estado() : e;
    }

    private Titulo comEstado(Retrato r, Titulo base) {
        return comEstado(r, base, true);
    }

    /** {@code comEdicao} false: sem a edição à mão (prévia do Restaurar original no Editar). */
    private Titulo comEstado(Retrato r, Titulo base, boolean comEdicao) {
        Titulo t = base.copia();
        // 2.2.0: com versões, o andamento é o da versão a tocar; favorito e nota, os de qualquer uma
        t.versaoEscolhida = Versoes.aTocar(t.versoes, versaoGuardada(t));
        Titulo arquivo = t.versaoEscolhida == null || t.versaoEscolhida.equals(t.id) ? null : r.titulos.get(t.versaoEscolhida);
        if (arquivo != null) {
            // O que é do arquivo vem da versão a tocar: qualidade, duração, caminho e origem
            t.qualidade = arquivo.qualidade;
            t.duracaoSegundos = arquivo.duracaoSegundos;
            t.duracaoMin = arquivo.duracaoMin;
            t.caminho = arquivo.caminho;
            t.arquivo = arquivo.arquivo;
            t.origem = arquivo.origem;
        }
        Acervo.Estado e = estadoDoTitulo(t);
        t.favorito = e.favorito;
        if (t.tipo == Tipo.SERIE) {
            List<Temporada> temporadas = r.temporadas.get(t.id);
            boolean todos = temporadas != null && !temporadas.isEmpty();
            if (temporadas != null) {
                for (Temporada temporada : temporadas) {
                    for (Episodio ep : temporada.episodios) todos &= estado(ep.id).assistido;
                }
            }
            t.assistido = todos;
        } else {
            t.assistido = e.assistido;
            t.posicaoSegundos = e.posicao;
        }
        if (!comEdicao) {
            completar(t, e);
            return t;
        }
        // Edição à mão por cima do original / do TMDB: o que foi editado sempre vale, a deste vídeo
        // ou, sem ela, a herdada de outro de mesmo nome (D13)
        Map<Edicoes.Campo, String> edicao = edicoes.valendo(t.id, t.chaveNome);
        for (Campo campo : Campo.values()) {
            String valor = edicao.get(Edicoes.Campo.valueOf(campo.name()));
            if (valor != null) {
                t.aplicar(campo, valor);
                t.editadosAMao.add(campo);
            }
        }
        if (t.tipo == Tipo.SHOW && !t.ehArtista() && t.artista != null) t.artista = artistaFinal(t.artista);
        if (t.naoIdentificado && t.editadosAMao.contains(Campo.TIPO) && t.tipo != null) t.naoIdentificado = false;
        if (t.editadosAMao.contains(Campo.GENEROS)) t.genero = primeiro(t.generos);
        String capa = edicao.get(Edicoes.Campo.CAPA);
        if (capa != null) {
            t.capaImagem = capa;
            if (capa.startsWith(Edicoes.PREFIXO_COR)) t.corCapa = corDe(capa, t.corCapa);
        }
        String fundo = edicao.get(Edicoes.Campo.FUNDO);
        if (fundo != null) {
            t.fundoImagem = fundo;
            if (fundo.startsWith(Edicoes.PREFIXO_COR)) {
                t.corFundo = corDe(fundo, t.corFundo);
                t.corCartao = t.corFundo;
            }
        }
        String colecao = edicao.get(Edicoes.Campo.COLECAO);
        if (colecao != null) t.colecaoNome = colecao.isEmpty() ? null : colecao;
        completar(t, e);
        return t;
    }

    /**
     * O que depende do tipo e do assistido já finais: a nota (D6) e a coletânea, em filme e, desde a 1.8.0
     * (D9), em desenho, com a chave pelo tipo ({@link Acervo#chaveColetanea(String, boolean)}).
     */
    private static void completar(Titulo t, Acervo.Estado e) {
        t.nota = t.podeDarNota() ? e.nota : null;
        boolean temColetanea = (t.tipo == Tipo.FILME || t.tipo == Tipo.DESENHO) && !t.ehColetanea() && temTexto(t.colecaoNome);
        t.idColetanea = temColetanea ? Acervo.chaveColetanea(t.colecaoNome, t.tipo == Tipo.DESENHO) : null;
    }

    private Episodio comEstado(Episodio base) {
        Episodio e = base.copia();
        Acervo.Estado estado = estado(e.id);
        e.assistido = estado.assistido;
        e.posicaoSegundos = estado.posicao;
        return e;
    }

    /**
     * Estado de um título com versões (2.2.0): o da versão a tocar (andamento, assistido, visto), com o favorito e a
     * nota de qualquer versão; sem versões, o dele.
     */
    private Acervo.Estado estadoDoTitulo(Titulo t) {
        if (t.versaoEscolhida == null) return estado(t.id);
        Acervo.Estado e = estado(t.versaoEscolhida).copia();
        for (Versao v : t.versoes) {
            Acervo.Estado outro = estado(v.id);
            if (outro.favorito && !e.favorito) {
                e.favorito = true;
                e.favoritado = outro.favoritado;
            }
            if (e.nota == null && outro.nota != null) e.nota = outro.nota;
        }
        return e;
    }

    /** A versão escolhida por último no título (pelo nome em comum, que não muda com o servidor); nula = nenhuma. */
    @Nullable
    private String versaoGuardada(Titulo t) {
        if (t.versoes.isEmpty() || t.chaveNome == null) return null;
        return app.getSharedPreferences(PREFS_VERSOES, Context.MODE_PRIVATE).getString(t.tipo + "|" + t.chaveNome, null);
    }

    /** Os ids que valem pelo título: ele e, com versões, todas elas (favorito, assistido e nota vão para todas). */
    private List<String> idsDoTitulo(String id) {
        Titulo t = id == null ? null : retrato.titulos.get(id);
        List<String> ids = new ArrayList<>();
        if (t == null || t.versoes.isEmpty()) {
            ids.add(id);
            return ids;
        }
        for (Versao v : t.versoes) ids.add(v.id);
        return ids;
    }

    @Override
    public String versaoATocar(String id) {
        Titulo t = id == null ? null : retrato.titulos.get(id);
        if (t == null || t.versoes.isEmpty()) return id;
        // Aberto já numa versão (escolhida nos Detalhes): fica ela
        if (t.versaoDe != null) return id;
        String escolhida = Versoes.aTocar(t.versoes, versaoGuardada(t));
        return escolhida == null ? id : escolhida;
    }

    @Override
    public void escolherVersao(String idTitulo, String idVersao) {
        Titulo t = idTitulo == null ? null : retrato.titulos.get(idTitulo);
        if (t == null || t.chaveNome == null || idVersao == null) return;
        app.getSharedPreferences(PREFS_VERSOES, Context.MODE_PRIVATE).edit()
                .putString(t.tipo + "|" + t.chaveNome, idVersao).apply();
        notificar();
    }

    /** Os títulos das abas, do Início e da busca; os vídeos de música (1.5.1, D4 do plano 006) ficam só em Músicas. */
    private List<Titulo> todos(Retrato r) {
        List<Titulo> lista = new ArrayList<>();
        for (Titulo base : r.titulos.values()) {
            if (base.tipo == Tipo.CLIPE) continue;
            // 2.2.0: as outras versões aparecem pelo título principal
            if (base.versaoDe != null) continue;
            Titulo t = comEstado(r, base);
            if (!t.naoIdentificado && t.tipo != null) lista.add(t);
        }
        return lista;
    }

    // =====================================================================
    // Vídeos de música (1.5.1): só para Músicas e o player
    // =====================================================================

    /** Os vídeos de música com o HD ligado, com a posição e o assistido. */
    public List<Titulo> clipes() {
        Retrato r = retrato;
        List<Titulo> lista = new ArrayList<>();
        for (Titulo base : r.titulos.values()) {
            if (base.tipo == Tipo.CLIPE) lista.add(comEstado(r, base));
        }
        return lista;
    }

    /** O número do vídeo de música na sequência (0 = sem número). */
    public int numeroDoClipe(String id) {
        Acervo.Video v = retrato.videos.get(id);
        return v == null ? 0 : v.episodio;
    }

    /**
     * A sequência do vídeo de música (D3 do plano 006, 1.6): os do mesmo álbum em vídeo ou, sem álbum, os
     * vídeos soltos do artista, pelo número e, sem ele, pelo nome; vazia se não é vídeo de música.
     */
    @Override
    public List<String> sequenciaDoClipe(String id) {
        Retrato r = retrato;
        Acervo.Video atual = r.videos.get(id);
        List<String> ids = new ArrayList<>();
        if (atual == null || atual.tipo != Classificador.Tipo.CLIPE) return ids;
        List<Acervo.Video> mesma = new ArrayList<>();
        for (Acervo.Video v : r.videos.values()) {
            if (v.tipo != Classificador.Tipo.CLIPE) continue;
            if (!normalizar(v.artista).equals(normalizar(atual.artista))) continue;
            if (!normalizar(v.grupo).equals(normalizar(atual.grupo))) continue;
            mesma.add(v);
        }
        Collections.sort(mesma, (a, b) -> {
            if (a.episodio != b.episodio) return Integer.compare(a.episodio == 0 ? Integer.MAX_VALUE : a.episodio,
                    b.episodio == 0 ? Integer.MAX_VALUE : b.episodio);
            int nome = normalizar(a.titulo).compareTo(normalizar(b.titulo));
            return nome != 0 ? nome : a.caminho.compareTo(b.caminho);
        });
        for (Acervo.Video v : mesma) ids.add(v.caminho);
        return ids;
    }

    /** Qualidade e formato do vídeo ("1080p · H.264"), para o selo de Músicas. */
    @Nullable
    public String formatoDoClipe(String id) {
        Acervo.Video v = retrato.videos.get(id);
        if (v == null) return null;
        String qualidade = qualidade(v);
        String codec = v.infoVideo == null ? "" : v.infoVideo.split(" · ")[0].trim();
        return juntar(" · ", qualidade, codec);
    }

    // =====================================================================
    // RepositorioBiblioteca — leitura
    // =====================================================================

    @Override
    public void ouvir(Runnable ouvinte) {
        if (!ouvintes.contains(ouvinte)) ouvintes.add(ouvinte);
    }

    @Override
    public void deixarDeOuvir(Runnable ouvinte) {
        ouvintes.remove(ouvinte);
    }

    @Override
    public synchronized boolean atualizando() {
        return emAndamento;
    }

    /** TMDB 0–40 %, leitura dos vídeos 40–90 %, quadros 90–100 %. */
    @Override
    public int progresso() {
        if (!atualizando()) return -1;
        int[] inicio = {0, 40, 90};
        int[] peso = {40, 50, 10};
        int total = totalDoPasso;
        int dentro = total <= 0 ? 0 : Math.min(100, feitosNoPasso * 100 / total);
        return Math.min(99, inicio[passo] + peso[passo] * dentro / 100);
    }

    private void andar(int novoPasso, int feitos, int total) {
        passo = novoPasso;
        feitosNoPasso = feitos;
        totalDoPasso = total;
        int agora = progresso();
        if (agora != ultimoAvisado) {
            ultimoAvisado = agora;
            tela.post(avisarAndamento);
        }
    }

    /** Só o indicador de atualização relê (as telas não piscam a cada por cento). */
    private final Runnable avisarAndamento = () -> {
        for (Runnable ouvinte : ouvintesDoAndamento) ouvinte.run();
    };

    @Override
    public void ouvirAndamento(Runnable ouvinte) {
        if (!ouvintesDoAndamento.contains(ouvinte)) ouvintesDoAndamento.add(ouvinte);
    }

    @Override
    public void deixarDeOuvirAndamento(Runnable ouvinte) {
        ouvintesDoAndamento.remove(ouvinte);
    }

    @Override
    public List<Titulo> destaques() {
        // Os mais recentes, sem exigir capa nem sinopse: a exigência escondia os shows
        List<Titulo> lista = recentes(todos(retrato));
        return new ArrayList<>(lista.subList(0, Math.min(DESTAQUES, lista.size())));
    }

    @Override
    public List<Titulo> continuarAssistindo() {
        Retrato r = retrato;
        List<Titulo> lista = new ArrayList<>();
        for (Titulo t : todos(r)) {
            if (t.tipo != Tipo.SERIE && t.emAndamento()) lista.add(t);
        }
        for (Episodio base : r.episodios.values()) {
            Episodio e = comEstado(base);
            if (!e.emAndamento()) continue;
            Titulo serie = r.titulos.get(e.idSerie);
            if (serie == null) continue;
            lista.add(cartaoDoEpisodio(r, comEstado(r, serie), e));
        }
        Collections.sort(lista, (a, b) -> Long.compare(estado(idDoEstado(b)).visto, estado(idDoEstado(a)).visto));
        for (Titulo t : lista) {
            if (t.fundoImagem == null && t.imagemFundo() == null && t.quadro == null) pedirQuadro(t.id);
        }
        return lista;
    }

    /** O id que guarda o andamento do título: a versão a tocar ou ele mesmo (2.2.0). */
    private static String idDoEstado(Titulo t) {
        return t.versaoEscolhida != null ? t.versaoEscolhida : t.id;
    }

    /**
     * Cartão de Continuar assistindo sem fundo e sem quadro: o quadro vem na hora, sem esperar a vez na
     * rodada, e quem já falhou tenta de novo. Uma vez por abertura do app; com o HD fora, quando ele voltar.
     */
    private void pedirQuadro(String id) {
        if (!quadrosPedidos.add(id)) return;
        agora.execute(() -> {
            try {
                if (!arquivos.disponivel(id)) quadrosPedidos.remove(id);
                else if (Varredura.quadroAgora(app, id)) reconstruirENotificar();
            } catch (RuntimeException e) {
                // fica a capa ou o bloco de cor
            }
        });
    }

    /** Episódio em andamento como cartão de Continuar assistindo: "Série · T1 E3", imagem do episódio. */
    private static Titulo cartaoDoEpisodio(Retrato r, Titulo serie, Episodio e) {
        Titulo t = serie.copia();
        t.id = e.id;
        t.caminho = e.caminho;
        t.titulo = String.format(Locale.ROOT, "%s · T%d E%d", serie.titulo, e.temporada, e.numero);
        t.duracaoSegundos = e.duracaoSegundos;
        t.duracaoMin = e.duracaoMin;
        t.posicaoSegundos = e.posicaoSegundos;
        t.assistido = e.assistido;
        if (e.miniatura != null) {
            t.fundoImagem = Modelo.ARQUIVO + e.miniatura;
            t.quadro = e.miniatura;
        }
        return t;
    }

    @Override
    public List<Titulo> favoritos() {
        List<Titulo> lista = new ArrayList<>();
        for (Titulo t : todos(retrato)) if (t.favorito) lista.add(t);
        Collections.sort(lista, (a, b) -> Long.compare(estadoDoTitulo(b).favoritado, estadoDoTitulo(a).favoritado));
        return lista;
    }

    @Override
    public List<Titulo> filmesAdicionadosRecentemente() {
        List<Titulo> lista = new ArrayList<>();
        // Todos: a fileira da TV mostra 6 e carrega mais 6 quando o foco chega ao último
        for (Titulo t : recentes(todos(retrato))) {
            if (t.tipo == Tipo.FILME) lista.add(t);
        }
        return lista;
    }

    @Override
    public List<Titulo> adicionadosRecentemente() {
        List<Titulo> lista = recentes(todos(retrato));
        return new ArrayList<>(lista.subList(0, Math.min(RECENTES, lista.size())));
    }

    static List<Titulo> recentes(List<Titulo> lista) {
        List<Titulo> ordem = new ArrayList<>(lista);
        Collator alfabetica = collator();
        Collections.sort(ordem, (a, b) -> {
            int c = Long.compare(b.adicionado, a.adicionado);
            if (c != 0) return c;
            // A varredura dá o mesmo "adicionado" a todos os que achou: desempata a data do arquivo
            c = Long.compare(b.modificado, a.modificado);
            return c != 0 ? c : alfabetica.compare(a.titulo, b.titulo);
        });
        return ordem;
    }

    @Override
    public List<Titulo> titulos(Tipo tipo) {
        List<Titulo> lista = new ArrayList<>();
        for (Titulo t : todos(retrato)) if (t.tipo == tipo) lista.add(t);
        Collator ordem = collator();
        Collections.sort(lista, (a, b) -> ordem.compare(a.titulo, b.titulo));
        return lista;
    }

    @Override
    public List<Titulo> buscar(String consulta) {
        List<Titulo> lista = new ArrayList<>();
        String alvo = normalizar(consulta);
        if (alvo.isEmpty()) return lista;
        for (Titulo t : todos(retrato)) {
            if (normalizar(t.titulo).contains(alvo) || normalizar(t.tituloOriginal).contains(alvo)) lista.add(t);
        }
        Collator ordem = collator();
        Collections.sort(lista, (a, b) -> ordem.compare(a.titulo, b.titulo));
        return lista;
    }

    @Override
    public Titulo titulo(String id) {
        Retrato r = retrato;
        if (Acervo.ehColetanea(id) || Acervo.ehArtista(id)) return capaMontada(r, id, true);
        Titulo t = id == null ? null : r.titulos.get(id);
        return t == null ? null : comEstado(r, t);
    }

    @Override
    public Titulo tituloOriginal(String id) {
        Retrato r = retrato;
        if (Acervo.ehColetanea(id) || Acervo.ehArtista(id)) return capaMontada(r, id, false);
        Titulo t = id == null ? null : r.titulos.get(id);
        return t == null ? null : comEstado(r, t, false);
    }

    @Override
    public boolean vazia() {
        return todos(retrato).isEmpty();
    }

    // =====================================================================
    // Coletânea (D5), shows por artista e por grupo (D7): montados na hora da leitura, com a edição
    // =====================================================================

    private List<Titulo> doTipo(Retrato r, Tipo tipo) {
        List<Titulo> lista = new ArrayList<>();
        for (Titulo t : todos(r)) if (t.tipo == tipo) lista.add(t);
        return lista;
    }

    /** Filme ou desenho: o tipo dos títulos de uma coletânea, pela chave (1.8.0, D9). */
    static Tipo tipoDaColetanea(String id) {
        return Acervo.ehColetaneaDeDesenho(id) ? Tipo.DESENHO : Tipo.FILME;
    }

    /**
     * Capa de coletânea ou de artista; nula se não existe (coletânea com menos de 2, artista sem show). A coletânea
     * de desenhos "Como série" é a série montada no retrato ({@link #montarColetaneasComoSerie}).
     */
    private Titulo capaMontada(Retrato r, String id, boolean comEdicao) {
        Titulo comoSerie = r.titulos.get(id);
        if (comoSerie != null) return comEstado(r, comoSerie, comEdicao);
        if (Acervo.ehColetanea(id)) {
            List<Titulo> filmes = porColetanea(doTipo(r, tipoDaColetanea(id))).get(id);
            return filmes == null || filmes.size() < FILMES_NA_COLETANEA ? null : capaDeColetanea(r, id, filmes, comEdicao);
        }
        List<Titulo> shows = showsDe(r, id);
        return shows.isEmpty() ? null : capaDeArtista(r, id, shows, comEdicao);
    }

    /** Sem imagem e sem dados: o bloco de cor, com o nome. */
    private static Titulo capaVazia(String id, Tipo tipo, String nome) {
        Titulo t = new Titulo();
        t.id = id;
        t.tipo = tipo;
        t.titulo = nome;
        t.tituloOriginal = nome;
        t.ano = "";
        t.generos = "";
        t.genero = "";
        t.qualidade = "";
        t.sinopse = "";
        t.arquivo = "";
        int cor = corDe(id);
        t.corCapa = cor;
        t.corFundo = cor;
        t.corCartao = cor;
        return t;
    }

    /** Os filmes de cada coletânea, pelo id dela, por ano. */
    static Map<String, List<Titulo>> porColetanea(List<Titulo> filmes) {
        Map<String, List<Titulo>> grupos = new LinkedHashMap<>();
        for (Titulo t : filmes) {
            if (t.idColetanea == null) continue;
            List<Titulo> grupo = grupos.get(t.idColetanea);
            if (grupo == null) {
                grupo = new ArrayList<>();
                grupos.put(t.idColetanea, grupo);
            }
            grupo.add(t);
        }
        Collator alfabetica = collator();
        for (List<Titulo> grupo : grupos.values()) {
            Collections.sort(grupo, (a, b) -> {
                int c = Integer.compare(anoDe(a), anoDe(b));
                return c != 0 ? c : alfabetica.compare(a.titulo, b.titulo);
            });
        }
        return grupos;
    }

    private static int anoDe(Titulo t) {
        Integer ano = numero(t.ano);
        return ano == null ? Integer.MAX_VALUE : ano;
    }

    /**
     * A capa e o fundo da coleção; sem eles, os do primeiro filme. A de desenhos tem o tipo DESENHO (1.8.0):
     * na TV, a tela da Coleção marca Desenhos no topo.
     */
    private Titulo capaDeColetanea(Retrato r, String id, List<Titulo> filmes, boolean comEdicao) {
        Titulo primeiro = filmes.get(0);
        Titulo t = capaVazia(id, tipoDaColetanea(id), primeiro.colecaoNome);
        t.numeroFilmes = filmes.size();
        t.todosAssistidos = true;
        for (Titulo filme : filmes) {
            if (t.capaTmdb == null) t.capaTmdb = filme.colecaoCapa;
            if (t.fundoTmdb == null) t.fundoTmdb = filme.colecaoFundo;
            t.adicionado = Math.max(t.adicionado, filme.adicionado);
            t.modificado = Math.max(t.modificado, filme.modificado);
            t.todosAssistidos &= filme.assistido;
        }
        if (t.capaTmdb == null) t.capaTmdb = primeiro.imagemCapa();
        if (t.fundoTmdb == null) t.fundoTmdb = primeiro.imagemFundo();
        t.origem = origemDaMaioria(filmes);
        return comEstado(r, t, comEdicao);
    }

    @Override
    public List<Titulo> filmesEColetaneas() {
        Retrato r = retrato;
        List<Titulo> lista = comColetaneas(r, Tipo.FILME);
        Collator ordem = collator();
        Collections.sort(lista, (a, b) -> ordem.compare(a.titulo, b.titulo));
        return lista;
    }

    /**
     * Aba Desenhos (1.8.0, D7 e D9), em ordem alfabética: os filmes de desenho soltos, as capas das coletâneas
     * de desenhos e os desenhos com episódios (séries da pasta Desenhos e coletâneas "Como série").
     */
    @Override
    public List<Titulo> desenhos() {
        Retrato r = retrato;
        List<Titulo> lista = comColetaneas(r, Tipo.DESENHO);
        for (Titulo t : todos(r)) if (t.tipo == Tipo.SERIE && t.desenho) lista.add(t);
        Collator ordem = collator();
        Collections.sort(lista, (a, b) -> ordem.compare(a.titulo, b.titulo));
        return lista;
    }

    /** Os títulos do tipo soltos e, no lugar de 2 ou mais da mesma coletânea, a capa dela (sem ordem). */
    private List<Titulo> comColetaneas(Retrato r, Tipo tipo) {
        List<Titulo> filmes = doTipo(r, tipo);
        Map<String, List<Titulo>> grupos = porColetanea(filmes);
        List<Titulo> lista = new ArrayList<>();
        for (Titulo t : filmes) {
            List<Titulo> grupo = t.idColetanea == null ? null : grupos.get(t.idColetanea);
            if (grupo == null || grupo.size() < FILMES_NA_COLETANEA) lista.add(t);
        }
        for (Map.Entry<String, List<Titulo>> grupo : grupos.entrySet()) {
            if (grupo.getValue().size() >= FILMES_NA_COLETANEA) lista.add(capaDeColetanea(r, grupo.getKey(), grupo.getValue(), true));
        }
        return lista;
    }

    @Override
    public List<Titulo> filmesDaColetanea(String idColetanea) {
        List<Titulo> filmes = idColetanea == null ? null
                : porColetanea(doTipo(retrato, tipoDaColetanea(idColetanea))).get(idColetanea);
        return filmes == null || filmes.size() < FILMES_NA_COLETANEA ? Collections.<Titulo>emptyList() : filmes;
    }

    @Override
    public List<String> nomesDeColetanea() {
        // 1.8.0 (D9): as de desenhos também (a mesma coleção nos dois tipos aparece uma vez)
        Set<String> unicos = new LinkedHashSet<>();
        for (Tipo tipo : new Tipo[]{Tipo.FILME, Tipo.DESENHO}) {
            for (List<Titulo> grupo : porColetanea(doTipo(retrato, tipo)).values()) unicos.add(grupo.get(0).colecaoNome);
        }
        // As de desenhos mostradas como série (ajuste de 22/11/2026): os desenhos dela viraram episódios
        for (Titulo t : retrato.titulos.values()) {
            if (t.tipo == Tipo.SERIE && Acervo.ehColetanea(t.id) && t.colecaoNome != null) unicos.add(t.colecaoNome);
        }
        List<String> nomes = new ArrayList<>(unicos);
        Collections.sort(nomes, collator());
        return nomes;
    }

    @Override
    public void definirColetanea(String idFilme, String nome) {
        if (idFilme == null) return;
        edicoes.salvar(idFilme, nomeComum(idFilme), Edicoes.Campo.COLECAO, nome == null ? null : nome.trim());
        avisarDaEdicao();
    }

    @Override
    public boolean coletaneaComoSerie(String idColetanea) {
        return Acervo.ehColetaneaDeDesenho(idColetanea)
                && Edicoes.COMO_SERIE.equals(edicoes.ler(idColetanea).get(Edicoes.Campo.EXIBICAO));
    }

    @Override
    public void definirColetaneaComoSerie(String idColetanea, boolean comoSerie) {
        if (!Acervo.ehColetaneaDeDesenho(idColetanea) || comoSerie == coletaneaComoSerie(idColetanea)) return;
        edicoes.salvar(idColetanea, Edicoes.Campo.EXIBICAO, comoSerie ? Edicoes.COMO_SERIE : null);
        // Na hora: a tela que volta (a da coletânea ou a da série) já lê a outra forma
        reconstruirENotificar();
    }

    /**
     * Edição que pode mudar quem está numa coletânea mostrada como série (a coletânea, o tipo, o nome): com
     * alguma assim, refaz o retrato fora da tela antes de avisar; sem nenhuma, só avisa.
     */
    private void avisarDaEdicao() {
        if (edicoes.doCampo(Edicoes.Campo.EXIBICAO).isEmpty()) notificar();
        else agora.execute(this::reconstruirENotificar);
    }

    /** Os shows do artista ({@code id} de {@link Acervo#chaveArtista}). */
    private List<Titulo> showsDe(Retrato r, String id) {
        List<Titulo> lista = new ArrayList<>();
        for (Titulo t : doTipo(r, Tipo.SHOW)) {
            if (id.equals(Acervo.chaveArtista(t.artista))) lista.add(t);
        }
        return lista;
    }

    /** A foto da API; sem ela, o bloco de cor. A contagem é a de {@code shows}. */
    private Titulo capaDeArtista(Retrato r, String id, List<Titulo> shows, boolean comEdicao) {
        String nome = shows.get(0).artista;
        Titulo t = capaVazia(id, Tipo.SHOW, nome != null ? nome : app.getString(R.string.st_sem_artista));
        t.artista = nome;
        t.numeroShows = shows.size();
        t.todosAssistidos = true;
        for (Titulo show : shows) t.todosAssistidos &= show.assistido;
        t.origem = origemDaMaioria(shows);
        Acervo.Artista dados = r.artistas.get(id);
        if (dados != null) {
            t.capaTmdb = existe(dados.foto);
            t.fundoTmdb = existe(dados.fundo);
            if (dados.descricao != null) t.sinopse = dados.descricao;
            if (dados.resumo != null) t.genero = dados.resumo;
        }
        return comEstado(r, t, comEdicao);
    }

    /** Uma capa por artista de {@code shows}, em ordem alfabética, com "Sem artista" por último. */
    private List<Titulo> artistasDe(Retrato r, List<Titulo> shows) {
        Map<String, List<Titulo>> porArtista = new LinkedHashMap<>();
        for (Titulo t : shows) {
            String id = Acervo.chaveArtista(t.artista);
            List<Titulo> dele = porArtista.get(id);
            if (dele == null) {
                dele = new ArrayList<>();
                porArtista.put(id, dele);
            }
            dele.add(t);
        }
        List<Titulo> lista = new ArrayList<>();
        for (Map.Entry<String, List<Titulo>> artista : porArtista.entrySet()) {
            lista.add(capaDeArtista(r, artista.getKey(), artista.getValue(), true));
        }
        String semArtista = Acervo.chaveArtista(null);
        Collator ordem = collator();
        Collections.sort(lista, (a, b) -> {
            boolean semA = semArtista.equals(a.id);
            if (semA != semArtista.equals(b.id)) return semA ? 1 : -1;
            return ordem.compare(a.titulo, b.titulo);
        });
        return lista;
    }

    @Override
    public List<Titulo> artistas() {
        Retrato r = retrato;
        return artistasDe(r, doTipo(r, Tipo.SHOW));
    }

    @Override
    public List<Titulo> showsDoArtista(String idArtista) {
        if (idArtista == null) return Collections.emptyList();
        List<Titulo> lista = showsDe(retrato, idArtista);
        for (Titulo t : lista) {
            // Na tela do artista, o nome dele no título só repete
            String prefixo = t.artista + " - ";
            if (t.artista != null && !t.editadosAMao.contains(Campo.TITULO) && t.titulo.startsWith(prefixo)) {
                t.titulo = t.titulo.substring(prefixo.length());
            }
        }
        Collator ordem = collator();
        Collections.sort(lista, (a, b) -> ordem.compare(a.titulo, b.titulo));
        return lista;
    }

    @Override
    public List<SecaoShows> gruposDeShows() {
        Retrato r = retrato;
        // Sem diferenciar maiúscula e acento, como as outras listas; o nome é o do primeiro show achado
        Map<String, List<Titulo>> porGrupo = new TreeMap<>(collator());
        List<Titulo> semGrupo = new ArrayList<>();
        for (Titulo t : doTipo(r, Tipo.SHOW)) {
            if (!temTexto(t.grupo)) {
                semGrupo.add(t);
                continue;
            }
            List<Titulo> grupo = porGrupo.get(t.grupo);
            if (grupo == null) {
                grupo = new ArrayList<>();
                porGrupo.put(t.grupo, grupo);
            }
            grupo.add(t);
        }
        List<SecaoShows> secoes = new ArrayList<>();
        for (Map.Entry<String, List<Titulo>> grupo : porGrupo.entrySet()) {
            secoes.add(new SecaoShows(grupo.getKey(), false, artistasDe(r, grupo.getValue())));
        }
        if (!semGrupo.isEmpty()) secoes.add(new SecaoShows(app.getString(R.string.st_sem_grupo), true, artistasDe(r, semGrupo)));
        return secoes;
    }

    @Override
    public List<Capitulo> capitulos(String id) {
        Acervo.Video v = id == null ? null : retrato.videos.get(id);
        return v == null ? Collections.<Capitulo>emptyList() : paraTela(v.capitulos);
    }

    /** Capítulos do motor como a tela usa: sem nome no arquivo, "Capítulo N". */
    public static List<Capitulo> paraTela(Capitulos capitulos) {
        if (capitulos == null || capitulos.vazio()) return Collections.emptyList();
        List<Capitulo> lista = new ArrayList<>();
        for (Capitulos.Capitulo c : capitulos.lista()) {
            String nome = c.nome.isEmpty() ? "Capítulo " + c.numero : c.nome;
            lista.add(new Capitulo(c.numero, nome, (int) (c.inicioMs / 1000), CORES[(c.numero - 1) % 4]));
        }
        return Collections.unmodifiableList(lista);
    }

    @Override
    public List<Temporada> temporadas(String idSerie) {
        List<Temporada> base = idSerie == null ? null : retrato.temporadas.get(idSerie);
        if (base == null) return Collections.emptyList();
        List<Temporada> lista = new ArrayList<>();
        for (Temporada temporada : base) {
            List<Episodio> eps = new ArrayList<>();
            for (Episodio e : temporada.episodios) eps.add(comEstado(e));
            lista.add(new Temporada(temporada.numero, eps));
        }
        return lista;
    }

    @Override
    public Episodio episodio(String idEpisodio) {
        Episodio e = idEpisodio == null ? null : retrato.episodios.get(idEpisodio);
        return e == null ? null : comEstado(e);
    }

    @Override
    public DadosTecnicos dadosTecnicos(String idTitulo) {
        Retrato r = retrato;
        Acervo.Video v = idTitulo == null ? null : r.videos.get(idTitulo);
        if (v == null) return null;
        String resolucao = v.largura > 0 && v.altura > 0 ? v.largura + "×" + v.altura : "";
        String video = juntar(" · ", resolucao, v.infoVideo);
        // Resumo curto (arquivo com muitas faixas empurrava os capítulos): 1 áudio e até 3 idiomas de
        // legenda, com "+N"; o resto em "Ver todos" (painel Áudio e legendas)
        String audio = v.audios.isEmpty() ? "—" : v.audios.get(0)
                + (v.audios.size() > 1 ? "  +" + (v.audios.size() - 1) : "");
        List<String> idiomas = new ArrayList<>();
        for (String legenda : v.legendas) {
            String idioma = legenda.replaceAll(" · .*$", "");
            if (!idiomas.contains(idioma)) idiomas.add(idioma);
        }
        String legendas = idiomas.isEmpty() ? "Sem legendas"
                : juntarLista(idiomas.subList(0, Math.min(LEGENDAS_NO_RESUMO, idiomas.size())))
                + (idiomas.size() > LEGENDAS_NO_RESUMO ? "  +" + (idiomas.size() - LEGENDAS_NO_RESUMO) : "");
        String capitulos = v.capitulos.vazio() ? "Sem capítulos" : v.capitulos.quantidade() + (temNome(v.capitulos) ? ", com nome" : "");
        String origem = origemDe(r, v);

        List<String> chips = new ArrayList<>();
        List<String> curtos = new ArrayList<>();
        int chipsVideo = 0;
        String qualidade = Faixas.qualidade(v.largura, v.altura);
        if (!qualidade.isEmpty()) {
            String nome = "4K".equals(qualidade) ? "4K UHD" : qualidade;
            chips.add(nome);
            curtos.add(nome);
            chipsVideo++;
        }
        String hdr = hdr(v.infoVideo);
        if (!hdr.isEmpty()) {
            chips.add(hdr);
            curtos.add(hdr);
            chipsVideo++;
        }
        if (!v.audios.isEmpty()) {
            String detalhe = v.audios.get(0).contains(" · ") ? v.audios.get(0).replaceAll("^.* · ", "") : "";
            if (!detalhe.isEmpty()) chips.add(detalhe);
            String canais = detalhe.replaceAll("^.* ", "");
            if (canais.matches("5\\.1|7\\.1|Estéreo|Mono")) curtos.add(canais);
        }
        for (String legenda : v.legendas) {
            if (legenda.startsWith("Português")) {
                chips.add("Legendas PT-BR");
                break;
            }
        }
        DadosTecnicos dados = new DadosTecnicos(video.isEmpty() ? "—" : video, audio, legendas, new File(v.caminho).getName(),
                capitulos, origem, chips, curtos, chipsVideo);
        dados.faixasDemais = v.audios.size() > 1 || idiomas.size() > LEGENDAS_NO_RESUMO;
        return dados;
    }

    /** D16: o texto completo da origem. */
    private static String origemDe(Retrato r, Acervo.Video v) {
        Pastas.Pasta pasta = r.pastas.get(v.pasta);
        return pasta == null ? "Memória interna" : pasta.origem == Pastas.Origem.SERVIDOR ? "Servidor em casa"
                : pasta.origem == Pastas.Origem.HD_EXTERNO ? "HD externo" : "Memória interna";
    }

    @Override
    @Nullable
    public DadosDoArquivo dadosDoArquivo(String id) {
        Retrato r = retrato;
        Acervo.Video v = id == null ? null : r.videos.get(id);
        if (v == null || v.caminho == null) return null;
        int barra = v.caminho.lastIndexOf('/');
        String nome = barra < 0 ? v.caminho : v.caminho.substring(barra + 1);
        String pasta = barra <= 0 ? "" : v.caminho.substring(0, barra);
        return new DadosDoArquivo(nome, pasta, origemDe(r, v), v.tamanho, v.duracaoMs, v.largura, v.altura,
                v.infoVideo, v.audios, v.legendas, v.capitulos.vazio() ? 0 : v.capitulos.quantidade(), temNome(v.capitulos));
    }

    @Override
    public List<PessoaElenco> elenco(String idTitulo) {
        Retrato r = retrato;
        if (idTitulo == null) return Collections.emptyList();
        String chave = idTitulo;
        Episodio e = r.episodios.get(idTitulo);
        if (e != null) chave = e.idSerie;
        Acervo.Tmdb dados = achado(r.tmdb.get(chave));
        if (dados == null) return Collections.emptyList();
        List<PessoaElenco> lista = new ArrayList<>();
        for (String[] pessoa : dados.elenco) {
            if (pessoa.length == 0 || pessoa[0].isEmpty()) continue;
            lista.add(new PessoaElenco(pessoa[0], pessoa.length > 1 ? pessoa[1] : ""));
        }
        return lista;
    }

    @Override
    public List<Faixa> faixas(String id, TipoFaixa tipo) {
        Acervo.Video v = id == null ? null : retrato.videos.get(id);
        List<Faixa> lista = new ArrayList<>();
        if (v == null) return lista;
        if (tipo == TipoFaixa.AUDIO) {
            for (int i = 0; i < v.audios.size(); i++) lista.add(new Faixa("a" + i, tipo, v.audios.get(i), i == 0));
        } else {
            lista.add(new Faixa("l-1", tipo, "Desligadas", true));
            for (int i = 0; i < v.legendas.size(); i++) lista.add(new Faixa("l" + i, tipo, v.legendas.get(i), false));
        }
        return lista;
    }

    @Override
    public String faixaEscolhida(String id, String idSerie, TipoFaixa tipo) {
        String doVideo = faixaDe(estado(id), tipo);
        return doVideo != null || idSerie == null ? doVideo : faixaDe(estado(idSerie), tipo);
    }

    private static String faixaDe(Acervo.Estado e, TipoFaixa tipo) {
        return tipo == TipoFaixa.AUDIO ? e.faixaAudio : e.faixaLegenda;
    }

    @Override
    public void guardarFaixa(String id, String idSerie, TipoFaixa tipo, String faixa) {
        gravarFaixa(id, tipo, faixa);
        if (idSerie != null) gravarFaixa(idSerie, tipo, faixa);
    }

    @Override
    public int atrasoLegenda(String id) {
        return estado(id).atrasoLegenda;
    }

    /** Sem avisar as telas: nada do que elas mostram muda. */
    @Override
    public void guardarAtrasoLegenda(String id, int ms) {
        Acervo.Estado e = estado(id).copia();
        if (e.atrasoLegenda == ms) return;
        e.atrasoLegenda = ms;
        estados.put(id, e);
        acervo.gravarEstado(id, e);
    }

    /** Sem avisar as telas: nada do que elas mostram muda. */
    private void gravarFaixa(String chave, TipoFaixa tipo, String faixa) {
        Acervo.Estado e = estado(chave).copia();
        if (tipo == TipoFaixa.AUDIO) e.faixaAudio = faixa;
        else e.faixaLegenda = faixa;
        estados.put(chave, e);
        acervo.gravarEstado(chave, e);
    }

    @Override
    public void lerDadosDoArquivo(String id) {
        Acervo.Video v = id == null ? null : retrato.videos.get(id);
        if (v == null || !Varredura.faltaLer(v) || !lendoAgora.add(id)) return;
        agora.execute(() -> {
            try {
                if (Varredura.lerAgora(app, id, this::reconstruirENotificar)) reconstruirENotificar();
            } catch (RuntimeException e) {
                // a varredura tenta de novo na fila
            } finally {
                lendoAgora.remove(id);
            }
        });
    }

    @Override
    public void lerQuadrosDaSerie(String idSerie) {
        List<Temporada> temporadas = idSerie == null ? null : retrato.temporadas.get(idSerie);
        if (temporadas == null) return;
        List<String> faltam = new ArrayList<>();
        for (Temporada temporada : temporadas) {
            for (Episodio e : temporada.episodios) {
                if (e.miniatura == null && quadrosPedidos.add(e.id)) faltam.add(e.id);
            }
        }
        if (faltam.isEmpty()) return;
        filaDeQuadros.execute(() -> {
            int feitos = 0;
            for (String id : faltam) {
                try {
                    // HD fora ou servidor longe: tenta de novo quando a tela abrir outra vez
                    if (!arquivos.disponivel(id)) quadrosPedidos.remove(id);
                    else if (Varredura.quadroAgora(app, id) && ++feitos % QUADROS_POR_AVISO == 0) reconstruirENotificar();
                } catch (RuntimeException e) {
                    // fica o número do episódio
                }
            }
            if (feitos % QUADROS_POR_AVISO != 0) reconstruirENotificar();
        });
    }

    @Override
    public void guardarCapitulos(String id, Capitulos capitulos) {
        if (id == null || capitulos == null || capitulos.vazio()) return;
        agora.execute(() -> {
            Acervo.Video v = acervo.video(id);
            if (v == null || !v.capitulos.vazio()) return;
            v.capitulos = capitulos;
            acervo.gravarVideos(Collections.singletonList(v), Collections.<String>emptyList());
            reconstruirENotificar();
        });
    }

    @Override
    public void guardarDuracao(String id, long duracaoMs) {
        if (id == null || duracaoMs <= 0) return;
        // O comum: a varredura já leu; nem entra na fila
        Acervo.Video lido = retrato.videos.get(id);
        if (lido != null && lido.duracaoMs > 0) return;
        agora.execute(() -> {
            try {
                synchronized (acervo) {
                    Acervo.Video v = acervo.video(id);
                    if (v == null || v.duracaoMs > 0) return;
                    v.duracaoMs = duracaoMs;
                    acervo.gravarVideos(Collections.singletonList(v), Collections.<String>emptyList());
                }
                reconstruirENotificar();
            } catch (RuntimeException e) {
                // o player acha a duração de novo na próxima vez que abrir
            }
        });
    }

    // =====================================================================
    // Editar e TMDB
    // =====================================================================

    @Override
    public List<String> opcoesCapa(String idTitulo) {
        return opcoes(idTitulo, true);
    }

    @Override
    public List<String> opcoesFundo(String idTitulo) {
        return opcoes(idTitulo, false);
    }

    @Override
    public List<String> fotosDoArtista(String idArtista) {
        Titulo artista = titulo(idArtista);
        // "Sem artista" não é ninguém para buscar
        if (artista == null || !artista.ehArtista() || idArtista.equals(Acervo.chaveArtista(null))) return Collections.emptyList();
        return fotosDoArtistaPeloNome(artista.titulo);
    }

    @Override
    public List<String> fotosDoArtistaPeloNome(String nome) {
        if (!temTexto(nome)) return Collections.emptyList();
        List<String> doFanart = new BuscaArtista(app).fotos(nome.trim());
        List<String> daWikipedia = new WikipediaArtista().fotos(nome.trim());
        if (doFanart == null && daWikipedia.isEmpty()) return null;
        List<String> referencias = new ArrayList<>();
        if (doFanart != null) for (String foto : doFanart) referencias.add("url:" + foto);
        for (String foto : daWikipedia) referencias.add("url:" + foto);
        return referencias;
    }

    @Override
    public List<ResultadoTmdb> buscarArtista(String idArtista, String consulta) {
        List<ResultadoTmdb> lista = new ArrayList<>();
        if (normalizar(consulta).isEmpty()) return lista;
        String alvo = normalizar(consulta);
        String semArtista = Acervo.chaveArtista(null);
        for (Titulo t : artistas()) {
            if (t.id.equals(idArtista) || t.id.equals(semArtista) || !normalizar(t.titulo).contains(alvo)) continue;
            String capa = t.imagemCapa();
            lista.add(new ResultadoTmdb(t.artista, t.titulo, "", Tipo.SHOW,
                    app.getResources().getQuantityString(R.plurals.st_artista_na_biblioteca, t.numeroShows, t.numeroShows),
                    t.corCapa, capa == null ? null : Uri.fromFile(new File(capa)).toString()));
        }
        for (BuscaArtista.Encontrado achado : new BuscaArtista(app).artistas(consulta.trim())) {
            lista.add(new ResultadoTmdb(achado.nome, achado.nome, "", Tipo.SHOW,
                    achado.detalhe.isEmpty() ? app.getString(R.string.st_artista_do_musicbrainz_so)
                            : app.getString(R.string.st_artista_do_musicbrainz, achado.detalhe),
                    corDe(Acervo.chaveArtista(achado.nome)), achado.foto));
        }
        return lista;
    }

    @Override
    public boolean definirArtista(String idArtista, String nome, String capa, String fundo) {
        if (!Acervo.ehArtista(idArtista) || !temTexto(nome)) return true;
        String limpo = nome.trim();
        String destino = Acervo.chaveArtista(limpo);
        boolean baixou = true;
        if (capa != null) baixou = escolherImagem(destino, Edicoes.Campo.CAPA, capa);
        if (fundo != null) baixou &= escolherImagem(destino, Edicoes.Campo.FUNDO, fundo);
        if (destino.equals(idArtista)) return baixou;
        // O outro já tinha sido juntado a este: agora quem manda é o outro, sem dar a volta
        if (idArtista.equals(Acervo.chaveArtista(artistaFinal(limpo)))) edicoes.salvar(destino, Edicoes.Campo.ARTISTA, null);
        edicoes.salvar(idArtista, Edicoes.Campo.ARTISTA, limpo);
        apelidos = edicoes.doCampo(Edicoes.Campo.ARTISTA);
        notificar();
        pedirArtistas(false);
        return baixou;
    }

    /** O nome que vale para o artista, depois das pastas juntadas no Editar; {@code nome} se não há nenhuma. */
    private String artistaFinal(String nome) {
        String atual = nome;
        for (int i = 0; i < MAXIMO_JUNTADOS; i++) {
            String proximo = apelidos.get(Acervo.chaveArtista(atual));
            if (proximo == null) return atual;
            atual = proximo;
        }
        return atual;
    }

    /** Restaurar original do artista: os shows que foram juntados a ele voltam para as pastas deles. */
    private void desfazerJuntados(String idArtista) {
        for (Map.Entry<String, String> apelido : apelidos.entrySet()) {
            if (idArtista.equals(Acervo.chaveArtista(artistaFinal(apelido.getValue())))) {
                edicoes.salvar(apelido.getKey(), Edicoes.Campo.ARTISTA, null);
            }
        }
        apelidos = edicoes.doCampo(Edicoes.Campo.ARTISTA);
    }

    @Override
    public void lerDadosDoArtista(String idArtista) {
        Titulo artista = titulo(idArtista);
        if (artista == null || !artista.ehArtista() || temTexto(artista.sinopse) || idArtista.equals(Acervo.chaveArtista(null))) return;
        if (!artigosPedidos.add(idArtista)) return;
        final String nome = artista.titulo;
        filaDeArtistas.execute(() -> {
            try {
                WikipediaArtista.Artigo artigo = new WikipediaArtista().artigo(nome);
                if (artigo == null) return;
                Acervo.Artista linha = acervo.artistas().get(idArtista);
                if (linha == null) {
                    linha = new Acervo.Artista();
                    linha.chave = idArtista;
                    linha.nome = nome;
                }
                linha.descricao = artigo.texto;
                linha.resumo = artigo.resumo;
                acervo.gravarArtista(linha);
                reconstruirENotificar();
            } catch (IOException | JSONException | RuntimeException e) {
                // sem texto: a página fica só com a capa e os shows
                artigosPedidos.remove(idArtista);
            }
        });
    }

    /** A atual primeiro; depois as outras do TMDB; sem TMDB, três cores. */
    private List<String> opcoes(String idTitulo, boolean capa) {
        Titulo t = titulo(idTitulo);
        if (t == null) return Collections.emptyList();
        return opcoes(idTitulo, capa ? t.referenciaCapa() : t.referenciaFundo(), achado(retrato.tmdb.get(idTitulo)), capa);
    }

    private List<String> opcoes(String idTitulo, String atual, Acervo.Tmdb dados, boolean capa) {
        List<String> lista = new ArrayList<>();
        lista.add(atual);
        if (dados != null) {
            List<String> doTmdb = capa ? dados.capas : dados.fundos;
            // A primeira do TMDB é a que já foi baixada (capa / fundo do título)
            for (int i = 1; i < doTmdb.size(); i++) lista.add("url:" + doTmdb.get(i));
        }
        if (lista.size() == 1) {
            int base = corDe(idTitulo);
            for (int i = 1; i <= 3; i++) {
                String cor = referenciaCor(CORES[(indice(base) + i * 3) % CORES.length]);
                if (!lista.contains(cor)) lista.add(cor);
            }
        }
        return lista;
    }

    @Override
    public boolean temChaveTmdb() {
        return new BuscaTmdb(app).temChave();
    }

    @Override
    public List<ResultadoTmdb> buscarTmdb(String idTitulo, String consulta) {
        Titulo t = titulo(idTitulo);
        if (t == null) return Collections.emptyList();
        boolean serie = t.tipo == Tipo.SERIE;
        Acervo.Tmdb atual = achado(retrato.tmdb.get(idTitulo));
        List<ResultadoTmdb> lista = new ArrayList<>();
        for (BuscaTmdb.Resultado achado : new BuscaTmdb(app).pesquisar(consulta, serie)) {
            resultados.put(achado.id, achado);
            Tipo tipo = serie ? Tipo.SERIE
                    : t.tipo == Tipo.SHOW || t.tipo == Tipo.STANDUP || t.tipo == Tipo.DESENHO ? t.tipo : Tipo.FILME;
            ResultadoTmdb r = new ResultadoTmdb(achado.id, achado.titulo, achado.ano, tipo, "", corDe(achado.id), achado.capa);
            r.atual = atual != null && achado.id.equals(idResultado(atual));
            lista.add(r);
        }
        return lista;
    }

    @Override
    public PreviaTmdb previaResultadoTmdb(String idTitulo, String idResultado) {
        BuscaTmdb.Resultado escolhido = resultados.get(idResultado);
        Titulo atual = titulo(idTitulo);
        if (escolhido == null || atual == null) return null;
        Acervo.Tmdb linha = new BuscaTmdb(app).escolher(escolhido, idTitulo);
        if (linha.situacao != Acervo.ACHADO) return null;
        previas.put(idTitulo, linha);
        // O que a tela vai mostrar depois do Salvar: os dados do resultado, com o que foi editado à
        // mão por cima; a capa e o fundo são os do resultado (os de antes eram de outro título).
        // Editado neste vídeo: a herança de outro de mesmo nome cai ao escolher um resultado
        Titulo t = atual.copia();
        if (t.naoIdentificado) {
            t.naoIdentificado = false;
            t.tipo = Tipo.FILME;
        }
        Set<Campo> aMao = editadosNele(idTitulo);
        if (!aMao.contains(Campo.TITULO) && temTexto(linha.titulo)) t.titulo = linha.titulo;
        if (!aMao.contains(Campo.TITULO_ORIGINAL) && linha.tituloOriginal != null) t.tituloOriginal = linha.tituloOriginal;
        if (!aMao.contains(Campo.ANO) && linha.ano != null) t.ano = linha.ano;
        if (!aMao.contains(Campo.GENEROS)) t.generos = linha.generos == null ? "" : linha.generos;
        if (!aMao.contains(Campo.SINOPSE)) t.sinopse = linha.sinopse == null ? "" : linha.sinopse;
        // Duração: a do arquivo, quando já lida; senão, a do TMDB
        if (!aMao.contains(Campo.DURACAO) && atual.duracaoSegundos <= 0) t.duracaoMin = linha.duracaoMin;
        t.capaImagem = null;
        t.fundoImagem = null;
        t.capaTmdb = existe(linha.capa);
        t.fundoTmdb = existe(linha.fundo);
        return new PreviaTmdb(t, opcoes(idTitulo, t.referenciaCapa(), linha, true), opcoes(idTitulo, t.referenciaFundo(), linha, false));
    }

    @Override
    public boolean selecionarResultadoTmdb(String idTitulo, String idResultado) {
        BuscaTmdb.Resultado escolhido = resultados.get(idResultado);
        Titulo atual = titulo(idTitulo);
        if (escolhido == null || atual == null) return false;
        Acervo.Tmdb linha = previas.remove(idTitulo);
        if (linha == null || !idResultado.equals(idResultado(linha))) linha = new BuscaTmdb(app).escolher(escolhido, idTitulo);
        if (linha.situacao != Acervo.ACHADO) return false;
        acervo.gravarTmdb(linha);
        // Capa e fundo escolhidos antes eram de outro título: valem os do resultado
        Map<Edicoes.Campo, String> semImagem = new EnumMap<>(Edicoes.Campo.class);
        semImagem.put(Edicoes.Campo.CAPA, null);
        semImagem.put(Edicoes.Campo.FUNDO, null);
        edicoes.salvar(idTitulo, semImagem);
        // A escolha é deste vídeo: a herança de outro de mesmo nome não passa por cima dela
        if (nomeComum(idTitulo) != null) edicoes.cortarHeranca(idTitulo);
        // Não identificado escolhido no TMDB: vira filme (é um arquivo só) e sai de Não identificados
        if (atual.naoIdentificado) edicoes.salvar(idTitulo, Edicoes.Campo.TIPO, Tipo.FILME.name());
        // Série: os episódios buscam de novo, agora pela série escolhida
        if (Acervo.ehSerie(idTitulo)) apagarEpisodiosDoTmdb(idTitulo);
        reconstruir();
        atualizarBiblioteca();
        return true;
    }

    @Override
    public void salvarEdicao(String idTitulo, Map<Campo, String> valores) {
        Titulo atual = titulo(idTitulo);
        if (atual == null || valores == null) return;
        Map<Edicoes.Campo, String> mudados = new EnumMap<>(Edicoes.Campo.class);
        for (Map.Entry<Campo, String> item : valores.entrySet()) {
            String novo = item.getValue() == null ? "" : item.getValue().trim();
            String antes = atual.valor(item.getKey());
            if (!novo.equals(antes == null ? "" : antes)) mudados.put(Edicoes.Campo.valueOf(item.getKey().name()), novo);
        }
        if (mudados.isEmpty()) return;
        edicoes.salvar(idTitulo, nomeComum(idTitulo), mudados);
        // Sem dados do TMDB (ou não identificado): busca de novo com o título e o ano editados
        boolean busca = mudados.containsKey(Edicoes.Campo.TITULO) || mudados.containsKey(Edicoes.Campo.ANO)
                || mudados.containsKey(Edicoes.Campo.TIPO);
        if (busca && achado(retrato.tmdb.get(idTitulo)) == null) {
            acervo.apagarTmdb(idTitulo);
            if (Acervo.ehSerie(idTitulo)) apagarEpisodiosDoTmdb(idTitulo);
            atualizarBiblioteca();
        }
        avisarDaEdicao();
    }

    @Override
    public void restaurarOriginal(String idTitulo) {
        if (Acervo.ehArtista(idTitulo)) desfazerJuntados(idTitulo);
        // Coletânea "Como série" (ajuste de 22/11/2026): a escolha sai junto, e o retrato muda
        boolean refazer = coletaneaComoSerie(idTitulo);
        // Vídeo com nome em comum: corta também a herança, só dele (D13)
        edicoes.restaurarOriginal(idTitulo, nomeComum(idTitulo));
        apelidos = edicoes.doCampo(Edicoes.Campo.ARTISTA);
        Acervo.Tmdb dados = retrato.tmdb.get(idTitulo);
        if (dados != null && dados.escolhido) {
            acervo.apagarTmdb(idTitulo);
            if (Acervo.ehSerie(idTitulo)) apagarEpisodiosDoTmdb(idTitulo);
            reconstruir();
            atualizarBiblioteca();
        } else if (refazer) {
            reconstruirENotificar();
        } else {
            notificar();
        }
    }

    @Override
    public boolean escolherCapa(String idTitulo, String referencia) {
        return escolherImagem(idTitulo, Edicoes.Campo.CAPA, referencia);
    }

    @Override
    public boolean escolherFundo(String idTitulo, String referencia) {
        return escolherImagem(idTitulo, Edicoes.Campo.FUNDO, referencia);
    }

    private boolean escolherImagem(String idTitulo, Edicoes.Campo campo, String referencia) {
        if (referencia == null) return false;
        String gravar = referencia;
        if (referencia.startsWith("url:")) {
            ImagemDoAparelho.Resultado baixada = ImagemDoAparelho.doEndereco(app, referencia.substring(4));
            if (!baixada.ok()) return false;
            gravar = baixada.referencia;
        }
        edicoes.salvar(idTitulo, nomeComum(idTitulo), campo, gravar);
        notificar();
        return true;
    }

    /** Nome em comum do vídeo (D13); nulo em série, coletânea, artista e não identificado. */
    private String nomeComum(String id) {
        Acervo.Video v = id == null ? null : retrato.videos.get(id);
        return v == null ? null : Acervo.chaveNome(v);
    }

    /** Os campos editados neste título, sem os herdados. */
    private Set<Campo> editadosNele(String id) {
        Map<Edicoes.Campo, String> proprias = edicoes.ler(id);
        Set<Campo> campos = EnumSet.noneOf(Campo.class);
        for (Campo campo : Campo.values()) {
            if (proprias.containsKey(Edicoes.Campo.valueOf(campo.name()))) campos.add(campo);
        }
        return campos;
    }

    private void apagarEpisodiosDoTmdb(String idSerie) {
        List<Temporada> temporadas = retrato.temporadas.get(idSerie);
        if (temporadas == null) return;
        for (Temporada temporada : temporadas) {
            for (Episodio e : temporada.episodios) acervo.apagarTmdb(e.id);
        }
    }

    // =====================================================================
    // Pastas
    // =====================================================================

    @Override
    public List<Pasta> pastas() {
        Retrato r = retrato;
        List<Pasta> lista = new ArrayList<>();
        for (Pastas.Pasta p : pastas.lista()) {
            Pasta m = new Pasta();
            m.id = p.caminho;
            m.nome = nomeDaPasta(p);
            m.origem = origemDoModelo(p.origem);
            m.caminho = exibirPasta(p);
            m.tipo = tipoPasta(p.tipo);
            m.reconhecidaPeloNome = p.tipo != null && !p.escolhido;
            m.aoAlcance = pastaLigada(p.caminho);
            int[] conta = r.contagem.get(p.caminho);
            if (conta != null) {
                m.videos = conta[0];
                m.series = conta[1];
                m.episodios = conta[2];
            }
            lista.add(m);
        }
        return lista;
    }

    @Override
    public List<Titulo> naoIdentificados() {
        Retrato r = retrato;
        List<Titulo> lista = new ArrayList<>();
        for (String id : r.naoIdentificados) {
            Titulo t = comEstado(r, r.titulos.get(id));
            if (t.naoIdentificado) lista.add(t);
        }
        return lista;
    }

    @Override
    public boolean hdConectado() {
        for (ArquivosDoAparelho.Raiz raiz : ArquivosDoAparelho.raizes(app)) {
            if (raiz.removivel) return true;
        }
        return false;
    }

    @Override
    public boolean podeLerVideos() {
        return ArquivosDoAparelho.podeLerVideos(app);
    }

    /** Nome da pasta; a raiz do compartilhamento do servidor leva o nome dele. */
    private String nomeDaPasta(Pastas.Pasta p) {
        if (!ArquivosDaBiblioteca.local(p.caminho) && Servidores.relativo(p.caminho).isEmpty()) {
            Servidores.Servidor s = servidores.doCaminho(p.caminho);
            return s == null ? p.nome() : s.compartilhamento;
        }
        return p.nome();
    }

    private static Origem origemDoModelo(Pastas.Origem origem) {
        return origem == Pastas.Origem.HD_EXTERNO ? Origem.HD_EXTERNO
                : origem == Pastas.Origem.SERVIDOR ? Origem.SERVIDOR : Origem.INTERNO;
    }

    // ---- Servidor em casa (2.0) ----

    @Override
    public List<Modelo.Servidor> servidores() {
        List<Modelo.Servidor> lista = new ArrayList<>();
        for (Servidores.Servidor s : servidores.lista()) lista.add(servidorDoModelo(s));
        return lista;
    }

    private Modelo.Servidor servidorDoModelo(Servidores.Servidor s) {
        Modelo.Servidor m = new Modelo.Servidor();
        m.id = s.id;
        m.ip = s.ip;
        m.compartilhamento = s.compartilhamento;
        m.usuario = s.usuario;
        m.conectado = estadoServidor.conectado(s.id);
        m.precisaDaSenha = servidores.precisaDaSenha(s.id);
        m.temSenha = s.temSenha();
        m.raiz = s.raiz();
        return m;
    }

    @Override
    public boolean servidorConectado() {
        return estadoServidor.algumConectado();
    }

    @Override
    public boolean temServidor() {
        return !servidores.lista().isEmpty();
    }

    @Override
    @Nullable
    public Modelo.Servidor salvarServidor(long id, String ip, String compartilhamento, String usuario, @Nullable String senha) {
        Servidores.Servidor s = id < 0 ? servidores.adicionar(ip, compartilhamento, usuario, senha)
                : servidores.editar(id, ip, compartilhamento, usuario, senha);
        if (s == null) return null;
        // Quem cadastra acabou de entrar no servidor: está ao alcance
        estadoServidor.conferir();
        // D10: as músicas já baixadas voltam a valer pelo caminho e pelo tamanho
        Downloads.de(app).reconhecer();
        notificar();
        return servidorDoModelo(s);
    }

    @Override
    public void removerServidor(long id) {
        pastas.removerDoServidor(id);
        servidores.remover(id);
        estadoServidor.esquecer(id);
        // Sem servidor, a origem some das capas e dos detalhes já, antes do fim da varredura (D16)
        notificar();
        atualizarBiblioteca();
    }

    /** Servidor que volta: varre (D8); que sai: some com os títulos dele, como o HD. */
    private void ouvirServidor() {
        estadoServidor.ouvir((idServidor, conectado) -> {
            if (conectado) {
                mostrarResultado = true;
                if (!vaiListarServidor) atualizarBiblioteca();
            } else {
                trabalho.execute(RepositorioReal.this::reconstruirENotificar);
            }
            RepositorioMusicas.de(app).recarregar();
        });
        estadoServidor.conferir();
    }

    @Override
    public void definirTipoPasta(String idPasta, TipoPasta tipo) {
        Pastas.Tipo novo = tipo == TipoPasta.FILMES ? Pastas.Tipo.FILMES : tipo == TipoPasta.SERIES ? Pastas.Tipo.SERIES
                : tipo == TipoPasta.TVSHOWS ? Pastas.Tipo.TVSHOWS
                : tipo == TipoPasta.DESENHOS ? Pastas.Tipo.DESENHOS
                : tipo == TipoPasta.SHOWS ? Pastas.Tipo.SHOWS : tipo == TipoPasta.STANDUP ? Pastas.Tipo.STANDUP
                : tipo == TipoPasta.MUSICAS ? Pastas.Tipo.MUSICAS
                : tipo == TipoPasta.IGNORAR ? Pastas.Tipo.IGNORAR : null;
        pastas.definirTipo(idPasta, novo);
        // Pasta marcada como Músicas: a aba passa a aparecer (desligada de fábrica)
        if (novo == Pastas.Tipo.MUSICAS) Preferencias.escolher(app, Preferencias.Item.NAV_MUSICAS, 0);
        atualizarBiblioteca();
    }

    @Override
    public boolean adicionarPasta(Origem origem, String caminho) {
        Pastas.Pasta nova = pastas.adicionar(caminho, origem == Origem.HD_EXTERNO ? Pastas.Origem.HD_EXTERNO
                : origem == Origem.SERVIDOR ? Pastas.Origem.SERVIDOR : Pastas.Origem.INTERNO);
        // A pasta de downloads de Músicas não entra (duplicaria as músicas do servidor)
        if (nova == null) return false;
        // Pasta reconhecida pelo nome como TV Shows ou Stand-up: a aba, desligada de fábrica, passa a aparecer
        if (nova.tipo == Pastas.Tipo.TVSHOWS) Preferencias.escolher(app, Preferencias.Item.NAV_TVSHOWS, 0);
        if (nova.tipo == Pastas.Tipo.STANDUP) Preferencias.escolher(app, Preferencias.Item.NAV_STANDUP, 0);
        if (nova.tipo == Pastas.Tipo.MUSICAS) Preferencias.escolher(app, Preferencias.Item.NAV_MUSICAS, 0);
        atualizarBiblioteca();
        return true;
    }

    /** A varredura tira os vídeos da pasta que saiu (mesmo com o HD desligado). */
    @Override
    public void removerPasta(String idPasta) {
        pastas.remover(idPasta);
        atualizarBiblioteca();
    }

    private static TipoPasta tipoPasta(Pastas.Tipo tipo) {
        if (tipo == null) return TipoPasta.NENHUM;
        switch (tipo) {
            case FILMES: return TipoPasta.FILMES;
            case SERIES: return TipoPasta.SERIES;
            case TVSHOWS: return TipoPasta.TVSHOWS;
            case DESENHOS: return TipoPasta.DESENHOS;
            case SHOWS: return TipoPasta.SHOWS;
            case STANDUP: return TipoPasta.STANDUP;
            case MUSICAS: return TipoPasta.MUSICAS;
            default: return TipoPasta.IGNORAR;
        }
    }

    // =====================================================================
    // Estado
    // =====================================================================

    @Override
    public void definirFavorito(String idTitulo, boolean favorito) {
        long quando = favorito ? System.currentTimeMillis() : 0;
        for (String id : idsDoTitulo(idTitulo)) {
            Acervo.Estado e = estado(id).copia();
            e.favorito = favorito;
            e.favoritado = quando;
            estados.put(id, e);
            acervo.gravarEstado(id, e);
        }
        notificar();
    }

    @Override
    public void definirAssistido(String id, boolean assistido) {
        List<Temporada> temporadas = id == null ? null : retrato.temporadas.get(id);
        // A coletânea "Como série" (ajuste de 22/11/2026) também é série: marca os episódios
        if (Acervo.ehSerie(id) || temporadas != null) {
            if (temporadas == null) return;
            for (Temporada temporada : temporadas) {
                for (Episodio ep : temporada.episodios) marcarAssistido(ep.id, assistido);
            }
        } else {
            for (String versao : idsDoTitulo(id)) marcarAssistido(versao, assistido);
        }
        notificar();
    }

    private void marcarAssistido(String id, boolean assistido) {
        Acervo.Estado e = estado(id).copia();
        e.assistido = assistido;
        if (assistido) e.posicao = 0;
        estados.put(id, e);
        acervo.gravarEstado(id, e);
    }

    @Override
    public void definirPosicao(String id, int segundos) {
        Acervo.Estado e = estado(id).copia();
        e.posicao = Math.max(0, segundos);
        e.visto = System.currentTimeMillis();
        gravarEstado(id, e);
    }

    @Override
    public boolean definirNota(String idFilme, Integer nota) {
        Titulo t = titulo(idFilme);
        if (t == null || !t.podeDarNota() || (nota != null && !Modelo.notaValida(nota))) return false;
        for (String id : idsDoTitulo(idFilme)) {
            Acervo.Estado e = estado(id).copia();
            e.nota = nota;
            estados.put(id, e);
            acervo.gravarEstado(id, e);
        }
        notificar();
        return true;
    }

    private void gravarEstado(String id, Acervo.Estado e) {
        estados.put(id, e);
        acervo.gravarEstado(id, e);
        notificar();
    }

    // =====================================================================
    // Atualizar biblioteca (varredura + TMDB), fora da tela
    // =====================================================================

    @Override
    public void atualizarBiblioteca() {
        // Pedido de fora (abrir o app, Atualizar, salvar pastas, servidor que volta): com o servidor
        pularServidor = false;
        iniciarAtualizacao();
    }

    private void iniciarAtualizacao() {
        synchronized (this) {
            if (emAndamento) {
                repetir = true;
                return;
            }
            emAndamento = true;
        }
        notificar();
        trabalho.execute(() -> {
            boolean outraVez;
            boolean deNovo;
            do {
                deNovo = false;
                synchronized (this) {
                    repetir = false;
                }
                try {
                    boolean pode = ArquivosDoAparelho.podeLerVideos(app);
                    // D8: voltar ao app antes de 30 min deixa o servidor como está
                    boolean comServidor = !pularServidor;
                    pularServidor = false;
                    vaiListarServidor = comServidor;
                    if (comServidor) estadoServidor.conferirEEsperar();
                    andar(0, 0, 0);
                    try {
                        if (pode) deNovo = Varredura.listar(app, this::reconstruirENotificar, comServidor);
                    } finally {
                        vaiListarServidor = false;
                    }
                    if (comServidor) ultimaVarreduraServidor = SystemClock.elapsedRealtime();
                    // O TMDB vem antes de ler os arquivos: só precisa do nome, e a leitura num HD USB
                    // leva minutos (esperar por ela fazia o Atualizar parecer parado)
                    boolean tudo = buscarTudo;
                    buscarNoTmdb(tudo);
                    if (tudo) buscarTudo = false;
                    reconstruirENotificar();
                    fecharResultado();
                    // Músicas (1.5): depois do TMDB e antes das fotos de artista, que também são as delas
                    if (ArquivosDoAparelho.podeLerMusicas(app)) {
                        RepositorioMusicas musicas = RepositorioMusicas.de(app);
                        if (VarreduraMusicas.atualizar(app, musicas::recarregar, comServidor)) deNovo = true;
                        // D10: a baixada que o servidor ainda tem volta a valer
                        Downloads.de(app).reconhecer();
                        musicas.recarregar();
                    }
                    pedirArtistas(tudo);
                    andar(1, 0, 0);
                    if (pode) Varredura.lerDadosTecnicos(app, this::reconstruirENotificar,
                            (feitos, total) -> passoLongo(1, feitos, total));
                    // Quadros por último (é o passo lento) e só para quem ficou sem imagem do TMDB
                    andar(2, 0, 0);
                    if (pode) Varredura.miniaturas(app, comImagemDoTmdb(), this::reconstruirENotificar,
                            (feitos, total) -> passoLongo(2, feitos, total));
                } catch (RuntimeException e) {
                    // um arquivo ou resposta estranha não derruba o app; a próxima atualização tenta de novo
                }
                synchronized (this) {
                    outraVez = repetir;
                    if (!outraVez) emAndamento = false;
                }
            } while (outraVez);
            reconstruirENotificar();
            ultimaVarredura = SystemClock.elapsedRealtime();
            if (!deNovo) {
                varredurasDeNovo = 0;
            } else if (varredurasDeNovo < VARREDURAS_DE_NOVO) {
                varredurasDeNovo++;
                tela.postDelayed(this::atualizarBiblioteca, NOVA_VARREDURA_MS);
            }
        });
    }

    /** Pedido novo com a leitura dos arquivos em andamento: a rodada recomeça, com o TMDB primeiro. */
    private static final class Recomecar extends RuntimeException {
    }

    private void passoLongo(int qual, int feitos, int total) {
        andar(qual, feitos, total);
        if (repetir) throw new Recomecar();
    }

    @Override
    public void atualizarAgora() {
        buscarTudo = true;
        mostrarResultado = true;
        indexarPastas();
        atualizarBiblioteca();
    }

    /**
     * O Android lista os arquivos do HD pelo índice dele: pede para ele olhar as pastas agora (arquivo
     * recém-copiado ainda não está lá) e procura de novo ao terminar cada uma.
     */
    private void indexarPastas() {
        agora.execute(() -> {
            // O índice do Android só vale para o aparelho (o servidor é lido pela listagem)
            Set<String> montadas = new HashSet<>();
            for (String pasta : pastasMontadas()) if (ArquivosDaBiblioteca.local(pasta)) montadas.add(pasta);
            if (montadas.isEmpty()) return;
            try {
                MediaScannerConnection.scanFile(app, montadas.toArray(new String[0]), null,
                        (caminho, uri) -> atualizarBiblioteca());
            } catch (RuntimeException e) {
                // sem o índice novo, fica o que o Android já conhece
            }
        });
    }

    @Override
    public boolean bibliotecaEmDia() {
        Retrato r = retrato;
        for (Acervo.Video v : r.videos.values()) {
            Acervo.Tmdb t = r.tmdb.get(v.caminho);
            if (t != null && t.situacao == Acervo.ERRO) return false;
        }
        return true;
    }

    /**
     * Ao terminar o TMDB, se foi pedido (Atualizar, HD ligado) ou se veio algo novo: as contagens vão
     * para o log ("12 atualizados · 2 não identificados"); com uma tela da biblioteca aberta, aviso só de
     * atualizada ou não.
     */
    private void fecharResultado() {
        if (!mostrarResultado && atualizadosNaRodada == 0) return;
        mostrarResultado = false;
        int naoIdentificados = 0;
        int semResposta = 0;
        Retrato r = retrato;
        for (Acervo.Video v : r.videos.values()) {
            Acervo.Tmdb t = r.tmdb.get(v.caminho);
            if (t != null && t.situacao == Acervo.ERRO) semResposta++;
            else if (achado(t) == null) naoIdentificados++;
        }
        Resources res = app.getResources();
        StringBuilder texto = new StringBuilder(quantos(res, R.plurals.st_n_atualizados, atualizadosNaRodada))
                .append(" · ").append(quantos(res, R.plurals.st_n_nao_identificados, naoIdentificados));
        if (semResposta > 0) texto.append(" · ").append(quantos(res, R.plurals.st_n_sem_resposta, semResposta));
        final int aviso = semResposta > 0 ? R.string.st_atualizacao_sem_resposta : R.string.st_biblioteca_atualizada;
        atualizadosNaRodada = 0;
        Log.i(LOG, "TMDB: " + texto);
        tela.post(() -> {
            avisarAndamento.run();
            if (!ouvintes.isEmpty()) Toast.makeText(app, aviso, Toast.LENGTH_LONG).show();
        });
    }

    /** Em português, zero também usa a forma "one" do plural: aqui fica "0 atualizados". */
    private static String quantos(Resources res, int plural, int n) {
        return res.getQuantityString(plural, n == 0 ? 2 : n, n);
    }

    @Override
    public void conferirBiblioteca() {
        // Na fila da varredura: se houver uma em andamento, confere depois dela (e ela já conta)
        // O servidor em casa também: se mudou, o aviso dele cuida (varre ao voltar, esconde ao sair)
        estadoServidor.conferir();
        // Fila de downloads parada (Android 15+, tempo do serviço) continua com o app à frente
        Downloads.de(app).retomar();
        trabalho.execute(() -> {
            boolean hdMudou = !pastasMontadas().equals(retrato.montadas);
            if (!Preferencias.atualizarAoAbrir(app)) {
                // Sem procurar nada: só some ou volta o que já está no banco
                if (hdMudou) reconstruirENotificar();
                return;
            }
            if (hdMudou || SystemClock.elapsedRealtime() - ultimaVarredura >= CONFERIR_MS) {
                // D8: o servidor só entra se já faz 30 min da última vez
                if (!hdMudou && SystemClock.elapsedRealtime() - ultimaVarreduraServidor < CONFERIR_SERVIDOR_MS) {
                    synchronized (this) {
                        if (!emAndamento) pularServidor = true;
                    }
                }
                indexarPastas();
                iniciarAtualizacao();
            }
        });
    }

    /**
     * Busca no TMDB o que ainda não tem dados (ou deu erro de rede há mais de 10 min); {@code tudo}:
     * também o que não achou ou veio sem capa. Um vídeo com problema não segura os outros.
     */
    private void buscarNoTmdb(boolean tudo) {
        BuscaTmdb busca = new BuscaTmdb(app);
        if (!busca.temChave()) return;
        colecaoSemResposta = false;
        Map<String, Acervo.Tmdb> tmdb = acervo.tmdb();
        Set<String> seriesFeitas = new HashSet<>();
        int feitos = 0;
        List<Acervo.Video> videos = acervo.videos();
        int vistos = 0;
        for (Acervo.Video v : videos) {
            andar(0, vistos++, videos.size());
            if (!pastaLigada(v.pasta)) continue; // HD desligado ou servidor fora: fica para quando ligar
            try {
                if (buscarDoVideo(busca, v, tmdb, seriesFeitas, tudo) && ++feitos % 5 == 0) reconstruirENotificar();
            } catch (RuntimeException e) {
                Log.w(LOG, "TMDB: não deu para buscar " + v.caminho, e);
            }
        }
    }

    /** Busca os dados de um vídeo; devolve true se foi ao TMDB. */
    private boolean buscarDoVideo(BuscaTmdb busca, Acervo.Video v, Map<String, Acervo.Tmdb> tmdb, Set<String> seriesFeitas, boolean tudo) {
        Map<Edicoes.Campo, String> edicao = edicoes.valendo(v.caminho, Acervo.chaveNome(v));
        Acervo.Tmdb antes = tmdb.get(v.caminho);
        switch (v.tipo) {
            case FILME:
            case DESENHO:
            case SHOW:
            case STANDUP: {
                // 1.8.0 (D9): a coleção do desenho também conta (coletânea de desenhos)
                if (!precisa(antes, tudo)) {
                    return (v.tipo == Classificador.Tipo.FILME || v.tipo == Classificador.Tipo.DESENHO)
                            && completarColecao(busca, v, antes);
                }
                String titulo = edicao.containsKey(Edicoes.Campo.TITULO) ? edicao.get(Edicoes.Campo.TITULO)
                        : v.artista != null ? v.artista + " " + v.titulo : v.titulo;
                Integer ano = edicao.containsKey(Edicoes.Campo.ANO) ? numero(edicao.get(Edicoes.Campo.ANO)) : v.ano;
                if (!temTexto(titulo)) return false;
                guardarDoTmdb(busca.filme(v.caminho, v.caminho, titulo, ano), antes);
                return true;
            }
            case EPISODIO: {
                String chaveSerie = chaveDaSerie(v, pastaDe(v.pasta));
                Acervo.Tmdb serie = tmdb.get(chaveSerie);
                boolean precisaSerie = precisa(serie, tudo) && !seriesFeitas.contains(chaveSerie);
                if (!precisa(antes, tudo) && !precisaSerie) return false;
                Map<Edicoes.Campo, String> daSerie = edicoes.ler(chaveSerie);
                boolean escolhida = serie != null && serie.escolhido && serie.situacao == Acervo.ACHADO;
                String nome = escolhida && serie.titulo != null ? serie.titulo
                        : daSerie.containsKey(Edicoes.Campo.TITULO) ? daSerie.get(Edicoes.Campo.TITULO) : v.serie;
                Integer ano = escolhida ? numero(serie.ano)
                        : daSerie.containsKey(Edicoes.Campo.ANO) ? numero(daSerie.get(Edicoes.Campo.ANO)) : v.ano;
                Acervo.Tmdb[] achados = busca.episodio(v.caminho, chaveSerie, v.caminho, nome, ano,
                        v.temporada, v.episodio, precisaSerie);
                guardarDoTmdb(achados[0], antes);
                if (precisaSerie) {
                    seriesFeitas.add(chaveSerie);
                    Acervo.Tmdb linhaSerie = achados[1];
                    if (linhaSerie == null && achados[0].situacao != Acervo.ERRO && achado(serie) == null) {
                        linhaSerie = new Acervo.Tmdb();
                        linhaSerie.chave = chaveSerie;
                        linhaSerie.situacao = Acervo.NAO_ACHADO;
                        linhaSerie.filme = false;
                        linhaSerie.buscado = System.currentTimeMillis();
                    }
                    if (linhaSerie != null) {
                        acervo.gravarTmdb(linhaSerie);
                        tmdb.put(chaveSerie, linhaSerie);
                    }
                }
                return true;
            }
            case CLIPE:
                // Vídeo de música (1.5.1): sem TMDB; a capa é o quadro do vídeo ou a imagem da pasta
                return false;
            default: {
                // Não identificado com tipo e título editados à mão: busca como filme / show
                String tipo = edicao.get(Edicoes.Campo.TIPO);
                String titulo = edicao.get(Edicoes.Campo.TITULO);
                if (tipo == null || Tipo.SERIE.name().equals(tipo) || !temTexto(titulo)) return false;
                if (!precisa(antes, tudo)) return false;
                guardarDoTmdb(busca.filme(v.caminho, v.caminho, titulo, numero(edicao.get(Edicoes.Campo.ANO))), antes);
                return true;
            }
        }
    }

    /** Grava o que veio do TMDB; erro de rede ou "não achou" não apaga o que já tinha. */
    private void guardarDoTmdb(Acervo.Tmdb novo, Acervo.Tmdb antes) {
        if (novo.situacao == Acervo.ACHADO) atualizadosNaRodada++;
        else if (achado(antes) != null) return;
        acervo.gravarTmdb(novo);
    }

    /**
     * Filme achado antes da versão 3 do banco: consulta a coleção uma vez, sem buscar tudo de novo.
     * O TMDB não respondeu: os outros ficam para a próxima rodada. Devolve true se foi ao TMDB.
     */
    private boolean completarColecao(BuscaTmdb busca, Acervo.Video v, Acervo.Tmdb antes) {
        if (colecaoSemResposta || achado(antes) == null || antes.idTmdb <= 0
                || antes.colecaoId != Acervo.COLECAO_NAO_CONSULTADA) return false;
        if (busca.completarColecao(antes, v.caminho)) acervo.gravarTmdb(antes);
        else colecaoSemResposta = true;
        return true;
    }

    /**
     * Pede a busca de artista, na fila dela: a rodada não espera nem conta no andamento, e
     * {@link #buscarArtistas} avisa as telas quando as capas chegam.
     */
    private void pedirArtistas(boolean tudo) {
        if (tudo) artistasTudo.set(true);
        if (!artistasNaFila.compareAndSet(false, true)) return;
        filaDeArtistas.execute(() -> {
            artistasNaFila.set(false);
            buscarArtistas(artistasTudo.getAndSet(false));
        });
    }

    /**
     * Capa de artista, depois do TMDB ({@code tudo}: também quem não achou ou perdeu a imagem). A
     * primeira falta de resposta encerra a rodada: API fora do ar fica no bloco de cor e tenta depois.
     * Pedido novo não corta a busca: fica na fila e acha feito o que esta já buscou.
     */
    private void buscarArtistas(boolean tudo) {
        try {
            BuscaArtista busca = null;
            Map<String, Acervo.Artista> conhecidos = acervo.artistas();
            Set<String> vistos = new HashSet<>();
            int feitos = 0;
            // Artistas dos Shows e, da 1.5 em diante, os das Músicas: a mesma foto vale nas duas abas
            List<String> nomes = new ArrayList<>();
            for (Acervo.Video v : acervo.videos()) {
                if (v.tipo != Classificador.Tipo.SHOW || !temTexto(v.artista) || !pastaLigada(v.pasta)) continue;
                // Pasta juntada a outro artista no Editar: quem precisa de capa é ele
                nomes.add(artistaFinal(v.artista));
            }
            RepositorioMusicas musicas = RepositorioMusicas.de(app);
            nomes.addAll(musicas.artistasParaFoto());
            for (String nome : nomes) {
                String chave = Acervo.chaveArtista(nome);
                if (!vistos.add(chave)) continue;
                Acervo.Artista antes = conhecidos.get(chave);
                if (!precisaArtista(antes, tudo)) continue;
                if (busca == null) busca = new BuscaArtista(app);
                Acervo.Artista novo = busca.buscar(chave, nome);
                if (antes != null && novo.descricao == null) {
                    novo.descricao = antes.descricao;
                    novo.resumo = antes.resumo;
                }
                // Achou só uma das imagens: a outra que já tinha fica
                if (antes != null && novo.foto == null && existe(antes.foto) != null) {
                    novo.foto = antes.foto;
                    novo.fonte = antes.fonte;
                }
                if (antes != null && novo.fundo == null && existe(antes.fundo) != null) novo.fundo = antes.fundo;
                // Falha não apaga a imagem que já tinha
                if (novo.situacao == Acervo.ACHADO || antes == null || antes.situacao != Acervo.ACHADO) acervo.gravarArtista(novo);
                if (++feitos % 5 == 0) reconstruirENotificar();
                if (novo.situacao == Acervo.ERRO) break;
            }
            if (feitos % 5 != 0) reconstruirENotificar();
            buscarTextosDeAlbum(musicas, tudo);
        } catch (RuntimeException e) {
            Log.w(LOG, "artista: não deu para buscar", e);
        }
    }

    /**
     * Texto dos álbuns de Músicas (1.5.1), da Wikipédia em português, depois das fotos de artista, um por
     * vez. Não achado não busca de novo (só com "Atualizar agora"); erro de rede encerra a rodada e tenta
     * depois.
     */
    private void buscarTextosDeAlbum(RepositorioMusicas musicas, boolean tudo) {
        AcervoMusicas acervoMusicas = AcervoMusicas.de(app);
        Map<String, AcervoMusicas.TextoAlbum> feitos = acervoMusicas.textosDeAlbum();
        WikipediaArtista wikipedia = null;
        int buscados = 0;
        long agora = System.currentTimeMillis();
        for (String[] album : musicas.albunsParaTexto()) {
            AcervoMusicas.TextoAlbum antes = feitos.get(album[0]);
            boolean precisa = antes == null || antes.situacao == Acervo.PENDENTE
                    || (antes.situacao == Acervo.ERRO && agora - antes.buscado > NOVA_TENTATIVA_MS)
                    || (tudo && antes.situacao == Acervo.NAO_ACHADO);
            if (!precisa) continue;
            if (wikipedia == null) wikipedia = new WikipediaArtista();
            AcervoMusicas.TextoAlbum novo = new AcervoMusicas.TextoAlbum();
            novo.chave = album[0];
            novo.buscado = System.currentTimeMillis();
            boolean semRede = false;
            try {
                WikipediaArtista.Artigo artigo = wikipedia.album(album[1], album[2]);
                novo.situacao = artigo == null ? Acervo.NAO_ACHADO : Acervo.ACHADO;
                if (artigo != null) {
                    novo.resumo = artigo.resumo;
                    novo.descricao = artigo.texto;
                }
            } catch (IOException | JSONException e) {
                novo.situacao = Acervo.ERRO;
                semRede = true;
            }
            acervoMusicas.gravarTextoDeAlbum(novo);
            if (++buscados % 5 == 0) musicas.recarregarTextos();
            if (semRede) break;
        }
        if (buscados % 5 != 0) musicas.recarregarTextos();
    }

    private static boolean precisaArtista(Acervo.Artista a, boolean tudo) {
        if (a == null || a.situacao == Acervo.PENDENTE) return true;
        if (tudo && (a.situacao != Acervo.ACHADO || existe(a.foto) == null)) return true;
        return a.situacao == Acervo.ERRO && System.currentTimeMillis() - a.buscado > NOVA_TENTATIVA_MS;
    }

    /**
     * Caminhos com fundo (filme, desenho, show, stand-up) ou imagem do episódio do TMDB: não precisam de quadro. O
     * episódio que ficou sem imagem precisa (2.0.1): o desenho da coletânea mostrada como série tem o fundo do TMDB,
     * mas o cartão do episódio mostra o quadro dele.
     */
    private Set<String> comImagemDoTmdb() {
        Set<String> caminhos = new HashSet<>();
        for (Acervo.Tmdb t : acervo.tmdb().values()) {
            if (t.situacao != Acervo.ACHADO || Acervo.ehSerie(t.chave)) continue;
            if (existe(t.fundo) != null || existe(t.miniatura) != null) caminhos.add(t.chave);
        }
        Retrato r = retrato;
        if (r != null) {
            for (Episodio e : r.episodios.values()) if (e.miniatura == null) caminhos.remove(e.caminho);
        }
        return caminhos;
    }

    private static boolean precisa(Acervo.Tmdb t, boolean tudo) {
        if (t == null || t.situacao == Acervo.PENDENTE) return true;
        if (tudo) {
            if (t.situacao != Acervo.ACHADO) return true;
            // Achou, mas a capa e o fundo não baixaram (filme, show ou a série; episódio não tem capa)
            boolean temCapa = t.filme || Acervo.ehSerie(t.chave);
            if (temCapa && !t.escolhido && existe(t.capa) == null && existe(t.fundo) == null) return true;
        }
        return t.situacao == Acervo.ERRO && System.currentTimeMillis() - t.buscado > NOVA_TENTATIVA_MS;
    }

    private void reconstruir() {
        synchronized (montagem) {
            retrato = montar();
            versao++;
        }
    }

    /** Muda a cada retrato novo da biblioteca (Músicas refaz os vídeos dela só quando muda). */
    int versao() {
        return versao;
    }

    private void reconstruirENotificar() {
        reconstruir();
        notificar();
    }

    /** Avisos juntos em 300 ms (a varredura muda muito de uma vez; a tela relê uma vez só). */
    private void notificar() {
        tela.removeCallbacks(avisar);
        tela.postDelayed(avisar, AVISO_MS);
    }

    private final Runnable avisar = () -> {
        for (Runnable ouvinte : ouvintes) ouvinte.run();
    };

    /**
     * HD ligado: varre; desligado: some com os títulos dele. O Android lista os arquivos do HD pelo
     * índice dele: ao terminar de indexar, varre de novo para pegar o que acabou de entrar.
     */
    private void ouvirHd() {
        IntentFilter filtro = new IntentFilter();
        filtro.addAction(Intent.ACTION_MEDIA_MOUNTED);
        filtro.addAction(Intent.ACTION_MEDIA_SCANNER_FINISHED);
        filtro.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
        filtro.addAction(Intent.ACTION_MEDIA_EJECT);
        filtro.addAction(Intent.ACTION_MEDIA_REMOVED);
        filtro.addAction(Intent.ACTION_MEDIA_BAD_REMOVAL);
        filtro.addDataScheme("file");
        ContextCompat.registerReceiver(app, new BroadcastReceiver() {
            @Override
            public void onReceive(Context contexto, Intent intent) {
                String acao = intent.getAction();
                if (Intent.ACTION_MEDIA_MOUNTED.equals(acao)) {
                    mostrarResultado = true;
                    atualizarBiblioteca();
                } else if (Intent.ACTION_MEDIA_SCANNER_FINISHED.equals(acao)) {
                    atualizarBiblioteca();
                } else {
                    trabalho.execute(RepositorioReal.this::reconstruirENotificar);
                }
            }
        }, filtro, ContextCompat.RECEIVER_EXPORTED);
    }

    // =====================================================================
    // Apoio
    // =====================================================================

    /** "HD / Filmes / Nome.mkv": origem e o caminho a partir da raiz do armazenamento. */
    private String exibir(Retrato r, String pasta, String caminho) {
        Pastas.Pasta p = r.pastas.get(pasta);
        return exibir(p == null ? Pastas.Origem.INTERNO : p.origem, pasta, caminho);
    }

    private String exibir(Pastas.Origem origem, String pasta, String caminho) {
        if (!ArquivosDaBiblioteca.local(caminho)) {
            // "Servidor / midias / Filmes / Nome.mkv": o compartilhamento e o caminho dentro dele
            Servidores.Servidor s = servidores.doCaminho(caminho);
            StringBuilder texto = new StringBuilder("Servidor");
            if (s != null) texto.append(" / ").append(s.compartilhamento);
            for (String parte : Servidores.relativo(caminho).split("/")) {
                if (!parte.isEmpty()) texto.append(" / ").append(parte);
            }
            return texto.toString();
        }
        String prefixo = origem == Pastas.Origem.HD_EXTERNO ? "HD" : "Interno";
        String base = pasta;
        ArquivosDoAparelho.Raiz raiz = ArquivosDoAparelho.raizDe(app, pasta);
        if (raiz != null) base = raiz.pasta.getAbsolutePath();
        else if (new File(pasta).getParent() != null) base = new File(pasta).getParent();
        String resto = caminho.length() > base.length() ? caminho.substring(base.length()) : "";
        StringBuilder texto = new StringBuilder(prefixo);
        for (String parte : resto.split("/")) {
            if (!parte.isEmpty()) texto.append(" / ").append(parte);
        }
        return texto.toString();
    }

    private String exibirPasta(Pastas.Pasta p) {
        return exibir(p.origem, p.caminho, p.caminho);
    }

    private static Acervo.Tmdb achado(Acervo.Tmdb t) {
        return t != null && t.situacao == Acervo.ACHADO ? t : null;
    }

    private static String idResultado(Acervo.Tmdb t) {
        return (t.filme ? "filme:" : "serie:") + t.idTmdb;
    }

    private static String qualidade(Acervo.Video v) {
        String q = Faixas.qualidade(v.largura, v.altura);
        String hdr = hdr(v.infoVideo);
        if (q.isEmpty()) return hdr;
        return hdr.isEmpty() ? q : q + " HDR";
    }

    private static String hdr(String infoVideo) {
        if (infoVideo == null) return "";
        if (infoVideo.contains("HDR10")) return "HDR10";
        if (infoVideo.contains("HLG")) return "HLG";
        return "";
    }

    private static boolean temNome(Capitulos capitulos) {
        for (Capitulos.Capitulo c : capitulos.lista()) if (!c.nome.isEmpty()) return true;
        return false;
    }

    private static String existe(String caminho) {
        return caminho != null && new File(caminho).isFile() ? caminho : null;
    }

    private static boolean temTexto(String texto) {
        return texto != null && !texto.trim().isEmpty();
    }

    private static String primeiro(String generos) {
        if (generos == null || generos.isEmpty()) return "";
        return generos.split("\\s*[,/|]\\s*")[0].trim();
    }

    private static Integer numero(String texto) {
        if (texto == null) return null;
        try {
            return Integer.valueOf(texto.replaceAll("\\D", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String semExtensao(String nome) {
        int ponto = nome.lastIndexOf('.');
        return ponto > 0 ? nome.substring(0, ponto) : nome;
    }

    private static String juntar(String separador, String... partes) {
        StringBuilder texto = new StringBuilder();
        for (String parte : partes) {
            if (parte == null || parte.isEmpty()) continue;
            if (texto.length() > 0) texto.append(separador);
            texto.append(parte);
        }
        return texto.toString();
    }

    private static String juntarLista(List<String> partes) {
        return juntar(" · ", partes.toArray(new String[0]));
    }

    /** Bloco de cor pelo id (também o das capas de Músicas). */
    static int corDe(String id) {
        return CORES[Math.abs(id.hashCode() % CORES.length)];
    }

    private static int indice(int cor) {
        for (int i = 0; i < CORES.length; i++) if (CORES[i] == cor) return i;
        return 0;
    }

    /** "cor:#RRGGBB" → cor ({@code padrao} se não der para ler). */
    private static int corDe(String referencia, int padrao) {
        try {
            return cor(referencia.substring(Edicoes.PREFIXO_COR.length()));
        } catch (RuntimeException e) {
            return padrao;
        }
    }

    private static String referenciaCor(int cor) {
        return Edicoes.PREFIXO_COR + String.format(Locale.ROOT, "#%06X", cor & 0xFFFFFF);
    }

    /** "#rrggbb" para ARGB opaco. */
    static int cor(String hex) {
        return (int) (0xFF000000L | Long.parseLong(hex.substring(1), 16));
    }

    private static Collator collator() {
        Collator ordem = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
        ordem.setStrength(Collator.PRIMARY);
        return ordem;
    }

    private static String normalizar(String texto) {
        if (texto == null) return "";
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.toLowerCase(Locale.ROOT).trim();
    }

}
