package com.whiteruby.midiqwerty.midi
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.InputEvent
import android.view.KeyEvent
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService

class KeyboardInjectionUserService : IKeyInjectorService.Stub() {
    private val downTimes = mutableMapOf<Int, Long>()
    private val pressed = mutableSetOf<Int>()

    private val inputManager: Any by lazy {
        val clazz = Class.forName("android.hardware.input.InputManager")
        clazz.getDeclaredMethod("getInstance").apply { isAccessible = true }.invoke(null)
            ?: error("InputManager.getInstance() retornou null")
    }
    private val injectMethod by lazy {
        inputManager.javaClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
    }

    @Synchronized override fun injectKey(keyCode: Int, down: Boolean, metaState: Int, eventTime: Long): Boolean {
        val now = maxOf(eventTime, SystemClock.uptimeMillis())
        val downTime = if (down) now else (downTimes[keyCode] ?: now)
        val event = KeyEvent(
            downTime, now, if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
            keyCode, 0, metaState, KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
            KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD
        )
        return try {
            val accepted = injectMethod.invoke(inputManager, event, 0) as? Boolean ?: false
            if (down) { downTimes[keyCode] = downTime; pressed.add(keyCode) }
            else { downTimes.remove(keyCode); pressed.remove(keyCode) }
            accepted
        } catch (e: Exception) {
            val cause = e.cause ?: e
            throw IllegalStateException("InputManager.injectInputEvent falhou: ${cause.javaClass.simpleName}: ${cause.message}", cause)
        }
    }

    @Synchronized override fun releaseAll() {
        pressed.toList().forEach { injectKey(it, false, 0, SystemClock.uptimeMillis()) }
        pressed.clear(); downTimes.clear()
    }
    override fun getProcessUid(): Int = android.os.Process.myUid()
}
