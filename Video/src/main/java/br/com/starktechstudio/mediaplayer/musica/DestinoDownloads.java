// Copyright 2026 StarkTech Studio. Todos os direitos reservados.

package br.com.starktechstudio.mediaplayer.musica;

import android.content.ContentResolver;
import android.content.Context;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.util.Log;

import androidx.annotation.Nullable;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Locale;

import br.com.starktechstudio.mediaplayer.comum.Preferencias;
import br.com.starktechstudio.mediaplayer.motor.ArquivosDoAparelho;
import br.com.starktechstudio.mediaplayer.motor.Pastas;

/**
 * Onde as músicas baixadas são gravadas de verdade (2.2.3), conferido gravando um arquivo de teste. No HD (ou
 * cartão), em ordem: a pasta {@code Music/StarkTech Media Player} direto pelo caminho (Android 11+ com o acesso a
 * todos os arquivos); a mesma pasta pela liberação do seletor do Android ({@link Modo#LIBERADA}); a pasta do app no
 * HD ({@code Android/data/…}, some ao desinstalar). Nada disso: a memória interna, com o motivo
 * ({@link Situacao#soLeitura}: o HD está só para leitura, comum em NTFS no Android; exFAT e FAT32 gravam).
 *
 * <p>O sistema de arquivos do HD (exFAT, NTFS, FAT32) vem do {@code /proc/mounts}, quando o Android mostra.
 */
public final class DestinoDownloads {

    private static final String LOG = "StarkTechDownloads";
    private static final String TESTE = ".starktech-gravacao";

    /** Como a gravação acontece. */
    public enum Modo {
        /** Pelo caminho, na pasta Music do armazenamento. */
        DIRETO,
        /** Pela pasta do HD liberada no seletor do Android (Configurações › Músicas). */
        LIBERADA,
        /** Na pasta do app no armazenamento (Android/data): grava sem permissão, some ao desinstalar. */
        PASTA_DO_APP
    }

    /** O resultado da conferência. */
    public static final class Situacao {
        /** A raiz onde grava (o HD escolhido ou a memória interna). */
        public final File raiz;
        /** A pasta das baixadas (o espelho Artista/Álbum fica dentro dela). */
        public final File pasta;
        public final Modo modo;
        /** true = grava no HD ou cartão escolhido. */
        public final boolean noHd;
        /** true = o HD foi escolhido mas não aceitou gravação: grava na memória interna. */
        public final boolean hdRecusou;
        /** true = o HD escolhido está montado só para leitura. */
        public final boolean soLeitura;
        /** "exFAT", "NTFS", "FAT32"…; nulo se o Android não mostra. */
        @Nullable
        public final String sistema;
        @Nullable
        final Uri arvore;

        Situacao(File raiz, File pasta, Modo modo, boolean noHd, boolean hdRecusou, boolean soLeitura,
                 @Nullable String sistema, @Nullable Uri arvore) {
            this.raiz = raiz;
            this.pasta = pasta;
            this.modo = modo;
            this.noHd = noHd;
            this.hdRecusou = hdRecusou;
            this.soLeitura = soLeitura;
            this.sistema = sistema;
            this.arvore = arvore;
        }
    }

    private DestinoDownloads() {}

    /** Confere onde dá para gravar; {@code hd} nulo = a memória interna escolhida. Faz disco: fora da tela de preferência. */
    public static Situacao conferir(Context contexto, @Nullable File hd) {
        if (hd != null) {
            String sistema = sistemaDe(hd);
            boolean soLeitura = soLeitura(contexto, hd);
            File direta = new File(hd, Pastas.PASTA_DOWNLOADS);
            if (!soLeitura) {
                if (gravaPeloCaminho(direta)) return new Situacao(hd, direta, Modo.DIRETO, true, false, false, sistema, null);
                Uri arvore = arvoreLiberada(contexto, hd);
                if (arvore != null && gravaPelaArvore(contexto, arvore, hd, direta)) {
                    return new Situacao(hd, direta, Modo.LIBERADA, true, false, false, sistema, arvore);
                }
                File doApp = pastaDoAppEm(contexto, hd);
                if (doApp != null && gravaPeloCaminho(doApp)) {
                    return new Situacao(hd, doApp, Modo.PASTA_DO_APP, true, false, false, sistema, null);
                }
            }
            Situacao interna = interna(contexto);
            return new Situacao(interna.raiz, interna.pasta, interna.modo, false, true, soLeitura, sistema, null);
        }
        return interna(contexto);
    }

    private static Situacao interna(Context contexto) {
        File raiz = Environment.getExternalStorageDirectory();
        File direta = new File(raiz, Pastas.PASTA_DOWNLOADS);
        if (gravaPeloCaminho(direta)) return new Situacao(raiz, direta, Modo.DIRETO, false, false, false, null, null);
        File musicaDoApp = contexto.getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        if (musicaDoApp != null) {
            File doApp = new File(musicaDoApp, "StarkTech Media Player");
            if (gravaPeloCaminho(doApp)) return new Situacao(raiz, doApp, Modo.PASTA_DO_APP, false, false, false, null, null);
        }
        // Nem a pasta do app: fica a de sempre, e a cópia avisa se não der
        return new Situacao(raiz, direta, Modo.DIRETO, false, false, false, null, null);
    }

    // ---- Conferência ----

    /** Cria a pasta e grava e apaga um arquivo de teste. */
    static boolean gravaPeloCaminho(File pasta) {
        try {
            if (!pasta.isDirectory() && !pasta.mkdirs()) return false;
            File teste = new File(pasta, TESTE);
            try (OutputStream saida = new FileOutputStream(teste)) {
                saida.write(1);
            }
            //noinspection ResultOfMethodCallIgnored
            teste.delete();
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static boolean gravaPelaArvore(Context contexto, Uri arvore, File hd, File pasta) {
        try {
            Uri dir = criarPastas(contexto, arvore, hd, pasta);
            if (dir == null) return false;
            ContentResolver resolver = contexto.getContentResolver();
            Uri teste = DocumentsContract.createDocument(resolver, dir, "application/octet-stream", TESTE);
            if (teste == null) return false;
            try (OutputStream saida = resolver.openOutputStream(teste, "w")) {
                if (saida == null) return false;
                saida.write(1);
            }
            DocumentsContract.deleteDocument(resolver, teste);
            return true;
        } catch (IOException | RuntimeException e) {
            Log.w(LOG, "a pasta liberada do HD não aceitou gravação", e);
            return false;
        }
    }

    /** A pasta do app ({@code Android/data/…/files/Music}) dentro do HD; nula se o Android não dá uma nele. */
    @Nullable
    private static File pastaDoAppEm(Context contexto, File hd) {
        String base = hd.getAbsolutePath() + "/";
        for (File f : contexto.getExternalFilesDirs(Environment.DIRECTORY_MUSIC)) {
            if (f != null && f.getAbsolutePath().startsWith(base)) return new File(f, "StarkTech Media Player");
        }
        return null;
    }

    private static boolean soLeitura(Context contexto, File hd) {
        StorageVolume volume = ArquivosDoAparelho.volumeDe(contexto, hd);
        if (volume != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N
                && Environment.MEDIA_MOUNTED_READ_ONLY.equals(volume.getState())) return true;
        String[] montagem = montagemDe(hd);
        return montagem != null && (montagem[1].equals("ro") || montagem[1].startsWith("ro,"));
    }

    /** "exFAT", "NTFS", "FAT32" ou o nome do Android em maiúsculas; nulo se não achou. */
    @Nullable
    public static String sistemaDe(File hd) {
        String[] montagem = montagemDe(hd);
        if (montagem == null) return null;
        String tipo = montagem[0].toLowerCase(Locale.ROOT);
        if (tipo.contains("exfat") || tipo.equals("sdfat")) return "exFAT";
        if (tipo.contains("ntfs") || tipo.equals("ufsd") || tipo.equals("fuseblk")) return "NTFS";
        if (tipo.equals("vfat") || tipo.equals("msdos") || tipo.equals("fat")) return "FAT32";
        return tipo.toUpperCase(Locale.ROOT);
    }

    /** {tipo, opções} da montagem real do HD (a do {@code /mnt/media_rw/<id>}), sem as camadas do Android. */
    @Nullable
    private static String[] montagemDe(File hd) {
        String id = hd.getName();
        if (id.isEmpty()) return null;
        try (BufferedReader leitor = new BufferedReader(new FileReader("/proc/self/mounts"))) {
            String linha;
            while ((linha = leitor.readLine()) != null) {
                String[] partes = linha.split(" ");
                if (partes.length < 4 || !partes[1].endsWith("/" + id)) continue;
                String tipo = partes[2];
                if (tipo.equals("fuse") || tipo.equals("sdcardfs") || tipo.equals("esdfs") || tipo.equals("tmpfs")) continue;
                return new String[]{tipo, partes[3]};
            }
        } catch (IOException | RuntimeException e) {
            // sem o /proc/mounts: segue sem o nome
        }
        return null;
    }

    // ---- Pasta liberada pelo seletor (SAF) ----

    /** A liberação guardada para o HD, se o Android ainda dá permissão de gravar nela. */
    @Nullable
    static Uri arvoreLiberada(Context contexto, File hd) {
        String guardada = Preferencias.arvoreDoHd(contexto, hd.getAbsolutePath());
        if (guardada == null) return null;
        Uri arvore = Uri.parse(guardada);
        for (UriPermission p : contexto.getContentResolver().getPersistedUriPermissions()) {
            if (p.getUri().equals(arvore) && p.isWritePermission()) return arvore;
        }
        return null;
    }

    /** A liberação serve se é a do próprio HD e fica acima da pasta das baixadas. */
    public static boolean arvoreServe(File hd, Uri arvore) {
        try {
            String id = DocumentsContract.getTreeDocumentId(arvore);
            String prefixo = hd.getName() + ":";
            if (id == null || !id.startsWith(prefixo)) return false;
            String dentro = id.substring(prefixo.length());
            return dentro.isEmpty() || (Pastas.PASTA_DOWNLOADS + "/").startsWith(dentro.endsWith("/") ? dentro : dentro + "/");
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Documento do caminho {@code arquivo} (dentro do HD) pela liberação. */
    private static Uri documento(Uri arvore, File hd, File arquivo) {
        String relativo = arquivo.getAbsolutePath().substring(hd.getAbsolutePath().length());
        if (relativo.startsWith("/")) relativo = relativo.substring(1);
        return DocumentsContract.buildDocumentUriUsingTree(arvore, hd.getName() + ":" + relativo);
    }

    private static boolean existe(ContentResolver resolver, Uri documento) {
        try (Cursor c = resolver.query(documento, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID}, null, null, null)) {
            return c != null && c.moveToFirst();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Cria as pastas que faltam até {@code pasta}, pela liberação; devolve o documento dela, ou nulo. */
    @Nullable
    private static Uri criarPastas(Context contexto, Uri arvore, File hd, File pasta) throws IOException {
        ContentResolver resolver = contexto.getContentResolver();
        String treeId = DocumentsContract.getTreeDocumentId(arvore);
        Uri atual = DocumentsContract.buildDocumentUriUsingTree(arvore, treeId);
        String jaLiberado = treeId.substring(treeId.indexOf(':') + 1);
        String relativo = pasta.getAbsolutePath().substring(hd.getAbsolutePath().length());
        if (relativo.startsWith("/")) relativo = relativo.substring(1);
        if (!jaLiberado.isEmpty()) {
            if (!relativo.startsWith(jaLiberado)) return null;
            relativo = relativo.substring(jaLiberado.length());
            if (relativo.startsWith("/")) relativo = relativo.substring(1);
        }
        StringBuilder caminho = new StringBuilder(jaLiberado);
        for (String parte : relativo.split("/")) {
            if (parte.isEmpty()) continue;
            if (caminho.length() > 0) caminho.append('/');
            caminho.append(parte);
            Uri proximo = DocumentsContract.buildDocumentUriUsingTree(arvore, hd.getName() + ":" + caminho);
            if (!existe(resolver, proximo)) {
                Uri criado = DocumentsContract.createDocument(resolver, atual, DocumentsContract.Document.MIME_TYPE_DIR, parte);
                if (criado == null) return null;
                proximo = criado;
            }
            atual = proximo;
        }
        return atual;
    }

    // ---- Gravação (ServicoDownload) ----

    /** Cria a pasta do arquivo; false se não deu. */
    static boolean prepararPasta(Context contexto, Situacao s, File pasta) {
        if (s.modo != Modo.LIBERADA || s.arvore == null) return pasta.isDirectory() || pasta.mkdirs();
        if (pasta.isDirectory()) return true;
        try {
            return criarPastas(contexto, s.arvore, s.raiz, pasta) != null;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Abre o {@code .parte} para gravar. */
    static OutputStream abrirParte(Context contexto, Situacao s, File parte) throws IOException {
        if (s.modo != Modo.LIBERADA || s.arvore == null) return new FileOutputStream(parte);
        ContentResolver resolver = contexto.getContentResolver();
        apagar(contexto, s, parte);
        File pai = parte.getParentFile();
        Uri dir = pai == null ? null : criarPastas(contexto, s.arvore, s.raiz, pai);
        if (dir == null) throw new IOException("sem a pasta no HD");
        Uri doc = DocumentsContract.createDocument(resolver, dir, "application/octet-stream", parte.getName());
        if (doc == null) throw new IOException("o HD não criou o arquivo");
        OutputStream saida = resolver.openOutputStream(doc, "w");
        if (saida == null) throw new IOException("o HD não abriu o arquivo");
        return saida;
    }

    /** Troca o {@code .parte} pelo nome final. */
    static boolean concluirParte(Context contexto, Situacao s, File parte, File destino) {
        if (s.modo != Modo.LIBERADA || s.arvore == null) {
            if (destino.exists()) apagar(contexto, s, destino);
            return parte.renameTo(destino);
        }
        try {
            if (existe(contexto.getContentResolver(), documento(s.arvore, s.raiz, destino))) apagar(contexto, s, destino);
            return DocumentsContract.renameDocument(contexto.getContentResolver(), documento(s.arvore, s.raiz, parte), destino.getName()) != null;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Apaga um arquivo (ou pasta vazia) da pasta das baixadas. */
    static boolean apagar(Context contexto, Situacao s, File arquivo) {
        if (arquivo.delete()) return true;
        if (s.modo != Modo.LIBERADA || s.arvore == null || !arquivo.getAbsolutePath().startsWith(s.raiz.getAbsolutePath() + "/")) return false;
        try {
            Uri doc = documento(s.arvore, s.raiz, arquivo);
            return existe(contexto.getContentResolver(), doc) && DocumentsContract.deleteDocument(contexto.getContentResolver(), doc);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
