package com.whiteruby.midiqwerty.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.whiteruby.midiqwerty.midi.MidiRuntime

private val Ink = Color(0xFF20232A)
private val Muted = Color(0xFF747B86)
private val Canvas = Color(0xFFF4F6F7)
private val Violet = Color(0xFF6556A5)

@Composable
fun MidiQwertyApp(onStart: () -> Unit, onStop: () -> Unit, onOpenShizukuNext: () -> Unit) {
    val service by MidiRuntime.serviceStatus.collectAsState()
    val midi by MidiRuntime.midiStatus.collectAsState()
    val event by MidiRuntime.lastEvent.collectAsState()
    val connected = midi.startsWith("CONECTADO")
    MaterialTheme {
        Surface(color = Canvas, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("midi-qwerty :3", style = MaterialTheme.typography.headlineMedium,
                        color = Ink, fontWeight = FontWeight.SemiBold)
                    Text("PIANO MIDI  →  QWERTY", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
                Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(
                    containerColor = if (connected) Color(0xFFE4F0E8) else Color(0xFFE5EDF5))) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Usb, null, tint = Violet)
                            Text("  Conexão do piano", style = MaterialTheme.typography.titleMedium, color = Ink)
                        }
                        Text(midi, color = Ink, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text("Busca automática a cada 1 segundo enquanto o serviço estiver ativo.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onStart, modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Violet)) {
                                Icon(Icons.Outlined.PlayArrow, null); Text("  Ativar QWERTY")
                            }
                            OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Outlined.Stop, null); Text("  Parar")
                            }
                        }
                    }
                }
                Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Keyboard, null, tint = Violet)
                            Text("  Mapeamento original · 88 teclas", style = MaterialTheme.typography.titleMedium, color = Ink)
                        }
                        MappingLine("21–35", "Graves · Ctrl + tecla")
                        MappingLine("36–96", "Região principal · sequência QWERTY")
                        MappingLine("97–108", "Agudas · Ctrl + tecla")
                        MappingLine("Velocity", "Alt + tecla conforme a velocidade MIDI")
                        MappingLine("CC64", "Barra de espaço para sustain")
                    }
                }
                Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFECE8F5))) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.MusicNote, null, tint = Violet)
                            Text("  Monitor MIDI", style = MaterialTheme.typography.titleMedium, color = Ink)
                        }
                        Text(event, color = Ink, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text("Última nota recebida e tecla QWERTY correspondente.", color = Muted,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFE5EDF5))) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("Saída de teclado", style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text(service, color = Ink)
                        Text("Inicie o Shizuku-Next e conceda permissão para enviar teclas globalmente.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = onOpenShizukuNext) { Text("Abrir Shizuku-Next") }
                    }
                }
                Text("Sem login · sem anúncios · sem blur de fundo", color = Muted,
                    style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun MappingLine(range: String, description: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(9.dp), color = Color(0xFFE4E0F0)) {
            Text(range, Modifier.padding(horizontal = 9.dp, vertical = 6.dp), color = Ink,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
        Text(description, color = Ink, style = MaterialTheme.typography.bodyMedium)
    }
}
