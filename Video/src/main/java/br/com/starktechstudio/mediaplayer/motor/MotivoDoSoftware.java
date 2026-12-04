// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.motor;

import android.os.Process;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Por que o vídeo saiu do chip de vídeo e foi para o processador (2.1.6), para a janela Detalhes do player.
 * <p>
 * O motor do Nova escreve no registro do Android (logcat) o que o chip respondeu: recusou o vídeo ao abrir, ou deu
 * erro no meio. O app só lê o próprio registro (o Android não entrega o dos outros apps, e nenhuma permissão é
 * pedida), guarda só as linhas do motor que falam do decodificador (sem nome de arquivo nem caminho) e nada sai do
 * aparelho. Sem linha nenhuma (registro já girou), o motivo fica vazio.
 */
public final class MotivoDoSoftware {

    /** O que aconteceu com o chip, do mais específico para o mais geral. */
    public enum Causa { NENHUMA, QUADRO_GRANDE, RECUSOU_AO_ABRIR, ERRO_NO_MEIO }

    /** A causa e a linha do motor que a mostra (curta, para ler numa foto da tela); vazia sem causa. */
    public static final class Motivo {
        public final Causa causa;
        public final String linha;

        Motivo(Causa causa, String linha) {
            this.causa = causa;
            this.linha = linha;
        }
    }

    static final Motivo SEM_MOTIVO = new Motivo(Causa.NENHUMA, "");

    /** Linhas do registro lidas, no máximo. */
    private static final int LINHAS_DO_REGISTRO = 6000;
    /** Tamanho da linha mostrada, no máximo. */
    static final int TAMANHO_DA_LINHA = 90;

    /** Abertura de um arquivo no motor: "stream_open (endereço)  etype …  flags XX"; a das miniaturas tem o bit 0x02. */
    private static final String ABERTURA = "stream_open ";
    private static final String BANDEIRAS = "  flags ";
    private static final int BANDEIRA_MINIATURA = 0x02;

    /** O chip de vídeo (MediaCodec) não abriu: a linha do motor que fecha a tentativa. */
    private static final String NAO_ABRIU = "error opening video_dec[sfdec";
    /** O que o chip respondeu ao abrir, quando o motor escreveu. */
    private static final String[] AO_ABRIR = {"configure failed", "sfdec_init failed", "sfdec_new failed", "sfdec_start failed"};
    /** O motor tratou um erro do chip no meio do vídeo (nova tentativa ou troca para o processador). */
    private static final String TRATOU_ERRO = "_handle_video_codec_error";
    /** O que o chip respondeu no meio do vídeo, quando o motor escreveu. */
    private static final String[] NO_MEIO = {"dequeueOutputBuffer returned", "we had enough", "sfdec_send_input2 failed",
            "sfdec_flush failed", "sfdec_stop failed"};
    private static final String QUADRO_GRANDE = "access unit too large";
    /** Aviso do motor que não é erro (o chip responde assim durante um salto). */
    private static final String SEM_IMPORTANCIA = "IGNORE";

    private MotivoDoSoftware() {}

    /**
     * Lê o registro do app e devolve o motivo; espera no máximo {@code esperaMs} (a leitura segue em outra linha de
     * execução e é descartada se passar disso). Nunca lança.
     */
    public static Motivo ler(long esperaMs) {
        AtomicReference<Motivo> saida = new AtomicReference<>(SEM_MOTIVO);
        Thread leitura = new Thread(() -> saida.set(motivo(linhasDoRegistro())), "st-motivo-software");
        leitura.setDaemon(true);
        leitura.start();
        try {
            leitura.join(Math.max(1, esperaMs));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return saida.get();
    }

    /**
     * O motivo pelas linhas do registro, da mais antiga para a mais nova. Só vale o que veio depois da última abertura
     * de vídeo do player (a das miniaturas não conta). Erro no meio do vídeo ganha de recusa ao abrir: é o que tirou o
     * vídeo do chip por último.
     */
    static Motivo motivo(List<String> linhas) {
        if (linhas == null || linhas.isEmpty()) return SEM_MOTIVO;
        int inicio = 0;
        for (int i = linhas.size() - 1; i >= 0; i--) {
            if (aberturaDoPlayer(linhas.get(i))) {
                inicio = i;
                break;
            }
        }
        String grande = null;
        String respostaAoAbrir = null;
        String naoAbriu = null;
        String respostaNoMeio = null;
        String tratou = null;
        for (int i = inicio; i < linhas.size(); i++) {
            String linha = linhas.get(i);
            if (linha == null || linha.contains(SEM_IMPORTANCIA)) continue;
            if (linha.contains(QUADRO_GRANDE)) {
                if (tratou == null) grande = linha;
            } else if (linha.contains(TRATOU_ERRO)) {
                if (tratou == null) tratou = linha;
            } else if (contem(linha, NO_MEIO)) {
                // só o que veio antes de o motor tratar o erro: depois disso o chip já foi fechado
                if (tratou == null) respostaNoMeio = linha;
            } else if (linha.contains(NAO_ABRIU)) {
                naoAbriu = linha;
            } else if (contem(linha, AO_ABRIR)) {
                if (respostaAoAbrir == null) respostaAoAbrir = linha;
            }
        }
        if (tratou != null) {
            if (grande != null) return new Motivo(Causa.QUADRO_GRANDE, curta(grande));
            return new Motivo(Causa.ERRO_NO_MEIO, curta(respostaNoMeio != null ? respostaNoMeio : tratou));
        }
        if (naoAbriu != null) {
            return new Motivo(Causa.RECUSOU_AO_ABRIR, curta(respostaAoAbrir != null ? respostaAoAbrir : naoAbriu));
        }
        return SEM_MOTIVO;
    }

    /** "stream_open …  flags XX" sem o bit das miniaturas. */
    static boolean aberturaDoPlayer(String linha) {
        if (linha == null) return false;
        int abertura = linha.indexOf(ABERTURA);
        int bandeiras = linha.lastIndexOf(BANDEIRAS);
        if (abertura < 0 || bandeiras < abertura) return false;
        try {
            int valor = Integer.parseInt(linha.substring(bandeiras + BANDEIRAS.length()).trim(), 16);
            return (valor & BANDEIRA_MINIATURA) == 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean contem(String linha, String[] marcas) {
        for (String marca : marcas) {
            if (linha.contains(marca)) return true;
        }
        return false;
    }

    /** A linha sem espaços nas pontas, até {@link #TAMANHO_DA_LINHA} caracteres. */
    static String curta(String linha) {
        String limpa = linha.trim();
        return limpa.length() <= TAMANHO_DA_LINHA ? limpa : limpa.substring(0, TAMANHO_DA_LINHA - 1) + "…";
    }

    /** As últimas linhas do registro deste processo, só o texto; vazio se o aparelho não deixar ler. */
    private static List<String> linhasDoRegistro() {
        List<String> linhas = new ArrayList<>();
        java.lang.Process logcat = null;
        try {
            logcat = new ProcessBuilder("logcat", "-d", "-v", "raw", "-t", String.valueOf(LINHAS_DO_REGISTRO),
                    "--pid=" + Process.myPid()).redirectErrorStream(true).start();
            try (BufferedReader leitor = new BufferedReader(
                    new InputStreamReader(logcat.getInputStream(), StandardCharsets.UTF_8))) {
                String linha;
                while ((linha = leitor.readLine()) != null) linhas.add(linha);
            }
        } catch (Exception e) {
            // sem registro, sem motivo
        } finally {
            if (logcat != null) logcat.destroy();
        }
        return linhas;
    }
}
