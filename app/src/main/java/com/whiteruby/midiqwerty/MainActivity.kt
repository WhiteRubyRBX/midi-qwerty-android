package com.whiteruby.midiqwerty

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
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
            if (result == PackageManager.PERMISSION_GRANTED) startMidiService()
            else {
                startMidiService()
                Toast.makeText(this, "Piano detectável; conceda Shizuku para enviar teclas.", Toast.LENGTH_LONG).show()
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
                onOpenShizukuNext = {
                    startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                        "https://github.com/rushiranpise/Shizuku-Next/releases"
                    )))
                },
                onBaseNoteChanged = { value ->
                    getSharedPreferences("midi-qwerty", MODE_PRIVATE).edit()
                        .putInt("base_note", value).apply()
                },
                initialBaseNote = getSharedPreferences("midi-qwerty", MODE_PRIVATE)
                    .getInt("base_note", 48)
            )
        }
    }

    private fun requestShizukuAndStart() {
        if (!Shizuku.pingBinder()) {
            startMidiService()
            Toast.makeText(this, "Busca MIDI iniciada. Inicie o Shizuku-Next para habilitar as teclas QWERTY.", Toast.LENGTH_LONG).show()
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) startMidiService()
        else {
            Shizuku.addRequestPermissionResultListener(permissionListener)
            Shizuku.requestPermission(requestCode)
        }
    }

    private fun startMidiService() {
        val intent = Intent(this, MidiKeyboardService::class.java)
        startForegroundService(intent)
        Toast.makeText(this, "Busca do piano MIDI iniciada.", Toast.LENGTH_SHORT).show()
    }

    private fun stopMidiService() {
        stopService(Intent(this, MidiKeyboardService::class.java))
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }
}
