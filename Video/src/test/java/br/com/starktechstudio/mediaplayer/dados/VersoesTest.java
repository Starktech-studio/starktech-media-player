// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.dados;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import br.com.starktechstudio.mediaplayer.dados.Modelo.Tipo;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Titulo;

/** Versões do mesmo título (2.2.0): 1080p e 4K, aparelho e servidor viram um título só. */
public class VersoesTest {

    private final Map<String, Titulo> titulos = new LinkedHashMap<>();
    private final Map<String, Integer> alturas = new HashMap<>();

    private Titulo titulo(String id, Tipo tipo, String chave, String qualidade, int altura, ModeloMusicas.Origem origem) {
        Titulo t = new Titulo();
        t.id = id;
        t.tipo = tipo;
        t.chaveNome = chave;
        t.qualidade = qualidade;
        t.origem = origem;
        titulos.put(id, t);
        alturas.put(id, altura);
        return t;
    }

    @Test
    public void juntaPeloNomeEmComum_eOAparelhoAparece() {
        Titulo q4k = titulo("/srv/Shows/4K/Show - 4K.mkv", Tipo.SHOW, "show:a|s", "4K", 2160, ModeloMusicas.Origem.SERVIDOR);
        Titulo hd = titulo("/hd/Shows/Show.mkv", Tipo.SHOW, "show:a|s", "1080p", 1080, ModeloMusicas.Origem.APARELHO);
        Titulo outro = titulo("/hd/Shows/Outro.mkv", Tipo.SHOW, "show:a|outro", "1080p", 1080, ModeloMusicas.Origem.APARELHO);
        Versoes.juntar(titulos, alturas);

        assertNull("o do aparelho aparece", hd.versaoDe);
        assertEquals(hd.id, q4k.versaoDe);
        assertEquals(2, hd.versoes.size());
        assertEquals("da maior qualidade para a menor", q4k.id, hd.versoes.get(0).id);
        assertTrue(outro.versoes.isEmpty());
        assertNull(outro.versaoDe);
    }

    @Test
    public void tiposDiferentes_naoJuntam_eSerieFicaDeFora() {
        Titulo filme = titulo("/hd/Filmes/A.mkv", Tipo.FILME, "x", "1080p", 1080, ModeloMusicas.Origem.APARELHO);
        Titulo desenho = titulo("/hd/Desenhos/A.mkv", Tipo.DESENHO, "x", "1080p", 1080, ModeloMusicas.Origem.APARELHO);
        Titulo serie1 = titulo("serie:a", Tipo.SERIE, "y", "", 0, ModeloMusicas.Origem.APARELHO);
        Titulo serie2 = titulo("serie:b", Tipo.SERIE, "y", "", 0, ModeloMusicas.Origem.APARELHO);
        Versoes.juntar(titulos, alturas);
        assertTrue(filme.versoes.isEmpty());
        assertTrue(desenho.versoes.isEmpty());
        assertTrue(serie1.versoes.isEmpty());
        assertTrue(serie2.versoes.isEmpty());
    }

    @Test
    public void aTocar_escolhidaOuA1080pDoAparelho() {
        Titulo q4k = titulo("/hd/Filmes/4K/F - 4K.mkv", Tipo.FILME, "f", "4K", 2160, ModeloMusicas.Origem.APARELHO);
        Titulo hd = titulo("/hd/Filmes/F.mkv", Tipo.FILME, "f", "1080p", 1080, ModeloMusicas.Origem.APARELHO);
        Titulo srv = titulo("/srv/Filmes/F.mkv", Tipo.FILME, "f", "1080p", 1080, ModeloMusicas.Origem.SERVIDOR);
        Versoes.juntar(titulos, alturas);

        assertEquals("de fábrica: a menor do aparelho", hd.id, Versoes.aTocar(q4k.versoes, null));
        assertEquals("a escolhida", q4k.id, Versoes.aTocar(q4k.versoes, q4k.id));
        assertEquals("escolhida que sumiu: a de fábrica", hd.id, Versoes.aTocar(q4k.versoes, "/sumiu.mkv"));
        assertEquals(srv.id, Versoes.aTocar(q4k.versoes, srv.id));
        assertNull(Versoes.aTocar(java.util.Collections.<Modelo.Versao>emptyList(), null));
    }
}
