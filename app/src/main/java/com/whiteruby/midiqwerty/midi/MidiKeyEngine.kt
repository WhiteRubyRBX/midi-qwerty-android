package com.whiteruby.midiqwerty.midi

import android.os.SystemClock
import android.view.KeyEvent
import com.whiteruby.midiqwerty.injection.KeyboardInjector

/**
 * Converts MIDI Note On/Off into held keyboard events.
 * Repeated notes, sustain and shared modifiers keep explicit reference counts.
 */
class MidiKeyEngine(
    private val injector: () -> KeyboardInjector?,
    private val targetUid: () -> Int
) {
    private val activeNotes = mutableMapOf<Int, KeySpec>()
    private val sustainedNotes = mutableSetOf<Int>()
    private val held = mutableMapOf<KeySpec, Int>()
    private val modifiers = ModifierManager(::inject)
    private var sustain = false
    private var sustainSpaceHeld = false
    private var lastVelocity = -1

    @Synchronized
    fun noteOn(note: Int, velocity: Int) {
        if (velocity <= 0) {
            noteOff(note)
            return
        }

        // Retriggering the same pitch must release its previous instance even
        // while sustain is down, otherwise the old instance masks the new one.
        releaseNote(note, force = true)

        val spec = KeyMapping.forMidiNote(note)
        if (spec == null) {
            MidiRuntime.event("Nota MIDI $note fora do mapa (21–108)")
            return
        }

        if (lastVelocity != velocity) {
            if (tap(KeyMapping.forVelocity(velocity))) {
                lastVelocity = velocity
            } else {
                MidiRuntime.service("Não foi possível enviar a tecla de velocity $velocity")
            }
        }

        if (!press(spec)) {
            MidiRuntime.event("Falha ao enviar ${spec.label} · verifique o Shizuku")
            return
        }

        activeNotes[note] = spec
        MidiRuntime.event("Note On $note → ${spec.label} DOWN")
    }

    @Synchronized
    fun noteOff(note: Int) {
        releaseNote(note)
    }

    @Synchronized
    fun setSustain(value: Int) {
        val down = value >= 64
        if (down == sustain) return

        sustain = down
        val space = KeySpec(KeyEvent.KEYCODE_SPACE, null, ' ')
        if (down) {
            sustainSpaceHeld = press(space)
            if (!sustainSpaceHeld) {
                MidiRuntime.service("CC64 recebido, mas não foi possível pressionar espaço")
            }
        } else {
            if (sustainSpaceHeld) {
                release(space)
                sustainSpaceHeld = false
            }
            val pending = sustainedNotes.toList()
            sustainedNotes.clear()
            pending.forEach { releaseNote(it, force = true) }
        }
        MidiRuntime.event(if (down) "Sustain MIDI ativado · espaço DOWN" else "Sustain MIDI liberado · espaço UP")
    }

    @Synchronized
    fun releaseAll() {
        // Release note keys before modifiers so no modifier remains held over a key-up.
        held.keys.toList().forEach { inject(it.keyCode, false) }
        held.clear()
        activeNotes.clear()
        sustainedNotes.clear()
        modifiers.releaseAll()
        runCatching { injector()?.releaseAll(targetUid()) }
            .onFailure { MidiRuntime.service("Falha ao liberar todas as teclas: ${it.message}") }
        sustain = false
        sustainSpaceHeld = false
        lastVelocity = -1
    }

    private fun releaseNote(note: Int, force: Boolean = false) {
        val spec = activeNotes[note] ?: return
        if (sustain && !force) {
            sustainedNotes.add(note)
            return
        }

        activeNotes.remove(note)
        sustainedNotes.remove(note)
        release(spec)
        MidiRuntime.event("Note Off $note → ${spec.label} UP")
    }

    private fun press(spec: KeySpec): Boolean {
        val count = held[spec] ?: 0
        if (count > 0) {
            held[spec] = count + 1
            return true
        }

        val modifier = spec.modifierKeyCode
        if (modifier != null && !modifiers.acquire(modifier)) return false

        if (!inject(spec.keyCode, true)) {
            modifier?.let { modifiers.release(it) }
            return false
        }

        held[spec] = 1
        return true
    }

    private fun release(spec: KeySpec): Boolean {
        val count = held[spec] ?: return true
        if (count > 1) {
            held[spec] = count - 1
            return true
        }

        held.remove(spec)
        val keyReleased = inject(spec.keyCode, false)
        val modifierReleased = spec.modifierKeyCode?.let(modifiers::release) ?: true
        return keyReleased && modifierReleased
    }

    private fun tap(spec: KeySpec?): Boolean {
        if (spec == null) return false
        val modifier = spec.modifierKeyCode
        if (modifier != null && !modifiers.acquire(modifier)) return false

        var keyDown = false
        try {
            if (!inject(spec.keyCode, true)) return false
            keyDown = true
            val keyUp = inject(spec.keyCode, false)
            if (keyUp) keyDown = false
            return keyUp
        } finally {
            if (keyDown) inject(spec.keyCode, false)
            modifier?.let { modifiers.release(it) }
        }
    }

    private fun inject(code: Int, down: Boolean): Boolean {
        return try {
            val service = injector()
            if (service == null || !service.isAlive()) {
                MidiRuntime.service("MIDI recebido, mas o injetor Shizuku não está conectado")
                false
            } else {
                val accepted = service.injectKey(code, down, 0, SystemClock.uptimeMillis(), targetUid())
                if (!accepted) {
                    MidiRuntime.service("Injetor recusou keyCode=$code ${if (down) "DOWN" else "UP"}")
                }
                accepted
            }
        } catch (e: Exception) {
            val cause = e.cause ?: e
            MidiRuntime.service("Erro ao injetar tecla: ${cause.javaClass.simpleName}: ${cause.message}")
            false
        }
    }
}