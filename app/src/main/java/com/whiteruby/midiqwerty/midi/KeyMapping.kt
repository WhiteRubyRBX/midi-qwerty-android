package com.whiteruby.midiqwerty.midi
import android.view.KeyEvent

data class KeySpec(val keyCode: Int, val metaState: Int = 0, val character: Char) {
    val label: String get() {
        val mods = buildList {
            if (metaState and KeyEvent.META_CTRL_ON != 0) add("Ctrl")
            if (metaState and KeyEvent.META_ALT_ON != 0) add("Alt")
            if (metaState and KeyEvent.META_SHIFT_ON != 0) add("Shift")
        }.joinToString("+")
        return if (mods.isEmpty()) character.uppercaseChar().toString()
        else mods + "+" + character.uppercaseChar()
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
        val modifier: Int
        when (note) {
            in 21..35 -> { char = LOW_NOTES[35 - note]; modifier = KeyEvent.META_CTRL_ON }
            in 36..96 -> { char = LETTER_NOTE_MAP[note - 36]; modifier = 0 }
            in 97..108 -> { char = HIGH_NOTES[note - 97]; modifier = KeyEvent.META_CTRL_ON }
            else -> return null
        }
        return fromChar(char, modifier)
    }

    fun forVelocity(velocity: Int): KeySpec {
        val v = velocity.coerceIn(0,127)
        var c = VELOCITIES[0]
        if (v > 4) {
            for (i in 0 until velocityList.size - 1) {
                val cur = velocityList[i]; val next = velocityList[i + 1]
                if ((cur <= v && next >= v) || next == 127) { c = VELOCITIES[i + 1]; break }
            }
        }
        return fromChar(c, KeyEvent.META_ALT_ON)!!
    }

    private fun fromChar(c: Char, extra: Int): KeySpec? {
        val shifted = c.isUpperCase() || c in "!@\$%^*("
        val base = when (c) {
            '!' -> '1'; '@' -> '2'; '\$' -> '4'; '%' -> '5'
            '^' -> '6'; '*' -> '8'; '(' -> '9'
            else -> c.lowercaseChar()
        }
        val code = when (base) {
            in 'a'..'z' -> KeyEvent.keyCodeFromString("KEYCODE_" + base.uppercaseChar())
            in '0'..'9' -> KeyEvent.keyCodeFromString("KEYCODE_" + base)
            else -> KeyEvent.KEYCODE_UNKNOWN
        }
        if (code == KeyEvent.KEYCODE_UNKNOWN) return null
        return KeySpec(code, extra or if (shifted) KeyEvent.META_SHIFT_ON else 0, c)
    }
}
