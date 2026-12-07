package com.whiteruby.midiqwerty.midi

import android.os.SystemClock
import android.view.KeyCharacterMap
import android.view.KeyEvent
import com.whiteruby.midiqwerty.injection.KeyboardInjector

/** Shizuku is the only output backend. It sends resolved characters, not modifier chords. */
class MidiKeyEngine(private val injector: () -> KeyboardInjector?) {
    private var sustain = false
    private var lastVelocityKey: KeySpec? = null
    private val characterMap by lazy { KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD) }

    @Synchronized
    fun noteOn(note: Int, velocity: Int) {
        if (velocity <= 0) { noteOff(note); return }
        val key = KeyMapping.forMidiNote(note)
        if (key == null) { MidiRuntime.event("Nota MIDI $note fora do mapa (21–108)"); return }

        val velocityKey = KeyMapping.forVelocity(velocity)
        if (velocityKey != lastVelocityKey) {
            if (send(velocityKey)) lastVelocityKey = velocityKey
            else MidiRuntime.service("Falha ao enviar caractere de velocity via Shizuku")
        }

        if (!send(key)) {
            MidiRuntime.event("Falha ao enviar caractere ${resolvedCharacter(key)} via Shizuku")
            return
        }
        MidiRuntime.event("MIDI $note → '${resolvedCharacter(key)}' · velocity $velocity")
    }

    @Synchronized
    fun noteOff(note: Int) {
        // Resolved-character input is an atomic character event, not a held key.
        MidiRuntime.event("Nota liberada: MIDI $note")
    }

    @Synchronized
    fun setSustain(value: Int) {
        val down = value >= 64
        if (down == sustain) return
        sustain = down
        if (down) send(KeySpec(KeyEvent.KEYCODE_SPACE, null, ' '))
        MidiRuntime.event(if (down) "Sustain · caractere espaço enviado" else "Sustain liberado")
    }

    @Synchronized
    fun releaseAll() {
        sustain = false
        lastVelocityKey = null
        injector()?.releaseAll()
    }

    private fun send(spec: KeySpec): Boolean {
        val character = resolvedCharacter(spec)
        val service = injector() ?: run {
            MidiRuntime.service("MIDI recebido, mas o injetor Shizuku não está pronto")
            return false
        }
        return try {
            val accepted = service.injectCharacter(character.toString(), SystemClock.uptimeMillis())
            if (!accepted) MidiRuntime.service("Shizuku recusou caractere '$character'")
            accepted
        } catch (e: Exception) {
            val cause = e.cause ?: e
            MidiRuntime.service("Erro Shizuku: ${cause.javaClass.simpleName}: ${cause.message}")
            false
        }
    }

    private fun resolvedCharacter(spec: KeySpec): Char {
        val meta = when (spec.modifierKeyCode) {
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> KeyEvent.META_SHIFT_ON
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> KeyEvent.META_ALT_ON
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> KeyEvent.META_CTRL_ON
            else -> 0
        }
        val mapped = try { characterMap.get(spec.keyCode, meta) } catch (_: Exception) { 0.toChar() }
        return if (mapped.code != 0 && !mapped.isISOControl()) mapped else spec.character
    }
}
