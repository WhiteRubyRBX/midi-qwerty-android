package com.whiteruby.midiqwerty.midi

import android.os.Binder
import android.os.Process
import android.system.Os
import android.system.OsConstants
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService
import java.io.File

class KeyboardInjectionUserService : IKeyInjectorService.Stub() {
    private val downKeys = linkedSetOf<Int>()
    private var uinputFd: Int = -1

    private object NativeUInput {
        init { System.loadLibrary("midiqwerty_uinput") }
        external fun nativeCreateKeyboard(): Int
        external fun nativeSendKey(fd: Int, keyCode: Int, down: Boolean): Int
        external fun nativeDestroyKeyboard(fd: Int): Int
    }

    private fun ensureUinputKeyboard(): Int {
        if (uinputFd >= 0) return uinputFd
        val fd = NativeUInput.nativeCreateKeyboard()
        if (fd < 0) throw IllegalStateException("UINPUT_CREATE falhou: errno=${-fd}")
        uinputFd = fd
        MidiRuntime.service("Teclado UINPUT registrado no Android · fd=$fd")
        return fd
    }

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
                line("Dispositivo $openedPath abriu para escrita.")
                try {
                    val testFd = NativeUInput.nativeCreateKeyboard()
                    if (testFd < 0) {
                        line("UI_DEV_CREATE=FALHOU · errno=${-testFd}")
                    } else {
                        line("UI_DEV_CREATE=SUCESSO · teclado virtual registrado · fd=$testFd")
                        val destroyResult = NativeUInput.nativeDestroyKeyboard(testFd)
                        line(if (destroyResult == 0) "UI_DEV_DESTROY=SUCESSO · dispositivo temporário removido" else "UI_DEV_DESTROY=FALHOU · errno=${-destroyResult}")
                    }
                } catch (e: Throwable) {
                    line("ERRO_NATIVE=${e.javaClass.name}: ${e.message}")
                    line(android.util.Log.getStackTraceString(e))
                }
                line("PRÓXIMA_ETAPA=teclado persistente para eventos MIDI Note On/Off.")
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

    @Synchronized
    override fun injectKey(keyCode: Int, down: Boolean, metaState: Int, eventTime: Long, targetUid: Int): Boolean {
        val token = Binder.clearCallingIdentity()
        try {
            val fd = ensureUinputKeyboard()
            val result = NativeUInput.nativeSendKey(fd, keyCode, down)
            if (result != 0) {
                val errno = -result
                MidiRuntime.error("UINPUT_KEY", "Falha ${if (down) "KEY_DOWN" else "KEY_UP"} keyCode=$keyCode errno=$errno")
                throw IllegalStateException("UINPUT_SEND falhou: errno=$errno · keyCode=$keyCode")
            }
            if (down) downKeys.add(keyCode) else downKeys.remove(keyCode)
            MidiRuntime.log("UINPUT_KEY", "${if (down) "DOWN" else "UP"} keyCode=$keyCode fd=$fd")
            return true
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    @Synchronized
    override fun releaseAll(targetUid: Int) {
        val token = Binder.clearCallingIdentity()
        try {
            val fd = uinputFd
            var resetDevice = false
            downKeys.toList().forEach { key ->
                if (fd >= 0) {
                    val result = runCatching {
                        NativeUInput.nativeSendKey(fd, key, false)
                    }.getOrElse {
                        MidiRuntime.error("UINPUT_RELEASE", "Falha ao liberar keyCode=$key", it)
                        resetDevice = true
                        0
                    }
                    if (result != 0) {
                        MidiRuntime.error("UINPUT_RELEASE", "KEY_UP falhou keyCode=$key errno=${-result}")
                        resetDevice = true
                    }
                }
            }
            downKeys.clear()

            // If any KEY_UP failed, destroy the virtual device. Kernel teardown releases
            // its remaining pressed state instead of leaving a key stuck across sessions.
            if (resetDevice && uinputFd >= 0) {
                val oldFd = uinputFd
                uinputFd = -1
                val result = NativeUInput.nativeDestroyKeyboard(oldFd)
                MidiRuntime.log("UINPUT", "Dispositivo recriado após falha de liberação · fd=$oldFd · resultado=$result")
            }
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    @Synchronized
    private fun destroyUinputKeyboard() {
        releaseAll(-1)
        if (uinputFd >= 0) {
            val fd = uinputFd
            uinputFd = -1
            val result = NativeUInput.nativeDestroyKeyboard(fd)
            MidiRuntime.log("UINPUT", "Teclado virtual destruído · fd=$fd · resultado=$result")
        }
    }

    override fun getProcessUid(): Int = Process.myUid()
}
