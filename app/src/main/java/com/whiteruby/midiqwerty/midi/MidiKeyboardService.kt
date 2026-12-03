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
    private var midiDevice: MidiDevice? = null
    private var midiOutput: MidiOutputPort? = null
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
            MidiRuntime.service("Shizuku conectado")
            connectMidiInput()
        }
        override fun onServiceDisconnected(name: ComponentName) {
            engine?.releaseAll(); injector = null; engine = null
            MidiRuntime.service("Shizuku desconectado")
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
            .setContentText("Recebendo MIDI e enviando teclas")
            .setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(
            41, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        ) else startForeground(41, notification)
        bindInjector()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    private fun bindInjector() {
        if (!Shizuku.pingBinder() ||
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            MidiRuntime.service("Permissão Shizuku necessária"); return
        }
        try {
            Shizuku.bindUserService(userServiceArgs, userServiceConnection)
            userServiceBound = true
        } catch (e: Exception) {
            MidiRuntime.service("Falha no injetor: ${e.javaClass.simpleName}")
        }
    }

    private fun connectMidiInput() {
        val manager = getSystemService(MidiManager::class.java)
        if (manager == null) { MidiRuntime.midi("Serviço MIDI indisponível"); return }
        val candidate = manager.devices.firstOrNull {
            it.type == MidiDeviceInfo.TYPE_USB && it.outputPortCount > 0
        }
        if (candidate == null) { MidiRuntime.midi("Conecte o piano por USB-OTG"); return }
        manager.openDevice(candidate, { device ->
            if (device == null) { MidiRuntime.midi("Falha ao abrir MIDI"); return@openDevice }
            midiDevice = device
            midiOutput = device.openOutputPort(0)
            val port = midiOutput
            if (port == null) MidiRuntime.midi("Saída MIDI indisponível")
            else {
                port.connect(receiver)
                MidiRuntime.midi("Conectado: ${candidate.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "Piano MIDI"}")
                MidiRuntime.service("Conversão ativa")
            }
        }, mainHandler)
    }

    override fun onDestroy() {
        engine?.releaseAll()
        try { midiOutput?.disconnect(receiver); midiOutput?.close(); midiDevice?.close() } catch (_: Exception) {}
        if (userServiceBound && Shizuku.pingBinder()) {
            try { Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true) } catch (_: Exception) {}
        }
        MidiRuntime.service("Parado")
        MidiRuntime.midi("Nenhum piano MIDI detectado")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
