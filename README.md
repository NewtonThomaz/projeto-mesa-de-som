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
- **Personalização por botão** (ícone `⋮` ou toque longo): renomear, escolher cor (8 cores), ajustar volume individual (0%–100%), ativar/desativar **Loop**, trocar o áudio vinculado ou excluir o botão (removendo também a cópia offline).

## Estrutura do Projeto

- `app/src/main/java/com/mesadesom/app/model/SoundPad.java` — Modelo de dados e paleta de cores.
- `app/src/main/java/com/mesadesom/app/data/PadDatabaseHelper.java` — Persistência local em SQLite.
- `app/src/main/java/com/mesadesom/app/data/AudioStorageManager.java` — Cópia offline, validação e leitura de duração dos áudios.
- `app/src/main/java/com/mesadesom/app/audio/PlaybackDecisionEngine.java` — Regras puras de pausa, retomada e corte do áudio anterior.
- `app/src/main/java/com/mesadesom/app/audio/SoundPlayerManager.java` — Streaming local com `MediaPlayer`, foco de áudio e atualização de progresso.
- `app/src/main/java/com/mesadesom/app/ui/SoundPadAdapter.java` — Grade de pads com atualização eficiente sem piscar.
- `app/src/main/java/com/mesadesom/app/ui/MainActivity.java` — Tela principal, seletor de arquivos, barra inferior e diálogo de edição.
- `app/src/main/res/layout/` — Interfaces XML (`activity_main.xml`, `item_sound_pad.xml`, `dialog_edit_pad.xml`).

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
