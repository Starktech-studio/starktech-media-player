# Build — StarkTech Media Player

Build só em Linux: no servidor de casa (§1.1), pelo GitHub Actions (§8) ou por SSH. O WSL do notebook foi apagado em 02/12/2026. O Gradle chama `make` e scripts bash antes de compilar (`MediaLib/build.gradle:146-155`, `FileCoreLibrary/build.gradle:111-120`). No Windows nativo não roda sem alterar o código do Nova (`make`, `uname`, scripts bash, sem `gradlew.bat`). Build só com autorização.

## 1. Ambiente (Ubuntu; o mesmo no servidor de casa)

Até 02/12/2026 este ambiente ficava também no WSL do notebook (coluna "Onde"); o WSL foi apagado nesse dia, depois de conferido que a assinatura e as chaves estão nos segredos do GitHub e na pasta `DOCUMENTOS` da gestão. Para montar de novo numa máquina Linux, seguir esta tabela.

| Item | Versão | Onde |
|---|---|---|
| Pacotes apt | `build-essential python3 python3-pip python3-setuptools ninja-build maven file wget curl unzip git pkg-config meson nasm openjdk-17-jdk-headless rsync` (lista do Nova sem `openjdk-8`, mais `rsync` para a montagem) | WSL |
| JDK | OpenJDK 17.0.20 (`/usr/lib/jvm/java-17-openjdk-amd64`) — o `core.mk` procura `java-17` em `update-alternatives` | WSL |
| repo | launcher em `~/bin/repo` | WSL |
| Command-line tools | `commandlinetools-linux-15859902_latest.zip` (sdkmanager 22.0) | `~/Android/Sdk/cmdline-tools/latest` |
| Plataforma | `platforms;android-37.0` (compileSdk 37) | `~/Android/Sdk` |
| Build-tools | 36.0.0 | `~/Android/Sdk` |
| Platform-tools | 37.0.1 | `~/Android/Sdk` |
| NDK | r30 LTS = `ndk;30.0.16248370` (um só: o `make` usa o maior instalado em `$SDK/ndk/`) | `~/Android/Sdk/ndk` |
| CMake | não instalado (só para regenerar nativos) | — |
| Gradle | 9.5.0, baixado pelo wrapper de `Video/` | `~/.gradle` |
| AGP | 9.3.3 · compileSdk 37 · minSdk 23 · targetSdk 36 | `Video/build.gradle` |

Variáveis no `~/.bashrc` (lidas em `AVP/core.mk:39-49`):

```bash
export ANDROID_SDK_ROOT=$HOME/Android/Sdk
export ANDROID_HOME=$ANDROID_SDK_ROOT
export PATH=$HOME/bin:$ANDROID_SDK_ROOT/cmdline-tools/latest/bin:$PATH
```

## 1.1 Servidor de casa (desde 01/12/2026)

| Item | Valor |
|---|---|
| Máquina | Ubuntu Server 26.04 · Ryzen 3 3300X · 16 GB · IP fixo 192.168.68.112 |
| Acesso | `ssh gustavo@192.168.68.112`, pela chave SSH do notebook |
| Projeto | `/srv/dev/starktech-media-player` (clone do GitHub; Git e build lá, sem o problema de fim de linha do Windows) |
| Ambiente | Os pacotes do apt e o OpenJDK 17 da §1; Android SDK em `~/Android/Sdk` (cmdline-tools 22.0, `platforms;android-37.0`, build-tools 36.0.0, platform-tools 37.0.3, `ndk;30.0.16248370`) |
| Chaves | TMDB e fanart.tv em `~/.gradle/gradle.properties` (600) do usuário `gustavo` |
| Assinatura | Não fica no disco do servidor: só nos segredos do GitHub, gravada pelo job de publicar e apagada no fim (§8). Build pelo SSH: só de teste |
| Runner do GitHub Actions | Usuário próprio `github-runner` (sem sudo, fora do grupo docker), serviço do sistema; SDK em `/opt/android-sdk`, só leitura (§8) |

As variáveis do Android estão no fim do `~/.bashrc`, que não é lido num comando por SSH. Exportar no próprio comando:

```bash
ssh gustavo@192.168.68.112 'cd /srv/dev/starktech-media-player/Video && export ANDROID_SDK_ROOT=$HOME/Android/Sdk ANDROID_HOME=$HOME/Android/Sdk && ./gradlew -Puniversal assembleNoamazonDebug -x lintNoamazonDebug'
```

## 2. Comando

No servidor de casa:

```bash
cd /srv/dev/starktech-media-player/Video
./gradlew -Puniversal assembleNoamazonDebug
```

- `-Puniversal`: um APK com as 4 ABIs e versão fixa (sem a data no nome da versão).
- Chamado por SSH, o shell não é interativo e o `~/.bashrc` não exporta as variáveis da seção 1: o Gradle para com "SDK location not found". Exportar `ANDROID_SDK_ROOT` e `ANDROID_HOME` no próprio comando.
- Alternativa equivalente ao fluxo do Nova: `make` na raiz (APKs por ABI, versão com data).
- Antes do Java, o Gradle roda o `make` dos nativos (avos, AudioCompress, libnativehelper, JNI do FileCoreLibrary) com os binários prontos de `native/prebuilt/`.
- O `assemble…` depende do lint (`Video/build.gradle:355-357`; `abortOnError = true` em `:307`).
- Builds de teste da F1, fases C a H: sem lint (Gustavo, 30/10/2026), pela linha de comando, sem mexer no `build.gradle`. O `-x` tira o `lintNoamazonDebug` e as tarefas que só ele usa (`lintAnalyze…`, `lintReport…`, modelos de lint), conferido com `--dry-run`:

```bash
./gradlew -Puniversal assembleNoamazonDebug -x lintNoamazonDebug
```

- Lint completo (comando da seção 2 sem o `-x`): uma vez no fim da F1 (fase I) e de novo na F4 (`docs/backlog.md`).
- Chave da API do TMDB (desde a F2): fora do repositório, na linha `starktech.tmdb.chave=` do `~/.gradle/gradle.properties` do servidor de casa (permissão 600; no Actions, vem do segredo `MP_TMDB_CHAVE`; o valor fica no documento do TMDB da pasta de gestão). O `MediaLib/build.gradle` (`chaveTmdb()`) a põe no APK na hora do build e nos testes que chamam o TMDB. Sem a linha, o build passa, a chave fica vazia e esses testes são pulados. Trakt e OpenSubtitles: desligados, sem chave (D5 da F2). Nunca gravar a chave no repositório, no `docs/` ou num commit.
- Chave de projeto do fanart.tv (foto e fundo de artista, 1.1.1): fora do repositório, na linha `starktech.fanart.chave=` do mesmo `~/.gradle/gradle.properties`, com cópia em `DOCUMENTOS\FANART - STARKTECH MEDIA PLAYER.md` da gestão. O `Video/build.gradle` a põe no APK na hora do build (`st_chave_fanart`). Sem a linha, o build passa e a capa de artista vem só da Wikipédia. Nunca gravar a chave no repositório, no `docs/` ou num commit.

## 3. Saída e instalação

- APK: `Video/build/outputs/apk/noamazon/debug/` (nome na linha `generated:` que o build imprime): `br.com.starktechstudio.mediaplayer-1-0.1.0-debug.apk`.
- Pacote `br.com.starktechstudio.mediaplayer`, versão 0.1.0 (versionCode 1), desde a F1 fase A (subir a versão: §6); só pt-BR no APK (`androidResources.localeFilters` em `Video/build.gradle`).
- Cópia de teste em `apks/` na raiz (fora do Git), com o nome `StarkTech Media Player 0.1.0 (teste).apk`; cada build de teste substitui a anterior.
- Instalar pelo Windows: `adb install -r <apk>`. Pacote, authorities, `taskAffinity` e `sharedUserId` diferentes dos do Nova: instala ao lado do Nova (`org.courville.nova`), sem desinstalar.
- Legenda em arquivo: com o acesso a todos os arquivos, o app e o motor leem a pasta do vídeo. Aparelho com a tela desse acesso: o app pede ao abrir. Sem ele (recusado, ou TV sem a tela, como a TCL de teste), desde a 1.1.1 as legendas vêm do índice de mídia do Android (`motor/LegendasNoIndice`). Liberar por adb continua valendo, para usar a pasta direto: `adb shell appops set --uid br.com.starktechstudio.mediaplayer MANAGE_EXTERNAL_STORAGE allow`.
- Desde a F2 (etapa 4) o APK não tem mais as chaves do Nova: o `MediaLib/res/values/donottranslate.xml` saiu e os valores de exemplo nos comentários e testes do MediaLib foram trocados. O APK de teste continua só nesta máquina até a F4 (assinatura e teste em aparelho limpo).

## 4. NDK

Se o `ndk-build` recusar o NDK r30 (`APP_PLATFORM := android-21` em `native/avos/jni/Application.mk:22`): instalar `ndk;29.0.14206865` (versão do Docker do Nova) e remover o r30, porque o `make` usa o maior instalado.

```bash
sdkmanager "ndk;29.0.14206865" && sdkmanager --uninstall "ndk;30.0.16248370"
```

## 5. Resultado

| Data | Comando | Resultado |
|---|---|---|
| 30/10/2026 | `./gradlew --no-daemon -Puniversal assembleNoamazonDebug` (código do Nova v6.6.2 sem alteração, em `/mnt/d`) | `BUILD SUCCESSFUL` em 24 min (primeira execução, com o download do Gradle e das dependências); lint passou. APK `org.courville.nova-6060002-6.6.2-debug.apk`, 105 MB, 4 ABIs (arm64-v8a, armeabi-v7a, x86, x86_64), pacote `org.courville.nova`, 6.6.2 / 6060002, targetSdk 36. Cópia em `apks/`. Teste no aparelho: não feito — o APK com as chaves do Nova não sai desta máquina |
| 30/10/2026 | `./gradlew -Puniversal assembleNoamazonDebug` (F1 fase A: pacote, versão, nome e idioma; daemon novo) | `BUILD SUCCESSFUL` em 18 min (65 de 131 tarefas executadas): APK pronto em ~6 min, o lint levou ~12 min; lint passou. APK `br.com.starktechstudio.mediaplayer-1-0.1.0-debug.apk`, 4 ABIs, pacote `br.com.starktechstudio.mediaplayer`, 0.1.0 / 1, idiomas no APK: padrão, `pt` e `pt-BR` |
| 30/10/2026 | idem, incremental (uma classe Java alterada, daemon aberto) | `BUILD SUCCESSFUL` em 9 min 21 s (16 de 131 tarefas executadas): APK pronto em ~2 min, o resto é lint. APK com 103 MB. Instalado nos emuladores de TV e tablet, ao lado do Nova |
| 30/10/2026 | idem, incremental (F1 fase B: fonte Inter, cores, estilos, fundos, ícone, banner e logo; só recursos e manifesto; daemon aberto) | `BUILD SUCCESSFUL` em 9 min 52 s (27 de 131 tarefas executadas): APK pronto em ~2 min 45 s, o resto é lint; lint passou (0 erros; os avisos novos são só `UnusedResources` dos recursos `st_*`, usados a partir da fase C). APK com 104 MB (109.264.587 bytes; as 5 fontes Inter somam ~2 MB). Ícone `res/mipmap-anydpi-v26/st_ic_launcher.xml` e banner `res/drawable-xxxhdpi-v4/st_banner.png` conferidos no `aapt2 dump badging`. Instalado nos emuladores de TV e tablet |
| 30/10/2026 | `./gradlew -Puniversal assembleNoamazonDebug -x lintNoamazonDebug` (F1 fase C: dados simulados, navegação e rotas; primeiro build sem lint; daemon aberto) | `BUILD SUCCESSFUL` em 3 min 2 s (20 de 82 tarefas executadas; nenhuma de lint). APK com 109.422.546 bytes |
| 30/10/2026 | idem, incremental (uma classe nova e duas alteradas) | `BUILD SUCCESSFUL` em 2 min 16 s (15 de 82 tarefas executadas). APK com 110.858.770 bytes (~106 MB). Instalado nos emuladores de TV e tablet |
| 30/10/2026 | `./gradlew -Puniversal assembleNoamazonDebug -x lintNoamazonDebug` (F1 fase D: Início, listas, Favoritos e slide; 7 classes novas, 9 layouts, 8 desenhos; daemon aberto) | `BUILD SUCCESSFUL` em 3 min 8 s (15 de 82 tarefas executadas). APK com 109.476.082 bytes |
| 30/10/2026 | idem, incrementais (correções depois do teste nos emuladores) | `BUILD SUCCESSFUL` em 1 min 46 s, 54 s e 1 min 1 s (14, 11 e 7 de 82 tarefas). APK final com 109.636.849 bytes (~105 MB). Instalado nos emuladores de TV e tablet |
| 31/10/2026 | `./gradlew -Puniversal assembleNoamazonDebug` (F1 fases E a I e ajustes; lint completo do fechamento da F1) | Primeira tentativa: lint com 1 erro (`GestureBackNavigation`: tecla Voltar tratada no `dispatchKeyEvent` do player da TV), corrigido. Final: `BUILD SUCCESSFUL` em 10 min 19 s; lint com 0 erros e 69 avisos (nenhum bloqueia). Builds de teste sem lint do dia: 1 a 2 min cada. APK com ~110 MB. Instalado nos emuladores de TV e tablet |
| 31/10/2026 | `./gradlew -Puniversal assembleNoamazonDebug` e `testNoamazonDebugUnitTest --tests 'br.com.starktechstudio.mediaplayer.motor.*'` (fechamento da F2: motor nativo com capítulos, pacote `motor`, chave do TMDB pelo Gradle) | Primeira tentativa: erro de compilação em `Capitulos` (dois métodos `vazio()`), corrigido. Final: `BUILD SUCCESSFUL` em 11 min 52 s, com o motor nativo recompilado; lint com 0 erros e 70 avisos. Testes do `motor`: 45 de 45 passaram (4 min). APK com ~116 MB. Instalado nos emuladores de TV e tablet |

Avisos do build, sem erro:
- NDK r30 aceitou o `APP_PLATFORM android-21` do avos, só com aviso: o risco do NDK (seção 4) não ocorreu.
- `stripNoamazonDebugDebugSymbols`: o AGP não removeu os símbolos de depuração das `.so` (não há `ndkVersion` nos `build.gradle`) e empacotou como vieram. Ver na F4, no APK de release.

## 6. Versão nova e `version.json`

Subir a versão a cada APK novo, em `Video/build.gradle` ou no comando, sempre com `-Puniversal` (sem ele, a data entra no nome e no `versionCode`):

```bash
./gradlew -Puniversal -Pstarktech.versionCode=N -Pstarktech.versionName=X.Y.Z assembleNoamazonDebug -x lintNoamazonDebug
```

O app compara o `versionCode` com o do `version.json` da última versão publicada (`motor/Atualizador.java`). O endereço fica só na constante `ENDERECO_VERSION_JSON`: `https://github.com/Starktech-studio/starktech-media-player/releases/latest/download/version.json`. O repositório é público desde 09/11/2026 e guarda o código e as versões. Enquanto não houver versão publicada, o app só avisa que não deu para verificar. Valores de exemplo:

```json
{
  "versao": "0.2.0",
  "versionCode": 2,
  "novidades": ["Novidade 1", "Novidade 2"],
  "apk": "https://github.com/Starktech-studio/starktech-media-player/releases/download/v0.2.0/StarkTech-Media-Player-0.2.0.apk"
}
```

| Regra | Como é |
|---|---|
| Campos | `versao`, `versionCode` (maior que 0) e `apk` obrigatórios; `novidades` opcional. Arquivo inválido: o app avisa que não deu para verificar |
| Novidades | A janela mostra até 8 linhas; o resto é cortado |
| APK | Só por https; mesmo pacote, mesma chave de assinatura e `versionCode` igual ao do json e maior que o instalado. Pacote ou `versionCode` diferente: o app recusa depois de baixar. Outra chave: o Android recusa |
| Chave | A definitiva já existe (§7). Quem tiver APK de teste antigo reinstala uma vez e perde o banco local |

## 7. Assinatura e versão publicada

Chave definitiva criada em 09/11/2026 (RSA 4096, válida por 100 anos). Toda versão publicada tem de sair com ela: com outra, o Android recusa instalar por cima, e quem instalou teria de desinstalar e perder os dados.

| O que | Onde |
|---|---|
| Chave e senha | Desde 01/12/2026, nos segredos do ambiente `producao` do GitHub (§8). Antes, no WSL do notebook: `~/.starktech/starktech-media-player.jks` e `~/.starktech/media-player-assinatura.properties`, lidos pelo `Video/build.gradle`; fora do repositório |
| Cópia de segurança | Pasta de gestão, `DOCUMENTOS/ASSINATURA APK - STARKTECH MEDIA PLAYER` (`.jks` e `.md`, com como usar em outra máquina). É o backup dos segredos do GitHub, que não deixa ler de volta: nunca apagar nem mover |
| Impressão digital (SHA-256) | `D0:9C:83:E8:7C:1A:30:3C:82:5A:F5:99:16:3E:45:96:53:16:A8:3B:FC:BF:F9:2D:DB:10:44:B2:67:BC:58:A6` |

Até 02/12/2026, com o arquivo no WSL, os builds de teste também saíam com essa chave. A versão publicada não encolhe o código (`minifyEnabled = false`): o que vai para quem instala é o que foi testado.

```bash
./gradlew -Puniversal assembleNoamazonRelease
```

APK em `Video/build/outputs/apk/noamazon/release/`; cópia em `apks/` com o nome `StarkTech Media Player X.Y.Z.apk`. 1.0.0 = `versionCode` 2 (o 1 foi o dos APKs de teste); 1.1.0 = 3; 1.1.1 = 4; 1.5.0 = 5; 1.5.1 = 6; 1.6.0 = 7; 1.7.0 = 8; 1.8.0 = 9; 2.0.0 = 10; 2.0.1 = 11; 2.1.0 = 12; 2.1.1 = 13; 2.1.2 = 14; 2.1.3 = 15; 2.1.4 = 16; 2.1.5 = 17; 2.1.6 = 18; 2.2.0 = 19; 2.2.1 = 20; 2.2.2 = 21; 2.2.3 = 22; 2.2.4 = 23.

Publicar uma versão:

1. Subir `versionCode` e `versionName` (§6) e gerar o APK.
2. No repositório `Starktech-studio/starktech-media-player`, criar uma release `vX.Y.Z` no commit do APK e anexar o APK, com nome sem espaços (`StarkTech-Media-Player-X.Y.Z.apk`), e o `version.json` apontando para ele. O da 1.0.0 está pronto em `apks/version.json`.
3. O anexo tem de se chamar `version.json`, e a release, ser a mais recente: é o que o endereço do app procura.

Desde 02/12/2026 a release sai só pelo Publicar do GitHub Actions (§8). O roteiro abaixo é o antigo, do WSL do notebook (apagado), e fica só como registro.

```bash
git -c credential.helper= -c 'credential.helper=!"/mnt/c/Program Files/Git/mingw64/bin/git-credential-manager.exe"' push origin main
```

```powershell
gh release create vX.Y.Z -R Starktech-studio/starktech-media-player --target <commit> --latest StarkTech-Media-Player-X.Y.Z.apk version.json
```

## 8. GitHub Actions (desde 01/12/2026)

Os builds saem dos workflows de `.github/workflows/`. Desde 13/12/2026 o Publicar e, desde 24/12/2026, o Teste rodam nas máquinas do GitHub (`ubuntu-24.04`), sem pesar no servidor de casa; o runner da casa (§1.1) ficou sem uso:

| Workflow | Quando | O que faz |
|---|---|---|
| `teste.yml` (Teste) | Push em qualquer ramo (menos só `docs/` e `.md`) ou botão | Testes de unidade, lint do release (o mesmo que barra o Publicar) e APK de teste (chave de debug), para baixar na aba Actions por 14 dias |
| `publicar.yml` (Publicar) | Só pelo botão (Actions › Publicar › Run workflow), com a aprovação do Gustavo no ambiente `producao` | Confere que o `versionCode` é maior que o publicado e que a tag não existe, roda os testes, gera o APK assinado, confere o SHA-256 do certificado (§7) e cria a release `vX.Y.Z` com o APK e o `version.json` (novidades de `st_cfg_novidades`, que tem de ser da mesma versão) |

Regras, porque o repositório é público e o runner é da casa:

- Nenhum gatilho de pull request. Em Settings › Actions › General, aprovação obrigatória para todos os colaboradores de fora.
- Runner no usuário próprio `github-runner` do servidor, sem sudo e fora do grupo docker, com o rótulo `media-player`. SDK em `/opt/android-sdk` (cópia só de leitura do de `gustavo`).
- Os dois workflows usam o mesmo grupo de concorrência: um build por vez.
- Segredos (Settings › Secrets and variables › Actions): `MP_TMDB_CHAVE` e `MP_FANART_CHAVE` no repositório; `MP_ASSINATURA_JKS_BASE64`, `MP_ASSINATURA_STORE_PASSWORD`, `MP_ASSINATURA_KEY_ALIAS` e `MP_ASSINATURA_KEY_PASSWORD` no ambiente `producao`. Os jobs gravam as chaves em `~/.gradle/gradle.properties` e `~/.starktech/` do `github-runner` só durante o build e apagam no fim.
- Backup dos segredos: as cópias da pasta `DOCUMENTOS` da gestão (§7). Nunca apagar nem mover.
