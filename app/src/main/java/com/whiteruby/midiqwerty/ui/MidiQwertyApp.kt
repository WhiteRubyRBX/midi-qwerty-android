package com.whiteruby.midiqwerty.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.whiteruby.midiqwerty.midi.MidiRuntime

private val Ink = Color(0xFF20232A)
private val Muted = Color(0xFF747B86)
private val Canvas = Color(0xFFF3F5F6)
private val Violet = Color(0xFF6C63A8)

@Composable
fun MidiQwertyApp(
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenShizukuNext: () -> Unit,
    onBaseNoteChanged: (Int) -> Unit,
    initialBaseNote: Int
) {
    val serviceStatus by MidiRuntime.serviceStatus.collectAsState()
    val midiStatus by MidiRuntime.midiStatus.collectAsState()
    val lastEvent by MidiRuntime.lastEvent.collectAsState()
    var baseNote by remember { mutableIntStateOf(initialBaseNote) }

    MaterialTheme {
        Surface(color = Canvas, modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("midi-qwerty :3", style = MaterialTheme.typography.headlineMedium, color = Ink)
                Text("MIDI INPUT  /  KEYBOARD OUTPUT", style = MaterialTheme.typography.labelSmall, color = Muted)
                InfoCard("Entrada MIDI", midiStatus, "Conecte o piano ao celular com um adaptador USB-OTG.", Icons.Outlined.Usb)
                Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFE6E9EE))) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Keyboard, contentDescription = null, tint = Violet)
                            Text("  Saída QWERTY", style = MaterialTheme.typography.titleMedium, color = Ink)
                        }
                        Text(serviceStatus, color = Ink)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onStart, modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Violet)) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null); Text("  Iniciar")
                            }
                            OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Outlined.Stop, contentDescription = null); Text("  Parar")
                            }
                        }
                    }
                }
                Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFE5ECE8))) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Mapeamento", style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text("Nota MIDI inicial: $baseNote", color = Ink)
                        Slider(value = baseNote.toFloat(), onValueChange = {
                            baseNote = it.toInt(); onBaseNoteChanged(baseNote)
                        }, valueRange = 36f..72f, steps = 35)
                        Text("A sequência segue o layout de Virtual Piano. Ajuste a nota inicial para alinhar a região do piano.", color = Muted)
                    }
                }
                InfoCard("Monitor MIDI", lastEvent, "Note On, Note Off e sustain (CC64).", Icons.Outlined.MusicNote)
                Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFE8E7F0))) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Acesso de entrada", style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text("A injeção global de teclas usa Shizuku. Instale e inicie o Shizuku-Next, ative a depuração sem fio e conceda acesso ao app.", color = Muted)
                        OutlinedButton(onClick = onOpenShizukuNext) { Text("Abrir Shizuku-Next") }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Sem login. Sem anúncios. Sem blur de fundo.", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFE5E9EA))) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = Violet)
                Text("  $title", style = MaterialTheme.typography.titleMedium, color = Ink)
            }
            Text(body, color = Ink)
            Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
