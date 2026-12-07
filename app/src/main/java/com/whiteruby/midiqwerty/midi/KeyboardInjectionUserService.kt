package com.whiteruby.midiqwerty.midi

import android.os.Binder
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService

/** Persistent shell-side keyboard injector hosted by Shizuku. */
class KeyboardInjectionUserService : IKeyInjectorService.Stub() {
    private val inputManager: Any by lazy {
        val c = Class.forName("android.hardware.input.InputManager")
        c.getDeclaredMethod("getInstance").apply { isAccessible = true }.invoke(null)
            ?: error("InputManager.getInstance() retornou null")
    }
    private val injectTargetMethod by lazy {
        inputManager.javaClass.getMethod("injectInputEvent", InputEvent::class.java,
            Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).apply { isAccessible = true }
    }
    private val downTimes = mutableMapOf<Int, Long>()

    @Synchronized
    override fun injectKey(keyCode: Int, down: Boolean, metaState: Int, eventTime: Long, targetUid: Int): Boolean {
        require(targetUid >= 0) { "UID do Roblox não encontrado; injeção global bloqueada por segurança" }
        val now = maxOf(eventTime, SystemClock.uptimeMillis())
        val downTime = if (down) downTimes[keyCode] ?: now else downTimes[keyCode] ?: now
        val event = KeyEvent(downTime, now,
            if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
            keyCode, 0, metaState, -1, 0,
            KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD)
        val token = Binder.clearCallingIdentity()
        try {
            val accepted = injectTargetMethod.invoke(inputManager, event, 0, targetUid) as? Boolean ?: false
            if (accepted) { if (down) downTimes[keyCode] = downTime else downTimes.remove(keyCode) }
            return accepted
        } catch (e: Exception) {
            val cause = e.cause ?: e
            throw IllegalStateException("Falha injetando tecla $keyCode para UID $targetUid: ${cause.javaClass.simpleName}: ${cause.message}", cause)
        } finally { Binder.restoreCallingIdentity(token) }
    }

    @Synchronized
    override fun releaseAll(targetUid: Int) {
        downTimes.toMap().forEach { (key, time) ->
            try { injectKey(key, false, 0, SystemClock.uptimeMillis(), targetUid) } catch (_: Exception) {}
        }
        downTimes.clear()
    }
    override fun getProcessUid(): Int = android.os.Process.myUid()
}
