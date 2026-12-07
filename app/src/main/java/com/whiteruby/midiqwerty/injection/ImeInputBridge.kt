package com.whiteruby.midiqwerty.injection

import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import java.util.concurrent.ConcurrentHashMap

/**
 * Text-field bridge for the experimental IME.
 *
 * An IME InputConnection belongs to the focused editor; it cannot inject keys
 * globally or control another app. For ordinary text editors, commit the
 * mapped character directly so the editor receives Q/q/etc. rather than a
 * platform/layout-dependent interpretation of a synthetic KeyEvent.
 */
object ImeInputBridge {
    @Volatile private var connection: InputConnection? = null
    private val modifiers = ConcurrentHashMap.newKeySet<Int>()

    val isReady: Boolean get() = connection != null

    @Synchronized
    fun attach(inputConnection: InputConnection?) {
        if (connection === inputConnection) return
        releaseAll()
        connection = inputConnection
    }

    @Synchronized
    fun injectKey(keyCode: Int, down: Boolean, metaState: Int, eventTime: Long): Boolean {
        val target = connection ?: return false

        if (isModifier(keyCode)) {
            if (down) modifiers.add(keyCode) else modifiers.remove(keyCode)
            return true
        }

        // Text editors do not need a key-up to insert a character. A note-on
        // commits exactly one mapped character; note-off only ends the hold.
        if (!down) return true

        // Ctrl/Alt combinations are game controls, not printable text. They
        // are intentionally not converted into visible characters in a field.
        val ctrlOrAlt = modifiers.contains(KeyEvent.KEYCODE_CTRL_LEFT) ||
            modifiers.contains(KeyEvent.KEYCODE_CTRL_RIGHT) ||
            modifiers.contains(KeyEvent.KEYCODE_ALT_LEFT) ||
            modifiers.contains(KeyEvent.KEYCODE_ALT_RIGHT)
        if (ctrlOrAlt) return true

        val shifted = modifiers.contains(KeyEvent.KEYCODE_SHIFT_LEFT) ||
            modifiers.contains(KeyEvent.KEYCODE_SHIFT_RIGHT) ||
            metaState and KeyEvent.META_SHIFT_ON != 0

        val character = characterFor(keyCode, shifted) ?: return false
        return try {
            target.commitText(character.toString(), 1)
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun releaseAll() {
        modifiers.clear()
    }

    private fun isModifier(code: Int): Boolean = when (code) {
        KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
        KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT,
        KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> true
        else -> false
    }

    private fun characterFor(code: Int, shifted: Boolean): Char? {
        val base = when (code) {
            in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z ->
                ('a'.code + (code - KeyEvent.KEYCODE_A)).toChar()
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                // Android keycodes are ordered 0..9, but start at KEYCODE_0.
                ('0'.code + (code - KeyEvent.KEYCODE_0)).toChar()
            }
            KeyEvent.KEYCODE_SPACE -> ' '
            else -> return null
        }

        if (!shifted) return base
        return when (base) {
            in 'a'..'z' -> base.uppercaseChar()
            '1' -> '!'
            '2' -> '@'
            '4' -> '$'
            '5' -> '%'
            '6' -> '^'
            '8' -> '*'
            '9' -> '('
            else -> base
        }
    }
}

class ImeKeyboardInjector : KeyboardInjector {
    override fun injectKey(keyCode: Int, down: Boolean, metaState: Int, eventTime: Long): Boolean =
        ImeInputBridge.injectKey(keyCode, down, metaState, eventTime)

    override fun releaseAll() = ImeInputBridge.releaseAll()
}
