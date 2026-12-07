package com.whiteruby.midiqwerty.midi

import android.os.Binder
import android.os.SystemClock
import android.view.KeyEvent
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService

/**
 * Registers a real Android virtual keyboard from the Shizuku shell process.
 *
 * Unlike synthetic KeyEvents with deviceId=-1, VirtualKeyboard is registered
 * as an input device, so games that listen for hardware keyboard input can
 * receive the events even when no text field is focused.
 */
class KeyboardInjectionUserService : IKeyInjectorService.Stub() {
    private val virtualKeyboard: Any by lazy { createVirtualKeyboard() }
    private val sendVirtualKeyEvent by lazy {
        virtualKeyboard.javaClass.getMethod(
            "sendKeyEvent",
            Class.forName("android.hardware.input.VirtualKeyEvent")
        )
    }
    private val downKeys = linkedSetOf<Int>()

    private fun createVirtualKeyboard(): Any {
        val token = Binder.clearCallingIdentity()
        try {
            val inputManagerClass = Class.forName("android.hardware.input.InputManager")
            val inputManager = inputManagerClass.getDeclaredMethod("getInstance")
                .apply { isAccessible = true }.invoke(null)
                ?: error("InputManager.getInstance() retornou null")

            val configClass = Class.forName("android.hardware.input.VirtualKeyboardConfig")
            val builderClass = Class.forName("android.hardware.input.VirtualKeyboardConfig\$Builder")
            val builder = builderClass.getConstructor().newInstance()
            builderClass.getMethod("setInputDeviceName", String::class.java)
                .invoke(builder, "midi-qwerty Virtual Keyboard")
            // Android 16 requires every virtual input device to target a display.
            // Display.DEFAULT_DISPLAY is 0, the phone's built-in screen.
            builderClass.getMethod("setAssociatedDisplayId", Int::class.javaPrimitiveType)
                .invoke(builder, 0)
            builderClass.getMethod("setVendorId", Int::class.javaPrimitiveType)
                .invoke(builder, 0x18D1)
            builderClass.getMethod("setProductId", Int::class.javaPrimitiveType)
                .invoke(builder, 0x4EE7)
            builderClass.getMethod("setLanguageTag", String::class.java)
                .invoke(builder, "en-Latn-US")
            builderClass.getMethod("setLayoutType", String::class.java)
                .invoke(builder, "qwerty")
            val config = builderClass.getMethod("build").invoke(builder)
            MidiRuntime.log("VIRTUAL_KEYBOARD", "Registrando teclado virtual no display principal (displayId=0)")
            // Prefer the public SystemApi exposed by InputManager. Some OEM builds
            // (including modified Android 16 frameworks) omit that wrapper while
            // retaining the implementation on InputManagerGlobal.
            val keyboard = try {
                val method = inputManagerClass.getMethod("createVirtualKeyboard", configClass)
                MidiRuntime.log("VIRTUAL_KEYBOARD", "API encontrada: InputManager.createVirtualKeyboard")
                method.invoke(inputManager, config)
            } catch (missing: NoSuchMethodException) {
                MidiRuntime.log("VIRTUAL_KEYBOARD", "InputManager não expõe createVirtualKeyboard; tentando InputManagerGlobal")
                val globalClass = Class.forName("android.hardware.input.InputManagerGlobal")
                val global = globalClass.getDeclaredMethod("getInstance")
                    .apply { isAccessible = true }.invoke(null)
                    ?: error("InputManagerGlobal.getInstance() retornou null")
                val method = globalClass.getMethod("createVirtualKeyboard", configClass)
                MidiRuntime.log("VIRTUAL_KEYBOARD", "API encontrada: InputManagerGlobal.createVirtualKeyboard")
                method.invoke(global, config)
            } ?: error("Android não criou o teclado virtual")
            MidiRuntime.log("VIRTUAL_KEYBOARD", "Teclado virtual registrado com sucesso")
            return keyboard
        } catch (e: Exception) {
            val cause = e.cause ?: e
            throw IllegalStateException(
                "Não foi possível registrar o teclado virtual Android: ${cause.javaClass.simpleName}: ${cause.message}",
                cause
            )
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    @Synchronized
    override fun injectKey(
        keyCode: Int,
        down: Boolean,
        metaState: Int,
        eventTime: Long,
        targetUid: Int
    ): Boolean {
        val token = Binder.clearCallingIdentity()
        try {
            val eventClass = Class.forName("android.hardware.input.VirtualKeyEvent")
            val builderClass = Class.forName("android.hardware.input.VirtualKeyEvent\$Builder")
            val builder = builderClass.getConstructor().newInstance()
            builderClass.getMethod("setAction", Int::class.javaPrimitiveType)
                .invoke(builder, if (down) 0 else 1)
            builderClass.getMethod("setKeyCode", Int::class.javaPrimitiveType)
                .invoke(builder, keyCode)
            builderClass.getMethod("setEventTimeNanos", Long::class.javaPrimitiveType)
                .invoke(builder, SystemClock.elapsedRealtimeNanos())
            val event = builderClass.getMethod("build").invoke(builder)
            sendVirtualKeyEvent.invoke(virtualKeyboard, event)
            MidiRuntime.log("KEY_EVENT", "${if (down) "DOWN" else "UP"} keyCode=$keyCode")

            if (down) downKeys.add(keyCode) else downKeys.remove(keyCode)
            return true
        } catch (e: Exception) {
            val cause = e.cause ?: e
            MidiRuntime.error("KEY_EVENT", "Falha ao enviar tecla pelo teclado virtual (keyCode=$keyCode)", e)
            throw IllegalStateException(
                "Falha ao enviar tecla pelo teclado virtual (keyCode=$keyCode): ${cause.javaClass.simpleName}: ${cause.message}",
                cause
            )
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    @Synchronized
    override fun releaseAll(targetUid: Int) {
        downKeys.toList().forEach { key ->
            try {
                injectKey(key, false, 0, SystemClock.uptimeMillis(), targetUid)
            } catch (_: Exception) {
            }
        }
        downKeys.clear()
    }

    override fun getProcessUid(): Int = android.os.Process.myUid()
}
