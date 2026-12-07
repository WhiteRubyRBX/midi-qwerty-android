package com.whiteruby.midiqwerty.midi

import android.os.Binder
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService

/** Runs inside Shizuku's shell-identity UserService. */
class KeyboardInjectionUserService : IKeyInjectorService.Stub() {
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
    override fun injectCharacter(character: String, eventTime: Long): Boolean {
        require(character.isNotEmpty()) { "Caractere vazio" }
        val now = maxOf(eventTime, SystemClock.uptimeMillis())
        // ACTION_MULTIPLE carries the resolved character itself. No Shift/Alt/Ctrl
        // key events are emitted, so Android cannot interpret them as global shortcuts.
        val event = KeyEvent(now, character, KeyCharacterMapDevice.VIRTUAL_KEYBOARD_ID, KeyEvent.FLAG_FROM_SYSTEM)
        val token = Binder.clearCallingIdentity()
        try {
            return injectMethod.invoke(inputManager, event, 0) as? Boolean ?: false
        } catch (e: Exception) {
            val cause = e.cause ?: e
            throw IllegalStateException(
                "Falha ao injetar caractere como UID ${android.os.Process.myUid()}: ${cause.javaClass.simpleName}: ${cause.message}",
                cause
            )
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    override fun releaseAll() {
        // Character events are atomic; there are no held modifier/key states.
    }

    override fun getProcessUid(): Int = android.os.Process.myUid()

    private object KeyCharacterMapDevice {
        const val VIRTUAL_KEYBOARD_ID = -1
    }
}
