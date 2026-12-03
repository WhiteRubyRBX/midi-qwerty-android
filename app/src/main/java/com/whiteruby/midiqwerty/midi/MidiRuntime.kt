package com.whiteruby.midiqwerty.midi

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object MidiRuntime {
    private val _serviceStatus = MutableStateFlow("Parado")
    val serviceStatus = _serviceStatus.asStateFlow()
    private val _midiStatus = MutableStateFlow("Nenhum piano MIDI detectado")
    val midiStatus = _midiStatus.asStateFlow()
    private val _lastEvent = MutableStateFlow("Aguardando notas")
    val lastEvent = _lastEvent.asStateFlow()

    internal fun service(value: String) { _serviceStatus.value = value }
    internal fun midi(value: String) { _midiStatus.value = value }
    internal fun event(value: String) { _lastEvent.value = value }
}
