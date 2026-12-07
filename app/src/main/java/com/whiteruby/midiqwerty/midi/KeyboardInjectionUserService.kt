package com.whiteruby.midiqwerty.midi

import android.os.Binder
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.view.KeyEvent
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService
import java.io.File

class KeyboardInjectionUserService : IKeyInjectorService.Stub() {
    private val virtualKeyboard: Any by lazy { createVirtualKeyboard() }
    private val sendVirtualKeyEvent by lazy {
        virtualKeyboard.javaClass.getMethod(
            "sendKeyEvent",
            Class.forName("android.hardware.input.VirtualKeyEvent")
        )
    }
    private val downKeys = linkedSetOf<Int>()

    @Synchronized
    override fun runUinputDiagnostics(): String {
        val token = Binder.clearCallingIdentity()
        val report = StringBuilder()
        fun line(value: String) {
            report.append(value).append('\n')
            android.util.Log.i("MidiQwerty-UINPUT", value)
        }
        try {
            line("=== MIDI QWERTY · DIAGNÓSTICO UINPUT ===")
            line("UID=${Process.myUid()} · PID=${Process.myPid()}")
            line("Android SDK=${android.os.Build.VERSION.SDK_INT} · fabricante=${android.os.Build.MANUFACTURER} · modelo=${android.os.Build.MODEL}")
            line("Kernel=${System.getProperty("os.version") ?: "indisponível"}")
            val enforce = try {
                File("/sys/fs/selinux/enforce").readText().trim()
            } catch (e: Exception) { "indisponível (${e.javaClass.simpleName}: ${e.message})" }
            line("SELinux enforce=$enforce")

            var openedPath: String? = null
            for (path in listOf("/dev/uinput", "/dev/input/uinput")) {
                val file = File(path)
                line("--- $path ---")
                line("exists=${file.exists()} isFile=${file.isFile} canRead=${file.canRead()} canWrite=${file.canWrite()}")
                try {
                    val stat = Os.stat(path)
                    line("stat: mode=0${Integer.toOctalString(stat.st_mode and 0x1FF)} uid=${stat.st_uid} gid=${stat.st_gid}")
                    line("access: read=${Os.access(path, OsConstants.R_OK)} write=${Os.access(path, OsConstants.W_OK)}")
                } catch (e: Exception) {
                    line("stat/access falhou: ${e.javaClass.simpleName}: ${e.message}")
                }
                try {
                    val fd = Os.open(path, OsConstants.O_WRONLY or OsConstants.O_NONBLOCK, 0)
                    try {
                        line("OPEN_WRONLY=SUCESSO · descritor aberto sem enviar dados nem ioctl")
                        openedPath = path
                    } finally {
                        Os.close(fd)
                    }
                    break
                } catch (e: Exception) {
                    val detail = if (e is android.system.ErrnoException) " errno=${e.errno} (${e.message})" else ""
                    line("OPEN_WRONLY=FALHOU · ${e.javaClass.simpleName}: ${e.message}$detail")
                }
            }
            if (openedPath != null) {
                line("RESULTADO=UINPUT_PRESENTE_E_ABRIVEL")
                line("Dispositivo $openedPath abriu para escrita. Nenhum teclado foi criado e nenhum evento foi enviado nesta etapa.")
                line("PRÓXIMA_ETAPA=validar ioctl e registro temporário com implementação nativa.")
            } else {
                line("RESULTADO=UINPUT_NAO_ABRIVEL")
                line("Nenhum caminho UINPUT pôde ser aberto pelo UID ${Process.myUid()}.")
                line("PRÓXIMA_ETAPA=avaliar permissões/SELinux/kernel; nenhum evento foi enviado.")
            }
        } catch (e: Exception) {
            line("ERRO_GERAL=${e.javaClass.name}: ${e.message}")
            line(android.util.Log.getStackTraceString(e))
        } finally {
            Binder.restoreCallingIdentity(token)
        }
        return report.toString()
    }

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
            builderClass.getMethod("setAssociatedDisplayId", Int::class.javaPrimitiveType)
                .invoke(builder, 0)
            builderClass.getMethod("setVendorId", Int::class.javaPrimitiveType).invoke(builder, 0x18D1)
            builderClass.getMethod("setProductId", Int::class.javaPrimitiveType).invoke(builder, 0x4EE7)
            builderClass.getMethod("setLanguageTag", String::class.java).invoke(builder, "en-Latn-US")
            builderClass.getMethod("setLayoutType", String::class.java).invoke(builder, "qwerty")
            val config = builderClass.getMethod("build").invoke(builder)
            MidiRuntime.log("VIRTUAL_KEYBOARD", "Registrando teclado virtual no display principal (displayId=0)")
            val keyboard = try {
                val method = inputManagerClass.getMethod("createVirtualKeyboard", configClass)
                MidiRuntime.log("VIRTUAL_KEYBOARD", "API encontrada: InputManager.createVirtualKeyboard")
                method.invoke(inputManager, config)
            } catch (missing: NoSuchMethodException) {
                MidiRuntime.log("VIRTUAL_KEYBOARD", "InputManager não expõe createVirtualKeyboard; tentando InputManagerGlobal")
                val globalClass = Class.forName("android.hardware.input.InputManagerGlobal")
                val global = globalClass.getDeclaredMethod("getInstance").apply { isAccessible = true }.invoke(null)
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
    override fun injectKey(keyCode: Int, down: Boolean, metaState: Int, eventTime: Long, targetUid: Int): Boolean {
        val token = Binder.clearCallingIdentity()
        try {
            val builderClass = Class.forName("android.hardware.input.VirtualKeyEvent\$Builder")
            val builder = builderClass.getConstructor().newInstance()
            builderClass.getMethod("setAction", Int::class.javaPrimitiveType).invoke(builder, if (down) 0 else 1)
            builderClass.getMethod("setKeyCode", Int::class.javaPrimitiveType).invoke(builder, keyCode)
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
            try { injectKey(key, false, 0, SystemClock.uptimeMillis(), targetUid) } catch (_: Exception) {}
        }
        downKeys.clear()
    }

    override fun getProcessUid(): Int = Process.myUid()
}
