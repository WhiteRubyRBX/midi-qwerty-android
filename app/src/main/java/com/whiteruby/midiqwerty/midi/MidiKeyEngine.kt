package com.whiteruby.midiqwerty.midi

import android.os.SystemClock
import android.view.KeyEvent
import com.whiteruby.midiqwerty.injection.KeyboardInjector

/** MIDI Note On/Off becomes a real held Android key, with short-lived modifiers. */
class MidiKeyEngine(private val injector: () -> KeyboardInjector?, private val targetUid: () -> Int) {
    private val activeNotes = mutableMapOf<Int, KeySpec>()
    private val keyRefCounts = mutableMapOf<Int, Int>()
    private var sustain = false
    private val sustainedNotes = mutableSetOf<Int>()
    private var lastVelocity = -1

    @Synchronized fun noteOn(note: Int, velocity: Int) {
        if (velocity <= 0) { noteOff(note); return }
        if (activeNotes.containsKey(note)) noteOff(note)
        val spec = KeyMapping.forMidiNote(note) ?: return
        if (lastVelocity != velocity) { sendVelocity(velocity); lastVelocity = velocity }
        val output = injector() ?: run { MidiRuntime.service("Injetor Shizuku indisponível"); return }
        val uid = targetUid()
        val modifier = spec.modifierKeyCode
        val modifierMeta = when (modifier) {
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> KeyEvent.META_SHIFT_ON
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> KeyEvent.META_CTRL_ON
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> KeyEvent.META_ALT_ON
            else -> 0
        }
        try {
            if (modifier != null && !output.injectKey(modifier, true, modifierMeta, SystemClock.uptimeMillis(), uid)) error("modifier down recusado")
            val count = keyRefCounts[spec.keyCode] ?: 0
            if (count == 0 && !output.injectKey(spec.keyCode, true, modifierMeta, SystemClock.uptimeMillis(), uid)) error("key down recusado")
            if (modifier != null) output.injectKey(modifier, false, 0, SystemClock.uptimeMillis(), uid)
            activeNotes[note] = spec
            keyRefCounts[spec.keyCode] = count + 1
            MidiRuntime.event("Note On $note → ${spec.label} DOWN · UID $uid")
        } catch (e: Exception) {
            if (modifier != null) try { output.injectKey(modifier, false, 0, SystemClock.uptimeMillis(), uid) } catch (_: Exception) {}
            MidiRuntime.service("Falha Note On: ${e.message}")
        }
    }

    @Synchronized fun noteOff(note: Int) {
        val spec = activeNotes.remove(note) ?: return
        if (sustain) { sustainedNotes.add(note); activeNotes[note] = spec; return }
        releaseSpec(spec)
    }

    @Synchronized fun setSustain(value: Int) {
        val down = value >= 64
        if (sustain && !down) {
            val pending = sustainedNotes.toList(); sustainedNotes.clear()
            pending.forEach { n -> activeNotes.remove(n)?.let(::releaseSpec) }
        }
        sustain = down
        // Sustain itself is not a piano note; it only delays Note Off releases.
    }

    @Synchronized fun releaseAll() {
        val uid = targetUid()
        try { injector()?.releaseAll(uid) } catch (_: Exception) {}
        activeNotes.clear(); keyRefCounts.clear(); sustainedNotes.clear(); sustain = false; lastVelocity = -1
    }

    private fun releaseSpec(spec: KeySpec) {
        val output = injector() ?: return
        val uid = targetUid(); val left = (keyRefCounts[spec.keyCode] ?: 1) - 1
        if (left <= 0) {
            keyRefCounts.remove(spec.keyCode)
            try { output.injectKey(spec.keyCode, false, 0, SystemClock.uptimeMillis(), uid) }
            catch (e: Exception) { MidiRuntime.service("Falha Note Off: ${e.message}") }
        } else keyRefCounts[spec.keyCode] = left
    }

    private fun sendVelocity(velocity: Int) {
        val spec = KeyMapping.forVelocity(velocity) ?: return
        val output = injector() ?: return; val uid = targetUid(); val mod = KeyEvent.KEYCODE_ALT_LEFT
        val meta = KeyEvent.META_ALT_ON
        try {
            output.injectKey(mod, true, meta, SystemClock.uptimeMillis(), uid)
            output.injectKey(spec.keyCode, true, meta, SystemClock.uptimeMillis(), uid)
            output.injectKey(spec.keyCode, false, meta, SystemClock.uptimeMillis(), uid)
            output.injectKey(mod, false, 0, SystemClock.uptimeMillis(), uid)
        } catch (e: Exception) { MidiRuntime.service("Velocity não enviada: ${e.message}") }
    }
}
