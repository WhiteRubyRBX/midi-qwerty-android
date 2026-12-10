package com.whiteruby.midiqwerty.midi

import android.os.SystemClock
import android.view.KeyEvent
import com.whiteruby.midiqwerty.injection.KeyboardInjector

/**
 * Converts MIDI Note On/Off into held keyboard events.
 * Overlapping notes sharing a QWERTY key are reference-counted.
 */
class MidiKeyEngine(
    private val injector: () -> KeyboardInjector?,
    private val targetUid: () -> Int
) {
    private val activeNotes = mutableMapOf<Int, KeySpec>()
    private val keyRefCounts = mutableMapOf<Int, Int>()
    private val sustainedNotes = mutableSetOf<Int>()
    private var sustain = false
    private var lastVelocity = -1

    @Synchronized
    fun noteOn(note: Int, velocity: Int) {
        if (velocity <= 0) {
            noteOff(note)
            return
        }

        // A repeated pitch is a retrigger. Release the previous instance,
        // including one whose Note Off was deferred by sustain.
        activeNotes.remove(note)?.let { previous ->
            sustainedNotes.remove(note)
            releaseSpec(previous)
        }

        val spec = KeyMapping.forMidiNote(note)
        if (spec == null) {
            MidiRuntime.event("Nota MIDI $note fora do mapa (21–108)")
            return
        }

        val output = injector()
        if (output == null || !output.isAlive()) {
            MidiRuntime.service("Nota MIDI $note recebida, mas o injetor Shizuku não está disponível")
            return
        }

        val uid = targetUid()
        if (lastVelocity != velocity && sendVelocity(output, velocity, uid)) {
            lastVelocity = velocity
        }

        val modifier = spec.modifierKeyCode
        val modifierMeta = when (modifier) {
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> KeyEvent.META_SHIFT_ON
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> KeyEvent.META_CTRL_ON
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> KeyEvent.META_ALT_ON
            else -> 0
        }

        var modifierPressed = false
        try {
            if (modifier != null) {
                check(output.injectKey(modifier, true, modifierMeta, SystemClock.uptimeMillis(), uid)) {
                    "modifier down recusado"
                }
                modifierPressed = true
            }

            val count = keyRefCounts[spec.keyCode] ?: 0
            if (count == 0) {
                check(output.injectKey(spec.keyCode, true, modifierMeta, SystemClock.uptimeMillis(), uid)) {
                    "key down recusado"
                }
            }

            activeNotes[note] = spec
            keyRefCounts[spec.keyCode] = count + 1
            MidiRuntime.event("Note On $note → ${spec.label} DOWN · UID $uid")
        } catch (e: Exception) {
            MidiRuntime.service("Falha Note On $note: ${e.cause?.message ?: e.message}")
        } finally {
            if (modifierPressed && modifier != null) {
                runCatching {
                    output.injectKey(modifier, false, 0, SystemClock.uptimeMillis(), uid)
                }.onFailure {
                    MidiRuntime.service("Falha ao liberar modificador ${spec.label}: ${it.message}")
                }
            }
        }
    }

    @Synchronized
    fun noteOff(note: Int) {
        val spec = activeNotes[note] ?: return
        if (sustain) {
            sustainedNotes.add(note)
            return
        }
        activeNotes.remove(note)
        sustainedNotes.remove(note)
        releaseSpec(spec)
    }

    @Synchronized
    fun setSustain(value: Int) {
        val down = value >= 64
        if (sustain == down) return

        sustain = down
        if (!down) {
            val pending = sustainedNotes.toList()
            sustainedNotes.clear()
            pending.forEach { pitch ->
                activeNotes.remove(pitch)?.let(::releaseSpec)
            }
        }
        MidiRuntime.event(if (down) "Sustain MIDI ativado" else "Sustain MIDI liberado")
    }

    @Synchronized
    fun releaseAll() {
        runCatching { injector()?.releaseAll(targetUid()) }
            .onFailure { MidiRuntime.service("Falha ao liberar todas as teclas: ${it.message}") }
        activeNotes.clear()
        keyRefCounts.clear()
        sustainedNotes.clear()
        sustain = false
        lastVelocity = -1
    }

    private fun releaseSpec(spec: KeySpec) {
        val remaining = (keyRefCounts[spec.keyCode] ?: 1) - 1
        if (remaining > 0) {
            keyRefCounts[spec.keyCode] = remaining
            return
        }

        // Clear local state even if Shizuku disappeared, or a stale count can
        // leave future notes permanently held after the service reconnects.
        keyRefCounts.remove(spec.keyCode)
        val output = injector()
        if (output == null || !output.isAlive()) {
            MidiRuntime.service("Note Off ${spec.label}: injetor indisponível; estado local liberado")
            return
        }

        runCatching {
            check(output.injectKey(spec.keyCode, false, 0, SystemClock.uptimeMillis(), targetUid())) {
                "key up recusado"
            }
            MidiRuntime.event("Note Off → ${spec.label} UP")
        }.onFailure {
            MidiRuntime.service("Falha Note Off ${spec.label}: ${it.message}")
        }
    }

    private fun sendVelocity(output: KeyboardInjector, velocity: Int, uid: Int): Boolean {
        val spec = KeyMapping.forVelocity(velocity) ?: return false
        val modifier = KeyEvent.KEYCODE_ALT_LEFT
        val meta = KeyEvent.META_ALT_ON
        var modifierPressed = false
        try {
            check(output.injectKey(modifier, true, meta, SystemClock.uptimeMillis(), uid)) {
                "Alt down recusado"
            }
            modifierPressed = true
            check(output.injectKey(spec.keyCode, true, meta, SystemClock.uptimeMillis(), uid)) {
                "velocity down recusado"
            }
            check(output.injectKey(spec.keyCode, false, meta, SystemClock.uptimeMillis(), uid)) {
                "velocity up recusado"
            }
        } catch (e: Exception) {
            MidiRuntime.service("Velocity $velocity não enviada: ${e.cause?.message ?: e.message}")
            return false
        } finally {
            if (modifierPressed) {
                runCatching {
                    output.injectKey(modifier, false, 0, SystemClock.uptimeMillis(), uid)
                }
            }
        }
        return true
    }
}