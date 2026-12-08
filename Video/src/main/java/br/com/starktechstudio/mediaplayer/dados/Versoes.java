// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.dados;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import br.com.starktechstudio.mediaplayer.dados.Modelo.Tipo;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Titulo;
import br.com.starktechstudio.mediaplayer.dados.Modelo.Versao;

/**
 * Versões do mesmo título (2.2.0): filme, desenho, show e stand-up com o mesmo nome em comum ({@link Titulo#chaveNome},
 * que já ignora a marca " - 4K" do nome) viram um título só. Assim ficam juntas a 1080p e a 4K, e o mesmo arquivo no
 * aparelho e no servidor. Aparece nas listas o título do aparelho (com o servidor desligado, as dele nem entram); as
 * outras versões ficam escondidas ({@link Titulo#versaoDe}) e são escolhidas nos Detalhes.
 */
public final class Versoes {

    private Versoes() {}

    /**
     * Junta os títulos de {@code titulos} (os do retrato, alterados no lugar). {@code alturas}: a altura do vídeo de
     * cada id, para ordenar as versões pela qualidade (0 = desconhecida).
     */
    public static void juntar(Map<String, Titulo> titulos, Map<String, Integer> alturas) {
        Map<String, List<Titulo>> porNome = new LinkedHashMap<>();
        for (Titulo t : titulos.values()) {
            t.versoes = Collections.emptyList();
            t.versaoDe = null;
            if (!entra(t)) continue;
            String chave = t.tipo.name() + "|" + t.chaveNome;
            List<Titulo> grupo = porNome.get(chave);
            if (grupo == null) {
                grupo = new ArrayList<>();
                porNome.put(chave, grupo);
            }
            grupo.add(t);
        }
        for (List<Titulo> grupo : porNome.values()) {
            if (grupo.size() < 2) continue;
            Titulo principal = principal(grupo);
            List<Titulo> ordem = new ArrayList<>(grupo);
            Collections.sort(ordem, (a, b) -> {
                int c = Integer.compare(altura(alturas, b.id), altura(alturas, a.id));
                if (c != 0) return c;
                c = Integer.compare(peso(a.origem), peso(b.origem));
                return c != 0 ? c : a.id.compareTo(b.id);
            });
            List<Versao> versoes = new ArrayList<>();
            for (Titulo t : ordem) versoes.add(new Versao(t.id, t.qualidade, t.origem));
            versoes = Collections.unmodifiableList(versoes);
            for (Titulo t : grupo) {
                t.versoes = versoes;
                t.versaoDe = t == principal ? null : principal.id;
            }
        }
    }

    /** Só os tipos de um arquivo por título; série e episódio ficam de fora (por enquanto). */
    private static boolean entra(Titulo t) {
        if (t.naoIdentificado || t.chaveNome == null || t.tipo == null) return false;
        return t.tipo == Tipo.FILME || t.tipo == Tipo.DESENHO || t.tipo == Tipo.SHOW || t.tipo == Tipo.STANDUP;
    }

    /** O que aparece nas listas: o do aparelho; depois, o que já tem capa do TMDB; depois, pelo caminho. */
    private static Titulo principal(List<Titulo> grupo) {
        Titulo melhor = null;
        for (Titulo t : grupo) {
            if (melhor == null || antes(t, melhor)) melhor = t;
        }
        return melhor;
    }

    private static boolean antes(Titulo a, Titulo b) {
        int c = Integer.compare(peso(a.origem), peso(b.origem));
        if (c != 0) return c < 0;
        boolean capaA = a.capaTmdb != null;
        boolean capaB = b.capaTmdb != null;
        if (capaA != capaB) return capaA;
        return a.id.compareTo(b.id) < 0;
    }

    private static int peso(ModeloMusicas.Origem origem) {
        return origem == ModeloMusicas.Origem.SERVIDOR ? 1 : 0;
    }

    private static int altura(Map<String, Integer> alturas, String id) {
        Integer a = alturas.get(id);
        return a == null ? 0 : a;
    }

    /**
     * A versão que o Assistir toca: a {@code escolhida} (a última, guardada), se ainda existe; senão a de fábrica,
     * a de menor qualidade do aparelho (a 1080p), ou a de menor qualidade do servidor. Nula sem versões.
     */
    @Nullable
    public static String aTocar(List<Versao> versoes, @Nullable String escolhida) {
        if (versoes.isEmpty()) return null;
        if (escolhida != null) {
            for (Versao v : versoes) if (v.id.equals(escolhida)) return escolhida;
        }
        Versao padrao = null;
        for (Versao v : versoes) {
            // Da maior para a menor qualidade: a última do aparelho é a menor; sem aparelho, a última de todas
            if (padrao == null || peso(v.origem) <= peso(padrao.origem)) padrao = v;
        }
        return padrao.id;
    }
}
