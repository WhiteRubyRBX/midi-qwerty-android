package com.whiteruby.midiqwerty.midi

/**
 * Keeps a modifier pressed until every active note that needs it has been released.
 * This matters for chords such as Ctrl+A plus Ctrl+B.
 */
internal class ModifierManager(
    private val sendKey: (keyCode: Int, down: Boolean) -> Boolean
) {
    private val activeModifiers = mutableMapOf<Int, Int>()

    @Synchronized
    fun acquire(keyCode: Int): Boolean {
        val count = activeModifiers[keyCode] ?: 0
        if (count > 0) {
            activeModifiers[keyCode] = count + 1
            return true
        }

        if (!sendKey(keyCode, true)) return false
        activeModifiers[keyCode] = 1
        return true
    }

    @Synchronized
    fun release(keyCode: Int): Boolean {
        val count = activeModifiers[keyCode] ?: return true
        if (count > 1) {
            activeModifiers[keyCode] = count - 1
            return true
        }

        activeModifiers.remove(keyCode)
        return sendKey(keyCode, false)
    }

    @Synchronized
    fun releaseAll() {
        activeModifiers.keys.toList().forEach { sendKey(it, false) }
        activeModifiers.clear()
    }
}
