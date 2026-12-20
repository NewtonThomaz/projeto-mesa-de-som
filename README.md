# Mesa de Som (Android Nativo em Java + Landing Page Vercel)

Aplicativo Android nativo desenvolvido em **Java** com interface gráfica **Material Design 3** (tema escuro de estúdio), projetado para tocar **vários áudios longos (mais de 1 minuto cada)** de forma rápida e **100% offline**, acompanhado de uma **landing page web** pronta para deploy na **Vercel**.

## Principais Funcionalidades (`v1.4.0`)

- **Escolha da origem ao clicar em `+ Adicionar Som`:**
  - **Acervo do Aplicativo:** áudios pré-carregados offline organizados em categorias (*Toques de Corneta* e *Canções*), com busca instantânea sem diferenciar acentos e botão `▶` para ouvir prévia antes de adicionar à mesa.
  - **Gerenciador de Arquivos do Celular:** selecione um ou vários arquivos de áudio (MP3, WAV, M4A, OGG, AAC, FLAC) das pastas do aparelho.
- **Organização na mesa de som:**
  - Categorias por botão (`Toques de Corneta`, `Canções`, `Meus Áudios` ou categoria personalizada).
  - Barra organizadora com **busca rápida sem acentos** e **chips de filtro por categoria** (o deck *Tocando Agora* continua ativo mesmo ao filtrar outra categoria).
  - Diálogo `⋮` permite alterar/personalizar a categoria de qualquer botão.
  - **Exclusão em lote (modo seleção):** pressione e segure qualquer botão (pad) para entrar no modo seleção, marque vários botões (ou use **Todos / Limpar** na barra superior) e exclua tudo de uma vez com confirmação, removendo também os arquivos offline internos.
  - **Adição em lote (Acervo e Gerenciador de Arquivos):** no **Acervo**, toque em **Selecionar** (ou pressione e segure um item) para marcar vários sons de uma vez e usar **Todos / Limpar**; pelo **Gerenciador de Arquivos**, escolha **2+ arquivos** ou **Importar em Lote (Várias Pastas)** para juntar áudios de pastas diferentes, definir a categoria do lote e salvar tudo junto (com escolha entre ir direto para a mesa ou definir início/fim de um por um).
- **Armazenamento 100% offline:** cópia na pasta privada do app (`files/sounds/`) e banco local **SQLite (v3)** com migrações seguras (`ALTER TABLE`) sem apagar seus sons.
- **Regras de reprodução:**
  - Clicar em **outro botão** enquanto um áudio está tocando ou pausado **corta imediatamente o anterior** e inicia o novo do zero (`00:00`).
  - Clicar novamente no **mesmo botão** que está tocando **pausa** o áudio na posição atual.
  - Clicar novamente no botão pausado **retoma** exatamente de onde parou.
- **Editor visual de ondas (Início e Fim):**
  - Abre **automaticamente** ao adicionar um som (do acervo ou do gerenciador de arquivos) ou ao trocar o arquivo de um botão.
  - Mini-mapa superior com onda completa e janela de zoom (navegável por toque/arraste).
  - Editor central com grade, régua de tempo dinâmica, onda simétrica roxa, linhas brancas verticais e abas laterais **`<`** (início) e **`>`** (fim), zoom por pinça até 32x e rolagem horizontal.
  - Barra inferior com 5 botões roxos: **Zoom `-`**, **`|<` Ir ao Início**, **Play/Pause**, **`>` Testar Fim (3s antes do corte)** e **Zoom `+`**.
  - Reprodução precisa (`SEEK_CLOSEST` no Android 8+) e **Loop** respeitando o trecho demarcado.

## Duas Edições do App (Flavors)

| Edição | APK na Landing Page | Tamanho | Conteúdo |
| :--- | :--- | :--- | :--- |
| **`completo`** | `web/downloads/mesa-de-som-completo.apk` | **46.65 MB** | Já vem com **59 áudios** offline no Acervo interno (`41 Toques de Corneta` + `18 Canções`) |
| **`padrao`** | `web/downloads/mesa-de-som-padrao.apk` | **4.82 MB** | Versão limpa e leve sem áudios pré-carregados |

> *Obs.:* Para que o APK completo ficasse leve e compatível com GitHub/Vercel (`< 50 MB`), os 19 áudios maiores que 1 MB foram empacotados em AAC-LC `.m4a` (`48k`) dentro de `app/src/completo/assets/acervo/` mantendo ótima clareza em caixa de som/celular, e os 40 toques curtos foram mantidos em `.mp3` original.

## Deploy da Landing Page na Vercel

A pasta `web/` já está pronta em HTML semântico puro, CSS e JavaScript, com `vercel.json` configurado na raiz:

1. Acesse [vercel.com](https://vercel.com) e importe este repositório do GitHub.
2. Mantenha as configurações padrão — o arquivo `vercel.json` já define `outputDirectory: "web"` e os cabeçalhos de download `application/vnd.android.package-archive` para `/downloads/*.apk`.
3. Clique em **Deploy** e compartilhe o link para qualquer pessoa escolher e baixar o APK (**Versão Completa com 59 Sons** ou **Versão Limpa**).

## Como Compilar Localmente

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testPadraoDebugUnitTest testCompletoDebugUnitTest assemblePadraoRelease assembleCompletoRelease
```

Os APKs gerados ficam em:
- `app\build\outputs\apk\completo\release\app-completo-release.apk`
- `app\build\outputs\apk\padrao\release\app-padrao-release.apk`

## Estrutura do Projeto

- `app/src/main/java/com/mesadesom/app/model/SoundPad.java` — Modelo de dados, categorias e limites de corte.
- `app/src/main/java/com/mesadesom/app/data/PadDatabaseHelper.java` — Banco SQLite v3 com migrações seguras.
- `app/src/main/java/com/mesadesom/app/data/AudioStorageManager.java` — Cópia offline e validação dos áudios do celular.
- `app/src/main/java/com/mesadesom/app/data/AcervoManager.java` — Leitura do catálogo e cópia offline dos 59 áudios do acervo.
- `app/src/main/java/com/mesadesom/app/audio/SoundPlayerManager.java` — Streaming local com `MediaPlayer`, corte preciso (`SEEK_CLOSEST`) e loop no trecho.
- `app/src/main/java/com/mesadesom/app/audio/WaveformExtractor.java` — Extração rápida de ondas com cache em disco.
- `app/src/main/java/com/mesadesom/app/ui/AcervoActivity.java` — Tela de navegação, busca, filtros e prévia do Acervo interno.
- `app/src/main/java/com/mesadesom/app/ui/TrimAudioActivity.java` — Editor visual de início e fim com prévia em tempo real.
- `app/src/main/java/com/mesadesom/app/ui/MainActivity.java` — Mesa de som principal, seletor Acervo/Arquivos, categorias e busca.
- `app/src/completo/assets/acervo/` — 59 áudios pré-empacotados + `catalog.json`.
- `web/` — Landing page semântica para Vercel + APKs em `web/downloads/`.
- `vercel.json` — Configuração de hospedagem e headers de download APK para a Vercel.
