package com.whiteruby.midiqwerty.midi

import android.os.SystemClock
import android.view.KeyEvent
import com.whiteruby.midiqwerty.injection.KeyboardInjector

/** Shizuku is the only output backend. */
class MidiKeyEngine(private val injector: () -> KeyboardInjector?) {
    private val held = mutableMapOf<KeySpec, Int>()
    private val activeNotes = mutableMapOf<Int, KeySpec>()
    private val modifiers = ModifierManager(::inject)
    private var sustain = false
    private var lastVelocityKey: KeySpec? = null

    @Synchronized
    fun noteOn(note: Int, velocity: Int) {
        if (velocity <= 0) { noteOff(note); return }
        releaseNote(note)
        val key = KeyMapping.forMidiNote(note)
        if (key == null) { MidiRuntime.event("Nota MIDI $note fora do mapa (21–108)"); return }
        val velocityKey = KeyMapping.forVelocity(velocity)
        // The reference MIDI2QWERTY sends velocity only when it changes.
        if (velocityKey != lastVelocityKey) {
            if (tap(velocityKey)) lastVelocityKey = velocityKey
            else MidiRuntime.service("Falha ao enviar velocity via Shizuku")
        }
        val count = held[key] ?: 0
        if (count == 0 && !press(key)) {
            MidiRuntime.event("Falha ao enviar ${key.label} via Shizuku")
            return
        }
        held[key] = count + 1
        activeNotes[note] = key
        MidiRuntime.event("MIDI $note → ${key.label} · velocity $velocity")
    }

    @Synchronized fun noteOff(note: Int) = releaseNote(note)

    @Synchronized
    fun setSustain(value: Int) {
        val down = value >= 64
        if (down == sustain) return
        sustain = down
        val space = KeySpec(KeyEvent.KEYCODE_SPACE, null, ' ')
        if (down) press(space) else release(space)
        MidiRuntime.event(if (down) "Sustain · espaço pressionado" else "Sustain · espaço liberado")
    }

    @Synchronized
    fun releaseAll() {
        held.keys.toList().forEach(::release)
        held.clear()
        activeNotes.clear()
        modifiers.releaseAll()
        if (sustain) release(KeySpec(KeyEvent.KEYCODE_SPACE, null, ' '))
        sustain = false
        lastVelocityKey = null
    }

    private fun releaseNote(note: Int) {
        val key = activeNotes.remove(note) ?: return
        val count = (held[key] ?: 1) - 1
        if (count <= 0) { held.remove(key); release(key) } else held[key] = count
        MidiRuntime.event("Nota liberada: MIDI $note · ${key.label}")
    }

    private fun press(spec: KeySpec): Boolean {
        val modifier = spec.modifierKeyCode
        if (modifier != null && !modifiers.acquire(modifier)) return false
        if (inject(spec.keyCode, true)) return true
        modifier?.let { modifiers.release(it) }
        return false
    }

    private fun release(spec: KeySpec): Boolean {
        val keyReleased = inject(spec.keyCode, false)
        val modifierReleased = spec.modifierKeyCode?.let(modifiers::release) ?: true
        return keyReleased && modifierReleased
    }

    private fun tap(spec: KeySpec): Boolean {
        val modifier = spec.modifierKeyCode
        if (modifier != null && !modifiers.acquire(modifier)) return false
        val down = inject(spec.keyCode, true)
        val up = if (down) inject(spec.keyCode, false) else false
        val modifierUp = modifier?.let(modifiers::release) ?: true
        return down && up && modifierUp
    }

    private fun inject(code: Int, down: Boolean): Boolean = try {
        val service = injector()
        if (service == null) {
            MidiRuntime.service("MIDI recebido, mas o injetor Shizuku não está pronto")
            false
        } else {
            val accepted = service.injectKey(code, down, 0, SystemClock.uptimeMillis())
            if (!accepted) MidiRuntime.service("Shizuku recusou KeyEvent $code (${if (down) "DOWN" else "UP"})")
            accepted
        }
    } catch (e: Exception) {
        val cause = e.cause ?: e
        MidiRuntime.service("Erro Shizuku: ${cause.javaClass.simpleName}: ${cause.message}")
        false
    }
}
