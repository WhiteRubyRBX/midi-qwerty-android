package com.whiteruby.midiqwerty.midi

import android.os.Binder
import android.os.Process
import android.system.Os
import android.system.OsConstants
import com.whiteruby.midiqwerty.ipc.IKeyInjectorService
import java.io.File

/**
 * Shizuku-side injector. This diagnostic safely checks UINPUT access before
 * any native ioctl, virtual-device registration, or synthetic key event.
 */
class KeyboardInjectionUserService : IKeyInjectorService.Stub() {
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

            val candidates = listOf("/dev/uinput", "/dev/input/uinput")
            var openedPath: String? = null
            for (path in candidates) {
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

    @Synchronized
    override fun injectKey(
        keyCode: Int,
        down: Boolean,
        metaState: Int,
        eventTime: Long,
        targetUid: Int
    ): Boolean {
        throw IllegalStateException("Injeção pausada: API VirtualKeyboard indisponível no HyperOS. Execute primeiro o diagnóstico UINPUT.")
    }

    @Synchronized
    override fun releaseAll(targetUid: Int) {
        downKeys.clear()
    }

    override fun getProcessUid(): Int = Process.myUid()
}
