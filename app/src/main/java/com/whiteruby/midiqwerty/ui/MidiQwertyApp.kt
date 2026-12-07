package com.whiteruby.midiqwerty.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import com.whiteruby.midiqwerty.midi.KeyMapping
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whiteruby.midiqwerty.midi.MidiRuntime

private val Page = Color(0xFFF5F6F6)
private val Ink = Color(0xFF20292D)
private val Muted = Color(0xFF68757A)
private val Accent = Color(0xFF356B72)
private val Line = Color(0xFFE1E6E6)
private val PanelColor = Color(0xFFFFFFFF)

@Composable
fun MidiQwertyApp(
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRunUinputDiagnostic: () -> Unit,
    onOpenShizukuNext: () -> Unit
) {
    val service by MidiRuntime.serviceStatus.collectAsState()
    val midi by MidiRuntime.midiStatus.collectAsState()
    val event by MidiRuntime.lastEvent.collectAsState()
    val sessionLog by MidiRuntime.sessionLog.collectAsState()
    val clipboard = LocalClipboardManager.current
    val connected = midi.startsWith("CONECTADO")
    var testNote by remember { mutableIntStateOf(60) }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Accent,
            onPrimary = Color.White,
            secondary = Color(0xFF557C80),
            background = Page,
            surface = PanelColor,
            onSurface = Ink,
            onBackground = Ink
        )
    ) {
        Surface(color = Page, modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "MIDI → QWERTY",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                    Text(
                        "Entrada MIDI do piano, saída QWERTY via Shizuku.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted
                    )
                }

                Panel {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(9.dp),
                            shape = CircleShape,
                            color = if (connected) Color(0xFF39845C) else Color(0xFFB18A45)
                        ) {}
                        Text(
                            if (connected) "Piano conectado" else "Aguardando piano",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        midi,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onStart,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Ativar")
                        }
                        OutlinedButton(
                            onClick = onStop,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Parar")
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    SectionTitle("Teste de mapeamento")
                    Panel {
                        Text("Toque em uma tecla para ver a nota MIDI e a saída QWERTY. Este teste é visual: não envia teclas ao Roblox.",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                        PianoTestKeyboard(selectedNote = testNote, onNoteSelected = { testNote = it })
                        val mapped = KeyMapping.forMidiNote(testNote)
                        Text("Nota MIDI $testNote · ${noteName(testNote)}",
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Saída: ${mapped?.label ?: "Sem mapeamento"}",
                            style = MaterialTheme.typography.headlineSmall, color = Accent,
                            fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Text("Role horizontalmente para acessar as 88 teclas.",
                            style = MaterialTheme.typography.labelSmall, color = Muted)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    SectionTitle("Mapeamento")
                    Panel {
                        MappingLine("21–35", "Graves", "Ctrl + tecla")
                        DividerLine()
                        MappingLine("36–96", "Região principal", "Sequência QWERTY")
                        DividerLine()
                        MappingLine("97–108", "Agudas", "Ctrl + tecla")
                        DividerLine()
                        MappingLine("Velocity", "Intensidade", "Alt + tecla")
                        DividerLine()
                        MappingLine("CC64", "Sustain", "Barra de espaço")
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    SectionTitle("Último evento MIDI")
                    Panel {
                        Text(
                            event,
                            color = Ink,
                            style = MaterialTheme.typography.bodyLarge,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    SectionTitle("Saída QWERTY")
                    Panel {
                        Text(
                            service,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Ink
                        )
                        Text(
                            "O Shizuku é o método de saída. Autorize o serviço para enviar as teclas ao aplicativo em primeiro plano.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted
                        )
                        TextButton(
                            onClick = onOpenShizukuNext,
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                        ) {
                            Text("Abrir Shizuku-Next")
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    SectionTitle("Diagnóstico UINPUT") 
                    Panel {
                        Text(
                            "Verifica UID do Shizuku, SELinux, existência, permissões e abertura de /dev/uinput. Nesta etapa não cria teclado nem envia teclas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted
                        )
                        Button(
                            onClick = onRunUinputDiagnostic,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Testar acesso ao UINPUT (Shizuku)")
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    SectionTitle("Diagnóstico completo")
                    Panel {
                        Text(
                            "Registro cronológico desta sessão: MIDI recebido, conexão USB, Shizuku, teclado virtual, teclas DOWN/UP e erros com stack trace.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted
                        )
                        Text(
                            "${sessionLog.length} caracteres registrados",
                            style = MaterialTheme.typography.labelSmall,
                            color = Muted,
                            fontFamily = FontFamily.Monospace
                        )
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(
                                    if (sessionLog.isBlank()) "Ainda não há registros nesta sessão." else sessionLog
                                ))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            enabled = sessionLog.isNotBlank()
                        ) {
                            Text("Copiar log completo")
                        }
                        OutlinedButton(
                            onClick = { MidiRuntime.clearLog() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Limpar log")
                        }
                    }
                }

                Text(
                    "O serviço permanece ativo com uma notificação enquanto estiver ligado. Use Parar para encerrar a leitura MIDI.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Muted
                )
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = PanelColor,
        border = BorderStroke(1.dp, Line)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
            content = content
        )
    }
}

@Composable
private fun SectionTitle(value: String) {
    Text(
        value,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = Ink
    )
}

@Composable
private fun MappingLine(range: String, title: String, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            range,
            modifier = Modifier.width(76.dp),
            color = Accent,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Ink)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

@Composable
private fun DividerLine() {
    HorizontalDivider(color = Line)
}

@Composable
private fun PianoTestKeyboard(selectedNote: Int, onNoteSelected: (Int) -> Unit) {
    val keyWidth = 22.dp
    val keyHeight = 126.dp
    val blackWidth = 13.dp
    val density = LocalDensity.current
    val keyWidthPx = with(density) { keyWidth.toPx() }
    val keyHeightPx = with(density) { keyHeight.toPx() }
    val blackWidthPx = with(density) { blackWidth.toPx() }
    val blackHeightPx = keyHeightPx * 0.62f
    fun isWhite(note: Int) = note % 12 !in setOf(1, 3, 6, 8, 10)
    fun whiteBefore(note: Int) = (21 until note).count(::isWhite)
    val width = keyWidth * 52
    Canvas(Modifier.fillMaxWidth().height(keyHeight).horizontalScroll(rememberScrollState())
        .width(width).pointerInput(keyWidthPx) {
            detectTapGestures { point ->
                var hit: Int? = null
                for (note in 21..108) {
                    if (isWhite(note)) continue
                    val x = whiteBefore(note) * keyWidthPx - blackWidthPx / 2f
                    if (point.x >= x && point.x <= x + blackWidthPx && point.y <= blackHeightPx) {
                        hit = note
                        break
                    }
                }
                if (hit == null) {
                    val index = (point.x / keyWidthPx).toInt().coerceIn(0, 51)
                    hit = (21..108).firstOrNull { isWhite(it) && whiteBefore(it) == index }
                }
                hit?.let(onNoteSelected)
            }
        }) {
        for (note in 21..108) {
            if (!isWhite(note)) continue
            val x = whiteBefore(note) * keyWidthPx
            drawRect(if (note == selectedNote) Color(0xFF9BC9B6) else Color.White,
                Offset(x, 0f), Size(keyWidthPx, keyHeightPx))
            drawRect(Color(0xFFE1E6E6), Offset(x, 0f), Size(keyWidthPx, keyHeightPx),
                style = Stroke(width = 1.dp.toPx()))
        }
        for (note in 21..108) {
            if (isWhite(note)) continue
            val x = whiteBefore(note) * keyWidthPx - blackWidthPx / 2f
            drawRect(if (note == selectedNote) Color(0xFF356B72) else Color(0xFF263238),
                Offset(x, 0f), Size(blackWidthPx, blackHeightPx))
        }
    }
}

private fun noteName(note: Int): String {
    val names = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    return names[note % 12] + (note / 12 - 1)
}
