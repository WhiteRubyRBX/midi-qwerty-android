package com.whiteruby.midiqwerty.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
    onOpenShizukuNext: () -> Unit
) {
    val service by MidiRuntime.serviceStatus.collectAsState()
    val midi by MidiRuntime.midiStatus.collectAsState()
    val event by MidiRuntime.lastEvent.collectAsState()
    val connected = midi.startsWith("CONECTADO")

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
                        "Entrada do piano, saída pelo teclado do Android.",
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
                            "O envio de teclas exige o Shizuku-Next com permissão concedida.",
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

                Text(
                    "A busca por dispositivos MIDI continua em segundo plano enquanto o serviço estiver ativo.",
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
