package com.whiteruby.midiqwerty.midi
import android.os.SystemClock
import android.view.KeyEvent
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService

class MidiKeyEngine(private val injector: () -> IKeyInjectorService?) {
    private val active = mutableMapOf<Int, KeySpec>()
    private val held = mutableMapOf<KeySpec, Int>()
    private var sustain = false

    @Synchronized fun noteOn(note: Int, velocity: Int) {
        if (velocity <= 0) { noteOff(note); return }
        releaseNote(note)
        val key = KeyMapping.forMidiNote(note)
        if (key == null) { MidiRuntime.event("Nota MIDI $note fora do mapa (21–108)"); return }
        tap(KeyMapping.forVelocity(velocity))
        active[note] = key
        val count = held[key] ?: 0
        held[key] = count + 1
        if (count == 0) press(key)
        MidiRuntime.event("Nota recebida: MIDI $note → ${key.label} · velocity $velocity")
    }

    @Synchronized fun noteOff(note: Int) { releaseNote(note) }

    @Synchronized fun setSustain(value: Int) {
        val down = value >= 64
        if (down == sustain) return
        sustain = down
        val space = KeySpec(KeyEvent.KEYCODE_SPACE, null, ' ')
        if (down) press(space) else release(space)
        MidiRuntime.event(if (down) "Sustain · espaço pressionado" else "Sustain · espaço liberado")
    }

    @Synchronized fun releaseAll() {
        held.keys.toList().forEach { release(it) }
        held.clear(); active.clear()
        if (sustain) release(KeySpec(KeyEvent.KEYCODE_SPACE, null, ' '))
        sustain = false
    }

    private fun releaseNote(note: Int) {
        val key = active.remove(note) ?: return
        val count = (held[key] ?: 1) - 1
        if (count <= 0) { held.remove(key); release(key) } else held[key] = count
        MidiRuntime.event("Nota liberada: MIDI $note · ${key.label}")
    }

    // Keep modifiers held for the complete key press, not just until KeyDown.
    private fun press(spec: KeySpec) {
        val modifier = spec.modifierKeyCode
        if (modifier != null) inject(modifier, true)
        inject(spec.keyCode, true)
    }

    private fun release(spec: KeySpec) {
        inject(spec.keyCode, false)
        spec.modifierKeyCode?.let { inject(it, false) }
    }

    private fun tap(spec: KeySpec) {
        val modifier = spec.modifierKeyCode
        if (modifier != null) inject(modifier, true)
        inject(spec.keyCode, true)
        inject(spec.keyCode, false)
        if (modifier != null) inject(modifier, false)
    }

    private fun inject(code: Int, down: Boolean) {
        try {
            val service = injector()
            if (service == null) {
                MidiRuntime.service("Nota recebida, mas Shizuku/injetor não está conectado")
                return
            }
            val accepted = service.injectKey(code, down, 0, SystemClock.uptimeMillis())
            if (!accepted) MidiRuntime.service("Android recusou KeyEvent $code (${if (down) "DOWN" else "UP"})")
        } catch (e: Exception) {
            MidiRuntime.service("Erro injetando tecla: ${e.cause?.javaClass?.simpleName ?: e.javaClass.simpleName}: ${e.cause?.message ?: e.message}")
        }
    }
}
