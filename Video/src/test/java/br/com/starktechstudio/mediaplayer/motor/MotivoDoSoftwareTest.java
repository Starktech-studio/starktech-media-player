// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.motor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import br.com.starktechstudio.mediaplayer.motor.MotivoDoSoftware.Causa;
import br.com.starktechstudio.mediaplayer.motor.MotivoDoSoftware.Motivo;

/** O motivo de o vídeo ir para o processador, pelas linhas do motor no registro (2.1.6). */
public class MotivoDoSoftwareTest {

    private static final String ABRIU = "stream_open /storage/emulated/0/Shows/show.mkv  etype 21->MKV  flags 01";
    private static final String MINIATURA = "stream_open /storage/emulated/0/Shows/outro.mkv  etype 21->MKV  flags 03";
    private static final String TENTA = "stream_open_video_dec: try format=24[HEVC] 3840x2160 subfmt=0 profile=2 prio=4 forced=0";
    private static final String NO_CHIP = "stream_open_video_dec: selected video_dec[sfdec2] cpu=4 at prio=4";
    private static final String NO_PROCESSADOR = "stream_open_video_dec: selected video_dec[ffmpeg] cpu=1 at prio=1";

    @Test
    public void semLinhasNaoHaMotivo() {
        assertEquals(Causa.NENHUMA, MotivoDoSoftware.motivo(null).causa);
        assertEquals(Causa.NENHUMA, MotivoDoSoftware.motivo(Collections.emptyList()).causa);
        assertEquals(Causa.NENHUMA, MotivoDoSoftware.motivo(Arrays.asList(ABRIU, TENTA, NO_CHIP)).causa);
    }

    @Test
    public void chipRecusouAoAbrirMostraARespostaDele() {
        Motivo motivo = MotivoDoSoftware.motivo(Arrays.asList(ABRIU, TENTA,
                "sfdec_init: Grabbing codec by type video/hevc",
                "sfdec_init: configure failed (-10000) with operating-rate/priority, retrying without them",
                "sfdec_init: sfdec_init failed: (err) == AMEDIA_OK",
                "videodec_open: sfdec_new failed codec=5 flags=0x0 decoder_name=(default) w=3840 h=2160",
                "error opening video_dec[sfdec2] cpu=4 at prio=4 (video_error=0 qual=0 desc=(none)), fallback",
                NO_PROCESSADOR));
        assertEquals(Causa.RECUSOU_AO_ABRIR, motivo.causa);
        assertTrue(motivo.linha, motivo.linha.startsWith("sfdec_init: configure failed (-10000)"));
    }

    @Test
    public void novaTentativaQueAbriuNaoEhMotivo() {
        // a 2.1.5 tenta de novo sem as dicas: se abriu, o vídeo ficou no chip
        assertEquals(Causa.NENHUMA, MotivoDoSoftware.motivo(Arrays.asList(ABRIU, TENTA,
                "sfdec_init: configure failed (-10000) with operating-rate/priority, retrying without them",
                NO_CHIP)).causa);
    }

    @Test
    public void erroNoMeioMostraOQueOChipDevolveu() {
        Motivo motivo = MotivoDoSoftware.motivo(Arrays.asList(ABRIU, TENTA, NO_CHIP,
                "sfdec_read: mCodec->dequeueOutputBuffer returned -10000 while flushing IGNORE!",
                "sfdec_read: mCodec->dequeueOutputBuffer returned -10000",
                "_handle_video_codec_error: retry 1/2 of the same decoder priority 4",
                NO_CHIP,
                "sfdec_read: mCodec->dequeueOutputBuffer returned: fffffc0e",
                "_handle_video_codec_error: downgrade decoder priority 4 -> 3",
                NO_PROCESSADOR));
        assertEquals(Causa.ERRO_NO_MEIO, motivo.causa);
        assertEquals("sfdec_read: mCodec->dequeueOutputBuffer returned -10000", motivo.linha);
    }

    @Test
    public void erroNoMeioSemRespostaMostraATroca() {
        Motivo motivo = MotivoDoSoftware.motivo(Arrays.asList(ABRIU, TENTA, NO_CHIP,
                "_handle_video_codec_error: downgrade decoder priority 4 -> 3", NO_PROCESSADOR));
        assertEquals(Causa.ERRO_NO_MEIO, motivo.causa);
        assertEquals("_handle_video_codec_error: downgrade decoder priority 4 -> 3", motivo.linha);
    }

    @Test
    public void quadroMaiorQueOChipAceita() {
        Motivo motivo = MotivoDoSoftware.motivo(Arrays.asList(ABRIU, TENTA, NO_CHIP,
                "sfdec_send_input2: invalid input buffer or access unit too large: 3145728 > 2097152",
                "_handle_video_codec_error: downgrade decoder priority 4 -> 3", NO_PROCESSADOR));
        assertEquals(Causa.QUADRO_GRANDE, motivo.causa);
        assertTrue(motivo.linha.contains("3145728 > 2097152"));
    }

    @Test
    public void soValeAUltimaAberturaDoPlayer() {
        // o vídeo anterior caiu no processador; o de agora abriu no chip e uma miniatura rodou no meio
        assertEquals(Causa.NENHUMA, MotivoDoSoftware.motivo(Arrays.asList(ABRIU, TENTA, NO_CHIP,
                "_handle_video_codec_error: downgrade decoder priority 4 -> 3", NO_PROCESSADOR,
                ABRIU, TENTA, NO_CHIP, MINIATURA,
                "error opening video_dec[ffmpeg] cpu=1 at prio=1 (video_error=0 qual=0 desc=(none)), fallback")).causa);
    }

    @Test
    public void aberturaDeMiniaturaNaoCorta() {
        assertTrue(MotivoDoSoftware.aberturaDoPlayer(ABRIU));
        assertTrue(MotivoDoSoftware.aberturaDoPlayer("\r" + ABRIU + "\r"));
        assertFalse(MotivoDoSoftware.aberturaDoPlayer(MINIATURA));
        assertFalse(MotivoDoSoftware.aberturaDoPlayer(TENTA));
        assertFalse(MotivoDoSoftware.aberturaDoPlayer(null));
        // a miniatura no meio não esconde o erro do vídeo que está tocando
        assertEquals(Causa.ERRO_NO_MEIO, MotivoDoSoftware.motivo(Arrays.asList(ABRIU, TENTA, NO_CHIP, MINIATURA,
                "_handle_video_codec_error: downgrade decoder priority 4 -> 3")).causa);
    }

    @Test
    public void linhaCompridaEhCortada() {
        StringBuilder comprida = new StringBuilder("  sfdec_init: configure failed ");
        while (comprida.length() < 200) comprida.append('x');
        String curta = MotivoDoSoftware.curta(comprida.toString());
        assertEquals(MotivoDoSoftware.TAMANHO_DA_LINHA, curta.length());
        assertTrue(curta.startsWith("sfdec_init"));
        assertTrue(curta.endsWith("…"));
        assertEquals("abc", MotivoDoSoftware.curta("  abc \r"));
    }
}
