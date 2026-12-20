# Mesa de Som (Android Nativo em Java)

Aplicativo Android nativo desenvolvido em **Java** com interface gráfica **Material Design 3** (tema escuro de estúdio), projetado especialmente para tocar **vários áudios longos (mais de 1 minuto cada)** de forma rápida e **100% offline**.

## Funcionalidades

- **Importação pelo gerenciador de arquivos do celular:** selecione um ou vários arquivos de áudio de uma só vez (MP3, WAV, M4A, OGG, AAC, FLAC, entre outros).
- **Armazenamento 100% offline:** cada áudio importado é copiado para a pasta privada do app (`files/sounds/`) e salvo em um banco local **SQLite**, sem depender de internet nem estourar a memória RAM.
- **Regras de reprodução:**
  - Clicar em **outro botão** enquanto um áudio está tocando ou pausado **corta imediatamente o anterior** e inicia o novo do zero (`00:00`).
  - Clicar novamente no **mesmo botão** que está tocando **pausa** o áudio na posição atual.
  - Clicar novamente no botão pausado **retoma** exatamente de onde parou.
- **Controles para áudios longos (> 1 minuto):**
  - Barra de progresso e contador de tempo direto em cada botão (pad).
  - Barra inferior **Tocando Agora** com barra deslizável (`SeekBar`) para avançar/voltar no áudio, botão **Reiniciar (`00:00`)**, **Play/Pause** e **Parar**.
- **Personalização por botão** (ícone `⋮` ou toque longo): renomear, escolher cor (8 cores), ajustar volume individual (0%–100%), ativar/desativar **Loop**, **definir início e fim do áudio**, trocar o áudio vinculado ou excluir o botão (removendo também a cópia offline).
- **Editor visual de ondas (Início e Fim):**
  - Mini-mapa superior com a onda completa e janela de zoom (navegável por toque/arraste).
  - Editor central com grade, régua de tempo dinâmica, onda simétrica roxa, linhas brancas verticais e abas laterais arrastáveis **`<`** (início) e **`>`** (fim), zoom por pinça e rolagem horizontal.
  - Barra inferior com 5 botões roxos: **Zoom `-`**, **`|<` Ir ao Início**, **Play/Pause**, **`>` Testar Fim (3s antes do corte)** e **Zoom `+`**.
  - Reprodução não-destrutiva e precisa na mesa de som (`SEEK_CLOSEST` + loop respeitando o trecho selecionado).

## Estrutura do Projeto

- `app/src/main/java/com/mesadesom/app/model/SoundPad.java` — Modelo de dados, paleta de cores e cálculo de limites de corte.
- `app/src/main/java/com/mesadesom/app/data/PadDatabaseHelper.java` — Persistência local em SQLite (v2 com migração segura preservando dados).
- `app/src/main/java/com/mesadesom/app/data/AudioStorageManager.java` — Cópia offline, validação e leitura de duração dos áudios.
- `app/src/main/java/com/mesadesom/app/audio/PlaybackDecisionEngine.java` — Regras puras de pausa, retomada e corte do áudio anterior.
- `app/src/main/java/com/mesadesom/app/audio/SoundPlayerManager.java` — Streaming local com `MediaPlayer`, corte preciso (`SEEK_CLOSEST`) e loop no trecho selecionado.
- `app/src/main/java/com/mesadesom/app/audio/WaveformExtractor.java` — Extração rápida de picos de onda via `MediaExtractor`/`MediaCodec` com cache em disco.
- `app/src/main/java/com/mesadesom/app/ui/view/WaveformOverviewView.java` — Mini-mapa superior da onda completa.
- `app/src/main/java/com/mesadesom/app/ui/view/WaveformTrimmerView.java` — Editor de onda com zoom, grade, régua e alças `<` e `>`.
- `app/src/main/java/com/mesadesom/app/ui/TrimAudioActivity.java` — Tela dedicada para definir início e fim com prévia em tempo real.
- `app/src/main/java/com/mesadesom/app/ui/SoundPadAdapter.java` — Grade de pads com ícone de tesoura e atualização eficiente sem piscar.
- `app/src/main/java/com/mesadesom/app/ui/MainActivity.java` — Tela principal, importação de múltiplos arquivos, barra inferior e diálogo de edição.
- `app/src/main/res/layout/` — Interfaces XML (`activity_main.xml`, `activity_trim_audio.xml`, `item_sound_pad.xml`, `dialog_edit_pad.xml`).

## Como Gerar o APK e Instalar no Celular

### Pelo terminal (Windows PowerShell)
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest assembleDebug
```

O APK será gerado em:
```text
app\build\outputs\apk\debug\app-debug.apk
```

### Para instalar no celular
1. Copie o arquivo `app-debug.apk` para o celular e toque nele para instalar (permitindo fontes desconhecidas se solicitado), **ou**
2. Conecte o celular com **Depuração USB** ativada e execute:
   ```powershell
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```

Você também pode abrir esta pasta diretamente no **Android Studio** para editar, depurar e rodar no emulador.
