package com.whiteruby.midiqwerty.midi

import com.whiteruby.midiqwerty.ipc.IKeyInjectorService

class MidiKeyEngine(
    private val injector: () -> IKeyInjectorService?,
    private val baseNote: () -> Int
) {
    private val activeNotes = mutableMapOf<Int, KeySpec>()
    private val heldCounts = mutableMapOf<KeySpec, Int>()
    private val sustainedNotes = mutableSetOf<Int>()
    private var sustain = false

    @Synchronized fun noteOn(note: Int, velocity: Int) {
        if (velocity <= 0) { noteOff(note); return }
        releaseNoteNow(note)
        val spec = KeyMapping.forMidiNote(note, baseNote()) ?: return
        activeNotes[note] = spec
        val count = heldCounts[spec] ?: 0
        heldCounts[spec] = count + 1
        if (count == 0) send(spec, true)
        MidiRuntime.event("Nota $note pressionada · ${spec.label}")
    }

    @Synchronized fun noteOff(note: Int) {
        if (!activeNotes.containsKey(note)) return
        if (sustain) sustainedNotes.add(note) else releaseNoteNow(note)
    }

    @Synchronized fun setSustain(value: Int) {
        val enabled = value >= 64
        if (sustain && !enabled) {
            sustainedNotes.toList().forEach(::releaseNoteNow)
            sustainedNotes.clear()
        }
        sustain = enabled
        MidiRuntime.event(if (enabled) "Sustain ligado" else "Sustain desligado")
    }

    @Synchronized fun releaseAll() {
        heldCounts.keys.toList().forEach { send(it, false) }
        activeNotes.clear(); heldCounts.clear(); sustainedNotes.clear(); sustain = false
    }

    private fun releaseNoteNow(note: Int) {
        val spec = activeNotes.remove(note) ?: return
        sustainedNotes.remove(note)
        val count = (heldCounts[spec] ?: 1) - 1
        if (count <= 0) { heldCounts.remove(spec); send(spec, false) }
        else heldCounts[spec] = count
        MidiRuntime.event("Nota $note solta · ${spec.label}")
    }

    private fun send(spec: KeySpec, down: Boolean) {
        try {
            injector()?.injectKey(spec.keyCode, down, spec.metaState, android.os.SystemClock.uptimeMillis())
        } catch (_: Exception) {
            MidiRuntime.service("Falha ao injetar tecla. Verifique o Shizuku.")
        }
    }
}
