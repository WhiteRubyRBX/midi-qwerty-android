# midi-qwerty :3

Aplicativo Android nativo em Kotlin para converter notas MIDI recebidas por USB-OTG em eventos de teclado QWERTY globais.

## Estado atual

- Entrada MIDI pelo Android MIDI API.
- Conversão de Note On / Note Off e sustain (CC64).
- Mapeamento configurável pela nota MIDI inicial.
- Injeção de eventos de teclado via Shizuku UserService.
- Interface nativa Jetpack Compose + Material 3.
- Build de APK debug pelo GitHub Actions.

> Protótipo em desenvolvimento. A injeção de teclas depende da versão do Android/HyperOS, das permissões concedidas pelo Shizuku-Next e das restrições do aplicativo de destino. Ainda precisa ser validada no dispositivo real e no Roblox.

## Como testar

1. Conecte o piano MIDI ao Android com um adaptador USB-OTG.
2. Instale e inicie o Shizuku-Next com depuração sem fio.
3. Abra o midi-qwerty e conceda a permissão solicitada.
4. Ajuste a nota MIDI inicial para a região do teclado desejada.
5. Toque em **Iniciar** e teste primeiro em um campo de texto simples.

## Build

O workflow `.github/workflows/android.yml` compila `app-debug.apk` em cada push na branch `main` e também pode ser iniciado manualmente pela aba Actions.

## Stack

- Kotlin
- Jetpack Compose / Material 3
- Android MIDI API
- Shizuku API

## Launcher icon

The Android launcher icon uses the paw photo supplied for this project. The image is stored in `app/src/main/res/` and is included in the APK at build time.

## MIDI mapping reference

The 88-note QWERTY layout, velocity buckets, and sustain behavior are ported from the public reference project [ArijanJ/miditoqwerty](https://github.com/ArijanJ/miditoqwerty), adapted to Android KeyEvents and Shizuku. USB discovery is restricted to USB MIDI devices so the app does not accidentally bind to an unrelated virtual/Bluetooth MIDI endpoint.
