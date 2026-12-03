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
        if (key == null) { MidiRuntime.event("Nota MIDI " + note + " fora do mapa (21–108)"); return }
        tap(KeyMapping.forVelocity(velocity))
        active[note] = key
        val count = held[key] ?: 0
        held[key] = count + 1
        if (count == 0) send(key, true)
        MidiRuntime.event("MIDI " + note + " → " + key.label + " · velocity " + velocity)
    }

    @Synchronized fun noteOff(note: Int) { releaseNote(note) }

    // Original desktop behavior: CC64 presses/releases Virtual Piano's spacebar.
    @Synchronized fun setSustain(value: Int) {
        val down = value >= 64
        if (down == sustain) return
        sustain = down
        send(KeySpec(KeyEvent.KEYCODE_SPACE, 0, ' '), down)
        MidiRuntime.event(if (down) "Sustain · espaço pressionado" else "Sustain · espaço liberado")
    }

    @Synchronized fun releaseAll() {
        held.keys.toList().forEach { send(it, false) }
        held.clear(); active.clear()
        if (sustain) send(KeySpec(KeyEvent.KEYCODE_SPACE, 0, ' '), false)
        sustain = false
    }

    private fun releaseNote(note: Int) {
        val key = active.remove(note) ?: return
        val count = (held[key] ?: 1) - 1
        if (count <= 0) { held.remove(key); send(key, false) } else held[key] = count
        MidiRuntime.event("MIDI " + note + " liberada · " + key.label)
    }

    private fun tap(key: KeySpec) { send(key, true); send(key, false) }
    private fun send(key: KeySpec, down: Boolean) {
        try {
            val ok = injector()?.injectKey(key.keyCode, down, key.metaState, SystemClock.uptimeMillis()) ?: false
            if (!ok) MidiRuntime.service("Injetor recusou a tecla · confira Shizuku")
        } catch (e: Exception) { MidiRuntime.service("Falha ao enviar tecla: " + e.javaClass.simpleName) }
    }
}
