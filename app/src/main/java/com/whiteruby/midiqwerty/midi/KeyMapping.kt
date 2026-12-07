package com.whiteruby.midiqwerty.midi
import android.view.KeyEvent

data class KeySpec(val keyCode: Int, val modifierKeyCode: Int? = null, val character: Char) {
    val label: String get() {
        val prefix = when (modifierKeyCode) {
            KeyEvent.KEYCODE_CTRL_LEFT -> "Ctrl+"
            KeyEvent.KEYCODE_SHIFT_LEFT -> "Shift+"
            KeyEvent.KEYCODE_ALT_LEFT -> "Alt+"
            else -> ""
        }
        return prefix + character.uppercaseChar()
    }
}

object KeyMapping {
    const val LOW_NOTES = "trewq0987654321"
    const val LETTER_NOTE_MAP = "1!2@34\$5%6^78*9(0qQwWeErtTyYuiIoOpPasSdDfgGhHjJklLzZxcCvVbBnm"
    const val HIGH_NOTES = "yuiopasdfghj"
    const val VELOCITIES = "1234567890qwertyuiopasdfghjklzxc"
    private val velocityList = intArrayOf(4,8,12,16,20,24,28,32,36,40,44,48,52,56,60,64,68,72,76,80,84,88,92,96,100,104,108,112,116,120,124,127)

    fun forMidiNote(note: Int): KeySpec? {
        val char: Char
        val modifier: Int?
        when (note) {
            in 21..35 -> { char = LOW_NOTES[35 - note]; modifier = KeyEvent.KEYCODE_CTRL_LEFT }
            in 36..96 -> { char = LETTER_NOTE_MAP[note - 36]; modifier = null }
            in 97..108 -> { char = HIGH_NOTES[note - 97]; modifier = KeyEvent.KEYCODE_CTRL_LEFT }
            else -> return null
        }
        return fromChar(char, modifier)
    }

    fun forVelocity(velocity: Int): KeySpec {
        val value = velocity.coerceIn(0,127)
        var char = VELOCITIES[0]
        if (value > 4) {
            for (i in 0 until velocityList.size - 1) {
                val current = velocityList[i]; val next = velocityList[i + 1]
                if ((current <= value && next >= value) || next == 127) { char = VELOCITIES[i + 1]; break }
            }
        }
        return fromChar(char, KeyEvent.KEYCODE_ALT_LEFT)!!
    }

    private fun fromChar(char: Char, extraModifier: Int?): KeySpec? {
        // Uppercase letters in the source map are aliases for the same
        // lowercase physical key, not a request to hold Shift in Roblox.
        // Shift is retained only for number-row symbols that require it.
        val needsShift = char in "!@\$%^*("
        val modifier = extraModifier ?: if (needsShift) KeyEvent.KEYCODE_SHIFT_LEFT else null
        val base = when (char) {
            '!' -> '1'; '@' -> '2'; '\$' -> '4'; '%' -> '5'
            '^' -> '6'; '*' -> '8'; '(' -> '9'
            else -> char.lowercaseChar()
        }
        val code = when (base) {
            in 'a'..'z' -> KeyEvent.keyCodeFromString("KEYCODE_" + base.uppercaseChar())
            in '0'..'9' -> KeyEvent.keyCodeFromString("KEYCODE_" + base)
            else -> KeyEvent.KEYCODE_UNKNOWN
        }
        if (code == KeyEvent.KEYCODE_UNKNOWN) return null
        return KeySpec(code, modifier, char)
    }
}
