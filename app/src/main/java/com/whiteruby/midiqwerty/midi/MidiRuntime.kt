package com.whiteruby.midiqwerty.midi

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MidiRuntime {
    private val _serviceStatus = MutableStateFlow("Parado")
    val serviceStatus = _serviceStatus.asStateFlow()
    private val _midiStatus = MutableStateFlow("Nenhum piano MIDI detectado")
    val midiStatus = _midiStatus.asStateFlow()
    private val _lastEvent = MutableStateFlow("Aguardando notas")
    val lastEvent = _lastEvent.asStateFlow()

    private val logLock = Any()
    private val logBuffer = StringBuilder()
    private val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val _sessionLog = MutableStateFlow("")
    val sessionLog = _sessionLog.asStateFlow()

    fun log(tag: String, message: String) {
        synchronized(logLock) {
            val timestamp = formatter.format(Date())
            val line = "[$timestamp] [$tag] $message"
            Log.i("MidiQwerty", line)
            logBuffer.append(line).append('\n')
            _sessionLog.value = logBuffer.toString()
        }
    }

    fun error(tag: String, message: String, throwable: Throwable? = null) {
        synchronized(logLock) {
            val timestamp = formatter.format(Date())
            val header = "[$timestamp] [ERROR/$tag] $message"
            Log.e("MidiQwerty", header, throwable)
            logBuffer.append(header).append('\n')
            if (throwable != null) {
                val stack = Log.getStackTraceString(throwable)
                if (stack.isNotBlank()) logBuffer.append(stack).append('\n')
            }
            _sessionLog.value = logBuffer.toString()
        }
    }

    fun clearLog() {
        synchronized(logLock) {
            logBuffer.clear()
            log("LOG", "Registro da sessão limpo pelo usuário")
        }
    }

    internal fun service(value: String) {
        _serviceStatus.value = value
        log("SERVICE", value)
    }

    internal fun midi(value: String) {
        _midiStatus.value = value
        log("MIDI", value)
    }

    internal fun event(value: String) {
        _lastEvent.value = value
        log("MIDI_EVENT", value)
    }
}
