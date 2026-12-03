package com.whiteruby.midiqwerty.midi

import android.view.KeyEvent

data class KeySpec(val keyCode: Int, val metaState: Int = 0) {
    val label: String
        get() = KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
            .let { if (metaState and KeyEvent.META_SHIFT_ON != 0) "Shift+$it" else it }
}

object KeyMapping {
    const val DEFAULT_LAYOUT = "1!2@34$5%6^78*9(0qQwWeErtTyYuiIoOpPasSdDfgGhHjJklLzZxcCvVbBnm"

    fun forMidiNote(note: Int, baseNote: Int): KeySpec? {
        val index = note - baseNote
        if (index !in DEFAULT_LAYOUT.indices) return null
        val char = DEFAULT_LAYOUT[index]
        val shifted = char.isUpperCase() || char in "!@#$%^&*()"
        val base = when (char) {
            '!' -> '1'; '@' -> '2'; '#' -> '3'; '$' -> '4'; '%' -> '5'
            '^' -> '6'; '&' -> '7'; '*' -> '8'; '(' -> '9'; ')' -> '0'
            else -> char.lowercaseChar()
        }
        val name = when {
            base in 'a'..'z' -> "KEYCODE_${base.uppercaseChar()}"
            base in '0'..'9' -> "KEYCODE_$base"
            else -> return null
        }
        val code = KeyEvent.keyCodeFromString(name)
        if (code == KeyEvent.KEYCODE_UNKNOWN) return null
        return KeySpec(code, if (shifted) KeyEvent.META_SHIFT_ON else 0)
    }
}
