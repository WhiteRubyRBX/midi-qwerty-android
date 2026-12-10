package com.whiteruby.midiqwerty.midi

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MidiRuntime {
    private const val MAX_LOG_CHARS = 160_000
    private const val TRIMMED_LOG_CHARS = 120_000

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
            appendLine(line)
            Log.i("MidiQwerty", line)
            publishLog()
        }
    }

    fun error(tag: String, message: String, throwable: Throwable? = null) {
        synchronized(logLock) {
            val timestamp = formatter.format(Date())
            val header = "[$timestamp] [ERROR/$tag] $message"
            appendLine(header)
            Log.e("MidiQwerty", header, throwable)
            if (throwable != null) {
                Log.getStackTraceString(throwable)
                    .lineSequence()
                    .filter(String::isNotBlank)
                    .forEach(::appendLine)
            }
            publishLog()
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

    private fun appendLine(line: String) {
        logBuffer.append(line).append('\n')
        if (logBuffer.length > MAX_LOG_CHARS) {
            val firstCompleteLine = logBuffer.indexOf("\n", logBuffer.length - TRIMMED_LOG_CHARS)
            val removeUntil = if (firstCompleteLine >= 0) firstCompleteLine + 1
            else logBuffer.length - TRIMMED_LOG_CHARS
            logBuffer.delete(0, removeUntil)
        }
    }

    private fun publishLog() {
        _sessionLog.value = logBuffer.toString()
    }
}