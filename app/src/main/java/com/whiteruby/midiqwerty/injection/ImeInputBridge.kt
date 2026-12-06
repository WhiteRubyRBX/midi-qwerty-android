package com.whiteruby.midiqwerty.injection

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import java.util.concurrent.ConcurrentHashMap

/**
 * Sends MIDI-derived key events through the InputConnection owned by this app's IME.
 * This is only available while Android has an active editor connection for the IME.
 */
object ImeInputBridge {
    @Volatile private var connection: InputConnection? = null
    private val downTimes = ConcurrentHashMap<Int, Long>()
    private val pressed = ConcurrentHashMap.newKeySet<Int>()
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
        val now = maxOf(eventTime, SystemClock.uptimeMillis())
        val downTime = if (down) now else (downTimes[keyCode] ?: return false)
        val event = KeyEvent(
            downTime,
            now,
            if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
            keyCode,
            0,
            metaState,
            KeyCharacterMap.VIRTUAL_KEYBOARD,
            0,
            KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE,
            InputDevice.SOURCE_KEYBOARD
        )
        val accepted = try { target.sendKeyEvent(event) } catch (_: Exception) { false }
        if (accepted) {
            if (down) {
                downTimes[keyCode] = downTime
                pressed.add(keyCode)
            } else {
                downTimes.remove(keyCode)
                pressed.remove(keyCode)
            }
        }
        return accepted
    }

    @Synchronized
    fun releaseAll() {
        val target = connection ?: run {
            downTimes.clear()
            pressed.clear()
            return
        }
        val now = SystemClock.uptimeMillis()
        pressed.toList().forEach { code ->
            val downTime = downTimes[code] ?: now
            val event = KeyEvent(
                downTime, now, KeyEvent.ACTION_UP, code, 0, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE,
                InputDevice.SOURCE_KEYBOARD
            )
            try { target.sendKeyEvent(event) } catch (_: Exception) {}
        }
        downTimes.clear()
        pressed.clear()
    }
}

class ImeKeyboardInjector : KeyboardInjector {
    override fun injectKey(keyCode: Int, down: Boolean, metaState: Int, eventTime: Long): Boolean =
        ImeInputBridge.injectKey(keyCode, down, metaState, eventTime)

    override fun releaseAll() = ImeInputBridge.releaseAll()
}
