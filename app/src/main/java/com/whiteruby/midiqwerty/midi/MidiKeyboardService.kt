package com.whiteruby.midiqwerty.midi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.usb.UsbManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService
import com.whiteruby.midiqwerty.injection.KeyboardInjector
import com.whiteruby.midiqwerty.injection.ShizukuKeyboardInjector
import rikka.shizuku.Shizuku

class MidiKeyboardService : Service() {
    private val channelId = "midi_qwerty_running"
    private val handler = Handler(Looper.getMainLooper())
    private var manager: MidiManager? = null
    private var device: MidiDevice? = null
    private var output: MidiOutputPort? = null
    private var openingId: Int? = null
    private var openingAt = 0L
    private var openingToken = 0L
    private var injector: KeyboardInjector? = null
    // "bound" means a bind request is outstanding, not that the remote service is ready.
    private var bound = false
    private var retryBindAt = 0L
    private val bindTimeout = Runnable {
        if (bound && injector == null) {
            bound = false
            retryBindAt = SystemClock.elapsedRealtime() + 5_000L
            MidiRuntime.service("Timeout iniciando o injetor Shizuku · tentando novamente")
        }
    }
    private var running = false
    private var lastSummary = ""
    private val robloxUid: Int by lazy {
        try { packageManager.getApplicationInfo("com.roblox.client", 0).uid }
        catch (_: Exception) { -1 }
    }
    private val keyEngine = MidiKeyEngine({ injector }, { robloxUid })
    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        handler.post {
            // Sticky delivery also happens on the first start. Do not duplicate
            // a bind that onCreate may already have requested.
            if (running && injector == null && !bound) {
                retryBindAt = 0L
                MidiRuntime.service("Shizuku disponível · iniciando/reconectando o injetor")
                bindInjector()
            }
        }
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        handler.post {
            keyEngine.releaseAll()
            injector = null
            bound = false
            retryBindAt = SystemClock.elapsedRealtime() + 1_000L
            MidiRuntime.service("Servidor Shizuku caiu · aguardando reinicialização")
        }
    }

    private val userArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(this, KeyboardInjectionUserService::class.java))
            .daemon(true).tag("midi-qwerty-injector").processNameSuffix("midi_qwerty_injector").version(12)
    }
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            handler.removeCallbacks(bindTimeout)
            try {
                if (!binder.isBinderAlive) error("Binder remoto já está encerrado")
                val remote = IKeyInjectorService.Stub.asInterface(binder)
                    ?: error("Binder incompatível com IKeyInjectorService")
                val uid = remote.processUid
                injector = ShizukuKeyboardInjector(remote)
                bound = true
                retryBindAt = 0L
                MidiRuntime.service(if (uid == 0 || uid == 2000)
                    "Shizuku conectado · injetor iniciado (UID $uid)"
                else "Injetor conectado, mas UID inesperado: $uid")
            } catch (e: Exception) {
                injector = null
                bound = false
                retryBindAt = SystemClock.elapsedRealtime() + 5_000L
                MidiRuntime.service("Injetor iniciou, mas falhou na verificação: ${e.cause?.message ?: e.message}")
            }
        }
        override fun onServiceDisconnected(name: ComponentName) {
            handler.removeCallbacks(bindTimeout)
            keyEngine.releaseAll(); injector = null; bound = false
            retryBindAt = SystemClock.elapsedRealtime() + 1_000L
            MidiRuntime.service("Injetor Shizuku desconectado · reconectando")
        }
        override fun onBindingDied(name: ComponentName) {
            handler.removeCallbacks(bindTimeout)
            keyEngine.releaseAll(); injector = null; bound = false
            retryBindAt = SystemClock.elapsedRealtime() + 3_000L
            MidiRuntime.service("Vínculo Shizuku morreu · tentando reiniciar")
        }
        override fun onNullBinding(name: ComponentName) {
            handler.removeCallbacks(bindTimeout)
            injector = null; bound = false
            retryBindAt = SystemClock.elapsedRealtime() + 5_000L
            MidiRuntime.service("Shizuku retornou conexão vazia para o injetor")
        }
    }
    private val callback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(info: MidiDeviceInfo) {
            MidiRuntime.midi("MIDI anunciado: " + name(info) + " · verificando porta")
            scan()
        }
        override fun onDeviceRemoved(info: MidiDeviceInfo) {
            if (device?.info?.id == info.id || openingId == info.id) {
                closeMidi()
                MidiRuntime.midi("Piano desconectado · procurando novamente")
            }
            scan()
        }
    }
    private val scanLoop = object : Runnable {
        override fun run() {
            if (!running) return
            val currentInjector = injector
            if (currentInjector != null && !currentInjector.isAlive()) {
                keyEngine.releaseAll()
                injector = null
                bound = false
                retryBindAt = SystemClock.elapsedRealtime() + 1_000L
                MidiRuntime.service("Conexão do injetor perdida · reconectando")
            }
            bindInjector()
            scan()
            handler.postDelayed(this, 1_000L)
        }
    }
    private val receiver = object : MidiReceiver() {
        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            parser.feed(msg, offset, count)
        }
    }
    private val parser = MidiParser { status, d1, d2 ->
        when (status and 0xF0) {
            0x90 -> {
                MidiRuntime.event("MIDI RX · Note On · nota $d1 · velocity $d2")
                keyEngine.noteOn(d1, d2)
            }
            0x80 -> {
                MidiRuntime.event("MIDI RX · Note Off · nota $d1")
                keyEngine.noteOff(d1)
            }
            0xB0 -> if (d1 == 64) {
                MidiRuntime.event("MIDI RX · Sustain CC64 · valor $d2")
                keyEngine.setSustain(d2)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        MidiRuntime.log("ENV", "Inicializando serviço · Android SDK=${Build.VERSION.SDK_INT} · fabricante=${Build.MANUFACTURER} · modelo=${Build.MODEL} · pacote=$packageName")
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channelId, "MIDI para QWERTY", NotificationManager.IMPORTANCE_LOW)
        )
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("midi-qwerty :3")
            .setContentText("Procurando piano MIDI a cada segundo")
            .setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).build()
        when {
            Build.VERSION.SDK_INT >= 34 -> startForeground(
                41, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
            Build.VERSION.SDK_INT >= 29 -> startForeground(
                41, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
            else -> startForeground(41, notification)
        }
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener, handler)
        Shizuku.addBinderDeadListener(binderDeadListener, handler)
        manager = getSystemService(MidiManager::class.java)
        manager?.registerDeviceCallback(callback, handler)
        bindInjector()
        scan()
        handler.postDelayed(scanLoop, 1_000L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_RUN_UINPUT_DIAGNOSTIC) {
            runUinputDiagnostic()
            return START_STICKY
        }
        bindInjector(); scan(); return START_STICKY
    }

    private fun runUinputDiagnostic() {
        val current = injector
        if (current == null || !current.isAlive()) {
            MidiRuntime.error("UINPUT", "Diagnóstico não executado: injetor Shizuku indisponível")
            bindInjector()
            return
        }
        try {
            MidiRuntime.log("UINPUT", "Iniciando diagnóstico remoto no UID do Shizuku")
            val report = current.runUinputDiagnostics()
            MidiRuntime.log("UINPUT_DIAGNOSTIC", report)
            MidiRuntime.service("Diagnóstico UINPUT concluído · copie o log completo")
        } catch (e: Exception) {
            MidiRuntime.error("UINPUT", "Falha ao executar diagnóstico remoto", e)
            MidiRuntime.service("Falha no diagnóstico UINPUT · consulte o log")
        }
    }

    companion object {
        const val ACTION_RUN_UINPUT_DIAGNOSTIC = "com.whiteruby.midiqwerty.RUN_UINPUT_DIAGNOSTIC"
    }

    private fun bindInjector() {
        if (bound || injector != null) return
        if (SystemClock.elapsedRealtime() < retryBindAt) return
        MidiRuntime.log("SHIZUKU", "Verificando Binder e permissão do aplicativo")
        if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            MidiRuntime.service("Busca MIDI ativa · conceda Shizuku para enviar QWERTY"); return
        }
        try {
            bound = true
            MidiRuntime.service("Solicitando inicialização do injetor Shizuku…")
            MidiRuntime.log("SHIZUKU", "Solicitando UserService versão 12")
            Shizuku.bindUserService(userArgs, connection)
            handler.removeCallbacks(bindTimeout)
            handler.postDelayed(bindTimeout, 15_000L)
        } catch (e: Exception) {
            bound = false
            retryBindAt = SystemClock.elapsedRealtime() + 5_000L
            MidiRuntime.error("SHIZUKU_BIND", "Falha ao solicitar injetor", e)
            MidiRuntime.service("Falha ao solicitar injetor: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    // Polling every 1000 ms is deliberate: some USB-MIDI devices miss device callbacks.
    private fun scan() {
        if (!running || device != null) return
        val midi = manager ?: run { MidiRuntime.midi("Serviço MIDI do Android indisponível"); return }
        if (openingId != null) {
            if (SystemClock.elapsedRealtime() - openingAt < 5_000L) return
            openingToken++
            openingId = null; openingAt = 0L
            MidiRuntime.midi("Timeout abrindo MIDI · nova tentativa")
        }
        val allDevices = midi.devices
        MidiRuntime.log("MIDI_SCAN", "Dispositivos MIDI listados pelo Android: ${allDevices.size}")
        val devices = allDevices.filter { it.type == MidiDeviceInfo.TYPE_USB && it.outputPortCount > 0 }
        if (devices.isEmpty()) {
            val usb = getSystemService(UsbManager::class.java)?.deviceList?.values.orEmpty()
            val raw = usb.joinToString { it.deviceName + " (VID " + it.vendorId.toString(16) + " / PID " + it.productId.toString(16) + ")" }
            val status = if (raw.isNotBlank()) "USB detectado, mas sem porta MIDI Android: " + raw
                else "Nenhum MIDI/USB detectado · confira cabo OTG e alimentação do piano"
            if (status != lastSummary) { MidiRuntime.midi(status); lastSummary = status }
            return
        }
        val summary = devices.joinToString { name(it) + " · " + it.outputPortCount + " porta(s)" }
        if (summary != lastSummary) { MidiRuntime.midi("MIDI encontrado: " + summary + " · abrindo"); lastSummary = summary }
        openNext(devices, 0)
    }

    private fun openNext(devices: List<MidiDeviceInfo>, index: Int) {
        if (!running || device != null) return
        if (index >= devices.size) {
            openingId = null; openingAt = 0L
            MidiRuntime.midi("Dispositivo listado, mas não abriu · nova tentativa em 1 s")
            return
        }
        val info = devices[index]
        val token = ++openingToken
        openingId = info.id; openingAt = SystemClock.elapsedRealtime()
        manager?.openDevice(info, { opened ->
            if (!running || openingToken != token || openingId != info.id) {
                opened?.close()
                return@openDevice
            }
            if (opened == null) {
                openingId = null; openingAt = 0L; openNext(devices, index + 1); return@openDevice
            }
            val port = try { opened.openOutputPort(0) } catch (_: Exception) { null }
            if (port == null) {
                opened.close(); openingId = null; openingAt = 0L
                openNext(devices, index + 1); return@openDevice
            }
            try {
                port.connect(receiver)
                device = opened; output = port; openingId = null; openingAt = 0L
                MidiRuntime.midi("CONECTADO · " + name(info) + " · porta MIDI 1")
                MidiRuntime.service(if (injector != null) "Piano conectado · Shizuku ativo" else "Piano conectado · aguardando Shizuku")
                lastSummary = name(info)
            } catch (e: Exception) {
                port.close(); opened.close(); openingToken++; openingId = null; openingAt = 0L
                MidiRuntime.error("MIDI_PORT", "Erro ao conectar à porta MIDI", e)
                MidiRuntime.midi("Erro na porta MIDI: " + e.javaClass.simpleName)
            }
        }, handler)
    }

    private fun name(info: MidiDeviceInfo): String =
        info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI " + info.id

    private fun closeMidi() {
        keyEngine.releaseAll()
        try { output?.disconnect(receiver) } catch (_: Exception) {}
        try { output?.close() } catch (_: Exception) {}
        try { device?.close() } catch (_: Exception) {}
        output = null; device = null; openingToken++; openingId = null; openingAt = 0L
    }

    override fun onDestroy() {
        running = false; handler.removeCallbacks(scanLoop); handler.removeCallbacks(bindTimeout); closeMidi()
        manager?.unregisterDeviceCallback(callback)
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        if (bound && Shizuku.pingBinder()) {
            try { Shizuku.unbindUserService(userArgs, connection, true) } catch (_: Exception) {}
        }
        bound = false; keyEngine.releaseAll(); MidiRuntime.service("Parado"); MidiRuntime.midi("Busca MIDI parada")
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
