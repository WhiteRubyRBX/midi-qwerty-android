package com.whiteruby.midiqwerty.midi

import android.os.Binder
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.InputEvent
import android.view.KeyEvent
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService

/**
 * Runs inside Shizuku's shell-identity UserService.
 * Binder.clearCallingIdentity is essential: otherwise InputManager sees the
 * app's Binder caller identity rather than the UserService's shell identity.
 */
class KeyboardInjectionUserService : IKeyInjectorService.Stub() {
    private val downTimes = mutableMapOf<Int, Long>()
    private val pressed = mutableSetOf<Int>()

    private val inputManager: Any by lazy {
        val clazz = Class.forName("android.hardware.input.InputManager")
        clazz.getDeclaredMethod("getInstance").apply { isAccessible = true }.invoke(null)
            ?: error("InputManager.getInstance() retornou null")
    }

    private val injectMethod by lazy {
        inputManager.javaClass.getMethod(
            "injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType
        ).apply { isAccessible = true }
    }

    @Synchronized
    override fun injectKey(keyCode: Int, down: Boolean, metaState: Int, eventTime: Long): Boolean {
        val now = maxOf(eventTime, SystemClock.uptimeMillis())
        val nextPressed = pressed.toMutableSet().apply {
            if (down) add(keyCode) else remove(keyCode)
        }
        val effectiveMetaState = metaState or metaStateFor(nextPressed)
        val downTime = if (down) now else (downTimes[keyCode] ?: now)
        val event = KeyEvent(
            downTime, now,
            if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
            keyCode, 0, effectiveMetaState, KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
            KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD
        )

        val token = Binder.clearCallingIdentity()
        try {
            val accepted = injectMethod.invoke(inputManager, event, 0) as? Boolean ?: false
            if (accepted) {
                if (down) downTimes[keyCode] = downTime else downTimes.remove(keyCode)
                pressed.clear()
                pressed.addAll(nextPressed)
            }
            return accepted
        } catch (e: Exception) {
            val cause = e.cause ?: e
            throw IllegalStateException(
                "Falha ao injetar como UID ${android.os.Process.myUid()}: ${cause.javaClass.simpleName}: ${cause.message}",
                cause
            )
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    private fun metaStateFor(keys: Set<Int>): Int {
        var state = 0
        if (KeyEvent.KEYCODE_SHIFT_LEFT in keys || KeyEvent.KEYCODE_SHIFT_RIGHT in keys) {
            state = state or KeyEvent.META_SHIFT_ON
        }
        if (KeyEvent.KEYCODE_CTRL_LEFT in keys || KeyEvent.KEYCODE_CTRL_RIGHT in keys) {
            state = state or KeyEvent.META_CTRL_ON
        }
        if (KeyEvent.KEYCODE_ALT_LEFT in keys || KeyEvent.KEYCODE_ALT_RIGHT in keys) {
            state = state or KeyEvent.META_ALT_ON
        }
        return state
    }

    @Synchronized
    override fun releaseAll() {
        pressed.toList().forEach { injectKey(it, false, 0, SystemClock.uptimeMillis()) }
        pressed.clear()
        downTimes.clear()
    }

    override fun getProcessUid(): Int = android.os.Process.myUid()
}
