package com.whiteruby.midiqwerty

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.whiteruby.midiqwerty.midi.MidiKeyboardService
import com.whiteruby.midiqwerty.ui.MidiQwertyApp
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private val requestCode = 4107
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { code, result ->
        if (code == requestCode) {
            if (result == PackageManager.PERMISSION_GRANTED) {
                startMidiService()
                Toast.makeText(this, "Shizuku autorizado · QWERTY ativado.", Toast.LENGTH_SHORT).show()
            } else {
                startMidiService()
                Toast.makeText(this, "Busca MIDI ativa; autorize o Shizuku para enviar teclas.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            MidiQwertyApp(
                onStart = ::requestShizukuAndStart,
                onStop = ::stopMidiService,
                onRunUinputDiagnostic = ::runUinputDiagnostic,
                onOpenShizukuNext = {
                    startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                        "https://github.com/rushiranpise/Shizuku-Next/releases"
                    )))
                }
            )
        }
        // Android 13+ requires notification permission for the persistent FGS notice to appear normally.
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4108)
        }
        // Start MIDI discovery immediately; it does not require Shizuku.
        startMidiService()
    }

    private fun requestShizukuAndStart() {
        if (!Shizuku.pingBinder()) {
            startMidiService()
            Toast.makeText(this, "Busca do piano ativa. Inicie Shizuku-Next e autorize o app.", Toast.LENGTH_LONG).show()
        } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            startMidiService()
        } else {
            Shizuku.addRequestPermissionResultListener(permissionListener)
            Shizuku.requestPermission(requestCode)
        }
    }

    private fun startMidiService() {
        startForegroundService(Intent(this, MidiKeyboardService::class.java))
    }
    private fun runUinputDiagnostic() {
        startService(Intent(this, MidiKeyboardService::class.java).apply {
            action = MidiKeyboardService.ACTION_RUN_UINPUT_DIAGNOSTIC
        })
        Toast.makeText(this, "Executando diagnóstico UINPUT pelo Shizuku…", Toast.LENGTH_SHORT).show()
    }
    private fun stopMidiService() {
        stopService(Intent(this, MidiKeyboardService::class.java))
    }
    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }
}
