package com.whiteruby.midiqwerty.midi

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService

class KeyboardInjectionUserService : IKeyInjectorService.Stub() {
    private val downTimes = mutableMapOf<String, Long>()
    private val pressed = mutableMapOf<String, Pair<Int, Int>>()

    private val inputManager: Any by lazy {
        val clazz = Class.forName("android.hardware.input.InputManager")
        clazz.getDeclaredMethod("getInstance").apply { isAccessible = true }.invoke(null)
    }
    private val injectMethod by lazy {
        inputManager.javaClass.getMethod(
            "injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType
        )
    }

    @Synchronized override fun injectKey(
        keyCode: Int, down: Boolean, metaState: Int, eventTime: Long
    ): Boolean {
        val key = "$keyCode:$metaState"
        val now = if (eventTime > 0) eventTime else SystemClock.uptimeMillis()
        val downTime = if (down) now else (downTimes[key] ?: now)
        val event = KeyEvent(
            downTime, now, if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
            keyCode, 0, metaState, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD
        )
        val accepted = injectMethod.invoke(inputManager, event, 0) as? Boolean ?: false
        if (down) { downTimes[key] = downTime; pressed[key] = keyCode to metaState }
        else { downTimes.remove(key); pressed.remove(key) }
        return accepted
    }

    @Synchronized override fun releaseAll() {
        pressed.values.toList().forEach { (code, meta) ->
            injectKey(code, false, meta, SystemClock.uptimeMillis())
        }
        pressed.clear(); downTimes.clear()
    }

    override fun getProcessUid(): Int = android.os.Process.myUid()
}
