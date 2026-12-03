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
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService
import rikka.shizuku.Shizuku

class MidiKeyboardService : Service() {
    private val channelId = "midi_qwerty_running"
    private val mainHandler = Handler(Looper.getMainLooper())
    private var midiManager: MidiManager? = null
    private var midiDevice: MidiDevice? = null
    private var midiOutput: MidiOutputPort? = null
    private var openingDeviceId: Int? = null
    private var injector: IKeyInjectorService? = null
    private var engine: MidiKeyEngine? = null
    private var userServiceBound = false

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(this, KeyboardInjectionUserService::class.java))
            .daemon(false).tag("midi-qwerty-key-injector").version(1)
    }

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            injector = IKeyInjectorService.Stub.asInterface(binder)
            engine = MidiKeyEngine(
                injector = { injector },
                baseNote = { getSharedPreferences("midi-qwerty", MODE_PRIVATE).getInt("base_note", 48) }
            )
            MidiRuntime.service("Shizuku conectado · conversão pronta")
        }

        override fun onServiceDisconnected(name: ComponentName) {
            engine?.releaseAll()
            injector = null
            engine = null
            userServiceBound = false
            MidiRuntime.service("Shizuku desconectado")
        }
    }

    private val midiDeviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(info: MidiDeviceInfo) {
            if (info.type == MidiDeviceInfo.TYPE_USB) {
                MidiRuntime.midi("Piano USB detectado. Abrindo conexão…")
                connectMidiInput()
            }
        }

        override fun onDeviceRemoved(info: MidiDeviceInfo) {
            if (midiDevice?.info?.id == info.id || openingDeviceId == info.id) {
                closeMidiConnection()
                MidiRuntime.midi("Piano desconectado")
                connectMidiInput()
            }
        }
    }

    private val receiver = object : MidiReceiver() {
        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            parser.feed(msg, offset, count)
        }
    }

    private val parser = MidiParser { status, data1, data2 ->
        when (status and 0xF0) {
            0x90 -> engine?.noteOn(data1, data2)
            0x80 -> engine?.noteOff(data1)
            0xB0 -> if (data1 == 64) engine?.setSustain(data2)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(
            channelId, "MIDI para QWERTY", NotificationManager.IMPORTANCE_LOW
        ))
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("midi-qwerty :3")
            .setContentText("Procurando piano MIDI conectado")
            .setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(
            41, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        ) else startForeground(41, notification)

        // MIDI discovery must not depend on Shizuku being available.
        midiManager = getSystemService(MidiManager::class.java)
        midiManager?.registerDeviceCallback(midiDeviceCallback, mainHandler)
        connectMidiInput()
        bindInjector()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Allows a later tap on Start to retry Shizuku binding without restarting the service.
        bindInjector()
        if (midiDevice == null) connectMidiInput()
        return START_STICKY
    }

    private fun bindInjector() {
        if (userServiceBound || injector != null) return
        if (!Shizuku.pingBinder() ||
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            MidiRuntime.service("Piano pode ser detectado; Shizuku é necessário para enviar teclas")
            return
        }
        try {
            Shizuku.bindUserService(userServiceArgs, userServiceConnection)
            userServiceBound = true
            MidiRuntime.service("Conectando ao Shizuku…")
        } catch (e: Exception) {
            MidiRuntime.service("Falha no injetor: ${e.javaClass.simpleName}")
        }
    }

    private fun connectMidiInput() {
        val manager = midiManager ?: run {
            MidiRuntime.midi("Serviço MIDI indisponível neste Android")
            return
        }
        if (midiDevice != null || openingDeviceId != null) return

        val candidates = manager.devices.filter {
            it.type == MidiDeviceInfo.TYPE_USB && it.outputPortCount > 0
        }
        if (candidates.isEmpty()) {
            MidiRuntime.midi("Nenhum piano USB MIDI encontrado. Conecte o piano via USB-OTG.")
            return
        }

        openNextCandidate(candidates, 0)
    }

    private fun openNextCandidate(candidates: List<MidiDeviceInfo>, index: Int) {
        if (index >= candidates.size) {
            openingDeviceId = null
            MidiRuntime.midi("Não foi possível abrir a entrada MIDI. Reconecte o cabo USB-OTG.")
            return
        }
        val candidate = candidates[index]
        openingDeviceId = candidate.id
        managerOpen(candidate) { device ->
            if (device == null) {
                openingDeviceId = null
                openNextCandidate(candidates, index + 1)
                return@managerOpen
            }
            val port = device.openOutputPort(0)
            if (port == null) {
                device.close()
                openingDeviceId = null
                openNextCandidate(candidates, index + 1)
                return@managerOpen
            }
            midiDevice = device
            midiOutput = port
            openingDeviceId = null
            port.connect(receiver)
            val name = candidate.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "Piano MIDI"
            MidiRuntime.midi("Conectado: $name")
            MidiRuntime.service(if (injector != null) "Conversão ativa" else "Piano conectado · aguardando Shizuku")
        }
    }

    private fun managerOpen(info: MidiDeviceInfo, callback: (MidiDevice?) -> Unit) {
        midiManager?.openDevice(info, callback, mainHandler) ?: callback(null)
    }

    private fun closeMidiConnection() {
        engine?.releaseAll()
        try {
            midiOutput?.disconnect(receiver)
            midiOutput?.close()
            midiDevice?.close()
        } catch (_: Exception) {
        }
        midiOutput = null
        midiDevice = null
        openingDeviceId = null
    }

    override fun onDestroy() {
        engine?.releaseAll()
        closeMidiConnection()
        midiManager?.unregisterDeviceCallback(midiDeviceCallback)
        if (userServiceBound && Shizuku.pingBinder()) {
            try { Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true) } catch (_: Exception) {}
        }
        userServiceBound = false
        MidiRuntime.service("Parado")
        MidiRuntime.midi("Nenhum piano MIDI detectado")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
