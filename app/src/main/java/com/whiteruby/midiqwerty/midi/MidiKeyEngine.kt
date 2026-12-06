package com.whiteruby.midiqwerty.midi

import android.os.SystemClock
import android.view.KeyEvent
import com.whiteruby.midiqwerty.injection.KeyboardInjector
import com.whiteruby.midiqwerty.injection.ImeInputBridge
import com.whiteruby.midiqwerty.injection.ImeKeyboardInjector

class MidiKeyEngine(private val injector: () -> KeyboardInjector?) {
    private val imeInjector = ImeKeyboardInjector()
    private fun activeInjector(): KeyboardInjector? =
        if (ImeInputBridge.isReady) imeInjector else injector()
    private val active = mutableMapOf<Int, KeySpec>()
    private val held = mutableMapOf<KeySpec, Int>()
    private val modifiers = ModifierManager(::inject)
    private var sustain = false

    @Synchronized
    fun noteOn(note: Int, velocity: Int) {
        if (velocity <= 0) {
            noteOff(note)
            return
        }

        releaseNote(note)

        val key = KeyMapping.forMidiNote(note)
        if (key == null) {
            MidiRuntime.event("Nota MIDI $note fora do mapa (21–108)")
            return
        }

        // Velocity is an additional short keypress. A failure here must not
        // prevent the actual note from being sent.
        if (!tap(KeyMapping.forVelocity(velocity))) {
            MidiRuntime.service("Não foi possível enviar a tecla de velocity")
        }

        val count = held[key] ?: 0
        if (count == 0 && !press(key)) {
            MidiRuntime.event("Falha ao enviar ${key.label} · verifique o teclado IME ou o Shizuku")
            return
        }

        held[key] = count + 1
        active[note] = key
        MidiRuntime.event("MIDI $note → ${key.label} · velocity $velocity")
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
        if (down) press(space) else release(space)
        MidiRuntime.event(if (down) "Sustain · espaço pressionado" else "Sustain · espaço liberado")
    }

    @Synchronized
    fun releaseAll() {
        held.keys.toList().forEach(::release)
        held.clear()
        active.clear()
        modifiers.releaseAll()

        if (sustain) {
            release(KeySpec(KeyEvent.KEYCODE_SPACE, null, ' '))
        }
        sustain = false
    }

    private fun releaseNote(note: Int) {
        val key = active.remove(note) ?: return
        val count = (held[key] ?: 1) - 1

        if (count <= 0) {
            held.remove(key)
            release(key)
        } else {
            held[key] = count
        }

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

        val keyDown = inject(spec.keyCode, true)
        val keyUp = if (keyDown) inject(spec.keyCode, false) else false
        val modifierUp = modifier?.let(modifiers::release) ?: true
        return keyDown && keyUp && modifierUp
    }

    private fun inject(code: Int, down: Boolean): Boolean {
        return try {
            val service = activeInjector()
            if (service == null) {
                MidiRuntime.service("MIDI recebido, mas nenhum método de saída está pronto")
                false
            } else {
                val accepted = service.injectKey(code, down, 0, SystemClock.uptimeMillis())
                if (!accepted) {
                    MidiRuntime.service(
                        "Android recusou KeyEvent $code (${if (down) "DOWN" else "UP"})"
                    )
                }
                accepted
            }
        } catch (e: Exception) {
            val cause = e.cause ?: e
            MidiRuntime.service(
                "Erro ao injetar tecla: ${cause.javaClass.simpleName}: ${cause.message}"
            )
            false
        }
    }
}
